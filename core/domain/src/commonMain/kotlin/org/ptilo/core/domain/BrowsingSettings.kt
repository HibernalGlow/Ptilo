package org.ptilo.core.domain

import kotlinx.serialization.Serializable

@Serializable
enum class FeedProgressResumeMode {
    BANNER,
    AUTO,
    MANUAL
}

@Serializable
enum class MuteFilterContext(val displayName: String, val description: String) {
    DISCOVER("发现与推荐", "发现流、推荐页、排行榜与 R-18"),
    FOLLOWING("关注动态", "已关注画师的最新动态流"),
    SEARCH("在线搜索", "插画与小说搜索结果"),
    LOCAL_RANKING("本地热度榜", "搜索预设采集的本地热度排行"),
    QUICK_REVIEW("快速回顾", "快速回顾批次与卡片栈"),
    RELATED("相关推荐", "作品详情页下方的相关作品推荐"),
    ARTIST_WORKS("画师主页", "画师工作区与作品列表"),
    LIBRARY("收藏与历史", "收藏夹、浏览历史、稍后观看与留存")
}

@Serializable
data class MuteFilterSettings(
    val enabled: Boolean = true,
    val discover: Boolean = true,
    val following: Boolean = true,
    val search: Boolean = true,
    val localRanking: Boolean = true,
    val quickReview: Boolean = true,
    val related: Boolean = true,
    val artistWorks: Boolean = false,
    val library: Boolean = false,
) {
    fun isEnabledFor(context: MuteFilterContext): Boolean {
        if (!enabled) return false
        return when (context) {
            MuteFilterContext.DISCOVER -> discover
            MuteFilterContext.FOLLOWING -> following
            MuteFilterContext.SEARCH -> search
            MuteFilterContext.LOCAL_RANKING -> localRanking
            MuteFilterContext.QUICK_REVIEW -> quickReview
            MuteFilterContext.RELATED -> related
            MuteFilterContext.ARTIST_WORKS -> artistWorks
            MuteFilterContext.LIBRARY -> library
        }
    }

    fun withContext(context: MuteFilterContext, active: Boolean): MuteFilterSettings = when (context) {
        MuteFilterContext.DISCOVER -> copy(discover = active)
        MuteFilterContext.FOLLOWING -> copy(following = active)
        MuteFilterContext.SEARCH -> copy(search = active)
        MuteFilterContext.LOCAL_RANKING -> copy(localRanking = active)
        MuteFilterContext.QUICK_REVIEW -> copy(quickReview = active)
        MuteFilterContext.RELATED -> copy(related = active)
        MuteFilterContext.ARTIST_WORKS -> copy(artistWorks = active)
        MuteFilterContext.LIBRARY -> copy(library = active)
    }
}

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
    val muteFilter: MuteFilterSettings = MuteFilterSettings(),
    val autoLoadMoreRecommendations: Boolean = false,
    val rememberFeedProgress: Boolean = true,
    val feedProgressResumeMode: FeedProgressResumeMode = FeedProgressResumeMode.BANNER,
)

data class BrowsingHistorySettings(
    val saveViewHistory: Boolean = true,
    val cloudHistorySync: Boolean = true,
    val cloudHistoryConsentShown: Boolean = false,
    val cloudHistoryBackfillDoneUid: Long = 0L,
    val recommendationHistoryMaxBatches: Int = 100,
    val recommendationHistoryMaxAgeDays: Int = 30,
)
