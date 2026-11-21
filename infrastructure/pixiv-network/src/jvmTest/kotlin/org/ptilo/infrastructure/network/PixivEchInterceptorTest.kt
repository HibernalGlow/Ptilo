package org.ptilo.infrastructure.network

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.nio.ByteBuffer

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
    fun explicitNeverFallsThroughAndAutoKeepsTlsFailuresTerminal() {
        for (strict in listOf(false, true)) {
            val client = client(strict, "handshake") { fail("Must not fall back on insecure or unidentified TLS failures") }
            assertThrows(IOException::class.java) { client.newCall(request()).execute().close() }
        }
        assertThrows(IOException::class.java) {
            client(true, "rejected") { fail("Explicit ECH must not fall back") }.newCall(request()).execute().close()
        }
        client(false, "rejected") {}.newCall(request()).execute().use { response ->
            assertEquals("fallback", response.body!!.string())
        }
    }

    @Test
    fun preservesResponseAndPostWithoutForwardingAfterNativeSuccess() {
        val interceptor = PixivEchInterceptor(true, { byteArrayOf(0, 1, 1) }) { _, metadata, body ->
            assertTrue(metadata.decodeToString().contains("\"method\":\"POST\""))
            assertEquals("grant_type=refresh_token", body.decodeToString())
            reply("""{"code":201,"version":"h2","headers":[["Content-Type","application/json"]]}""", "{}")
        }
        OkHttpClient.Builder().addInterceptor(interceptor).build().newCall(request()).execute().use {
            assertEquals(201, it.code)
            assertEquals(Protocol.HTTP_2, it.protocol)
            assertEquals("{}", it.body!!.string())
        }
    }

    private fun request() = Request.Builder().url("https://oauth.secure.pixiv.net/auth/token")
        .post("grant_type=refresh_token".toRequestBody()).build()

    private fun client(strict: Boolean, error: String, onFallback: () -> Unit) = OkHttpClient.Builder()
        .addInterceptor(PixivEchInterceptor(strict, { ByteArray(0) }) { _, _, _ ->
            reply("""{"code":0,"version":"","headers":[],"error":"$error"}""", "")
        })
        .addInterceptor { chain ->
            onFallback()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("fallback".toResponseBody()).build()
        }.build()

    private fun reply(head: String, body: String): ByteArray {
        val meta = head.encodeToByteArray()
        return ByteBuffer.allocate(4).putInt(meta.size).array() + meta + body.encodeToByteArray()
    }
}
