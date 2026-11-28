package org.ptilo.infrastructure.booru

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.MultiSourceSubscription
import org.ptilo.core.domain.source.SubscriptionPolicyEngine
import org.ptilo.core.domain.source.SubscriptionQualityAdvice
import org.ptilo.core.domain.source.SubscriptionSettings
import org.ptilo.core.domain.source.TagWorkspaceSettings

data class SubscriptionCheckOutcome(
    val updatedSubscription: MultiSourceSubscription,
    val newArtworks: List<UnifiedArtwork>,
    val allFetchedArtworks: List<UnifiedArtwork>,
    val qualityAdvice: SubscriptionQualityAdvice?,
    val warnings: Map<String, String>
)

data class SubscriptionBatchCheckResult(
    val updatedSettings: SubscriptionSettings,
    val outcomes: List<SubscriptionCheckOutcome>,
    val totalNewCount: Int
)

/**
 * 统一跨图源订阅增量检查引擎（Phase 2）：
 * - 对单条或全部到期订阅执行增量拉取，仅统计未见过的 `MediaKey`；
 * - 按最近更新活跃度自动调整下次检查间隔（借鉴 Hydrus）；
 * - 记录发现量与留存转化率，自动输出低转化订阅的质量优化提示；
 * - 任一订阅异常由 [PtiloFaultRegistry] 隔离，不影响其他订阅执行。
 */
class MultiSourceSubscriptionEngine(
    private val unifiedSearchEngine: UnifiedMultiSourceSearchEngine
) {
    suspend fun checkSubscription(
        subscription: MultiSourceSubscription,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings = TagWorkspaceSettings(),
        defaultSourceIds: List<String> = emptyList(),
        maxSeenKeys: Int = 200,
        nowMillis: Long = currentTimeMillis()
    ): SubscriptionCheckOutcome {
        val targetSources = subscription.sourceIds.ifEmpty { defaultSourceIds }.distinct()
        if (targetSources.isEmpty()) {
            val updated = subscription.copy(
                lastCheckedAt = nowMillis,
                lastError = "未指定任何可用图源",
                consecutiveFailures = subscription.consecutiveFailures + 1
            )
            return SubscriptionCheckOutcome(
                updatedSubscription = updated,
                newArtworks = emptyList(),
                allFetchedArtworks = emptyList(),
                qualityAdvice = SubscriptionPolicyEngine.evaluateQualityAdvice(updated),
                warnings = mapOf("subscription" to "未指定任何可用图源")
            )
        }

        val featureId = "subscription:${subscription.id}"
        return try {
            val snapshot = unifiedSearchEngine.search(
                rawQuery = subscription.query,
                targetSourceIds = targetSources,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                maxRating = subscription.maxRating,
                limitPerSource = 20
            )
            val allFailed = snapshot.succeededCount == 0 && snapshot.warningsBySource.isNotEmpty()
            val prevSeen = subscription.seenKeys.toSet()
            val newItems = snapshot.items.filter { it.key.toCanonicalString() !in prevSeen }
            val mergedSeen = (snapshot.items.map { it.key.toCanonicalString() } + subscription.seenKeys)
                .distinct()
                .take(maxSeenKeys.coerceAtLeast(50))

            val nextInterval = SubscriptionPolicyEngine.computeNextIntervalMinutes(
                mode = subscription.cadenceMode,
                newCount = newItems.size,
                previousIntervalMinutes = subscription.effectiveIntervalMinutes,
                failed = allFailed
            )

            val updated = if (allFailed) {
                subscription.copy(
                    lastCheckedAt = nowMillis,
                    effectiveIntervalMinutes = nextInterval,
                    consecutiveFailures = subscription.consecutiveFailures + 1,
                    lastError = snapshot.warningsBySource.values.firstOrNull() ?: "全部图源检查失败"
                )
            } else {
                PtiloFaultRegistry.clearFault(featureId)
                subscription.copy(
                    lastCheckedAt = nowMillis,
                    lastSuccessAt = nowMillis,
                    lastNewCount = newItems.size,
                    unreadNewCount = subscription.unreadNewCount + newItems.size,
                    totalDiscoveredCount = subscription.totalDiscoveredCount + newItems.size,
                    discoveredNotDownloadedCount = subscription.discoveredNotDownloadedCount + newItems.size,
                    seenKeys = mergedSeen,
                    effectiveIntervalMinutes = nextInterval,
                    consecutiveFailures = 0,
                    lastError = snapshot.warningsBySource.values.firstOrNull()
                )
            }

            SubscriptionCheckOutcome(
                updatedSubscription = updated,
                newArtworks = newItems,
                allFetchedArtworks = snapshot.items,
                qualityAdvice = SubscriptionPolicyEngine.evaluateQualityAdvice(updated),
                warnings = snapshot.warningsBySource
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            PtiloFaultRegistry.recordFault(featureId, "订阅检查: ${subscription.name}", t, quarantine = false)
            val nextInterval = SubscriptionPolicyEngine.computeNextIntervalMinutes(
                mode = subscription.cadenceMode,
                newCount = 0,
                previousIntervalMinutes = subscription.effectiveIntervalMinutes,
                failed = true
            )
            val updated = subscription.copy(
                lastCheckedAt = nowMillis,
                effectiveIntervalMinutes = nextInterval,
                consecutiveFailures = subscription.consecutiveFailures + 1,
                lastError = t.message ?: t::class.simpleName ?: "订阅检查异常"
            )
            SubscriptionCheckOutcome(
                updatedSubscription = updated,
                newArtworks = emptyList(),
                allFetchedArtworks = emptyList(),
                qualityAdvice = SubscriptionPolicyEngine.evaluateQualityAdvice(updated),
                warnings = mapOf(subscription.id to (updated.lastError ?: "订阅检查异常"))
            )
        }
    }

    suspend fun checkAllSubscriptions(
        settings: SubscriptionSettings,
        booruSettings: BooruSourcesSettings,
        tagWorkspaceSettings: TagWorkspaceSettings = TagWorkspaceSettings(),
        defaultSourceIds: List<String> = emptyList(),
        onlyDue: Boolean = false,
        nowMillis: Long = currentTimeMillis()
    ): SubscriptionBatchCheckResult {
        if (!settings.enabled || settings.subscriptions.isEmpty()) {
            return SubscriptionBatchCheckResult(settings, emptyList(), 0)
        }

        val updatedList = ArrayList<MultiSourceSubscription>(settings.subscriptions.size)
        val outcomes = ArrayList<SubscriptionCheckOutcome>()
        var totalNew = 0

        for (sub in settings.subscriptions) {
            val shouldRun = !sub.paused && (!onlyDue || sub.isDue(nowMillis))
            if (!shouldRun) {
                updatedList.add(sub)
                continue
            }
            val outcome = checkSubscription(
                subscription = sub,
                booruSettings = booruSettings,
                tagWorkspaceSettings = tagWorkspaceSettings,
                defaultSourceIds = defaultSourceIds,
                maxSeenKeys = settings.maxSeenKeysPerSubscription,
                nowMillis = nowMillis
            )
            updatedList.add(outcome.updatedSubscription)
            outcomes.add(outcome)
            totalNew += outcome.newArtworks.size
        }

        return SubscriptionBatchCheckResult(
            updatedSettings = settings.copy(subscriptions = updatedList),
            outcomes = outcomes,
            totalNewCount = totalNew
        )
    }
}
