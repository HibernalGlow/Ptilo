package org.ptilo.infrastructure.network

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/** Routes requests to PiPixiv's isolated strict client and governs Ptilo fallback only. */
internal class PixivEchInterceptor(
    private val strict: Boolean,
    private val client: OkHttpClient = echClient()
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.isHttps || request.url.port != 443 || request.url.host !in pixivEchHosts) {
            if (strict) throw IOException("该目标没有经过验证的 ECH 入口")
            return chain.proceed(request)
        }

        return try {
            val reply = exchange(chain, request)
            reply.newBuilder().request(reply.request.withEchTrace("ECH 已接受 · 证书及主机名验证通过")).build()
        } catch (failure: IOException) {
            // TLS and post-connect failures are terminal. An ambiguous OAuth POST must not be replayed.
            if (strict || chain.call().isCanceled() || !isSafeEchFallback(failure)) throw failure
            chain.proceed(request.withEchTrace("ECH 连接未建立：${failure.javaClass.simpleName}"))
        }
    }

    private fun exchange(chain: Interceptor.Chain, request: Request): Response {
        if (chain.call().isCanceled()) throw IOException("Canceled")
        val response = client.newCall(request.withOneShotBody()).execute()
        if (!chain.call().isCanceled()) return response
        response.close()
        throw IOException("Canceled")
    }
}

private fun Request.withOneShotBody(): Request {
    val original = body ?: return this
    if (original.isOneShot()) return this
    val oneShot = object : RequestBody() {
        override fun contentType() = original.contentType()
        override fun contentLength() = original.contentLength()
        override fun writeTo(sink: BufferedSink) = original.writeTo(sink)
        override fun isDuplex() = original.isDuplex()
        override fun isOneShot() = true
    }
    return newBuilder().method(method, oneShot).build()
}

internal fun isSafeEchFallback(error: IOException): Boolean =
    PiPixivApiBridge.wasEchRejected(error) || error is ConnectException || error is NoRouteToHostException ||
        error is UnknownHostException

private fun echClient(): OkHttpClient = PiPixivApiBridge.ech(OkHttpClient.Builder())
    // HTTP/1.1 avoids relying on platform-specific ALPN for the per-client Conscrypt provider.
    .protocols(listOf(Protocol.HTTP_1_1))
    // Recover from an unreachable edge without repeating an OAuth or other body-bearing request.
    .retryOnConnectionFailure(true)
    .followRedirects(false)
    .callTimeout(20, TimeUnit.SECONDS)
    .connectTimeout(4, TimeUnit.SECONDS)
    .build()
    .let { upstream -> upstream.newBuilder().dns(upstream.dns.withoutFakeEchOrigins()).build() }

private fun Request.withEchTrace(status: String): Request = newBuilder().tag(EchTrace::class.java, EchTrace(status)).build()

internal data class EchTrace(val status: String)

internal data class QuicFallback(val reason: String)

internal fun Request.withQuicFallback(reason: String): Request =
    newBuilder().tag(QuicFallback::class.java, QuicFallback(reason)).build()

internal fun Response.transportDescription(): String = listOfNotNull(
    protocol.toString(), request.tag(EchTrace::class.java)?.status, request.tag(QuicFallback::class.java)?.reason
).joinToString(" · ")
