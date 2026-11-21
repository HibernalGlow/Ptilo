package org.ptilo.core.domain

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.IllustSummaryDto

@Serializable
enum class RecommendationStatus { PARTIAL, COMPLETE }

@Serializable
data class RecommendationBatch(
    val id: String,
    val accountId: Long,
    val recommendationType: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastFetchedAt: Long?,
    val status: RecommendationStatus,
    val nextCursor: String?,
    val itemCount: Int = 0,
    val pageCount: Int = 1,
    val schemaVersion: Int = 1,
    val source: String = "ptilo"
)

@Serializable
data class RecommendationHistoryItem(
    val batchId: String,
    val artworkId: Long,
    val position: Int,
    val pageIndex: Int,
    val snapshot: IllustSummaryDto,
    val savedAt: Long,
    val schemaVersion: Int = 1
) {
    val id: String get() = "$batchId:$artworkId"
}

data class RecommendationRetention(val maxBatches: Int = 100, val maxAgeDays: Int = 30) {
    init {
        require(maxBatches in 1..5000)
        require(maxAgeDays in 0..3650)
    }
}

sealed interface RecommendationBatchLookup {
    data class IdPrefix(val value: String) : RecommendationBatchLookup {
        init { require(value.isNotBlank() && value.length <= 128) }
    }

    data class CreatedBetween(val fromInclusive: Long, val untilExclusive: Long) : RecommendationBatchLookup {
        init { require(fromInclusive < untilExclusive) }
    }
}

/** All operations require an explicit account, including reads and deletion. */
interface RecommendationHistoryRepository {
    suspend fun createBatch(
        batch: RecommendationBatch,
        items: List<IllustSummaryDto>,
        importKey: String? = null
    ): RecommendationBatch?
    suspend fun appendPage(
        accountId: Long,
        batchId: String,
        requestCursor: String,
        items: List<IllustSummaryDto>,
        nextCursor: String?,
        fetchedAt: Long
    ): RecommendationBatch?
    suspend fun insertItemsAfter(
        accountId: Long,
        batchId: String,
        anchorArtworkId: Long,
        items: List<IllustSummaryDto>,
        insertedAt: Long
    ): RecommendationBatch? = getBatch(accountId, batchId)
    suspend fun getBatch(accountId: Long, batchId: String): RecommendationBatch?
    suspend fun latestBatch(accountId: Long, recommendationType: String): RecommendationBatch?
    suspend fun listBatches(accountId: Long, limit: Int = 30, offset: Int = 0): List<RecommendationBatch>
    suspend fun searchBatches(accountId: Long, lookup: RecommendationBatchLookup, limit: Int = 30, offset: Int = 0): List<RecommendationBatch>
    suspend fun listItems(accountId: Long, batchId: String, limit: Int = 60, offset: Int = 0): List<RecommendationHistoryItem>
    suspend fun deleteBatch(accountId: Long, batchId: String)
    suspend fun clear(accountId: Long)
    suspend fun prune(accountId: Long, retention: RecommendationRetention, now: Long)
}
