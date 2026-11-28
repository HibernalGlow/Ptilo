package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.domain.currentTimeMillis

@Serializable
enum class SubscriptionTargetKind(val displayName: String) {
    ARTIST("画师订阅"),
    CHARACTER("角色订阅"),
    TAG_QUERY("标签组合订阅"),
    SERIES("作品系列订阅")
}

@Serializable
enum class SubscriptionCadenceMode(val displayName: String, val fixedIntervalMinutes: Int?) {
    ADAPTIVE("自适应活跃度", null),
    HOURLY("每小时", 60),
    EVERY_6_HOURS("每 6 小时", 360),
    DAILY("每天", 1440),
    WEEKLY("每周", 10080)
}

@Serializable
data class MultiSourceSubscription(
    val id: String,
    val name: String,
    val kind: SubscriptionTargetKind = SubscriptionTargetKind.TAG_QUERY,
    val query: String,
    val sourceIds: List<String> = emptyList(),
    val maxRating: ContentRating? = null,
    val cadenceMode: SubscriptionCadenceMode = SubscriptionCadenceMode.ADAPTIVE,
    val effectiveIntervalMinutes: Int = 360,
    val paused: Boolean = false,
    val notifyOnNew: Boolean = true,
    val createdAt: Long = currentTimeMillis(),
    val lastCheckedAt: Long = 0L,
    val lastSuccessAt: Long = 0L,
    val lastNewCount: Int = 0,
    val unreadNewCount: Int = 0,
    val totalDiscoveredCount: Int = 0,
    val totalKeptCount: Int = 0,
    val discoveredNotDownloadedCount: Int = 0,
    val seenKeys: List<String> = emptyList(),
    val consecutiveFailures: Int = 0,
    val lastError: String? = null
) {
    val conversionRate: Float
        get() = if (totalDiscoveredCount <= 0) 0f else (totalKeptCount.toFloat() / totalDiscoveredCount.toFloat()).coerceIn(0f, 1f)

    fun isDue(nowMillis: Long = currentTimeMillis()): Boolean {
        if (paused) return false
        if (lastCheckedAt <= 0L) return true
        val intervalMs = effectiveIntervalMinutes.coerceAtLeast(15) * 60_000L
        return nowMillis - lastCheckedAt >= intervalMs
    }
}

@Serializable
data class SubscriptionQualityAdvice(
    val subscriptionId: String,
    val subscriptionName: String,
    val discoveredCount: Int,
    val keptCount: Int,
    val message: String,
    val suggestedAction: String
)

@Serializable
data class SubscriptionSettings(
    val enabled: Boolean = true,
    val subscriptions: List<MultiSourceSubscription> = emptyList(),
    val maxSeenKeysPerSubscription: Int = 200
)

/**
 * 订阅自适应频率与质量反馈分析器（借鉴 Hydrus 活跃度策略）：
 * - 按最近新增量动态调整检查间隔（高产 1h / 常规 6h / 低产 24h / 沉寂 72h）；
 * - 当订阅产出大量作品但收藏/留存转化率极低时给出降频或加排除标签的优化建议。
 */
object SubscriptionPolicyEngine {
    fun computeNextIntervalMinutes(
        mode: SubscriptionCadenceMode,
        newCount: Int,
        previousIntervalMinutes: Int,
        failed: Boolean
    ): Int {
        mode.fixedIntervalMinutes?.let { fixed ->
            return if (failed) (fixed * 2).coerceAtMost(10080) else fixed
        }
        if (failed) {
            return (previousIntervalMinutes.coerceAtLeast(60) * 2).coerceAtMost(4320)
        }
        return when {
            newCount >= 10 -> 60       // 高活跃：1 小时
            newCount in 3..9 -> 240    // 中活跃：4 小时
            newCount in 1..2 -> 720    // 低活跃：12 小时
            else -> (previousIntervalMinutes.coerceAtLeast(360) * 3 / 2).coerceAtMost(4320) // 无更新逐步拉长至 72 小时
        }
    }

    fun evaluateQualityAdvice(subscription: MultiSourceSubscription): SubscriptionQualityAdvice? {
        if (subscription.paused) return null
        if (subscription.totalDiscoveredCount < 30) return null
        if (subscription.conversionRate >= 0.05f) return null
        val pct = (subscription.conversionRate * 100f).toInt()
        return SubscriptionQualityAdvice(
            subscriptionId = subscription.id,
            subscriptionName = subscription.name,
            discoveredCount = subscription.totalDiscoveredCount,
            keptCount = subscription.totalKeptCount,
            message = "累计发现 ${subscription.totalDiscoveredCount} 张作品，但仅留存 ${subscription.totalKeptCount} 张（转化率 ${pct}%）",
            suggestedAction = "建议补充排除标签（如 -sketch / -monochrome）或降低检查频率"
        )
    }

    fun recordPositiveEngagement(
        subscriptions: List<MultiSourceSubscription>,
        artworkKeyCanonical: String
    ): List<MultiSourceSubscription> = subscriptions.map { sub ->
        if (artworkKeyCanonical in sub.seenKeys) {
            sub.copy(totalKeptCount = sub.totalKeptCount + 1)
        } else sub
    }
}
