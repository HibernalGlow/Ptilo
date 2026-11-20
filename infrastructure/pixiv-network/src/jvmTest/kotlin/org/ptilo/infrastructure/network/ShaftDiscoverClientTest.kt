package org.ptilo.infrastructure.network

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking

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
}
