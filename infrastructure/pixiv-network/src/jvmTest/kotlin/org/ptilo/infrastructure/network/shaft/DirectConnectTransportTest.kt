package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.net.SocketAddress
import java.util.concurrent.TimeUnit

class DirectConnectTransportTest {
    @Test
    fun onlyOfficialHttpsOriginsWithoutProxyUseQuic() {
        fun allowed(url: String, proxy: Proxy? = Proxy.NO_PROXY, selector: ProxySelector? = null) =
            DirectConnectPolicy.shouldIntercept(Request.Builder().url(url).build(), proxy, selector)
        assertTrue(allowed("https://app-api.pixiv.net/v1/illust/detail"))
        assertTrue(allowed("https://oauth.secure.pixiv.net/auth/token"))
        assertFalse(allowed("http://app-api.pixiv.net/"))
        assertFalse(allowed("https://app-api.pixiv.net:8443/"))
        assertFalse(allowed("https://app-api.pixiv.net.example.com/"))
        assertFalse(allowed("https://pixshaft.com/"))
        assertFalse(allowed("https://i.pximg.net/"))
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 7890))
        assertFalse(allowed("https://app-api.pixiv.net/", proxy))
        val selector = object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = listOf(proxy)
            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
        assertFalse(allowed("https://app-api.pixiv.net/", null, selector))
        assertTrue(allowed("https://app-api.pixiv.net/", Proxy.NO_PROXY, selector))
    }

    @Test
    fun directModeDisablesSystemProxyForDnsAndApiTransport() {
        val settings = PtiloSettings(
            network = PixivConnectionSettings(directConnect = true, desktopProxyType = ProxyType.SYSTEM),
        )
        val client = PixivNetworkFactory.createApiClient(settings)
        assertEquals(Proxy.NO_PROXY, client.proxy)
    }

    @Test
    fun proxyModeDoesNotInstallPlatformTransport() {
        val builder = OkHttpClient.Builder()
        assertFalse(PixivNetworkFactory.installDirectTransport(builder, PtiloSettings(
            network = PixivConnectionSettings(directConnect = false),
        )))
        assertFalse(PixivNetworkFactory.installDirectTransport(builder,
            PtiloSettings(network = PixivConnectionSettings(directConnect = true, desktopProxyType = ProxyType.HTTP))))
        assertFalse(PixivNetworkFactory.installDirectTransport(builder,
            PtiloSettings(network = PixivConnectionSettings(directConnect = true, desktopProxyType = ProxyType.SOCKS5))))
        assertTrue(builder.interceptors().isEmpty())
    }

    @Test
    fun quicForwardsOauthPostWithoutPuttingCredentialsInArgumentsAndCleansFiles() {
        lateinit var directory: File
        val client = fakeClient { config, builder ->
            assertEquals(listOf("test-curl", "--disable", "--config", "-"), builder.command())
            assertTrue(config.contains("http3-only"))
            assertTrue(config.contains("request = \"POST\""))
            assertTrue(config.contains("Authorization: Bearer test-secret"))
            assertTrue(config.contains("oauth.secure.pixiv.net:443:104.18.42.239,172.64.145.17"))
            assertFalse(config.contains("insecure"))
            val upload = config.lineSequence().first { it.startsWith("data-binary") }.substringAfter('"').substringBeforeLast('"').removePrefix("@")
            assertEquals("refresh_token=secret-value", File(upload).readText())
            directory = File(upload).parentFile
        }
        val request = Request.Builder().url("https://oauth.secure.pixiv.net/auth/token")
            .header("Authorization", "Bearer test-secret").post("refresh_token=secret-value".toRequestBody()).build()
        client.newCall(request).execute().use { response ->
            assertEquals(Protocol.QUIC, response.protocol)
            assertEquals(200, response.code)
            assertEquals("{\"ok\":true}", response.body!!.string())
            assertNull(response.header("Content-Encoding"))
            assertEquals(listOf("a=1", "b=2"), response.headers.values("Set-Cookie"))
        }
        assertFalse(directory.exists())
    }

    @Test
    fun failedQuicAndProtocolDowngradeAreNeverReportedAsSuccessfulResponses() {
        for ((exit, version) in listOf(28 to "3", 0 to "2")) {
            val client = fakeClient(exit = exit, version = version)
            try {
                client.newCall(Request.Builder().url("https://app-api.pixiv.net/").build()).execute()
                fail("A failed/downgraded QUIC call must throw")
            } catch (e: IOException) {
                assertFalse(e.message.orEmpty().contains("secret-value"))
            }
        }
    }

    @Test
    fun canceledCallStopsNativeProcessAndRemovesTemporaryFiles() {
        val processRef = java.util.concurrent.atomic.AtomicReference<FakeProcess>()
        val client = OkHttpClient.Builder().addInterceptor(CurlHttp3Interceptor("test-curl", Proxy.NO_PROXY, null) { builder ->
            FakeProcess(builder, hangs = true).also { processRef.set(it) }
        }).build()
        val call = client.newCall(Request.Builder().url("https://app-api.pixiv.net/").build())
        val future = java.util.concurrent.CompletableFuture.runAsync {
            try { call.execute(); fail("Expected cancellation") } catch (_: IOException) { }
        }
        // Wait for the concrete process creation rather than assuming scheduling order.
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (processRef.get() == null && System.nanoTime() < deadline) Thread.yield()
        call.cancel()
        future.get(3, TimeUnit.SECONDS)
        val child = processRef.get()
        assertNotNull(child)
        assertTrue(child.destroyed)
        assertFalse(child.directory.exists())
    }

    @Test
    fun connectivityTimeoutFallsBackToDownstreamAndCoolsDown() {
        CurlHttp3Interceptor.resetCooldownForTest()
        try {
            var now = 10_000L
            var curlLaunches = 0
            val client = OkHttpClient.Builder()
                .addInterceptor(
                    CurlHttp3Interceptor(
                        executable = "test-curl",
                        proxy = Proxy.NO_PROXY,
                        proxySelector = null,
                        fallbackOnConnectivityFailure = true,
                        clockMillis = { now }
                    ) { builder ->
                        curlLaunches++
                        FakeProcess(builder, exit = 28)
                    }
                )
                .addInterceptor { chain ->
                    okhttp3.Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_2)
                        .code(200)
                        .message("OK")
                        .body("{\"fallback\":true}".toResponseBody())
                        .build()
                }
                .build()

            client.newCall(Request.Builder().url("https://app-api.pixiv.net/v1/novel/recommended").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals(Protocol.HTTP_2, resp.protocol)
                assertEquals("{\"fallback\":true}", resp.body!!.string())
            }
            assertEquals(1, curlLaunches)

            now += 1_000L
            client.newCall(Request.Builder().url("https://app-api.pixiv.net/v1/trending-tags/novel").build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals(Protocol.HTTP_2, resp.protocol)
            }
            assertEquals(1, curlLaunches)

            now += CurlHttp3Interceptor.COOLDOWN_MS + 1L
            client.newCall(Request.Builder().url("https://app-api.pixiv.net/v1/novel/follow").build()).execute().use { resp ->
                assertEquals(200, resp.code)
            }
            assertEquals(2, curlLaunches)
        } finally {
            CurlHttp3Interceptor.resetCooldownForTest()
        }
    }

    @Test
    fun quicNeverReplaysPostOrRetriesCertificateFailure() {
        val settings = listOf(
            Request.Builder().url("https://oauth.secure.pixiv.net/").post("code=test".toRequestBody()).build() to 28,
            Request.Builder().url("https://app-api.pixiv.net/").build() to 60
        )
        for ((request, exit) in settings) {
            val client = OkHttpClient.Builder()
                .addInterceptor(CurlHttp3Interceptor("test-curl", Proxy.NO_PROXY, null, fallbackOnConnectivityFailure = true) {
                    FakeProcess(it, exit)
                })
                .addInterceptor { throw AssertionError("Unexpected QUIC fallback") }
                .build()
            org.junit.Assert.assertThrows(IOException::class.java) { client.newCall(request).execute().close() }
        }
    }

    private fun fakeClient(exit: Int = 0, version: String = "3", check: (String, ProcessBuilder) -> Unit = { _, _ -> }) =
        OkHttpClient.Builder().addInterceptor(CurlHttp3Interceptor("test-curl", Proxy.NO_PROXY, null) { builder ->
            FakeProcess(builder, exit, version, check = check)
        }).build()

    private class FakeProcess(
        private val builder: ProcessBuilder,
        private val exit: Int = 0,
        private val version: String = "3",
        private val hangs: Boolean = false,
        private val check: (String, ProcessBuilder) -> Unit = { _, _ -> }
    ) : Process() {
        val directory: File = builder.redirectOutput().file().parentFile
        @Volatile var destroyed = false
        private val input = object : ByteArrayOutputStream() {
            override fun close() {
                super.close()
                val config = toString("UTF-8")
                check(config, builder)
                File(directory, "headers").writeText("HTTP/3 200\r\nContent-Type: application/json\r\nContent-Encoding: gzip\r\nSet-Cookie: a=1\r\nSet-Cookie: b=2\r\n\r\n")
                File(directory, "body").writeText("{\"ok\":true}")
                builder.redirectOutput().file().writeText("200\n$version\n")
            }
        }
        override fun getOutputStream() = input
        override fun getInputStream() = ByteArrayInputStream(ByteArray(0))
        override fun getErrorStream() = ByteArrayInputStream(ByteArray(0))
        override fun waitFor() = exit
        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            if (hangs && !destroyed) { Thread.sleep(minOf(unit.toMillis(timeout), 20)); return false }
            return true
        }
        override fun exitValue() = exit
        override fun destroy() { destroyed = true }
        override fun destroyForcibly(): Process { destroyed = true; return this }
    }
}
