package org.ptilo.infrastructure.booru

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.DiscoverySettings
import org.ptilo.core.domain.source.LocalInterestProfile
import org.ptilo.core.domain.source.MultiSourceSubscription
import org.ptilo.core.domain.source.SmartDiscoveryTask
import org.ptilo.core.domain.source.SubscriptionSettings
import org.ptilo.core.domain.source.SubscriptionTargetKind
import org.ptilo.core.domain.source.TagWorkspaceSettings
import org.ptilo.infrastructure.config.ShaftSettingsCompat

class SubscriptionAndDiscoveryEngineTest {

    @Test
    fun incrementalSubscriptionCheckTracksOnlyUnseenDelta(): Unit = runBlocking {
        var round = 0
        val unifiedEngine = UnifiedMultiSourceSearchEngine(
            booruRegistry = BooruSourceRegistry(),
            pixivSearchProvider = { _, _, _ ->
                round++
                val items = if (round == 1) {
                    listOf(pixivWork(101L, listOf("ptilopsis")), pixivWork(102L, listOf("ptilopsis")))
                } else {
                    listOf(pixivWork(103L, listOf("ptilopsis")), pixivWork(101L, listOf("ptilopsis")))
                }
                ArtworkPage(sourceId = SourceIds.PIXIV, items = items)
            }
        )
        val subEngine = MultiSourceSubscriptionEngine(unifiedEngine)
        val initialSub = MultiSourceSubscription(
            id = "sub_ptilopsis",
            name = "白面鸮订阅",
            kind = SubscriptionTargetKind.CHARACTER,
            query = "ptilopsis",
            sourceIds = listOf(SourceIds.PIXIV)
        )

        val first = subEngine.checkSubscription(
            subscription = initialSub,
            booruSettings = BooruSourcesSettings(sites = emptyList()),
            nowMillis = 1_000_000L
        )
        assertEquals(2, first.newArtworks.size)
        assertEquals(2, first.updatedSubscription.unreadNewCount)
        assertEquals(2, first.updatedSubscription.totalDiscoveredCount)

        val second = subEngine.checkSubscription(
            subscription = first.updatedSubscription,
            booruSettings = BooruSourcesSettings(sites = emptyList()),
            nowMillis = 2_000_000L
        )
        assertEquals(1, second.newArtworks.size)
        assertEquals("103", second.newArtworks.single().key.nativeId)
        assertEquals(3, second.updatedSubscription.unreadNewCount)
        assertEquals(3, second.updatedSubscription.totalDiscoveredCount)
    }

    @Test
    fun smartDiscoveryExcludesAiKeptAndDismissedWorks(): Unit = runBlocking {
        val keptKey = MediaKey.pixiv(201L).toCanonicalString()
        val dismissedKey = MediaKey.pixiv(202L).toCanonicalString()

        val unifiedEngine = UnifiedMultiSourceSearchEngine(
            booruRegistry = BooruSourceRegistry(),
            pixivSearchProvider = { _, _, _ ->
                ArtworkPage(
                    sourceId = SourceIds.PIXIV,
                    items = listOf(
                        pixivWork(201L, listOf("arknights")), // already kept
                        pixivWork(202L, listOf("arknights")), // dismissed
                        pixivWork(203L, listOf("arknights"), isAi = true), // AI
                        pixivWork(204L, listOf("arknights", "blue_eyes")) // valid match
                    )
                )
            }
        )
        val discoveryEngine = MultiSourceDiscoveryEngine(BooruSourceRegistry(), unifiedEngine)
        val task = SmartDiscoveryTask(
            id = "smart_1",
            name = "明日方舟精选",
            query = "arknights",
            preferredSourceIds = listOf(SourceIds.PIXIV),
            excludeAi = true,
            excludeAlreadyKept = true,
            excludeDismissed = true
        )
        val result = discoveryEngine.runSmartDiscovery(
            task = task,
            availableSourceIds = listOf(SourceIds.PIXIV),
            booruSettings = BooruSourcesSettings(sites = emptyList()),
            tagWorkspaceSettings = TagWorkspaceSettings(),
            discoverySettings = DiscoverySettings(
                interestProfile = LocalInterestProfile(
                    tagWeights = mapOf("blue_eyes" to 3.0f),
                    dismissedArtworkKeys = listOf(dismissedKey)
                )
            ),
            keptCanonicalKeys = setOf(keptKey)
        )

        assertEquals(1, result.items.size)
        assertEquals("204", result.items.single().artwork.key.nativeId)
        assertTrue(result.items.single().reasons.any { it.contains("明日方舟精选") })
        assertFalse(result.items.any { it.artwork.key.nativeId == "203" })
    }

    @Test
    fun subscriptionAndDiscoverySettingsPersistAcrossRestart() {
        val original = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(
                subscriptions = SubscriptionSettings(
                    subscriptions = listOf(
                        MultiSourceSubscription(
                            id = "sub_1",
                            name = "蓝瞳订阅",
                            query = "blue_eyes",
                            sourceIds = listOf(SourceIds.PIXIV, SourceIds.BOORU_DANBOORU),
                            unreadNewCount = 5
                        )
                    )
                ),
                discovery = DiscoverySettings(
                    interestProfile = LocalInterestProfile(
                        tagWeights = mapOf("blue_eyes" to 6.5f),
                        dismissedArtworkKeys = listOf("pixiv:999")
                    ),
                    smartTasks = listOf(
                        SmartDiscoveryTask(
                            id = "st_1",
                            name = "近期新作",
                            query = "scenery",
                            excludeAi = true
                        )
                    )
                )
            )
        )

        val json = ShaftSettingsCompat.exportToJson(original, includeDesktopSection = true)
        val restored = ShaftSettingsCompat.importFromJson(json).settings.ptiloExtensions
        assertEquals(1, restored.subscriptions.subscriptions.size)
        assertEquals("蓝瞳订阅", restored.subscriptions.subscriptions.first().name)
        assertEquals(5, restored.subscriptions.subscriptions.first().unreadNewCount)
        assertEquals(6.5f, restored.discovery.interestProfile.tagWeights["blue_eyes"])
        assertEquals(listOf("pixiv:999"), restored.discovery.interestProfile.dismissedArtworkKeys)
        assertEquals(1, restored.discovery.smartTasks.size)
        assertEquals("近期新作", restored.discovery.smartTasks.first().name)
    }

    private fun pixivWork(id: Long, tags: List<String>, isAi: Boolean = false): UnifiedArtwork = UnifiedArtwork(
        key = MediaKey.pixiv(id),
        title = "pixiv-$id",
        tags = tags.map { NormalizedTag(it, category = TagCategory.GENERAL) },
        rating = ContentRating.GENERAL,
        score = 120,
        extMetadata = if (isAi) mapOf("isAi" to "true") else emptyMap()
    )
}
