package org.ptilo.core.application

import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup

/** Apply the content type before pagination, including when locating an older batch. */
suspend fun RecommendationHistoryUseCase.listBatchesByType(
    accountId: Long,
    recommendationType: String?,
    offset: Int = 0,
    lookup: RecommendationBatchLookup? = null
): List<RecommendationBatch> {
    require(offset >= 0)
    if (recommendationType == null) return listBatches(accountId, offset, lookup)
    val matches = mutableListOf<RecommendationBatch>()
    var scanned = 0
    var skipped = 0
    do {
        val page = if (lookup == null) repository.listBatches(accountId, SCAN_SIZE, scanned)
        else repository.searchBatches(accountId, lookup, SCAN_SIZE, scanned)
        for (batch in page) {
            if (batch.recommendationType != recommendationType) continue
            if (skipped < offset) skipped++ else matches += batch
            if (matches.size == PAGE_SIZE) return matches
        }
        scanned += page.size
    } while (page.size == SCAN_SIZE)
    return matches
}

/** Clearing novel history must not erase illustration or manga batches. */
suspend fun RecommendationHistoryUseCase.clearBatchesByType(accountId: Long, recommendationType: String?) {
    check(this.accountId() == accountId) { "账号已切换" }
    if (recommendationType == null) {
        repository.clear(accountId)
        return
    }
    do {
        val page = listBatchesByType(accountId, recommendationType)
        for (batch in page) {
            check(this.accountId() == accountId) { "账号已切换" }
            repository.deleteBatch(accountId, batch.id)
        }
    } while (page.isNotEmpty())
}

private const val PAGE_SIZE = 30
private const val SCAN_SIZE = 100
