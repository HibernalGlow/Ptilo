package org.ptilo.infrastructure.booru

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruProxyConfig
import org.ptilo.core.domain.source.BooruProxyMode
import org.ptilo.core.domain.source.BooruSiteConfig

class BooruNetworkAndAccountTest {

    @Test
    fun `danbooru account verify sends basic auth cookie custom headers and parses profile`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"id":42,"name":"alice","level_string":"Gold"}""")
            )
            val site = BooruSiteConfig(
                id = "booru.danbooru_test",
                displayName = "Danbooru Test",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = server.url("/").toString().trimEnd('/'),
                username = "alice",
                apiKey = "secret_key_123",
                cookieHeader = "cf_clearance=ok123",
                customHeaders = mapOf("X-Ptilo-Trace" to "enabled"),
                connectTimeoutSeconds = 12,
                readTimeoutSeconds = 25
            )
            val client = BooruHttpClientFactory.buildClient(site, baseClient = OkHttpClient())
            assertEquals(12_000, client.connectTimeoutMillis)
            assertEquals(25_000, client.readTimeoutMillis)

            val result = BooruSourceDiagnostics.verifyAccount(site, client)
            val req = server.takeRequest()
            assertEquals("/profile.json", req.path)
            assertTrue(req.getHeader("Authorization")?.startsWith("Basic ") == true)
            assertEquals("cf_clearance=ok123", req.getHeader("Cookie"))
            assertEquals("enabled", req.getHeader("X-Ptilo-Trace"))
            assertTrue(result.ok)
            assertTrue(result.authenticated)
            assertEquals("@alice (Gold)", result.accountLabel)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `moebooru search appends login and password_hash and sha1 helper matches standard salt`() = runBlocking {
        val hash = BooruPasswordHashHelper.computeMoebooruHash("my-pass")
        assertTrue(BooruPasswordHashHelper.isAlreadySha1Hex(hash))

        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
            val site = BooruSiteConfig(
                id = "booru.moe_test",
                displayName = "Moe Test",
                engineType = BooruEngineType.MOEBOORU,
                baseUrl = server.url("/").toString().trimEnd('/'),
                username = "bob",
                passwordHash = hash
            )
            val source = MoebooruSource(site, OkHttpClient(), SiteRateLimiter(0L))
            source.search(ArtworkQuery(rawQuery = "sky", limit = 10))
            val req = server.takeRequest()
            assertTrue(req.path.orEmpty().contains("login=bob"))
            assertTrue(req.path.orEmpty().contains("password_hash=$hash"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `wallhaven account verify checks settings endpoint and rejects 401`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"data":{"thumb_size":"large"}}"""))
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Unauthorized"}"""))
            val site = BooruSiteConfig(
                id = "booru.wh_test",
                displayName = "Wallhaven Test",
                engineType = BooruEngineType.WALLHAVEN,
                baseUrl = server.url("/").toString().trimEnd('/'),
                apiKey = "wh_key_abc",
                proxy = BooruProxyConfig(mode = BooruProxyMode.DIRECT)
            )
            val client = BooruHttpClientFactory.buildClient(site, baseClient = OkHttpClient())
            val okRes = BooruSourceDiagnostics.verifyAccount(site, client)
            assertTrue(okRes.ok && okRes.authenticated)
            val req1 = server.takeRequest()
            assertTrue(req1.path.orEmpty().contains("/api/v1/settings"))
            assertTrue(req1.path.orEmpty().contains("apikey=wh_key_abc"))

            val failRes = BooruSourceDiagnostics.verifyAccount(site, client)
            assertFalse(failRes.ok)
            assertEquals(401, failRes.httpStatus)
        } finally {
            server.shutdown()
        }
    }
}
