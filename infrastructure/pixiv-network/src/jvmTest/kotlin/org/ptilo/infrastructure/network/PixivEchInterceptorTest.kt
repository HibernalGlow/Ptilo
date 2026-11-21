package org.ptilo.infrastructure.network

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class PixivEchInterceptorTest {
    @Test
    fun directEchKeepsUpstreamOriginsAndDiscardsFakeIps() {
        val fake = InetAddress.getByAddress(byteArrayOf(198.toByte(), 18, 1, 2))
        val first = InetAddress.getByAddress(byteArrayOf(104, 18, 42, 1))
        val second = InetAddress.getByAddress(byteArrayOf(104, 18, 42, 2))
        val upstream = Dns { listOf(fake, first, second) }.withoutFakeEchOrigins()
        assertEquals(listOf(first, second), upstream.lookup(PIXIV_APP_API_HOST))
        assertEquals(listOf(first, second), upstream.lookup(PIXIV_OAUTH_HOST))
        assertEquals(listOf(fake, first, second), upstream.lookup("custom.example"))
        assertThrows(UnknownHostException::class.java) {
            Dns { listOf(fake) }.withoutFakeEchOrigins().lookup(PIXIV_APP_API_HOST)
        }
    }

    @Test
    fun webHostCannotEnterTheStrictPiPixivClient() {
        val inner = OkHttpClient.Builder().addInterceptor { error("Web is not a PiPixiv ECH origin") }.build()
        val client = OkHttpClient.Builder().addInterceptor(PixivEchInterceptor(true, client = inner)).build()
        val request = Request.Builder().url("https://www.pixiv.net/").build()
        assertThrows(IOException::class.java) { client.newCall(request).execute().close() }
    }

    @Test
    fun explicitNeverFallsThroughAndAutoKeepsTlsFailuresTerminal() {
        for (strict in listOf(false, true)) {
            val client = client(strict, SSLHandshakeException("untrusted")) { fail("Must not fall back on insecure or unidentified TLS failures") }
            assertThrows(IOException::class.java) { client.newCall(request()).execute().close() }
        }
        assertThrows(IOException::class.java) {
            client(true, ConnectException("offline")) { fail("Explicit ECH must not fall back") }.newCall(request()).execute().close()
        }
        client(false, ConnectException("offline")) {}.newCall(request()).execute().use { response ->
            assertEquals("fallback", response.body!!.string())
        }
    }

    @Test
    fun ambiguousPostTimeoutIsNotReplayed() {
        assertThrows(InterruptedIOException::class.java) {
            client(false, InterruptedIOException("read timeout")) { fail("An OAuth POST must not be replayed") }
                .newCall(request()).execute().close()
        }
    }

    @Test
    fun preservesPostAndResponseWithOkHttp() {
        val inner = OkHttpClient.Builder().addInterceptor { chain ->
            assertEquals("POST", chain.request().method)
            assertTrue(chain.request().body!!.isOneShot())
            val sink = okio.Buffer()
            chain.request().body!!.writeTo(sink)
            assertEquals("grant_type=refresh_token", sink.readUtf8())
            response(chain.request(), 201, "{}")
        }.build()
        val interceptor = PixivEchInterceptor(true, client = inner)
        OkHttpClient.Builder().addInterceptor(interceptor).build().newCall(request()).execute().use {
            assertEquals(201, it.code)
            assertEquals("{}", it.body!!.string())
            assertNotNull(it.request.tag(EchTrace::class.java))
        }
    }

    @Test
    fun innerRouteRecoveryDoesNotRepeatPostEvenWhenServerRequestsRetry() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"))
            server.enqueue(MockResponse().setResponseCode(200))
            val inner = OkHttpClient.Builder().retryOnConnectionFailure(true).addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().url(server.url("/auth/token")).build())
            }.build()
            val interceptor = PixivEchInterceptor(true, client = inner)
            val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
            client.newCall(request()).execute().use { assertEquals(503, it.code) }
            assertEquals(1, server.requestCount)
            assertEquals("grant_type=refresh_token", server.takeRequest().body.readUtf8())
        }
    }

    private fun request() = Request.Builder().url("https://oauth.secure.pixiv.net/auth/token")
        .post("grant_type=refresh_token".toRequestBody()).build()

    private fun client(strict: Boolean, error: IOException, onFallback: () -> Unit): OkHttpClient {
        val inner = OkHttpClient.Builder().addInterceptor { throw error }.build()
        return OkHttpClient.Builder().addInterceptor(PixivEchInterceptor(strict, client = inner))
            .addInterceptor { chain ->
                onFallback()
                response(chain.request(), 200, "fallback")
            }.build()
    }

    private fun response(request: Request, code: Int, body: String) = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("OK").body(body.toResponseBody()).build()
}
