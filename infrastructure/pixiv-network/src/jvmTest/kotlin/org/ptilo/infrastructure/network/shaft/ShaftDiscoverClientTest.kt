package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ShaftDiscoverClientTest {
    @Test
    fun testParseTrendingWorksFromLiveServerOrGracefulFallback() = runBlocking {
        // Test network call against live server or graceful fallback
        val (site, recent) = ShaftDiscoverClient.fetchDiscover()
        assertNotNull(site)
        assertNotNull(recent)
        // If server is reachable, verify parsed fields
        if (site.isNotEmpty()) {
            val first = site.first()
            assert(first.id > 0)
            assert(first.previewUrl.isNotBlank())
        }
    }

    @Test
    fun discoverMapsAiTypeOnlyWhenValueIsTwo() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""
                {"site":{"items":[
                    {"bean":{"id":1,"illust_ai_type":1}},
                    {"bean":{"id":2,"illust_ai_type":2}},
                    {"bean":{"id":3,"illust_ai_type":0}},
                    {"bean":{"id":4}}
                ]}}
            """.trimIndent()))
            val (site, _) = ShaftDiscoverClient.fetchDiscover(server.url("/").toString())
            assertEquals(listOf(false, true, false, false), site.map { it.isAi })
        }
    }

    @Test
    fun discoverPreservesDistinctOriginalNamesForIdenticalTranslations() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""
                {"site":{"items":[{"bean":{"id":42,"tags":[
                    {"name":"ねこ","translated_name":"猫"},
                    {"name":"ネコ","translated_name":"猫"},
                    {"name":"風景","translated_name":null},
                    {"translated_name":"无原名"}
                ]}}]}}
            """.trimIndent()))
            val (site, _) = ShaftDiscoverClient.fetchDiscover(server.url("/").toString())
            val tags = site.single().tagDetails
            assertEquals(listOf("ねこ", "ネコ", "風景"), tags.map { it.name })
            assertEquals(listOf("猫", "猫", "風景"), tags.map { it.displayName })
        }
    }

    @Test
    fun pathBuildersMatchShaftApiV2Contracts() {
        assertEquals(
            "api/v1/discover/most-bookmarked?type=illust&limit=30&tag=%E3%81%86%E3%81%94%E3%82%A4%E3%83%A9",
            ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust", tag = ShaftDiscoverClient.UGOIRA_TAG)
        )
        assertEquals(
            "api/v1/discover/most-bookmarked?type=novel&limit=30&length=long",
            ShaftDiscoverClient.buildMostBookmarkedPath(type = "novel", length = "long")
        )
        assertEquals(
            "api/v1/discover/most-bookmarked?type=illust&limit=30",
            ShaftDiscoverClient.buildMostBookmarkedPath(type = "illust", length = "long")
        )
        assertEquals(
            "api/v1/recent/works?type=illust&limit=30&window=day",
            ShaftDiscoverClient.buildRecentWorksPath(type = "illust", window = "day")
        )
        assertEquals(
            "api/v1/trending/works?type=manga&window=month&limit=30&sort=bookmark&include_meta=1",
            ShaftDiscoverClient.buildTrendingWorksPath(type = "manga", window = "month")
        )
    }

    @Test
    fun rankingsClearReporterBookmarkStateAndSurfaceHttpErrors() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""
                {"items":[{"target_id":99,"bookmark_count":500,"bean":{"id":99,"title":"t","is_bookmarked":true}}]}
            """.trimIndent()))
            val page = ShaftDiscoverClient.fetchRankingsPage("api/v1/discover/most-bookmarked?type=illust", server.url("/").toString())
            assertEquals(1, page.items.size)
            assertEquals(false, page.items.single().isBookmarked)

            server.enqueue(MockResponse().setResponseCode(502))
            val failed = ShaftDiscoverClient.fetchRankingsPage("api/v1/discover/most-bookmarked?type=illust", server.url("/").toString())
            assertEquals(0, failed.items.size)
            assertNotNull(failed.error)
        }
    }

    @Test
    fun trendingArtistsParsesFollowCountAndMeta() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""
                {"items":[
                    {"target_id":777,"follow_count":128,"meta":{"name":"ArtistA","account":"art_a","avatar_url":"https://img/a.jpg"}}
                ],"next_url":"api/v1/trending/users?window=week&offset=30"}
            """.trimIndent()))
            val page = ShaftDiscoverClient.fetchTrendingArtistsPage(window = "week", baseUrl = server.url("/").toString())
            assertEquals(1, page.items.size)
            assertEquals(777L, page.items.single().user.id)
            assertEquals("ArtistA", page.items.single().user.name)
            assertEquals(128, page.items.single().followCount)
            assertEquals("api/v1/trending/users?window=week&offset=30", page.nextUrl)
        }
    }
}
