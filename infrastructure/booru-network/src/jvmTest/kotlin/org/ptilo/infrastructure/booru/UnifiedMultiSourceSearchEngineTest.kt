package org.ptilo.infrastructure.booru

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.TagGroup
import org.ptilo.core.domain.source.TagGroupCategory
import org.ptilo.core.domain.source.TagMappingStatus
import org.ptilo.core.domain.source.TagWorkspaceSettings
import org.ptilo.core.domain.source.UnifiedSearchSettings
import org.ptilo.infrastructure.config.ShaftSettingsCompat

class UnifiedMultiSourceSearchEngineTest {

    @Test
    fun unifiedSearchMergesPixivAndBooruWithTagMappingAndFaultIsolation(): Unit = runBlocking {
        val danbooruServer = MockWebServer()
        val failingServer = MockWebServer()
        danbooruServer.start()
        failingServer.start()
        try {
            danbooruServer.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        [
                          {
                            "id": 9001,
                            "score": 88,
                            "rating": "g",
                            "image_width": 1200,
                            "image_height": 1600,
                            "tag_string_general": "blue_eyes long_hair",
                            "tag_string_artist": "artist_a",
                            "preview_file_url": "https://cdn.example.test/9001_p.jpg",
                            "file_url": "https://cdn.example.test/9001.jpg"
                          }
                        ]
                        """.trimIndent()
                    )
            )
            failingServer.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))

            val danbooruSite = BooruSiteConfig(
                id = "booru.test_danbooru",
                displayName = "Test Danbooru",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = danbooruServer.url("/").toString().trimEnd('/'),
                minRequestIntervalMs = 100L
            )
            val failingSite = BooruSiteConfig(
                id = "booru.test_offline",
                displayName = "Offline Site",
                engineType = BooruEngineType.DANBOORU_V2,
                baseUrl = failingServer.url("/").toString().trimEnd('/'),
                minRequestIntervalMs = 100L
            )
            val settings = BooruSourcesSettings(
                sites = listOf(danbooruSite, failingSite)
            )
            var capturedPixivQuery = ""
            val engine = UnifiedMultiSourceSearchEngine(
                booruRegistry = BooruSourceRegistry(),
                pixivSearchProvider = { mappedQuery, _, _ ->
                    capturedPixivQuery = mappedQuery
                    ArtworkPage(
                        sourceId = SourceIds.PIXIV,
                        items = listOf(
                            UnifiedArtwork(
                                key = MediaKey.pixiv(777L),
                                title = "Pixiv Blue Eyes",
                                mediaAssets = listOf(MediaVariant(MediaVariantRole.PREVIEW, "https://cdn.example.test/pixiv_777.jpg")),
                                tags = listOf(NormalizedTag("青い目", category = TagCategory.GENERAL)),
                                rating = ContentRating.GENERAL,
                                score = 450
                            ),
                            UnifiedArtwork(
                                key = MediaKey.pixiv(778L),
                                title = "Should Be Excluded Locally",
                                mediaAssets = listOf(MediaVariant(MediaVariantRole.PREVIEW, "https://cdn.example.test/pixiv_778.jpg")),
                                tags = listOf(NormalizedTag("sketch", category = TagCategory.GENERAL)),
                                rating = ContentRating.GENERAL,
                                score = 10
                            )
                        ),
                        nextCursor = "pixiv_offset_20"
                    )
                }
            )

            val snapshot = engine.search(
                rawQuery = "blue_eyes -sketch",
                targetSourceIds = listOf(SourceIds.PIXIV, danbooruSite.id, failingSite.id),
                booruSettings = settings
            )

            assertEquals("青い目", capturedPixivQuery)
            assertEquals(2, snapshot.items.size)
            assertTrue(snapshot.items.any { it.key == MediaKey.pixiv(777L) })
            assertTrue(snapshot.items.any { it.key == MediaKey(danbooruSite.id, "9001") })
            assertTrue(snapshot.warningsBySource.containsKey(failingSite.id))
            assertEquals(2, snapshot.succeededCount)

            val pixivReport = snapshot.sourceReports.first { it.sourceId == SourceIds.PIXIV }
            assertEquals(TagMappingStatus.PARTIAL_DEGRADED, pixivReport.mappingStatus)
            assertTrue(pixivReport.degradedNotes.isNotEmpty())
        } finally {
            danbooruServer.shutdown()
            failingServer.shutdown()
        }
    }

    @Test
    fun tagWorkspaceAndUnifiedSearchSettingsPersistThroughShaftCompatCodec() {
        val group = TagGroup(
            id = "grp_ptilopsis",
            name = "白面鸮精选",
            category = TagGroupCategory.CHARACTER,
            includeTags = listOf("ptilopsis_(arknights)", "arknights"),
            excludeTags = listOf("sketch")
        )
        val original = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(
                tagWorkspace = TagWorkspaceSettings(
                    favoriteTags = listOf("blue_eyes", "ptilopsis_(arknights)"),
                    tagGroups = listOf(group),
                    customTagMappings = mapOf("blue_eyes" to mapOf(SourceIds.PIXIV to "青い目"))
                ),
                unifiedSearch = UnifiedSearchSettings(
                    enabledSourceIds = listOf(SourceIds.PIXIV, SourceIds.BOORU_DANBOORU),
                    recentQueries = listOf("blue_eyes", "arknights"),
                    lastMaxRating = ContentRating.SENSITIVE
                )
            )
        )

        val exported = ShaftSettingsCompat.exportToJson(original, includeDesktopSection = true)
        val restored = ShaftSettingsCompat.importFromJson(exported).settings.ptiloExtensions
        assertEquals(listOf("blue_eyes", "ptilopsis_(arknights)"), restored.tagWorkspace.favoriteTags)
        assertEquals(1, restored.tagWorkspace.tagGroups.size)
        assertEquals("白面鸮精选", restored.tagWorkspace.tagGroups.first().name)
        assertEquals("青い目", restored.tagWorkspace.customTagMappings["blue_eyes"]?.get(SourceIds.PIXIV))
        assertEquals(listOf(SourceIds.PIXIV, SourceIds.BOORU_DANBOORU), restored.unifiedSearch.enabledSourceIds)
        assertEquals(ContentRating.SENSITIVE, restored.unifiedSearch.lastMaxRating)
    }
}
