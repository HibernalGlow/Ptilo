package org.ptilo.core.domain.source

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.currentTimeMillis

@Serializable
enum class LocalPoolStatus {
    IDLE,
    RUNNING,
    PAUSED,
    PARTIAL,
    COMPLETED,
    FAILED
}

@Serializable
enum class LocalPoolSort {
    LATEST,
    SCORE_DESC,
    SCORE_GROWTH_DESC,
    FAVORITES_DESC,
    COLLECTED_AT_DESC
}

/**
 * 跨图源按需本地采集池定义：
 * - 仅针对用户关心的种子标签（合规 1~2 个核心标签）做小体量本地采集，不依赖全站离线大库；
 * - 完全解耦 Pixiv 登录态，统一按 `sourceId` + `nativeId`（`MediaKey`）索引。
 */
@Serializable
data class LocalCollectionPool(
    val poolId: String,
    val name: String,
    val sourceId: String,
    val seedQuery: String,
    val maxRating: ContentRating = ContentRating.SENSITIVE,
    val maxPagesPerRun: Int = 20,
    val maxArtworks: Int = 5_000,
    val autoIntervalMinutes: Int = 0,
    val enabled: Boolean = true,
    val status: LocalPoolStatus = LocalPoolStatus.IDLE,
    val watermarkId: String? = null,
    val watermarkTime: Long? = null,
    val backfillCursor: String? = null,
    val lastRunAt: Long? = null,
    val lastError: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class LocalPoolArtworkRecord(
    val artwork: UnifiedArtwork,
    val md5: String = "",
    val mediaType: ArtworkMediaFilter = ArtworkMediaFilter.IMAGE,
    val publishedAt: Long? = null,
    val collectedAt: Long,
    val updatedAt: Long,
    val scoreDelta: Int? = null
)

@Serializable
data class LocalPoolSnapshot(
    val key: MediaKey,
    val capturedAt: Long,
    val score: Int,
    val favoriteCount: Int
)

@Serializable
data class LocalPoolSearchQuery(
    val poolId: String? = null,
    val sourceIds: Set<String> = emptySet(),
    val includeTags: List<String> = emptyList(),
    val anyTags: List<String> = emptyList(),
    val excludeTags: List<String> = emptyList(),
    val maxRating: ContentRating? = null,
    val mediaFilter: ArtworkMediaFilter = ArtworkMediaFilter.ALL,
    val minScore: Int? = null,
    val publishedAfterMs: Long? = null,
    val deduplicateByMd5: Boolean = false,
    val sort: LocalPoolSort = LocalPoolSort.LATEST,
    val growthWindowMs: Long = 7L * 86_400_000L,
    val limit: Int = 50,
    val offset: Int = 0
)

@Serializable
data class LocalPoolStats(
    val poolId: String,
    val artworkCount: Int,
    val uniqueTagCount: Int,
    val snapshotCount: Int,
    val lastCollectedAt: Long?
)

interface LocalCollectionPoolRepository {
    suspend fun upsertPool(pool: LocalCollectionPool)
    suspend fun getPool(poolId: String): LocalCollectionPool?
    suspend fun listPools(sourceId: String? = null): List<LocalCollectionPool>
    fun observePools(): Flow<List<LocalCollectionPool>>
    suspend fun deletePool(poolId: String, pruneOrphans: Boolean = true): Boolean
    suspend fun updatePoolCheckpoint(
        poolId: String,
        status: LocalPoolStatus,
        watermarkId: String? = null,
        watermarkTime: Long? = null,
        backfillCursor: String? = null,
        lastRunAt: Long? = null,
        lastError: String? = null,
        updatedAt: Long = currentTimeMillis()
    )
    suspend fun saveCollectedBatch(
        poolId: String,
        artworks: List<UnifiedArtwork>,
        collectedAt: Long = currentTimeMillis(),
        captureSnapshot: Boolean = true
    ): Int
    suspend fun queryArtworks(
        query: LocalPoolSearchQuery,
        nowMs: Long = currentTimeMillis()
    ): List<LocalPoolArtworkRecord>
    suspend fun countArtworks(poolId: String? = null, sourceId: String? = null): Int
    suspend fun poolStats(poolId: String): LocalPoolStats
    suspend fun listSnapshots(key: MediaKey): List<LocalPoolSnapshot>
    suspend fun pruneOrphanedArtworks(): Int
}
