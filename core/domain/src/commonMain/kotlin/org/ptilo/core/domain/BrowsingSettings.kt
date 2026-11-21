package org.ptilo.core.domain

data class BrowsingSettings(
    val mainViewR18: Boolean = false,
    val deleteStarIllust: Boolean = false,
    val filterRankBookmarked: Boolean = true,
    val searchFilterBookmarked: Boolean = false,
    val filterRecmdBookmarked: Boolean = false,
    val deleteAIIllust: Boolean = false,
    val aiBlockStrength: Int = 0,
    val aiBlockExemptAuthorIds: List<Long> = emptyList(),
    val aiBlockExemptDisabledIds: List<Long> = emptyList(),
    val aiBlockExemptFollowedAuthors: Boolean = true,
    val aiTagUserTags: List<String> = emptyList(),
    val aiTagDisabledTags: List<String> = emptyList(),
    val showLargeThumbnailImage: Boolean = false,
    val showOriginalPreviewImage: Boolean = false,
    val scrollEdgeHapticEnable: Boolean = true,
    val r18FilterDefaultEnable: Boolean = false,
    val aiTagAssistEnabled: Boolean = true,
    val aiTagCustomTags: List<String> = emptyList(),
    val hideBookmarkedInFeeds: Boolean = false,
    val filterMutedInFeeds: Boolean = false,
    val autoLoadMoreRecommendations: Boolean = false,
)

data class BrowsingHistorySettings(
    val saveViewHistory: Boolean = true,
    val cloudHistorySync: Boolean = true,
    val cloudHistoryConsentShown: Boolean = false,
    val cloudHistoryBackfillDoneUid: Long = 0L,
    val recommendationHistoryMaxBatches: Int = 100,
    val recommendationHistoryMaxAgeDays: Int = 30,
)
