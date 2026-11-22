package org.ptilo.core.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** Wire projection: deliberately never contains Pixiv cursors or local artwork snapshots. */
@Serializable
data class SyncedRecommendationBatch(
    val id: String,
    val type: String,
    val createdAt: Long,
    val updatedAt: Long,
    val works: List<Long>
)

@Serializable
data class RecommendationSyncArchive(
    val batches: List<SyncedRecommendationBatch> = emptyList(),
    val deleted: Set<String> = emptySet(),
    val clearedThrough: Long = 0
) {
    fun merge(other: RecommendationSyncArchive, now: Long): RecommendationSyncArchive {
        val clear = maxOf(clearedThrough, other.clearedThrough)
        val removed = deleted + other.deleted
        val cutoff = now - 30L * 86_400_000
        val retained = (batches + other.batches).asSequence()
            .filter { it.id !in removed && it.createdAt > clear && it.createdAt >= cutoff }
            .groupBy { it.id }.values.map { versions ->
                versions.maxWith(compareBy({ it.updatedAt }, { it.works.size }, { it.works.joinToString(",") }))
            }.sortedWith(compareByDescending<SyncedRecommendationBatch> { it.createdAt }.thenByDescending { it.id }).take(100)
        return RecommendationSyncArchive(retained, removed.sorted().toSet(), clear)
    }
}

/** Capture and merge under the same storage transaction as local recommendation deletions. */
interface RecommendationSyncRepository {
    val recommendationSyncChanges: Flow<Long>
    suspend fun mergeRecommendationArchive(accountId: Long, remote: RecommendationSyncArchive, now: Long): RecommendationSyncArchive
}
