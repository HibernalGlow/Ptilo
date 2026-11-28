package org.ptilo.infrastructure.booru

import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.source.BooruProxyMode
import org.ptilo.core.domain.source.BooruSiteConfig

class BooruAuthRequiredException(
    val sourceId: String,
    message: String
) : Exception(message)

class BooruHttpException(
    val sourceId: String,
    val statusCode: Int,
    message: String
) : Exception(message)

/**
 * 站点级令牌桶/最小间隔限流器，确保并发请求安全排队且不突破上游速率限制（如 e621 的 1 req/s）。
 */
class SiteRateLimiter(
    private val minIntervalMs: Long,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val sleepFn: suspend (Long) -> Unit = { delay(it) }
) {
    private val mutex = Mutex()
    private var lastRequestAtMs: Long = Long.MIN_VALUE

    suspend fun acquire() {
        if (minIntervalMs <= 0L) return
        mutex.withLock {
            val now = nowMs()
            if (lastRequestAtMs != Long.MIN_VALUE) {
                val elapsed = now - lastRequestAtMs
                val wait = minIntervalMs - elapsed
                if (wait > 0L) {
                    sleepFn(wait)
                }
            }
            lastRequestAtMs = nowMs()
        }
    }
}

data class GlobalProxyFallback(
    val type: ProxyType = ProxyType.SYSTEM,
    val host: String = "",
    val port: Int = 7890
)

object BooruHttpClientFactory {
    fun buildClient(
        site: BooruSiteConfig,
        globalProxy: GlobalProxyFallback = GlobalProxyFallback(),
        baseClient: OkHttpClient? = null
    ): OkHttpClient {
        val builder = (baseClient?.newBuilder() ?: OkHttpClient.Builder())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)

        val resolvedProxy = when (site.proxy.mode) {
            BooruProxyMode.DIRECT -> Proxy.NO_PROXY
            BooruProxyMode.HTTP -> buildProxy(Proxy.Type.HTTP, site.proxy.host, site.proxy.port)
            BooruProxyMode.SOCKS5 -> buildProxy(Proxy.Type.SOCKS, site.proxy.host, site.proxy.port)
            BooruProxyMode.FOLLOW_GLOBAL -> when (globalProxy.type) {
                ProxyType.DIRECT -> Proxy.NO_PROXY
                ProxyType.SYSTEM -> null
                ProxyType.HTTP -> buildProxy(Proxy.Type.HTTP, globalProxy.host, globalProxy.port)
                ProxyType.SOCKS5 -> buildProxy(Proxy.Type.SOCKS, globalProxy.host, globalProxy.port)
            }
        }
        if (resolvedProxy != null) {
            builder.proxy(resolvedProxy)
        }
        return builder.build()
    }

    private fun buildProxy(type: Proxy.Type, host: String, port: Int): Proxy? {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) return null
        return Proxy(type, InetSocketAddress(cleanHost, port))
    }
}

internal object BooruJson {
    val instance = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
}

internal suspend fun OkHttpClient.executeBooruGet(
    site: BooruSiteConfig,
    url: String,
    rateLimiter: SiteRateLimiter,
    useBasicAuth: Boolean = false
): String {
    rateLimiter.acquire()
    return withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", site.effectiveUserAgent())
            .header("Accept", "application/json")
        if (useBasicAuth && site.username.isNotBlank() && site.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(site.username.trim(), site.apiKey.trim()))
        }
        newCall(reqBuilder.build()).execute().use { response ->
            val body = response.body.string()
            if (response.code == 401) {
                throw BooruAuthRequiredException(
                    sourceId = site.id,
                    message = "${site.displayName} 需要有效凭据（HTTP 401），请在「设置 → 多图源与 Booru」填写 API Key / User ID 或账号。"
                )
            }
            if (!response.isSuccessful) {
                throw BooruHttpException(
                    sourceId = site.id,
                    statusCode = response.code,
                    message = "${site.displayName} 请求失败（HTTP ${response.code}）"
                )
            }
            body
        }
    }
}

internal fun JsonObject.str(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

internal fun JsonObject.strOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

internal fun JsonObject.intVal(key: String, default: Int = 0): Int =
    (this[key] as? JsonPrimitive)?.intOrNull ?: default

internal fun JsonObject.longOrNull(key: String): Long? =
    (this[key] as? JsonPrimitive)?.longOrNull

internal fun JsonObject.boolVal(key: String, default: Boolean = false): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

internal fun JsonElement.asJsonObjectOrNull(): JsonObject? = this as? JsonObject

internal fun normalizeMediaUrl(baseUrl: String, raw: String?): String {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty()) return ""
    return when {
        clean.startsWith("https://") || clean.startsWith("http://") -> clean
        clean.startsWith("//") -> "https:$clean"
        clean.startsWith("/") -> "${baseUrl.trimEnd('/')}$clean"
        else -> "${baseUrl.trimEnd('/')}/$clean"
    }
}
