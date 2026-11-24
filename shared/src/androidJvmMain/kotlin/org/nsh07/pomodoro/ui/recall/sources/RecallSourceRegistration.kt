package org.nsh07.pomodoro.ui.recall.sources

import org.nsh07.pomodoro.ui.quickreview.LegacyQuickReviewActivityStoreAdapter
import org.nsh07.pomodoro.ui.quickreview.LegacyQuickReviewSessionStoreAdapter
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.recall.RecallActivityUseCases
import org.ptilo.core.application.recall.RecallEngine
import org.ptilo.core.application.recall.RecallRegistry
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.infrastructure.network.shaft.ShaftDiscoverClient

internal typealias RecallSourceIds = org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds

internal class RecallRuntime(
    val registry: RecallRegistry,
    val activityStore: LegacyQuickReviewActivityStoreAdapter,
    val sessionStore: LegacyQuickReviewSessionStoreAdapter,
    val activityUseCases: RecallActivityUseCases,
    val engine: RecallEngine
)

internal fun createDefaultRecallRegistry(
    pixiv: PixivUseCases,
    presetRepository: PresetCollectionRepository? = null,
    fetchArtistRankings: suspend (String) -> List<UserSummaryDto> = { sort ->
        ShaftDiscoverClient.fetchArtistRankings(sort = sort, limit = 30)
    }
): RecallRegistry = RecallRegistry().apply {
    val sources = mutableListOf<RecallDataSource>(
        FollowingRecallSource(pixiv),
        BookmarkRecallSource(pixiv),
        HistoryRecallSource(pixiv),
        NovelMarkerRecallSource(pixiv),
        WatchLaterRecallSource(pixiv),
        KeepRecallSource(pixiv),
        RecommendationBatchRecallSource(pixiv),
        SearchRecallSource(pixiv),
        RankingRecallSource(pixiv),
        ArtistRankingRecallSource(pixiv, fetchRankings = fetchArtistRankings),
        ArtistRankingRecallSource(pixiv, fetchRankings = fetchArtistRankings, recommendation = true),
        DiscoverRecallSource(pixiv),
        ArtistWorksRecallSource(pixiv)
    )
    val resolvedPresetRepo = presetRepository ?: runCatching {
        org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PresetCollectionRepository>()
    }.getOrNull()
    if (resolvedPresetRepo != null) {
        sources.add(PresetRankingRecallSource(resolvedPresetRepo))
    }
    registerAll(sources)
}

internal fun createRecallRuntime(
    pixiv: PixivUseCases,
    statistics: StatisticsUseCases? = null,
    presetRepository: PresetCollectionRepository? = null
): RecallRuntime {
    val registry = createDefaultRecallRegistry(pixiv, presetRepository = presetRepository)
    val activityStore = LegacyQuickReviewActivityStoreAdapter()
    val sessionStore = LegacyQuickReviewSessionStoreAdapter()
    val activityUseCases = RecallActivityUseCases(activityStore, statistics)
    val engine = RecallEngine(registry, sessionStore, activityUseCases)
    return RecallRuntime(
        registry = registry,
        activityStore = activityStore,
        sessionStore = sessionStore,
        activityUseCases = activityUseCases,
        engine = engine
    )
}
