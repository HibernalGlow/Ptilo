package org.ptilo.core.application

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.domain.RecommendationRetention
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString

class RecommendationHistoryUseCase(
    val repository: RecommendationHistoryRepository,
    private val accounts: AccountRepository,
    private val settings: SettingsRepository
) {
    fun accountId(): Long? = accounts.getActiveAccount()?.userId

    suspend fun savePage(
        accountId: Long, batchId: String?, requestCursor: String?, items: List<IllustSummaryDto>, nextCursor: String?
    ): RecommendationBatch? {
        // A response belonging to the account that just left must never enter the new account's history.
        check(this.accountId() == accountId) { "账号已切换，未保存此响应" }
        val now = currentTimeMillis()
        val batch = if (requestCursor == null) {
            repository.createBatch(
                RecommendationBatch(
                    id = randomUuidString(), accountId = accountId, recommendationType = ILLUST,
                    createdAt = now, updatedAt = now, lastFetchedAt = now,
                    status = if (nextCursor.isNullOrBlank()) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL,
                    nextCursor = nextCursor?.takeIf { it.isNotBlank() }
                ), items
            )
        } else {
            // Never guess a batch from a global "current" id or a cursor shared by two refreshes.
            requireNotNull(batchId) { "此推荐分页没有关联的历史批次" }
            val previous = repository.getBatch(accountId, batchId) ?: error("此推荐批次已被删除")
            require(previous.recommendationType == ILLUST) { "推荐类型不匹配" }
            repository.appendPage(accountId, batchId, requestCursor, items, nextCursor, now)
                ?: error("此推荐批次已被删除")
        }
        prune(accountId)
        return batch
    }

    suspend fun prune(accountId: Long) {
        val config = settings.load()
        repository.prune(accountId, RecommendationRetention(
            config.recommendationHistoryMaxBatches, config.recommendationHistoryMaxAgeDays
        ), currentTimeMillis())
    }

    suspend fun listBatches(accountId: Long, offset: Int = 0, lookup: RecommendationBatchLookup? = null) =
        if (lookup == null) repository.listBatches(accountId, 30, offset)
        else repository.searchBatches(accountId, lookup, 30, offset)
    suspend fun listItems(accountId: Long, batchId: String, offset: Int = 0) = repository.listItems(accountId, batchId, 60, offset)

    companion object {
        const val ILLUST = "illust"
        const val MANGA = "manga"
    }
}
