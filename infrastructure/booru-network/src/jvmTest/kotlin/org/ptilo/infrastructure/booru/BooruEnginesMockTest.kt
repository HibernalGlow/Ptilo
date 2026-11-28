package org.ptilo.infrastructure.booru

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.extractPixivIllustId

class BooruEnginesMockTest {

    @Test
    fun danbooruV2ParsesPostsCategoriesAutocompleteAndNotes(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """[
                      {
                        "id": 90010,
                        "rating": "g",
                        "score": 88,
                        "fav_count": 42,
                        "image_width": 1600,
                        "image_height": 1200,
                        "file_ext": "png",
                        "md5": "abc123",
                        "source": "https://www.pixiv.net/artworks/7654321",
                        "preview_file_url": "/preview/90010.jpg",
                        "large_file_url": "/sample/90010.jpg",
                        "file_url": "/original/90010.png",
                        "tag_string_artist": "artist_demo",
                        "tag_string_character": "ptilopsis",
                        "tag_string_copyright": "arknights",
                        "tag_string_general": "scenery clouds",
                        "tag_string_meta": "highres"
                      }
                    ]"""
                )
            )
            server.enqueue(
                MockResponse().setBody(
                    """[{"value":"ptilopsis","category":4,"post_count":1520}]"""
                )
            )
            server.enqueue(
                MockResponse().setBody(
                    """[{"id":7,"x":10,"y":20,"width":100,"height":40,"body":"Hello","is_active":true}]"""
                )
            )

            val site = BooruSiteConfig(
                id = SourceIds.BOORU_SAFEBOORU_DONMAI,
                displayName = "Safebooru Test",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = server.url("/").toString(),
                minRequestIntervalMs = 0L
            )
            val source = DanbooruV2Source(site, OkHttpClient(), SiteRateLimiter(0L))

            val page = source.search(ArtworkQuery(rawQuery = "ptilopsis", limit = 20))
            assertEquals(1, page.items.size)
            assertEquals("b90010", page.nextCursor)
            val item = page.items.first()
            assertEquals(ContentRating.GENERAL, item.rating)
            assertEquals(7654321L, item.extractPixivIllustId())
            assertTrue(item.tags.any { it.name == "artist_demo" && it.category == TagCategory.ARTIST })
            assertTrue(item.tags.any { it.name == "ptilopsis" && it.category == TagCategory.CHARACTER })
            assertTrue(item.originalUrl().endsWith("/original/90010.png"))

            val suggestions = source.autocompleteTags("ptil")
            assertEquals(1, suggestions.size)
            assertEquals(TagCategory.CHARACTER, suggestions.first().category)

            val notes = source.getTranslationNotes("90010")
            assertEquals(1, notes.size)
            assertEquals("Hello", notes.first().body)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun gelbooruDapiSupportsWrappedObjectAndThrowsHelpful401(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """{
                      "post": [
                        {
                          "id": 5001,
                          "width": 800,
                          "height": 600,
                          "rating": "safe",
                          "score": 15,
                          "tags": "arknights scenery",
                          "file_url": "https://cdn.example.test/5001.png",
                          "preview_url": "https://cdn.example.test/thumb_5001.jpg"
                        }
                      ]
                    }"""
                )
            )
            server.enqueue(MockResponse().setResponseCode(401).setBody("Unauthorized"))

            val site = BooruSiteConfig(
                id = SourceIds.BOORU_GELBOORU,
                displayName = "Gelbooru Test",
                engineType = BooruEngineType.GELBOORU_DAPI,
                baseUrl = server.url("/").toString(),
                apiKey = "k1",
                userId = "u1"
            )
            val source = GelbooruDapiSource(site, OkHttpClient(), SiteRateLimiter(0L))

            val page = source.search(ArtworkQuery(rawQuery = "arknights", limit = 20))
            assertEquals(1, page.items.size)
            val req = server.takeRequest()
            assertTrue(req.path!!.contains("api_key=k1"))
            assertTrue(req.path!!.contains("user_id=u1"))

            assertFailsWith<BooruAuthRequiredException> {
                source.search(ArtworkQuery(rawQuery = "arknights"))
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun moebooruAndE621EnginesParseAndEnforceUserAgentAndRateLimit(): Unit = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody(
                    """[
                      {
                        "id": 3001,
                        "tags": "landscape sky",
                        "rating": "s",
                        "score": 9,
                        "width": 1920,
                        "height": 1080,
                        "md5": "moe123",
                        "preview_url": "https://cdn.example.test/p3001.jpg",
                        "sample_url": "https://cdn.example.test/s3001.jpg",
                        "file_url": "https://cdn.example.test/f3001.png"
                      }
                    ]"""
                )
            )
            server.enqueue(
                MockResponse().setBody(
                    """{
                      "posts": [
                        {
                          "id": 4001,
                          "rating": "s",
                          "fav_count": 12,
                          "score": {"total": 33},
                          "file": {"width": 1000, "height": 1000, "ext": "png", "md5": "e123", "size": 2048, "url": "https://cdn.example.test/4001.png"},
                          "preview": {"width": 150, "height": 150, "url": "https://cdn.example.test/p4001.jpg"},
                          "sample": {"width": 800, "height": 800, "url": "https://cdn.example.test/s4001.jpg"},
                          "tags": {"artist": ["owl_artist"], "species": ["owl"], "general": ["wings"]}
                        }
                      ]
                    }"""
                )
            )

            val moeSite = BooruSiteConfig(
                id = SourceIds.BOORU_KONACHAN,
                displayName = "Moe Test",
                engineType = BooruEngineType.MOEBOORU,
                baseUrl = server.url("/").toString()
            )
            val moePage = MoebooruSource(moeSite, OkHttpClient(), SiteRateLimiter(0L))
                .search(ArtworkQuery(rawQuery = "sky"))
            assertEquals(1, moePage.items.size)
            assertEquals("3001", moePage.items.first().key.nativeId)
            server.takeRequest()

            var virtualNow = 0L
            val sleptDurations = mutableListOf<Long>()
            val limiter = SiteRateLimiter(
                minIntervalMs = 1000L,
                nowMs = { virtualNow },
                sleepFn = { ms ->
                    sleptDurations.add(ms)
                    virtualNow += ms
                }
            )
            limiter.acquire()
            virtualNow += 200L
            limiter.acquire()
            assertEquals(listOf(800L), sleptDurations)

            val eSite = BooruSiteConfig(
                id = SourceIds.BOORU_E926,
                displayName = "e926 Test",
                engineType = BooruEngineType.E621,
                baseUrl = server.url("/").toString(),
                customUserAgent = "PtiloTest/2.0"
            )
            val ePage = E621Source(eSite, OkHttpClient(), SiteRateLimiter(0L))
                .search(ArtworkQuery(rawQuery = "owl"))
            val eReq = server.takeRequest()
            assertEquals("PtiloTest/2.0", eReq.getHeader("User-Agent"))
            assertEquals(1, ePage.items.size)
            assertTrue(ePage.items.first().tags.any { it.name == "owl" && it.category == TagCategory.SPECIES })
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun registryIsolatesFaultsAndAppliesBlacklist(): Unit = runBlocking {
        PtiloFaultRegistry.clearAll()
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(503).setBody("Rate limited"))
            val site = BooruSiteConfig(
                id = "booru.fault_test",
                displayName = "Faulty Booru",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = server.url("/").toString()
            )
            val registry = BooruSourceRegistry(rateLimiterFactory = { SiteRateLimiter(0L) })
            val result = registry.searchSafely(
                settings = BooruSourcesSettings(sites = listOf(site)),
                site = site,
                query = ArtworkQuery(rawQuery = "test")
            )
            assertTrue(result.isFailure)
            val fault = PtiloFaultRegistry.faultFor("source:booru:booru.fault_test")
            assertNotNull(fault)
            assertTrue(fault.message.contains("503"))
        } finally {
            PtiloFaultRegistry.clearAll()
            server.shutdown()
        }
    }
}
