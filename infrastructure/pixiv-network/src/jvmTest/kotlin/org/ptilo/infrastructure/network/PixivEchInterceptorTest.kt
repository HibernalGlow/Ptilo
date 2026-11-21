package org.ptilo.infrastructure.network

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
import javax.net.ssl.SSLHandshakeException

class PixivEchInterceptorTest {
    @Test
    fun configParserChecksOwnerAndLengthAndBoundsTtl() {
        fun answer(host: String, config: String) =
            """{"Answer":[{"name":"$host","TTL":999,"type":65,"data":"1 . ech=\"$config\""}]}"""
        val parsed = PixivEchConfigSource.parse(answer("cloudflare-ech.com.", "AAEB"))!!
        assertArrayEquals(byteArrayOf(0, 1, 1), parsed.first)
        assertEquals(300L, parsed.second)
        assertNull(PixivEchConfigSource.parse(answer("example.org.", "AAEB")))
        assertNull(PixivEchConfigSource.parse(answer("cloudflare-ech.com.", "AAIB")))
    }

    @Test
    fun bootstrapTriesAnotherResolverWhenTheFirstTimesOut() {
        val queried = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            queried += request.url.host
            assertEquals("HTTPS", request.url.queryParameter("type"))
            if (queried.size == 1) throw InterruptedIOException("resolver timeout")
            response(request, 200, """{"Answer":[{"name":"cloudflare-ech.com.","TTL":45,"type":65,"data":"1 . ech=AAEB"}]}""")
        }.build()
        val (config, ttl) = PixivEchConfigSource.lookup(client)
        assertArrayEquals(byteArrayOf(0, 1, 1), config)
        assertEquals(45L, ttl)
        assertEquals(listOf("223.5.5.5", "223.6.6.6"), queried)
    }

    @Test
    fun onlyAutoUsesTheNextTransportWhenEchBootstrapFails() {
        for (strict in listOf(false, true)) {
            val inner = OkHttpClient.Builder().addInterceptor { error("No ECH config, no handshake") }.build()
            val failure = IOException("resolver offline")
            val client = OkHttpClient.Builder()
                .addInterceptor(PixivEchInterceptor(strict, { throw failure }, client = inner))
                .addInterceptor { chain ->
                    assertFalse("Enhanced must not enter the next transport", strict)
                    assertEquals("ECH 配置不可用", chain.request().tag(EchTrace::class.java)?.status)
                    response(chain.request(), 200, "fallback")
                }.build()
            val call = client.newCall(request())
            if (strict) assertSame(failure, assertThrows(IOException::class.java) { call.execute().close() })
            else call.execute().use { assertEquals("fallback", it.body!!.string()) }
        }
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
        val interceptor = PixivEchInterceptor(true, { ByteArray(0) }, client = inner)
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
            val interceptor = PixivEchInterceptor(true, { ByteArray(0) }, client = inner)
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
        return OkHttpClient.Builder().addInterceptor(PixivEchInterceptor(strict, { ByteArray(0) }, client = inner))
            .addInterceptor { chain ->
                onFallback()
                response(chain.request(), 200, "fallback")
            }.build()
    }

    private fun response(request: Request, code: Int, body: String) = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("OK").body(body.toResponseBody()).build()
}
