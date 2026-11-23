package org.ptilo.core.domain

import kotlinx.serialization.Serializable

const val MAX_FEED_PROGRESS_ITEMS: Int = 200
const val FEED_PROGRESS_TTL_MS: Long = 30L * 24 * 60 * 60 * 1000L

@Serializable
data class FeedProgressCheckpoint(
    val streamKey: String,
    val anchorWorkId: Long,
    val neighborWorkIds: List<Long> = emptyList(),
    val approxIndex: Int,
    val scrollOffsetRatio: Float = 0f,
    val batchId: String? = null,
    val nextCursor: String? = null,
    val updatedAt: Long,
    val deviceId: String,
    val deviceLabel: String
)

@Serializable
data class FeedProgressSyncArchive(
    val version: Int = 1,
    val checkpoints: Map<String, FeedProgressCheckpoint> = emptyMap(),
    val tombstones: Map<String, Long> = emptyMap()
) {
    fun merge(other: FeedProgressSyncArchive, now: Long): FeedProgressSyncArchive {
        val cutoff = now - FEED_PROGRESS_TTL_MS

        val allTombstoneKeys = tombstones.keys + other.tombstones.keys
        val mergedTombstones = allTombstoneKeys.asSequence()
            .mapNotNull { key ->
                val d1 = tombstones[key]
                val d2 = other.tombstones[key]
                val maxDel = when {
                    d1 != null && d2 != null -> maxOf(d1, d2)
                    d1 != null -> d1
                    else -> d2!!
                }
                if (maxDel >= cutoff) key to maxDel else null
            }
            .toMap()

        val allCheckpointKeys = checkpoints.keys + other.checkpoints.keys
        val mergedCheckpoints = allCheckpointKeys.asSequence()
            .mapNotNull { key ->
                val c1 = checkpoints[key]
                val c2 = other.checkpoints[key]
                val winner = when {
                    c1 != null && c2 != null -> if (c1.updatedAt >= c2.updatedAt) c1 else c2
                    c1 != null -> c1
                    else -> c2!!
                }
                val tombstoneDeletedAt = mergedTombstones[key] ?: tombstones[key] ?: other.tombstones[key]
                if (tombstoneDeletedAt != null && tombstoneDeletedAt >= winner.updatedAt) {
                    null
                } else if (winner.updatedAt < cutoff) {
                    null
                } else {
                    key to winner
                }
            }
            .sortedByDescending { it.second.updatedAt }
            .take(MAX_FEED_PROGRESS_ITEMS)
            .toMap()

        val survivingTombstones = mergedTombstones.asSequence()
            .filter { (key, del) ->
                val cp = mergedCheckpoints[key]
                cp == null || del >= cp.updatedAt
            }
            .map { it.key to it.value }
            .sortedByDescending { it.second }
            .take(MAX_FEED_PROGRESS_ITEMS)
            .toMap()

        return FeedProgressSyncArchive(
            version = maxOf(version, other.version),
            checkpoints = mergedCheckpoints,
            tombstones = survivingTombstones
        )
    }
}

object FeedProgressStreamKey {
    fun presetRank(
        presetId: String,
        revisionId: String,
        sort: String,
        dateWindowHash: String
    ): String = "preset_rank:$presetId:$revisionId:$sort:$dateWindowHash"

    fun search(
        mode: String,
        normalizedQuery: String,
        filterHash: String
    ): String = "search:$mode:$normalizedQuery:$filterHash"

    fun following(
        restrict: String,
        media: String
    ): String = "following:$restrict:$media"

    fun ranking(
        period: String,
        mode: String
    ): String = "ranking:$period:$mode"

    fun recommend(
        mediaType: String
    ): String = "recommend:$mediaType"

    fun library(
        tab: String,
        filter: String
    ): String = "library:$tab:$filter"

    fun keep(
        sort: String
    ): String = "keep:$sort"

    fun watchLater(
        sort: String
    ): String = "watch_later:$sort"
}
