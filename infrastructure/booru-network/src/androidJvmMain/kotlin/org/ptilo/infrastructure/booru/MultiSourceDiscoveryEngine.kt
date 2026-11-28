package org.ptilo.infrastructure.booru

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.DiscoveryFeedSnapshot
import org.ptilo.core.domain.source.DiscoveryRecommendationItem
import org.ptilo.core.domain.source.DiscoverySettings
import org.ptilo.core.domain.source.DiscoveryStreamKind
import org.ptilo.core.domain.source.LocalDiscoveryRanker
import org.ptilo.core.domain.source.PopularPeriod
import org.ptilo.core.domain.source.SmartDiscoveryTask
import org.ptilo.core.domain.source.SubscriptionSettings
import org.ptilo.core.domain.source.TagWorkspaceSettings

/**
 * 统一跨图源主动发现引擎（Phase 2）：
 * - 驱动 For You / Following / Trending / Fresh / Underexplored / Smart Discovery 全部推荐流；
 * - 结合本地兴趣权重、多样性控制与透明推荐理由输出排序结果。
 */
class MultiSourceDiscoveryEngine(
    private val booruRegistry: BooruSourceRegistry,
    private val unifiedSearchEngine: UnifiedMultiSourceSearchEngine
) {
    suspend fun loadStream(
        stream: DiscoveryStreamKind,
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        subscriptionSettings: SubscriptionSettings,
        discoverySettings: DiscoverySettings,
        keptCanonicalKeys: Set<String> = emptySet(),
        smartTask: SmartDiscoveryTask? = null
    ): DiscoveryFeedSnapshot {
        return when (stream) {
            DiscoveryStreamKind.FOR_YOU -> loadForYou(
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                subscriptionSettings = subscriptionSettings,
                discoverySettings = discoverySettings
            )
            DiscoveryStreamKind.FOLLOWING -> loadFollowing(
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                subscriptionSettings = subscriptionSettings,
                discoverySettings = discoverySettings
            )
            DiscoveryStreamKind.TRENDING -> loadTrending(
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                discoverySettings = discoverySettings,
                tagWorkspaceSettings = tagWorkspaceSettings
            )
            DiscoveryStreamKind.FRESH -> loadFresh(
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                discoverySettings = discoverySettings
            )
            DiscoveryStreamKind.UNDEREXPLORED -> loadUnderexplored(
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                discoverySettings = discoverySettings
            )
            DiscoveryStreamKind.SMART_DISCOVERY -> runSmartDiscovery(
                task = smartTask,
                availableSourceIds = availableSourceIds,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                discoverySettings = discoverySettings,
                keptCanonicalKeys = keptCanonicalKeys
            )
        }
    }

    private suspend fun loadForYou(
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        subscriptionSettings: SubscriptionSettings,
        discoverySettings: DiscoverySettings
    ): DiscoveryFeedSnapshot = coroutineScope {
        val seeds = LocalDiscoveryRanker.topSeedTags(
            profile = discoverySettings.interestProfile,
            favoriteTags = tagWorkspaceSettings.favoriteTags,
            limit = 3
        )
        val queries = seeds.ifEmpty { listOf("") }
        val warnings = LinkedHashMap<String, String>()
        val candidates = ArrayList<UnifiedArtwork>()

        val snapshots = queries.map { q ->
            async {
                unifiedSearchEngine.search(
                    rawQuery = q,
                    targetSourceIds = availableSourceIds,
                    booruSettings = booruSettings,
                    tagWorkspaceSettings = tagWorkspaceSettings,
                    limitPerSource = 12
                )
            }
        }.awaitAll()

        snapshots.forEach { snap ->
            candidates.addAll(snap.items)
            warnings.putAll(snap.warningsBySource)
        }

        val subKeyMap = LinkedHashMap<String, String>()
        subscriptionSettings.subscriptions.filterNot { it.paused }.forEach { sub ->
            sub.seenKeys.forEach { key -> subKeyMap.putIfAbsent(key, sub.name) }
        }

        val ranked = LocalDiscoveryRanker.rankForYou(
            candidates = candidates,
            profile = discoverySettings.interestProfile,
            favoriteTags = tagWorkspaceSettings.favoriteTags,
            subscriptionMatchedKeys = subKeyMap,
            diversityPenaltyPerRepeat = discoverySettings.diversityPenaltyPerRepeat,
            customTranslations = booruSettings.customTagTranslations
        )

        DiscoveryFeedSnapshot(
            stream = DiscoveryStreamKind.FOR_YOU,
            items = ranked,
            warningsBySource = warnings,
            seedTagsUsed = seeds
        )
    }

    private suspend fun loadFollowing(
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        subscriptionSettings: SubscriptionSettings,
        discoverySettings: DiscoverySettings
    ): DiscoveryFeedSnapshot = coroutineScope {
        val activeSubs = subscriptionSettings.subscriptions.filterNot { it.paused }.take(5)
        val warnings = LinkedHashMap<String, String>()
        val candidates = ArrayList<UnifiedArtwork>()
        val subMatchedKeys = LinkedHashMap<String, String>()
        val usedSeeds = mutableListOf<String>()

        if (activeSubs.isNotEmpty()) {
            val subResults = activeSubs.map { sub ->
                usedSeeds.add(sub.name)
                async {
                    val targets = sub.sourceIds.ifEmpty { availableSourceIds }
                    sub to unifiedSearchEngine.search(
                        rawQuery = sub.query,
                        targetSourceIds = targets,
                        booruSettings = booruSettings,
                        tagWorkspaceSettings = tagWorkspaceSettings,
                        maxRating = sub.maxRating,
                        limitPerSource = 10
                    )
                }
            }.awaitAll()

            subResults.forEach { (sub, snap) ->
                warnings.putAll(snap.warningsBySource)
                snap.items.forEach { item ->
                    candidates.add(item)
                    subMatchedKeys.putIfAbsent(item.key.toCanonicalString(), sub.name)
                }
            }
        } else {
            val favSeeds = tagWorkspaceSettings.favoriteTags.take(3)
            usedSeeds.addAll(favSeeds)
            favSeeds.map { tag ->
                async {
                    unifiedSearchEngine.search(
                        rawQuery = tag,
                        targetSourceIds = availableSourceIds,
                        booruSettings = booruSettings,
                        tagWorkspaceSettings = tagWorkspaceSettings,
                        limitPerSource = 10
                    )
                }
            }.awaitAll().forEach { snap ->
                candidates.addAll(snap.items)
                warnings.putAll(snap.warningsBySource)
            }
        }

        val ranked = LocalDiscoveryRanker.rankForYou(
            candidates = candidates,
            profile = discoverySettings.interestProfile,
            favoriteTags = tagWorkspaceSettings.favoriteTags,
            subscriptionMatchedKeys = subMatchedKeys,
            diversityPenaltyPerRepeat = discoverySettings.diversityPenaltyPerRepeat,
            customTranslations = booruSettings.customTagTranslations
        )

        DiscoveryFeedSnapshot(
            stream = DiscoveryStreamKind.FOLLOWING,
            items = ranked,
            warningsBySource = warnings,
            seedTagsUsed = usedSeeds
        )
    }

    private suspend fun loadTrending(
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        discoverySettings: DiscoverySettings,
        tagWorkspaceSettings: TagWorkspaceSettings
    ): DiscoveryFeedSnapshot = coroutineScope {
        val siteById = booruSettings.sites.associateBy { it.id }
        val popularSites = availableSourceIds.mapNotNull { siteById[it] }.filter { booruRegistry.supportsPopular(it) }
        val warnings = LinkedHashMap<String, String>()
        val candidates = ArrayList<UnifiedArtwork>()

        val outcomes = popularSites.map { site ->
            async {
                site to booruRegistry.getPopularSafely(
                    settings = booruSettings,
                    site = site,
                    period = PopularPeriod.DAY,
                    page = 1,
                    limit = 16
                )
            }
        }.awaitAll()

        outcomes.forEach { (site, res) ->
            res.onSuccess { page -> candidates.addAll(page.items) }
                .onFailure { err -> warnings[site.id] = err.message ?: "热门榜单加载失败" }
        }

        val ranked = LocalDiscoveryRanker.rankForYou(
            candidates = candidates,
            profile = discoverySettings.interestProfile,
            favoriteTags = tagWorkspaceSettings.favoriteTags,
            diversityPenaltyPerRepeat = discoverySettings.diversityPenaltyPerRepeat,
            customTranslations = booruSettings.customTagTranslations
        )

        DiscoveryFeedSnapshot(
            stream = DiscoveryStreamKind.TRENDING,
            items = ranked,
            warningsBySource = warnings
        )
    }

    private suspend fun loadFresh(
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        discoverySettings: DiscoverySettings
    ): DiscoveryFeedSnapshot {
        val booruOnly = availableSourceIds.filterNot { it == SourceIds.PIXIV }
        val targets = booruOnly.ifEmpty { availableSourceIds }
        val snap = unifiedSearchEngine.search(
            rawQuery = "",
            targetSourceIds = targets,
            booruSettings = booruSettings,
            tagWorkspaceSettings = tagWorkspaceSettings,
            limitPerSource = 15
        )
        val dismissed = discoverySettings.interestProfile.dismissedArtworkKeys.toSet()
        val items = snap.items
            .filterNot { it.key.toCanonicalString() in dismissed }
            .map { work ->
                DiscoveryRecommendationItem(
                    artwork = work,
                    score = work.score.toFloat(),
                    reasons = listOf("跨图源最新投稿")
                )
            }
        return DiscoveryFeedSnapshot(
            stream = DiscoveryStreamKind.FRESH,
            items = items,
            warningsBySource = snap.warningsBySource
        )
    }

    private suspend fun loadUnderexplored(
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        discoverySettings: DiscoverySettings
    ): DiscoveryFeedSnapshot = coroutineScope {
        val suggestedTags = LocalDiscoveryRanker.suggestUnderexploredTags(
            profile = discoverySettings.interestProfile,
            tagWorkspace = tagWorkspaceSettings,
            limit = 3
        )
        val warnings = LinkedHashMap<String, String>()
        val candidates = ArrayList<UnifiedArtwork>()

        suggestedTags.map { tag ->
            async {
                tag to unifiedSearchEngine.search(
                    rawQuery = tag,
                    targetSourceIds = availableSourceIds,
                    booruSettings = booruSettings,
                    tagWorkspaceSettings = tagWorkspaceSettings,
                    limitPerSource = 10
                )
            }
        }.awaitAll().forEach { (_, snap) ->
            candidates.addAll(snap.items)
            warnings.putAll(snap.warningsBySource)
        }

        val dismissed = discoverySettings.interestProfile.dismissedArtworkKeys.toSet()
        val items = candidates
            .distinctBy { it.key.toCanonicalString() }
            .filterNot { it.key.toCanonicalString() in dismissed }
            .map { work ->
                val hit = suggestedTags.firstOrNull { seed ->
                    work.tags.any { it.name.equals(seed, ignoreCase = true) }
                } ?: suggestedTags.firstOrNull().orEmpty()
                DiscoveryRecommendationItem(
                    artwork = work,
                    score = work.score.toFloat(),
                    reasons = listOf("尚未充分探索的关联标签：$hit"),
                    matchedTags = listOfNotNull(hit.takeIf { it.isNotBlank() })
                )
            }

        DiscoveryFeedSnapshot(
            stream = DiscoveryStreamKind.UNDEREXPLORED,
            items = items,
            warningsBySource = warnings,
            seedTagsUsed = suggestedTags
        )
    }

    suspend fun runSmartDiscovery(
        task: SmartDiscoveryTask?,
        availableSourceIds: List<String>,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings,
        discoverySettings: DiscoverySettings,
        keptCanonicalKeys: Set<String> = emptySet()
    ): DiscoveryFeedSnapshot {
        if (task == null) {
            return DiscoveryFeedSnapshot(stream = DiscoveryStreamKind.SMART_DISCOVERY)
        }
        val targets = task.preferredSourceIds.filter { it in availableSourceIds }.ifEmpty { availableSourceIds }
        val snap = unifiedSearchEngine.search(
            rawQuery = task.query,
            targetSourceIds = targets,
            booruSettings = booruSettings,
            tagWorkspaceSettings = tagWorkspaceSettings,
            maxRating = task.maxRating,
            limitPerSource = 20
        )

        val dismissed = if (task.excludeDismissed) discoverySettings.interestProfile.dismissedArtworkKeys.toSet() else emptySet()
        val filtered = snap.items.filter { work ->
            val keyStr = work.key.toCanonicalString()
            if (task.excludeAlreadyKept && keyStr in keptCanonicalKeys) return@filter false
            if (keyStr in dismissed) return@filter false
            if (task.excludeAi && isAiGeneratedWork(work)) return@filter false
            true
        }

        val ranked = LocalDiscoveryRanker.rankForYou(
            candidates = filtered,
            profile = discoverySettings.interestProfile,
            favoriteTags = tagWorkspaceSettings.favoriteTags,
            diversityPenaltyPerRepeat = discoverySettings.diversityPenaltyPerRepeat,
            customTranslations = booruSettings.customTagTranslations
        ).map { item ->
            item.copy(
                reasons = (listOf("智能探索「${task.name}」命中") + item.reasons).distinct().take(2)
            )
        }

        return DiscoveryFeedSnapshot(
            stream = DiscoveryStreamKind.SMART_DISCOVERY,
            items = ranked,
            warningsBySource = snap.warningsBySource,
            seedTagsUsed = listOf(task.query)
        )
    }

    private fun isAiGeneratedWork(work: UnifiedArtwork): Boolean {
        if (work.extMetadata["isAi"].equals("true", ignoreCase = true)) return true
        return work.tags.any { tag ->
            val lower = tag.name.lowercase()
            lower == "ai-generated" || lower == "ai_generated" || lower == "novelai" || lower == "stable_diffusion"
        }
    }
}
