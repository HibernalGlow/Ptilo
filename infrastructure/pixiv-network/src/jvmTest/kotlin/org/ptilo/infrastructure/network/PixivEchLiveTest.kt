package org.ptilo.infrastructure.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.FormBody
import okhttp3.Request
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkPolicy
import org.ptilo.core.domain.network.PixivNetworkTarget
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils

class PixivEchLiveTest {
    @Test
    fun appApiAndOAuthReachPixivApplicationOverBundledEch() {
        assumeTrue(System.getenv("PTILO_ECH_LIVE_TEST") == "1")
        assertTrue(PixivNetworkFactory.supportsEnhanced(PixivNetworkTarget.APP_API))
        for (mode in listOf(PixivNetworkMode.ENHANCED, PixivNetworkMode.AUTO)) {
            val settings = PtiloSettings(
                network = PixivConnectionSettings(
                    directConnect = true,
                    pixivNetworkPolicy = PixivNetworkPolicy(appApi = mode, oauth = mode),
                ),
            )
            val api = Request.Builder().url("https://$PIXIV_APP_API_HOST/v1/illust/detail?illust_id=73949833").build()
            val oauth = Request.Builder().url("https://$PIXIV_OAUTH_HOST/auth/token").post(
                FormBody.Builder().add("grant_type", "ptilo_transport_smoke_test").build()
            ).build()
            for ((client, request) in listOf(
                PixivNetworkFactory.createApiClient(settings) to api,
                PixivNetworkFactory.createOAuthClient(settings) to oauth
            )) {
                client.newCall(request).execute().use {
                    val body = it.body!!.string()
                    println("$mode ${request.url.host}: HTTP ${it.code} · ${it.transportDescription()} · ${body.take(250)}")
                    // No credentials: a JSON application rejection is expected, never a CDN 403/421.
                    assertTrue("${request.url.host}: HTTP ${it.code}", it.code in setOf(400, 401))
                    assertNotNull(Json.parseToJsonElement(body).jsonObject["error"])
                    assertTrue(it.request.tag(EchTrace::class.java)!!.status.startsWith("ECH 已接受"))
                    assertNotNull(it.handshake)
                }
            }
        }
    }

    @Test
    fun appApiReturnsPublicWalkthroughWithImageUrls() {
        assumeTrue(System.getenv("PTILO_ECH_LIVE_TEST") == "1")
        val settings = PtiloSettings(network = PixivConnectionSettings(directConnect = true))
        val request = Request.Builder().url("https://$PIXIV_APP_API_HOST/v1/walkthrough/illusts").build()
        PixivNetworkFactory.createApiClient(settings).newCall(request).execute().use {
            println("Walkthrough: HTTP ${it.code} · ${it.transportDescription()}")
            assertTrue("HTTP ${it.code}", it.isSuccessful)
            val body = Json.parseToJsonElement(it.body!!.string()).jsonObject
            assertNotNull(body["illusts"])
            assertTrue(it.request.tag(EchTrace::class.java)!!.status.startsWith("ECH 已接受"))
        }
    }

    @Test
    fun directWebReturnsPublicAjaxMetadataWithoutClaimingEch() {
        assumeTrue(System.getenv("PTILO_ECH_LIVE_TEST") == "1")
        val settings = PtiloSettings(network = PixivConnectionSettings(directConnect = true))
        val request = Request.Builder().url("https://$PIXIV_WEB_HOST/ajax/illust/73949833?lang=zh").build()
        PixivNetworkFactory.createWebClient(settings).newCall(request).execute().use {
            println("Web AJAX: HTTP ${it.code} · ${it.transportDescription()}")
            assertTrue(it.isSuccessful)
            val body = Json.parseToJsonElement(it.body!!.string()).jsonObject
            assertTrue(body["error"].toString() == "false")
            assertNotNull(body["body"])
            assertTrue(it.request.tag(EchTrace::class.java) == null)
            assertNotNull(it.handshake)
        }
    }

    @Test
    fun directImageClientDownloadsRealPixivImage() {
        assumeTrue(System.getenv("PTILO_ECH_LIVE_TEST") == "1")
        val settings = PtiloSettings(network = PixivConnectionSettings(directConnect = true))
        val request = Request.Builder().url(ShaftNetworkDiagnosticsUtils.FALLBACK_ILLUST_URL).build()
        PixivNetworkFactory.createImageClient(settings).newCall(request).execute().use {
            println("Image: HTTP ${it.code} ${it.header("Content-Type")}")
            assertTrue(it.isSuccessful)
            assertTrue(it.header("Content-Type").orEmpty().startsWith("image/"))
            assertTrue(it.body!!.byteStream().read() >= 0)
            assertNotNull(it.handshake)
        }
    }
}
