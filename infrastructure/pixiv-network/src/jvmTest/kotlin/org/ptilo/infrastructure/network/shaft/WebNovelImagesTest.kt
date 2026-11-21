package org.ptilo.infrastructure.network.shaft

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory

class WebNovelImagesTest {
    @Test
    fun embeddedImagesAreResolvedByMarkerAndPage() {
        val html = """<script>Object.defineProperty(window, 'pixiv', { value: {
          "novel": {
            "text": "[uploadedimage:42] [pixivimage:42-2]",
            "images": {"42": {"urls": {"original": "https://i.pximg.net/original.jpg", "1200x1200": "https://i.pximg.net/large.jpg"}},
                       "43": {"urls": {"1200x1200": "file:///bad", "480mw": "https://i.pximg.net/fallback.jpg"}}},
            "illusts": {"42": {"illust": {"images": {"medium": "https://i.pximg.net/page0.jpg"}}},
                        "42-2": {"illust": {"images": {"large": "https://i.pximg.net/page2.jpg"}}},
                        "44": {"illust": null}}
          }
        }});</script>"""
        val parsed = assertNotNull(WebNovelHtmlParser.parse(html))
        assertEquals(mapOf(
            "uploadedimage:42" to "https://i.pximg.net/large.jpg",
            "uploadedimage:43" to "https://i.pximg.net/fallback.jpg",
            "pixivimage:42" to "https://i.pximg.net/page0.jpg",
            "pixivimage:42-2" to "https://i.pximg.net/page2.jpg",
        ), parsed.images)
    }

    @Test
    fun absentAndNonObjectMapsAndInvalidUrlsAreSafe() {
        for (maps in listOf("\"images\": [], \"illusts\": null", "\"images\": {\"1\": {\"urls\": {\"original\": \"https://\"}}}")) {
            val html = "Object.defineProperty(window, 'pixiv', { value: {\"novel\": {\"text\": \"body\", $maps}}});"
            assertTrue(assertNotNull(WebNovelHtmlParser.parse(html)).images.isEmpty())
        }
    }

    @Test
    fun uploadedImageUsesDirectImageClientAndPixivReferer() {
        val html = """Object.defineProperty(window, 'pixiv', { value: {"novel": {
            "text": "[uploadedimage:42]", "images": {"42": {"urls": {"original": "https://i.pximg.net/novel/test.jpg"}}}
        }}});"""
        val url = assertNotNull(WebNovelHtmlParser.parse(html)?.images?.get("uploadedimage:42"))
        var sent: Request? = null
        val client = PixivNetworkFactory.createImageClient(PtiloSettings(network = PixivConnectionSettings(directConnect = true))).newBuilder()
            .addInterceptor { chain ->
                sent = chain.request()
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body("image".toResponseBody()).build()
            }.build()
        client.newCall(Request.Builder().url(url).build()).execute().close()
        assertEquals("i.pximg.net", sent?.url?.host)
        assertEquals("https://app-api.pixiv.net/", sent?.header("Referer"))
        assertEquals(java.net.Proxy.NO_PROXY, client.proxy)
    }

}
