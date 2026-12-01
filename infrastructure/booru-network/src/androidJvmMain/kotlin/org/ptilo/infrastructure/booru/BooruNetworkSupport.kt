package org.ptilo.infrastructure.booru

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.security.MessageDigest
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
import okhttp3.Authenticator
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
    message: String,
    val endpoint: String = "",
    val retryAfterMs: Long? = null,
    val responsePreview: String = ""
) : Exception(message)

class BooruParseException(
    val sourceId: String,
    val endpoint: String,
    val responsePreview: String,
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

object BooruPasswordHashHelper {
    private val HEX_40_REGEX = Regex("^[0-9a-fA-F]{40}$")

    fun isAlreadySha1Hex(value: String): Boolean = HEX_40_REGEX.matches(value.trim())

    /**
     * 计算 Moebooru 兼容的 SHA-1 password_hash：
     * - Yande.re / 标准 Moebooru 盐值模板：`choujin-steiner--<password>--`
     * - Konachan 盐值模板：`So-I-Heard-You-Like-Mupkids-?--<password>--`
     */
    fun computeMoebooruHash(plainPassword: String, saltTemplate: String = "choujin-steiner--%s--"): String {
        val raw = saltTemplate.replace("%s", plainPassword)
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

object BooruHttpClientFactory {
    fun buildClient(
        site: BooruSiteConfig,
        globalProxy: GlobalProxyFallback = GlobalProxyFallback(),
        baseClient: OkHttpClient? = null,
        globalConnectTimeoutSeconds: Int = 15,
        globalReadTimeoutSeconds: Int = 20
    ): OkHttpClient {
        val connectSec = site.effectiveConnectTimeoutSeconds(globalConnectTimeoutSeconds).toLong()
        val readSec = site.effectiveReadTimeoutSeconds(globalReadTimeoutSeconds).toLong()
        val builder = (baseClient?.newBuilder() ?: OkHttpClient.Builder())
            .connectTimeout(connectSec, TimeUnit.SECONDS)
            .readTimeout(readSec, TimeUnit.SECONDS)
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
        if (site.proxy.mode == BooruProxyMode.HTTP && site.proxy.hasAuth()) {
            val credential = Credentials.basic(site.proxy.username.trim(), site.proxy.password)
            builder.proxyAuthenticator(Authenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) return@Authenticator null
                response.request.newBuilder()
                    .header("Proxy-Authorization", credential)
                    .build()
            })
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

internal fun Request.Builder.applyBooruHeaders(
    site: BooruSiteConfig,
    useBasicAuth: Boolean = false,
    useBearerToken: Boolean = false,
    includeAcceptJson: Boolean = true,
    globalDefaultUa: String = ""
): Request.Builder {
    header("User-Agent", site.effectiveUserAgent(globalDefaultUa))
    if (includeAcceptJson) {
        header("Accept", "application/json")
    }
    if (site.customReferer.isNotBlank()) {
        header("Referer", site.customReferer.trim())
    }
    if (site.cookieHeader.isNotBlank()) {
        header("Cookie", site.cookieHeader.trim())
    }
    if (useBasicAuth && site.username.isNotBlank() && site.apiKey.isNotBlank()) {
        header("Authorization", Credentials.basic(site.username.trim(), site.apiKey.trim()))
    } else if (useBearerToken && site.authToken.isNotBlank()) {
        val token = site.authToken.trim()
        header("Authorization", if (token.startsWith("Bearer ", ignoreCase = true)) token else "Bearer $token")
    }
    site.customHeaders.forEach { (k, v) ->
        val key = k.trim()
        val value = v.trim()
        if (key.isNotEmpty() && value.isNotEmpty()) {
            header(key, value)
        }
    }
    return this
}

internal fun buildBooruMediaHeaders(site: BooruSiteConfig): Map<String, String> = buildMap {
    put("User-Agent", site.effectiveUserAgent())
    put("Referer", site.effectiveReferer())
    if (site.cookieHeader.isNotBlank()) {
        put("Cookie", site.cookieHeader.trim())
    }
    site.customHeaders.forEach { (k, v) ->
        val key = k.trim()
        val value = v.trim()
        if (key.isNotEmpty() && value.isNotEmpty()) put(key, value)
    }
}

internal suspend fun OkHttpClient.executeBooruGet(
    site: BooruSiteConfig,
    url: String,
    rateLimiter: SiteRateLimiter,
    useBasicAuth: Boolean = false,
    useBearerToken: Boolean = false,
    retryCount: Int = 0
): String {
    val maxAttempts = (retryCount.coerceIn(0, 3)) + 1
    var lastError: Throwable? = null
    for (attempt in 1..maxAttempts) {
        rateLimiter.acquire()
        try {
            return withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .applyBooruHeaders(site = site, useBasicAuth = useBasicAuth, useBearerToken = useBearerToken)
                    .build()
                newCall(request).execute().use { response ->
                    val body = response.body.string()
                    if (response.code == 401) {
                        throw BooruAuthRequiredException(
                            sourceId = site.id,
                            message = "${site.displayName} 需要有效凭据（HTTP 401），请在「设置 → 多图源与 Booru → 账号与凭据」配置账号或 API Key。"
                        )
                    }
                    if (!response.isSuccessful) {
                        val retryAfterMs = response.header("Retry-After")?.trim()?.toLongOrNull()?.let { it * 1000L }
                        throw BooruHttpException(
                            sourceId = site.id,
                            statusCode = response.code,
                            message = "${site.displayName} 请求失败（HTTP ${response.code}）",
                            endpoint = url,
                            retryAfterMs = retryAfterMs,
                            responsePreview = body.take(200)
                        )
                    }
                    body
                }
            }
        } catch (authErr: BooruAuthRequiredException) {
            throw authErr
        } catch (httpErr: BooruHttpException) {
            val retryable = httpErr.statusCode == 502 || httpErr.statusCode == 504 || httpErr.statusCode == 429
            lastError = httpErr
            if (!retryable || attempt >= maxAttempts) throw httpErr
            val backoff = httpErr.retryAfterMs?.coerceIn(500L, 15_000L) ?: (400L * attempt)
            delay(backoff)
        } catch (ioErr: IOException) {
            lastError = ioErr
            if (attempt >= maxAttempts) throw ioErr
            delay(400L * attempt)
        }
    }
    throw lastError ?: IOException("${site.displayName} 请求失败")
}

internal fun parseBooruJsonArray(
    site: BooruSiteConfig,
    endpoint: String,
    body: String
): kotlinx.serialization.json.JsonArray {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) return kotlinx.serialization.json.JsonArray(emptyList())
    val element = try {
        BooruJson.instance.parseToJsonElement(trimmed)
    } catch (e: Throwable) {
        val hint = if (trimmed.startsWith("<")) "（上游返回了 HTML/过盾页面而非 JSON）" else ""
        throw BooruParseException(
            sourceId = site.id,
            endpoint = endpoint,
            responsePreview = trimmed.take(200),
            message = "${site.displayName} 响应解析失败$hint：${e.message ?: e::class.simpleName}"
        )
    }
    if (element is kotlinx.serialization.json.JsonArray) return element
    val errMsg = (element as? JsonObject)?.let { obj ->
        obj.strOrNull("message") ?: obj.strOrNull("error") ?: obj.strOrNull("reason")
    }
    throw BooruParseException(
        sourceId = site.id,
        endpoint = endpoint,
        responsePreview = trimmed.take(200),
        message = if (!errMsg.isNullOrBlank()) {
            "${site.displayName} 返回异常响应：$errMsg"
        } else {
            "${site.displayName} 预期返回 JSON 数组，但收到非数组响应"
        }
    )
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
