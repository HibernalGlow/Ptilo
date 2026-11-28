package org.ptilo.infrastructure.booru

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkSourceDescriptor
import org.ptilo.core.domain.source.ArtworkSourceKind
import org.ptilo.core.domain.workspace.FeatureId
import org.ptilo.core.domain.workspace.FeatureStateKey
import org.ptilo.core.domain.workspace.ProviderBinding
import org.ptilo.core.domain.workspace.ProviderCapabilityRegistry
import org.ptilo.core.domain.workspace.ProviderIds
import org.ptilo.core.domain.workspace.SourceScope
import org.ptilo.core.domain.workspace.WorkspaceDefinition
import org.ptilo.core.domain.workspace.WorkspacePresets
import org.ptilo.core.domain.workspace.WorkspaceSettings
import org.ptilo.core.domain.workspace.WorkspaceStateStore
import org.ptilo.infrastructure.config.ShaftSettingsCompat

/**
 * 覆盖动态 Workspace + Provider/Capability/SourceScope 架构全部 11 项集成验收场景。
 */
class WorkspaceMultiSourceIntegrationTest {

    private class FakeArtworkSource(
        private val id: String,
        private val failWith: Throwable? = null,
        private val nextCursor: String? = "next_2"
    ) : ArtworkSource {
        var searchCallCount = 0
        override val descriptor = ArtworkSourceDescriptor(
            sourceId = id,
            displayName = id,
            kind = ArtworkSourceKind.BOORU_BUILTIN
        )

        override suspend fun search(query: ArtworkQuery): ArtworkPage {
            searchCallCount++
            if (failWith != null) throw failWith
            return ArtworkPage(
                sourceId = id,
                items = listOf(
                    UnifiedArtwork(
                        key = MediaKey(id, "101"),
                        title = "$id work",
                        mediaAssets = listOf(MediaVariant(MediaVariantRole.PREVIEW, "https://cdn.example.test/$id/101.jpg")),
                        rating = ContentRating.GENERAL
                    )
                ),
                nextCursor = nextCursor,
                hasMore = nextCursor != null
            )
        }

        override suspend fun getDetail(nativeId: String): UnifiedArtwork? = null
    }

    @Test
    fun singleSourcePixivAndBooruWorkspacesAreIndependent(): Unit = runBlocking {
        val pixivWs = WorkspacePresets.ptiloWorkspace()
        val booruWs = WorkspacePresets.booruFlowWorkspace()

        assertEquals(listOf(SourceIds.PIXIV), pixivWs.enabledInstanceIds())
        assertTrue(pixivWs.hasProvider(ProviderIds.PIXIV))
        assertFalse(booruWs.hasProvider(ProviderIds.PIXIV))
        assertTrue(booruWs.enabledInstanceIds().isNotEmpty())
        assertTrue(ProviderCapabilityRegistry.forProvider(ProviderIds.PIXIV).media.supportsUgoira)
        assertTrue(ProviderCapabilityRegistry.forProvider(ProviderIds.DANBOORU_V2).tags.supportsCategories)
    }

