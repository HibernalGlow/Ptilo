package org.ptilo.infrastructure.network

import ceui.lisa.http.AppApiTimeouts
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * 桌面与 CLI 共用的网络客户端工厂：
 * 直接复用 `upstream/pixiv-shaft` 的 `PixivHeaders`、`AppApiTimeouts` 与 `ImageHostManager` 源码。
 */
object PixivNetworkFactory {

    fun createApiClient(
        settings: PtiloSettings,
        bearerTokenProvider: () -> String? = { null },
        onRefreshToken: (() -> String?)? = null
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(AppApiTimeouts.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(AppApiTimeouts.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(AppApiTimeouts.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .dns(DoHDnsResolver(settings.useSecureDns, settings.directConnect))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))

        configureProxy(builder, settings)

        builder.addInterceptor { chain ->
            val original = chain.request()
            val nonce = PixivHeaderCompat.createNonce()
            val reqBuilder = original.newBuilder()
                .header("User-Agent", PixivHeaderCompat.USER_AGENT)
                .header("App-OS", "android")
                .header("App-OS-Version", PixivHeaderCompat.APP_OS_VERSION)
                .header("App-Version", PixivHeaderCompat.APP_VERSION)
                .header("X-Client-Time", nonce.clientTime)
                .header("X-Client-Hash", nonce.clientHash)
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8,ja;q=0.7")

            val token = bearerTokenProvider()
            if (!token.isNullOrBlank() && original.header("Authorization") == null) {
                reqBuilder.header("Authorization", if (token.startsWith("Bearer ")) token else "Bearer $token")
            }
            chain.proceed(reqBuilder.build())
        }

        if (onRefreshToken != null) {
            builder.addInterceptor(TokenRefreshInterceptor(onRefreshToken))
        }

        if (settings.appApiProxy.isNotBlank()) {
            builder.addInterceptor { chain ->
                val req = chain.request()
                val rewritten = AppApiProxyRewriter.rewrite(req.url, settings.appApiProxy)
                chain.proceed(if (rewritten != req.url) req.newBuilder().url(rewritten).build() else req)
            }
        }

        return builder.build()
    }

    fun createOAuthClient(settings: PtiloSettings): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(AppApiTimeouts.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(AppApiTimeouts.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(AppApiTimeouts.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .dns(DoHDnsResolver(settings.useSecureDns, settings.directConnect))
            .protocols(listOf(Protocol.HTTP_1_1))

        configureProxy(builder, settings)

        builder.addInterceptor { chain ->
            val original = chain.request()
            val nonce = PixivHeaderCompat.createNonce()
            val reqBuilder = original.newBuilder()
                .header("User-Agent", PixivHeaderCompat.USER_AGENT)
                .header("App-OS", "android")
                .header("App-OS-Version", PixivHeaderCompat.APP_OS_VERSION)
                .header("App-Version", PixivHeaderCompat.APP_VERSION)
                .header("X-Client-Time", nonce.clientTime)
                .header("X-Client-Hash", nonce.clientHash)
            if (settings.appApiProxy.isNotBlank()) {
                val rewritten = AppApiProxyRewriter.rewrite(original.url, settings.appApiProxy)
                if (rewritten != original.url) reqBuilder.url(rewritten)
            }
            chain.proceed(reqBuilder.build())
        }

        return builder.build()
    }

    fun createImageClient(settings: PtiloSettings): OkHttpClient {
        val rawTimeout = if (settings.imageReadTimeoutSeconds > 0) settings.imageReadTimeoutSeconds else settings.imageReadTimeout
        val timeout = ceui.lisa.http.ImageReadTimeout.clampSeconds(rawTimeout, settings.directConnect).toLong()
        // 桌面瀑布流同时展示 16~24 张缩略图，默认 maxRequestsPerHost=5 会导致严重排队；提升单域名并发与连接池复用
        val imageDispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        }
        val builder = OkHttpClient.Builder()
            .dispatcher(imageDispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .dns(DoHDnsResolver(settings.useSecureDns, settings.directConnect))
            .addNetworkInterceptor(BufferCorruptionGuardInterceptor())

        configureProxy(builder, settings)

        val isolatedNoSni = settings.allowInsecureNoSniImageTls &&
            settings.directConnect &&
            settings.imageHostMode == ImageHostMode.PIXIV

        if (isolatedNoSni) {
            builder.protocols(listOf(Protocol.HTTP_1_1))
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
            }
            builder.sslSocketFactory(NoSniSocketFactory(sslContext.socketFactory), trustAll)
            builder.hostnameVerifier(HostnameVerifier { hostname, _ ->
                hostname.lowercase() in DoHDnsResolver.PIXIV_IMAGE_HOSTS
            })
        } else {
            builder.protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        }

        builder.addInterceptor { chain ->
            val req = chain.request()
            val rawUrl = req.url.toString()
            val rewritten = ImageUrlRewriter.rewrite(rawUrl, settings.imageHostMode, settings.customImageHost)
            val newReq = req.newBuilder()
                .apply { if (rewritten != rawUrl) url(rewritten) }
                .header("Referer", "https://app-api.pixiv.net/")
                .build()
            chain.proceed(newReq)
        }

        return builder.build()
    }

    private fun configureProxy(builder: OkHttpClient.Builder, settings: PtiloSettings) {
        when (settings.desktopProxyType) {
            ProxyType.DIRECT -> builder.proxy(Proxy.NO_PROXY)
            ProxyType.SYSTEM -> Unit
            ProxyType.HTTP -> if (settings.desktopProxyHost.isNotBlank() && settings.desktopProxyPort > 0) {
                builder.proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(settings.desktopProxyHost, settings.desktopProxyPort)))
            }
            ProxyType.SOCKS5 -> if (settings.desktopProxyHost.isNotBlank() && settings.desktopProxyPort > 0) {
                builder.proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress(settings.desktopProxyHost, settings.desktopProxyPort)))
            }
        }
    }

    private class TokenRefreshInterceptor(
        private val onRefreshToken: () -> String?
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val req = chain.request()
            val resp = chain.proceed(req)
            if (resp.code != 400) return resp

            val body = runCatching { resp.peekBody(16 * 1024).string() }.getOrDefault("")
            if (body.contains("Error occurred at the OAuth process")) {
                val refreshed = onRefreshToken()
                if (!refreshed.isNullOrBlank()) {
                    resp.close()
                    val replayed = req.newBuilder()
                        .header("Authorization", if (refreshed.startsWith("Bearer ")) refreshed else "Bearer $refreshed")
                        .build()
                    return chain.proceed(replayed)
                }
            }
            return resp
        }
    }

    private class NoSniSocketFactory(private val delegate: SSLSocketFactory) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
        override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket {
            val socket = s ?: throw IOException("Socket cannot be null")
            val ssl = delegate.createSocket(socket, null, port, autoClose) as SSLSocket
            ssl.enabledProtocols = ssl.supportedProtocols
            return ssl
        }
        override fun createSocket(host: String?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(host: InetAddress?, port: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket = throw UnsupportedOperationException()
    }

    /**
     * 对齐上游 `ceui.lisa.http.BufferCorruptionGuardInterceptor`：
     * 将 OkHttp/Okio 并发写缓冲导致的 RuntimeException 降级为 IOException，
     * 挂载于 networkInterceptor 以便触发连接的暴力拆除与重试。
     */
    private class BufferCorruptionGuardInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            return try {
                chain.proceed(request)
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                throw IOException("okhttp internal state corrupted for ${request.url}", e)
            }
        }
    }
}
