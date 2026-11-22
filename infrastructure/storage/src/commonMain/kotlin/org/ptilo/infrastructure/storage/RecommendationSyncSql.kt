package org.ptilo.infrastructure.storage

import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.RecommendationSyncArchive
import org.ptilo.core.domain.SyncedRecommendationBatch
import org.ptilo.core.domain.currentTimeMillis

const val SYNCED_RECOMMENDATION_SOURCE = "ptilo-reading-cloud"
const val SYNCED_RECOMMENDATION_PLACEHOLDER = "ptilo-reading-cloud-ref"

// This additive, private table is created lazily for existing Room and JDBC installations.
private suspend fun RecommendationHistoryConnection.ensureSyncMetadata() = execute(
    """CREATE TABLE IF NOT EXISTS recommendation_sync_meta (
        accountId INTEGER NOT NULL, key TEXT NOT NULL, clearedThrough INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY(accountId, key))""".trimIndent()
)

internal suspend fun RecommendationHistoryConnection.recordRecommendationDeletion(account: String, id: String) {
    ensureSyncMetadata()
    execute("INSERT OR IGNORE INTO recommendation_sync_meta (accountId,key) VALUES (?,?)", account, "d:$id")
}

internal suspend fun RecommendationHistoryConnection.recordRecommendationClear(account: String) {
    ensureSyncMetadata()
    val previous = query("SELECT clearedThrough FROM recommendation_sync_meta WHERE accountId=? AND key='clear'", account)
        .firstOrNull()?.first()?.toLong() ?: 0L
    execute("INSERT OR REPLACE INTO recommendation_sync_meta (accountId,key,clearedThrough) VALUES (?,'clear',?)",
        account, maxOf(previous, currentTimeMillis()).toString())
}

internal suspend fun RecommendationHistoryConnection.mergeArchive(
    account: String,
    remote: RecommendationSyncArchive,
    now: Long,
    json: Json,
    delete: suspend (String) -> Unit
): RecommendationSyncArchive {
    ensureSyncMetadata()
    val metadata = query("SELECT key,clearedThrough FROM recommendation_sync_meta WHERE accountId=?", account)
    val deleted = metadata.mapNotNull { row -> row[0]?.takeIf { it.startsWith("d:") }?.removePrefix("d:") }.toSet()
    val clear = metadata.firstOrNull { it[0] == "clear" }?.get(1)?.toLong() ?: 0L
    val rows = query(
        """SELECT id,recommendationType,createdAt,updatedAt FROM recommendation_batches
           WHERE accountId=? AND createdAt>=? ORDER BY createdAt DESC,id DESC LIMIT 100""",
        account, (now - 30L * 86_400_000).toString()
    )
    val local = rows.map { row ->
        val id = requireNotNull(row[0])
        val works = query("SELECT artworkId FROM recommendation_items WHERE batchId=? ORDER BY position", id)
            .map { requireNotNull(it[0]).toLong() }
        SyncedRecommendationBatch(id, requireNotNull(row[1]), requireNotNull(row[2]).toLong(), requireNotNull(row[3]).toLong(), works)
    }
    val merged = RecommendationSyncArchive(local, deleted, clear).merge(remote, now)
    val localById = local.associateBy { it.id }
    for (id in merged.deleted - deleted) recordRecommendationDeletion(account, id)
    if (merged.clearedThrough > clear) execute(
        "INSERT OR REPLACE INTO recommendation_sync_meta (accountId,key,clearedThrough) VALUES (?,'clear',?)", account,
        merged.clearedThrough.toString()
    )
    for (id in merged.deleted) delete(id)
    if (merged.clearedThrough > 0) {
        query("SELECT id FROM recommendation_batches WHERE accountId=? AND createdAt<=?", account, merged.clearedThrough.toString())
            .forEach { delete(requireNotNull(it[0])) }
    }
    // Cloud retention never deletes an older local snapshot. It only bounds the synced archive.
    for (batch in merged.batches) if (localById[batch.id] != batch) importCloudBatch(account, batch, json)
    return merged
}

private suspend fun RecommendationHistoryConnection.importCloudBatch(account: String, batch: SyncedRecommendationBatch, json: Json) {
    require(batch.id.isNotBlank() && batch.id.length <= 128 && batch.type.isNotBlank() && batch.type.length <= 48)
    require(batch.works.all { it > 0 } && batch.works.distinct().size == batch.works.size)
    val existing = query("SELECT accountId,source FROM recommendation_batches WHERE id=?", batch.id).firstOrNull()
    if (existing != null && existing[0] != account) return
    // A local producer owns the live Pixiv cursor. Other devices only update their archived copy.
    if (existing != null && existing[1] != SYNCED_RECOMMENDATION_SOURCE) return
    if (existing == null) execute(
        """INSERT INTO recommendation_batches (id,accountId,recommendationType,createdAt,updatedAt,lastFetchedAt,status,
           nextCursor,itemCount,pageCount,schemaVersion,source) VALUES (?,?,?,?,?,NULL,'COMPLETE',NULL,?,1,1,?)""",
        batch.id, account, batch.type, batch.createdAt.toString(), batch.updatedAt.toString(), batch.works.size.toString(), SYNCED_RECOMMENDATION_SOURCE
    ) else execute("UPDATE recommendation_batches SET updatedAt=?,itemCount=? WHERE accountId=? AND id=?",
        batch.updatedAt.toString(), batch.works.size.toString(), account, batch.id)
    val cached = query("SELECT artworkId,snapshot FROM recommendation_items WHERE batchId=?", batch.id)
        .associate { requireNotNull(it[0]).toLong() to requireNotNull(it[1]) }
    execute("DELETE FROM recommendation_items WHERE batchId=?", batch.id)
    batch.works.forEachIndexed { index, id ->
        val snapshot = cached[id] ?: json.encodeToString(IllustSummaryDto.serializer(), IllustSummaryDto(
            id = id, title = "作品 #$id", authorId = 0, authorName = "", width = 0, height = 0, pageCount = 1,
            totalBookmarks = 0, totalViews = 0, isBookmarked = false, isAi = false, isR18 = false,
            tags = emptyList(), previewUrl = "", type = SYNCED_RECOMMENDATION_PLACEHOLDER
        ))
        execute("INSERT INTO recommendation_items (batchId,artworkId,position,pageIndex,snapshot,savedAt,schemaVersion) VALUES (?,?,?,0,?,?,1)",
            batch.id, id.toString(), index.toString(), snapshot, batch.updatedAt.toString())
    }
}