    @Test
    fun customCombinationsPixivDanbooruAndDanbooruGelbooruWorkWithoutHardcodedModes(): Unit = runBlocking {
        val pixivDanbooru = WorkspaceDefinition(
            id = "ws_anime",
            name = "Anime",
            providers = listOf(
                ProviderBinding(ProviderIds.PIXIV, SourceIds.PIXIV),
                ProviderBinding(ProviderIds.DANBOORU_V2, SourceIds.BOORU_SAFEBOORU_DONMAI)
            )
        )
        val booruMix = WorkspaceDefinition(
            id = "ws_booru_mix",
            name = "Booru Mix",
            providers = listOf(
                ProviderBinding(ProviderIds.DANBOORU_V2, SourceIds.BOORU_SAFEBOORU_DONMAI),
                ProviderBinding(ProviderIds.GELBOORU_DAPI, SourceIds.BOORU_SAFEBOORU_ORG)
            )
        )
        assertEquals(2, pixivDanbooru.enabledInstanceIds().size)
        assertFalse(booruMix.hasProvider(ProviderIds.PIXIV))

        val pixivSrc = FakeArtworkSource(SourceIds.PIXIV)
        val danbooruSrc = FakeArtworkSource(SourceIds.BOORU_SAFEBOORU_DONMAI)
        val gelbooruSrc = FakeArtworkSource(SourceIds.BOORU_SAFEBOORU_ORG)
        val map = mapOf(
            SourceIds.PIXIV to pixivSrc,
            SourceIds.BOORU_SAFEBOORU_DONMAI to danbooruSrc,
            SourceIds.BOORU_SAFEBOORU_ORG to gelbooruSrc
        )
        val aggregator = MultiSourceGalleryAggregator { map[it] }

        // Unified Gallery = AllEnabled merges both sources
        val allRes = aggregator.fetch(SourceScope.AllEnabled, pixivDanbooru.enabledInstanceIds(), ArtworkQuery())
        assertEquals(2, allRes.items.size)
        assertEquals(setOf(SourceIds.PIXIV, SourceIds.BOORU_SAFEBOORU_DONMAI), allRes.succeededSources)

        // Unified Search = Single(Pixiv) calls ONLY Pixiv
        val pixivBefore = pixivSrc.searchCallCount
        val danBefore = danbooruSrc.searchCallCount
        aggregator.fetch(SourceScope.Single(SourceIds.PIXIV), pixivDanbooru.enabledInstanceIds(), ArtworkQuery(rawQuery = "ptilopsis"))
        assertEquals(pixivBefore + 1, pixivSrc.searchCallCount)
        assertEquals(danBefore, danbooruSrc.searchCallCount)

        // Unified Search = Single(Danbooru) calls ONLY Danbooru
        aggregator.fetch(SourceScope.Single(SourceIds.BOORU_SAFEBOORU_DONMAI), pixivDanbooru.enabledInstanceIds(), ArtworkQuery(rawQuery = "ptilopsis"))
        assertEquals(pixivBefore + 1, pixivSrc.searchCallCount)
        assertEquals(danBefore + 1, danbooruSrc.searchCallCount)

        // Pure Booru Mix works without Pixiv
        val mixRes = aggregator.fetch(SourceScope.AllEnabled, booruMix.enabledInstanceIds(), ArtworkQuery())
        assertEquals(setOf(SourceIds.BOORU_SAFEBOORU_DONMAI, SourceIds.BOORU_SAFEBOORU_ORG), mixRes.succeededSources)
    }

    @Test
    fun switchingWorkspacesPreservesAndRestoresIndependentState(): Unit = runBlocking {
        val store = WorkspaceStateStore()
        val ptiloWs = WorkspacePresets.ptiloWorkspace()
        val booruWs = WorkspacePresets.booruFlowWorkspace()

        store.updateSession(ptiloWs) {
            it.copy(
                activeTabName = "FOLLOWING",
                searchQuery = "白面鸮",
                selectedDetailKey = "pixiv:12345"
            )
        }
        store.updateSession(booruWs) {
            it.copy(
                activeTabName = "SEARCH",
                searchQuery = "ptilopsis scenery",
                activeSearchInstanceId = SourceIds.BOORU_SAFEBOORU_DONMAI
            )
        }
        val key = FeatureStateKey(booruWs.id, FeatureId.GALLERY, SourceIds.BOORU_SAFEBOORU_DONMAI)
        store.writeFeatureState(key, mapOf("scrollIndex" to "50"))

        // Switching back to Ptilo restores Ptilo's exact tab, query, and detail context
        val restoredPtilo = store.snapshotFor(ptiloWs)
        assertEquals("FOLLOWING", restoredPtilo.activeTabName)
        assertEquals("白面鸮", restoredPtilo.searchQuery)
        assertEquals("pixiv:12345", restoredPtilo.selectedDetailKey)

        // Switching back to BooruFlow restores its independent search and scroll state
        val restoredBooru = store.snapshotFor(booruWs)
        assertEquals("SEARCH", restoredBooru.activeTabName)
        assertEquals("ptilopsis scenery", restoredBooru.searchQuery)
        assertEquals("50", store.readFeatureState(key)["scrollIndex"])
    }

