package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.currentTimeMillis

@Serializable
enum class DiscoveryStreamKind(val displayName: String, val subtitle: String) {
    FOR_YOU("为你推荐", "按本地标签与画师兴趣权重推荐"),
    FOLLOWING("订阅追踪", "关注订阅与常用标签的最新作品"),
    TRENDING("跨源热门", "聚合各图源当前热门作品"),
    FRESH("最新发布", "跨图源最新投稿作品"),
    UNDEREXPLORED("待探索", "与你偏好相邻但尚未深挖的标签"),
    SMART_DISCOVERY("智能探索", "按自定义目标组合检索、去重并排除已留存")
}

@Serializable
enum class InterestFeedbackAction(val displayName: String, val tagWeightDelta: Float, val artistWeightDelta: Float) {
    KEEP_OR_FAVORITE("留存/收藏", 3.0f, 4.0f),
    DOWNLOAD("下载原图", 2.5f, 3.0f),
    DETAIL_VIEW("查看详情", 1.0f, 1.2f),
    SEARCH_QUERY("主动搜索", 0.8f, 0.0f),
    QUICK_SKIP("快速划过", -0.5f, -0.3f),
    NOT_INTERESTED("不感兴趣", -4.0f, -3.5f)
}

@Serializable
data class LocalInterestProfile(
    val tagWeights: Map<String, Float> = emptyMap(),
    val artistWeights: Map<String, Float> = emptyMap(),
    val dismissedArtworkKeys: List<String> = emptyList(),
    val updatedAt: Long = currentTimeMillis()
)

@Serializable
data class SmartDiscoveryTask(
    val id: String,
    val name: String,
    val goalDescription: String = "",
    val query: String,
    val preferredSourceIds: List<String> = emptyList(),
    val excludeAi: Boolean = true,
    val excludeAlreadyKept: Boolean = true,
    val excludeDismissed: Boolean = true,
    val maxRating: ContentRating? = ContentRating.SENSITIVE,
    val createdAt: Long = currentTimeMillis(),
    val lastRunAt: Long = 0L,
    val lastMatchedCount: Int = 0
)

@Serializable
data class DiscoverySettings(
    val interestProfile: LocalInterestProfile = LocalInterestProfile(),
    val smartTasks: List<SmartDiscoveryTask> = emptyList(),
    val diversityPenaltyPerRepeat: Float = 2.5f
)

@Serializable
data class DiscoveryRecommendationItem(
    val artwork: UnifiedArtwork,
    val score: Float,
    val reasons: List<String> = emptyList(),
    val matchedTags: List<String> = emptyList()
)

@Serializable
data class DiscoveryFeedSnapshot(
    val stream: DiscoveryStreamKind,
    val items: List<DiscoveryRecommendationItem> = emptyList(),
    val warningsBySource: Map<String, String> = emptyMap(),
    val seedTagsUsed: List<String> = emptyList(),
    val generatedAt: Long = currentTimeMillis()
)
