package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings

/** The quick controls and the Settings screen address the same per-destination preferences. */
internal enum class FeedLayoutDestination(
    val label: String,
    val mode: (PtiloSettings) -> FeedLayoutMode,
    val update: (PtiloSettings, FeedLayoutMode) -> PtiloSettings
) {
    DISCOVER("发现页", PtiloSettings::discoverFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(discoverFeedLayout = mode),
    ) }),
    FOLLOWING("动态页", PtiloSettings::followingFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(followingFeedLayout = mode),
    ) }),
    SEARCH("搜索页", PtiloSettings::searchFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(searchFeedLayout = mode),
    ) }),
    RANKING("榜单页", PtiloSettings::rankingFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(rankingFeedLayout = mode),
    ) }),
    RECOMMENDATIONS("推荐页", PtiloSettings::recommendationsFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(recommendationsFeedLayout = mode),
    ) }),
    BOOKMARKS("我的收藏", PtiloSettings::libraryFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(libraryFeedLayout = mode),
    ) }),
    WATCH_LATER("稍后观看", PtiloSettings::watchLaterFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(watchLaterFeedLayout = mode),
    ) }),
    HISTORY("浏览历史", PtiloSettings::historyFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(historyFeedLayout = mode),
    ) }),
    RECOMMENDATION_HISTORY("推荐历史", PtiloSettings::recommendationHistoryFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(recommendationHistoryFeedLayout = mode),
    ) }),
    RECOMMENDED_ARTISTS(
        "推荐画师",
        { settings -> settings.ptiloExtensions.recommendedArtistsFeedLayout },
        { settings, mode ->
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistsFeedLayout = mode)
            )
        }
    ),
    QUICK_REVIEW(
        "快速回顾",
        { settings -> settings.ptiloExtensions.quickReviewFeedLayout },
        { settings, mode ->
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(quickReviewFeedLayout = mode)
            )
        }
    ),
    R18("R-18", PtiloSettings::r18FeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(r18FeedLayout = mode),
    ) }),
    ARTIST("画师主页", PtiloSettings::artistFeedLayout, { settings, mode -> settings.copy(
        feedPresentation = settings.feedPresentation.copy(artistFeedLayout = mode),
    ) });
}

internal fun FeedLayoutMode.otherLayout(): FeedLayoutMode = when (this) {
    FeedLayoutMode.MASONRY -> FeedLayoutMode.SOCIAL
    FeedLayoutMode.SOCIAL -> FeedLayoutMode.MASONRY
}