    @Test
    fun removingProviderAndOfflineProviderFaultIsolationKeepHealthySourcesWorking(): Unit = runBlocking {
        PtiloFaultRegistry.clearAll()
        val unified = WorkspacePresets.unifiedWorkspace()
        val afterRemoval = unified.withRemovedInstance(SourceIds.BOORU_SAFEBOORU_ORG)
        assertFalse(afterRemoval.hasInstance(SourceIds.BOORU_SAFEBOORU_ORG))
        assertTrue(afterRemoval.hasInstance(SourceIds.PIXIV))

        // SourceScope pointing to removed instance gracefully falls back to first remaining provider
        val resolvedFallback = SourceScope.Single(SourceIds.BOORU_SAFEBOORU_ORG)
            .resolve(afterRemoval.enabledInstanceIds())
        assertEquals(listOf(SourceIds.PIXIV), resolvedFallback)

        // Multi-source gallery: one provider offline/503, the other still returns items and pagination
        val healthy = FakeArtworkSource(SourceIds.PIXIV, nextCursor = "cursor_page_2")
        val offline = FakeArtworkSource(SourceIds.BOORU_SAFEBOORU_DONMAI, failWith = RuntimeException("503 Offline"))
        val aggregator = MultiSourceGalleryAggregator { id ->
            when (id) {
                SourceIds.PIXIV -> healthy
                SourceIds.BOORU_SAFEBOORU_DONMAI -> offline
                else -> null
            }
        }
        val res = aggregator.fetch(
            scope = SourceScope.AllEnabled,
            enabledInstanceIds = listOf(SourceIds.PIXIV, SourceIds.BOORU_SAFEBOORU_DONMAI),
            query = ArtworkQuery()
        )
        assertEquals(1, res.items.size)
        assertEquals(setOf(SourceIds.PIXIV), res.succeededSources)
        assertTrue(res.warnings.containsKey(SourceIds.BOORU_SAFEBOORU_DONMAI))
        assertTrue(res.hasMore)
        assertEquals("cursor_page_2", res.nextCursors[SourceIds.PIXIV])
        PtiloFaultRegistry.clearAll()
    }

    @Test
    fun workspaceSettingsPersistAcrossAppRestart() {
        val custom = WorkspaceDefinition(
            id = "ws_custom_1",
            name = "Wallpaper Hub",
            icon = "WH",
            subtitle = "Wallhaven + Safebooru",
            providers = listOf(
                ProviderBinding(ProviderIds.WALLHAVEN, SourceIds.BOORU_WALLHAVEN),
                ProviderBinding(ProviderIds.DANBOORU_V2, SourceIds.BOORU_SAFEBOORU_DONMAI)
            ),
            pinned = true
        )
        val originalWs = WorkspaceSettings()
            .upsertWorkspace(custom)
            .switchTo(custom.id, nowMs = 9999L)
        val settings = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(workspaces = originalWs)
        )

        val json = ShaftSettingsCompat.exportToJson(settings, includeDesktopSection = true)
        val restored = ShaftSettingsCompat.importFromJson(json).settings.ptiloExtensions.workspaces
        assertEquals(custom.id, restored.activeWorkspaceId)
        assertEquals(custom.name, restored.activeWorkspace().name)
        assertEquals(custom.enabledInstanceIds(), restored.activeWorkspace().enabledInstanceIds())
    }
}
