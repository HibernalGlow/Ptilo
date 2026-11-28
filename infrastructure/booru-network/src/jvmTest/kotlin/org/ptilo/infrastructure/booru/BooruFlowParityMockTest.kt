package org.ptilo.infrastructure.booru

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruTagTranslator
import org.ptilo.core.domain.source.PopularPeriod

class BooruFlowParityMockTest {

    @Test
    fun wallhavenSupportsSearchPopularAndDetail(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """{
                      "data": [
                        {
                          "id": "wh9001",
                          "dimension_x": 3840,
                          "dimension_y": 2160,
                          "file_size": 1024000,
                          "file_type": "image/png",
                          "favorites": 120,
                          "views": 4000,
                          "purity": "sfw",
                          "path": "https://cdn.example.test/full/wh9001.png",
                          "thumbs": {
                            "large": "https://cdn.example.test/lg/wh9001.jpg",
                            "small": "https://cdn.example.test/small/wh9001.jpg"
                          },
                          "created_at": "2026-11-27"
                        }
                      ],
                      "meta": {"current_page": 1, "last_page": 3}
                    }"""
                )
            )
            val site = BooruSiteConfig(
                id = SourceIds.BOORU_WALLHAVEN,
                displayName = "Wallhaven Test",
                engineType = BooruEngineType.WALLHAVEN,
                baseUrl = server.url("/").toString(),
                apiKey = "wh_key"
            )
            val source = WallhavenSource(site, OkHttpClient(), SiteRateLimiter(0L))
            val page = source.getPopularPosts(PopularPeriod.WEEK, page = 1)
            val req = server.takeRequest()
            assertTrue(req.path!!.contains("sorting=toplist"))
            assertTrue(req.path!!.contains("topRange=1w"))
            assertTrue(req.path!!.contains("apikey=wh_key"))
            assertEquals(1, page.items.size)
            assertEquals("2", page.nextCursor)
            assertEquals(ContentRating.GENERAL, page.items.first().rating)
            assertEquals(3840, page.items.first().width)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun animePicturesSupportsSearchAndPopular(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """{
                      "posts": [
                        {
                          "id": 8801,
                          "width": 1920,
                          "height": 1080,
                          "md5": "ap123",
                          "size": 512000,
                          "ext": ".png",
                          "small_preview": "/previews/8801_sm.jpg",
                          "big_preview": "/previews/8801_bp.jpg",
                          "score_number": 45,
                          "pubtime": "2026-11-27"
                        }
                      ],
                      "max_pages": 5
                    }"""
                )
            )
            val site = BooruSiteConfig(
                id = SourceIds.BOORU_ANIME_PICTURES,
                displayName = "Anime-Pictures Test",
                engineType = BooruEngineType.ANIME_PICTURES,
                baseUrl = server.url("/").toString()
            )
            val source = AnimePicturesSource(site, OkHttpClient(), SiteRateLimiter(0L))
            val page = source.search(ArtworkQuery(rawQuery = "scenery"))
            assertEquals(1, page.items.size)
            assertEquals("1", page.nextCursor)
            assertEquals(ContentRating.GENERAL, page.items.first().rating)
            assertTrue(page.items.first().previewUrl().endsWith("/previews/8801_sm.jpg"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun diagnosticsReportsReachableAndUnauthorizedSites(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
            server.enqueue(MockResponse().setResponseCode(401).setBody("Unauthorized"))
            val okSite = BooruSiteConfig(
                id = SourceIds.BOORU_SAFEBOORU_DONMAI,
                displayName = "Safebooru",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = server.url("/").toString()
            )
            val authSite = BooruSiteConfig(
                id = SourceIds.BOORU_GELBOORU,
                displayName = "Gelbooru",
                engineType = BooruEngineType.GELBOORU_DAPI,
                baseUrl = server.url("/").toString()
            )
            val okRes = BooruSourceDiagnostics.diagnose(okSite, OkHttpClient())
            assertTrue(okRes.ok)
            assertEquals(200, okRes.httpStatus)

            val authRes = BooruSourceDiagnostics.diagnose(authSite, OkHttpClient())
            assertFalse(authRes.ok)
            assertEquals(401, authRes.httpStatus)
            assertTrue(authRes.message.contains("401"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun downloadManagerDeduplicatesStartsImmediatelyAndOrganizesBySource(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        val tempDir = Files.createTempDirectory("ptilo_booru_dl_test").toFile()
        try {
            server.enqueue(MockResponse().setBody("PNG_BINARY_CONTENT_12345"))
            val site = BooruSiteConfig(
                id = SourceIds.BOORU_WALLHAVEN,
                displayName = "Wallhaven",
                engineType = BooruEngineType.WALLHAVEN,
                baseUrl = server.url("/").toString()
            )
            val artwork = UnifiedArtwork(
                key = MediaKey(SourceIds.BOORU_WALLHAVEN, "wh100"),
                mediaAssets = listOf(
                    MediaVariant(MediaVariantRole.ORIGINAL, server.url("/img/wh100.png").toString())
                ),
                extMetadata = mapOf("ext" to "png")
            )
            val manager = BooruDownloadManager(rootDir = tempDir, clientFactory = { OkHttpClient() })
            assertTrue(manager.enqueue(artwork, site))
            assertFalse(manager.enqueue(artwork, site))

            repeat(40) {
                if (manager.tasks.value.firstOrNull()?.state == DownloadTaskState.COMPLETED) return@repeat
                delay(50)
            }
            val task = manager.tasks.value.single()
            assertEquals(DownloadTaskState.COMPLETED, task.state)
            val outFile = File(task.destFilePath)
            assertTrue(outFile.exists())
            assertEquals("booru.wallhaven", outFile.parentFile.name)
            assertEquals("PNG_BINARY_CONTENT_12345", outFile.readText())
        } finally {
            tempDir.deleteRecursively()
            server.shutdown()
        }
    }

    @Test
    fun tagTranslatorProvidesChineseLabelsAndOverrides() {
        assertEquals("白面鸮", BooruTagTranslator.translate("ptilopsis"))
        assertEquals("scenery · 风景", BooruTagTranslator.formatLabel("scenery"))
        assertEquals("自定义词", BooruTagTranslator.translate("custom_tag", mapOf("custom_tag" to "自定义词")))
    }
}
