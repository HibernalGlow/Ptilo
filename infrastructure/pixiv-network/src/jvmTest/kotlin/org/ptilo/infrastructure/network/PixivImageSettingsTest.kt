package org.ptilo.infrastructure.network

import ceui.lisa.http.RubySSLSocketFactory
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PtiloSettings

class PixivImageSettingsTest {
    @Test
    fun imageTimeoutUsesImportedValueAndShaftLimits() {
        val direct = PtiloSettings(directConnect = true, imageReadTimeout = 15, imageReadTimeoutSeconds = 23)
        assertEquals(23_000, PixivNetworkFactory.createImageClient(direct).readTimeoutMillis)
        assertEquals(10_000, PixivNetworkFactory.createImageClient(direct.copy(directConnect = false)).readTimeoutMillis)
        assertEquals(7_000, PixivNetworkFactory.createImageClient(direct.copy(imageReadTimeoutSeconds = 0, imageReadTimeout = 7)).readTimeoutMillis)
    }

    @Test
    fun noSniUsesUpstreamTlsOnlyForExplicitOfficialImageCompatibility() {
        val compatibility = PtiloSettings(directConnect = true, allowInsecureNoSniImageTls = true)
        val client = PixivNetworkFactory.createImageClient(compatibility)
        assertTrue(client.sslSocketFactory is RubySSLSocketFactory)
        assertEquals(listOf(Protocol.HTTP_1_1), client.protocols)
        assertFalse(PixivNetworkFactory.createApiClient(compatibility).sslSocketFactory is RubySSLSocketFactory)
        assertFalse(PixivNetworkFactory.createOAuthClient(compatibility).sslSocketFactory is RubySSLSocketFactory)
        for (normal in listOf(compatibility.copy(directConnect = false),
            compatibility.copy(allowInsecureNoSniImageTls = false),
            compatibility.copy(imageHostMode = ImageHostMode.CUSTOM, customImageHost = "images.example.test"))) {
            assertFalse(PixivNetworkFactory.createImageClient(normal).sslSocketFactory is RubySSLSocketFactory)
        }
    }

    @Test
    fun imageRequestsUseConfiguredHostAndPixivReferer() {
        val settings = PtiloSettings(imageHostMode = ImageHostMode.CUSTOM, customImageHost = "https://example.org/proxy")
        var sent: Request? = null
        val client = PixivNetworkFactory.createImageClient(settings).newBuilder()
            .addInterceptor { chain ->
                sent = chain.request()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body("image".toResponseBody()).build()
            }.build()
        client.newCall(Request.Builder().url("https://i.pximg.net/img/test.jpg?x=1").build()).execute().close()
        assertEquals("https://example.org/proxy/img/test.jpg?x=1", sent?.url.toString())
        assertEquals("https://app-api.pixiv.net/", sent?.header("Referer"))
    }
}
