package org.ptilo.infrastructure.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.IOException
import java.nio.ByteBuffer

internal class PixivEchInterceptor(
    private val strict: Boolean,
    private val config: () -> ByteArray = PixivEchConfigSource::get,
    private val exchange: (ByteArray, ByteArray, ByteArray) -> ByteArray = PixivNativeEch::exchange
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.isHttps || request.url.port != 443 || request.url.host !in hosts) {
            if (strict) throw IOException("该目标没有经过验证的 ECH 入口")
            return chain.proceed(request)
        }
        val ech = try {
            config()
        } catch (error: IOException) {
            if (strict || chain.call().isCanceled()) throw error
            return chain.proceed(request.newBuilder().tag(EchTrace::class.java, EchTrace("ECH 配置不可用")).build())
        }
        val body = request.body
        val declaredSize = body?.contentLength() ?: 0
        if (body?.isDuplex() == true || body?.isOneShot() == true || declaredSize !in 0..MAX_UPLOAD_BYTES) {
            if (strict) throw IOException("ECH 后端不支持该请求体")
            return chain.proceed(request)
        }
        val payload = body?.let { Buffer().apply { it.writeTo(this) }.readByteArray() } ?: ByteArray(0)
        if (payload.size > MAX_UPLOAD_BYTES) throw IOException("ECH 请求体超出大小限制")
        val headers = request.headers.map { (name, value) -> listOf(name, value) }.toMutableList()
        if (request.header("Content-Type") == null) {
            body?.contentType()?.let { headers.add(listOf("Content-Type", it.toString())) }
        }
        val remainingMs = chain.call().timeout().let { timeout ->
            if (timeout.hasDeadline()) ((timeout.deadlineNanoTime() - System.nanoTime()) / 1_000_000L).coerceIn(1, 30_000)
            else 30_000L
        }
        val timeout = minOf(remainingMs, chain.readTimeoutMillis().takeIf { it > 0 }?.toLong() ?: 30_000L).toInt()
        val meta = Metadata(request.url.toString(), request.method, headers, timeout, body != null)
        if (chain.call().isCanceled()) throw IOException("Canceled")
        val start = System.currentTimeMillis()
        val encoded = exchange(ech, Json.encodeToString(Metadata.serializer(), meta).encodeToByteArray(), payload)
        if (chain.call().isCanceled()) throw IOException("Canceled")
        if (encoded.size < 4) throw IOException("ECH 后端返回无效数据")
        val length = ByteBuffer.wrap(encoded, 0, 4).int
        if (length !in 1..minOf(65_536, encoded.size - 4)) throw IOException("ECH 后端返回无效状态")
        val result = runCatching { Json.decodeFromString<Reply>(encoded.decodeToString(4, 4 + length)) }
            .getOrElse { throw IOException("ECH 后端返回无效状态") }
        if (result.error != null) {
            // Retry only when native reports that no HTTP request was sent. Certificate errors are terminal.
            if (!strict && result.error in setOf("config", "connect", "rejected")) {
                val reason = when (result.error) {
                    "connect" -> "ECH TCP 连接失败"
                    "rejected" -> "服务端未接受 ECH"
                    else -> "ECH 配置无效"
                }
                return chain.proceed(request.newBuilder().tag(EchTrace::class.java, EchTrace(reason)).build())
            }
            throw IOException("ECH 请求失败：${result.error}")
        }
        if (result.code !in 100..599) throw IOException("ECH 后端返回无效 HTTP 状态")
        val response = Response.Builder().request(request.newBuilder()
            .tag(EchTrace::class.java, EchTrace("ECH 已接受 · 证书及主机名验证通过"))
            .build())
            .protocol(if (result.version == "h2") Protocol.HTTP_2 else Protocol.HTTP_1_1)
            .code(result.code).message("")
            .sentRequestAtMillis(start).receivedResponseAtMillis(System.currentTimeMillis())
        result.headers.forEach { header ->
            if (header.size != 2) throw IOException("ECH 后端返回无效响应头")
            response.addHeader(header[0], header[1])
        }
        val type = result.headers.firstOrNull { it.firstOrNull()?.equals("content-type", true) == true }?.getOrNull(1)
        return response.body(encoded.copyOfRange(4 + length, encoded.size).toResponseBody(type?.toMediaTypeOrNull())).build()
    }

    @Serializable
    private data class Metadata(
        val url: String,
        val method: String,
        val headers: List<List<String>>,
        val timeoutMs: Int,
        val hasBody: Boolean
    )

    @Serializable
    private data class Reply(val code: Int, val version: String, val headers: List<List<String>>, val error: String? = null)

    companion object {
        val hosts = setOf("app-api.pixiv.net", "oauth.secure.pixiv.net", "accounts.pixiv.net")
        private const val MAX_UPLOAD_BYTES = 1024L * 1024
    }
}

internal data class EchTrace(val status: String)

internal data class QuicFallback(val reason: String)

internal fun okhttp3.Request.withQuicFallback(reason: String): okhttp3.Request =
    newBuilder().tag(QuicFallback::class.java, QuicFallback(reason)).build()

internal fun Response.transportDescription(): String = listOfNotNull(
    protocol.toString(), request.tag(EchTrace::class.java)?.status, request.tag(QuicFallback::class.java)?.reason
).joinToString(" · ")
