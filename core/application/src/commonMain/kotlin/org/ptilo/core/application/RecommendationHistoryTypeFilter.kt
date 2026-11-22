package org.ptilo.core.application

import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup

/** Apply the content types before pagination, including when locating an older batch. */
suspend fun RecommendationHistoryUseCase.listBatchesByTypes(
    accountId: Long,
    recommendationTypes: Set<String>,
    offset: Int = 0,
    lookup: RecommendationBatchLookup? = null
): List<RecommendationBatch> {
    require(offset >= 0)
    require(recommendationTypes.isNotEmpty())
    val matches = mutableListOf<RecommendationBatch>()
    var scanned = 0
    var skipped = 0
    do {
        val page = if (lookup == null) repository.listBatches(accountId, SCAN_SIZE, scanned)
        else repository.searchBatches(accountId, lookup, SCAN_SIZE, scanned)
        for (batch in page) {
            if (batch.recommendationType !in recommendationTypes) continue
            if (skipped < offset) skipped++ else matches += batch
            if (matches.size == PAGE_SIZE) return matches
        }
        scanned += page.size
    } while (page.size == SCAN_SIZE)
    return matches
}

suspend fun RecommendationHistoryUseCase.listBatchesByType(
    accountId: Long,
    recommendationType: String?,
    offset: Int = 0,
    lookup: RecommendationBatchLookup? = null
): List<RecommendationBatch> {
    if (recommendationType == null) return listBatches(accountId, offset, lookup)
    return listBatchesByTypes(accountId, setOf(recommendationType), offset, lookup)
}

/** Clearing one content type must not erase batches of any other type. */
suspend fun RecommendationHistoryUseCase.clearBatchesByTypes(accountId: Long, recommendationTypes: Set<String>) {
    check(this.accountId() == accountId) { "账号已切换" }
    if (recommendationTypes.isEmpty()) return
    do {
        val page = listBatchesByTypes(accountId, recommendationTypes)
        for (batch in page) {
            check(this.accountId() == accountId) { "账号已切换" }
            repository.deleteBatch(accountId, batch.id)
        }
    } while (page.isNotEmpty())
}

suspend fun RecommendationHistoryUseCase.clearBatchesByType(accountId: Long, recommendationType: String?) {
    check(this.accountId() == accountId) { "账号已切换" }
    if (recommendationType == null) {
        repository.clear(accountId)
        return
    }
    clearBatchesByTypes(accountId, setOf(recommendationType))
}

private const val PAGE_SIZE = 30
private const val SCAN_SIZE = 100
