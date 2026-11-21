package org.ptilo.infrastructure.network

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings

class PixivImageSettingsTest {
    @Test
    fun imageTimeoutUsesImportedValueAndShaftLimits() {
        val direct = PtiloSettings(
            network = PixivConnectionSettings(
                directConnect = true,
                imageReadTimeout = 15,
                imageReadTimeoutSeconds = 23,
            ),
        )
        assertEquals(23_000, PixivNetworkFactory.createImageClient(direct).readTimeoutMillis)
        assertEquals(10_000, PixivNetworkFactory.createImageClient(direct.copy(network = direct.network.copy(directConnect = false))).readTimeoutMillis)
        assertEquals(7_000, PixivNetworkFactory.createImageClient(direct.copy(
            network = direct.network.copy(imageReadTimeoutSeconds = 0, imageReadTimeout = 7),
        )).readTimeoutMillis)
    }

    @Test
    fun importedInsecureFlagDoesNotDisableCertificateOrHostnameVerification() {
        val legacy = PtiloSettings(network = PixivConnectionSettings(directConnect = true, allowInsecureNoSniImageTls = true))
        val client = PixivNetworkFactory.createImageClient(legacy)
        val verified = okhttp3.OkHttpClient()
        assertSame(verified.hostnameVerifier, client.hostnameVerifier)
        assertFalse(verified.sslSocketFactory === client.sslSocketFactory)
        assertEquals(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1), client.protocols)
    }

    @Test
    fun imageRequestsUseConfiguredHostAndPixivReferer() {
        val settings = PtiloSettings(
            network = PixivConnectionSettings(
                imageHostMode = ImageHostMode.CUSTOM,
                customImageHost = "https://example.org/proxy",
            ),
        )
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
