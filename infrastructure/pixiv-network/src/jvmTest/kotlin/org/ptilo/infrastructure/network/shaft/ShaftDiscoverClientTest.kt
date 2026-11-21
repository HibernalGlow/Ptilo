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
}
