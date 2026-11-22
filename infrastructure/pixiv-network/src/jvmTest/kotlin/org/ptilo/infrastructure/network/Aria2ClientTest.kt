package org.ptilo.infrastructure.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShaftNativeSettings
import java.io.IOException

class Aria2ClientTest {

    @Test
    fun testAddUriPayloadAndSuccess() {
        var capturedBody = ""
        val fakeOkHttp = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val buffer = okio.Buffer()
            req.body?.writeTo(buffer)
            capturedBody = buffer.readUtf8()

            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"jsonrpc":"2.0","id":"ptilo","result":"2089b05ecca3d829"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        val client = Aria2Client(fakeOkHttp)
        val gid = client.addUri(
            rpcUrl = "http://192.168.1.100:6800/jsonrpc",
            secret = "mypassword",
            fileUrl = "https://i.pximg.net/img-original/img/2024/01/01/123456_p0.jpg",
            out = "123456_p0.jpg",
            dir = "/downloads/pixiv",
            headers = listOf("Referer: https://app-api.pixiv.net/")
        )

        assertEquals("2089b05ecca3d829", gid)
        assertTrue(capturedBody.contains("aria2.addUri"))
        assertTrue(capturedBody.contains("token:mypassword"))
        assertTrue(capturedBody.contains("123456_p0.jpg"))
        assertTrue(capturedBody.contains("/downloads/pixiv"))
        assertTrue(capturedBody.contains("Referer: https://app-api.pixiv.net/"))
    }

    @Test
    fun testGetVersionAndErrorHandling() {
        val errorOkHttp = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .body("""{"jsonrpc":"2.0","id":"ptilo","error":{"code":1,"message":"Unauthorized"}}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        val client = Aria2Client(errorOkHttp)
        try {
            client.getVersion("http://localhost:6800/jsonrpc", "wrong_secret")
            fail("Expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("Unauthorized"))
        }
    }

    @Test
    fun testDispatchHelper() {
        val fakeOkHttp = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("""{"jsonrpc":"2.0","id":"ptilo","result":"gid1234"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        val client = Aria2Client(fakeOkHttp)
        val settings = PtiloSettings(
            shaftNative = ShaftNativeSettings(
                aria2Enabled = true,
                aria2RpcUrl = "http://nas.local:6800/jsonrpc",
                aria2RpcSecret = "secret123",
                aria2RemoteDir = "/share/Pixiv"
            )
        )

        val res = client.dispatch(settings, "https://i.pximg.net/sample.jpg", "sample.jpg")
        assertTrue(res.isSuccess)
        assertEquals("gid1234", res.getOrNull())
    }
}
