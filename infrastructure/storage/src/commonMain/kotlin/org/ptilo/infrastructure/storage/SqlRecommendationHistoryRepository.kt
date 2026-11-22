package org.ptilo.infrastructure.storage

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import org.ptilo.core.domain.RecommendationHistoryItem
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.domain.RecommendationRetention
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.RecommendationSyncArchive
import org.ptilo.core.domain.RecommendationSyncRepository

class SqlRecommendationHistoryRepository(private val store: RecommendationHistoryStore) : RecommendationHistoryRepository, RecommendationSyncRepository {
    private val syncChanges = MutableSharedFlow<Long>(extraBufferCapacity = 64)
    override val recommendationSyncChanges = syncChanges.asSharedFlow()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val batchColumns = "id,accountId,recommendationType,createdAt,updatedAt,lastFetchedAt,status,nextCursor,itemCount,pageCount,schemaVersion,source"

    override suspend fun createBatch(batch: RecommendationBatch, items: List<IllustSummaryDto>, importKey: String?) = store.write {
        require(batch.schemaVersion == 1)
        if (importKey != null && query(
                "SELECT importKey FROM recommendation_imports WHERE accountId=? AND importKey=?",
                batch.accountId.toString(), importKey
            ).isNotEmpty()) return@write null
        get(batch.accountId, batch.id)?.let { return@write it }
        execute(
            "INSERT INTO recommendation_batches ($batchColumns) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
            batch.id, batch.accountId.toString(), batch.recommendationType, batch.createdAt.toString(),
            batch.updatedAt.toString(), batch.lastFetchedAt?.toString(), batch.status.name, batch.nextCursor,
            "0", "1", batch.schemaVersion.toString(), batch.source
        )
        val count = insertItems(batch.id, items, 0, 0, batch.updatedAt)
        execute("UPDATE recommendation_batches SET itemCount=? WHERE id=?", count.toString(), batch.id)
        if (importKey != null) execute(
            "INSERT INTO recommendation_imports (accountId,importKey) VALUES (?,?)", batch.accountId.toString(), importKey
        )
        get(batch.accountId, batch.id)
    }.also { if (it != null) syncChanges.tryEmit(batch.accountId) }

    override suspend fun appendPage(
        accountId: Long, batchId: String, requestCursor: String, items: List<IllustSummaryDto>, nextCursor: String?, fetchedAt: Long
    ) = store.write {
        val batch = get(accountId, batchId) ?: return@write null
        // An already accepted page cannot change the cursor or snapshots on a network retry.
        if (query("SELECT pageIndex FROM recommendation_pages WHERE batchId=? AND requestCursor=?", batchId, requestCursor).isNotEmpty()) {
            return@write batch
        }
        require(batch.schemaVersion == 1) { "Unsupported recommendation history schema" }
        require(batch.nextCursor == requestCursor) { "推荐分页已变化，请重新打开此批次" }
        val count = insertItems(batchId, items, batch.itemCount, batch.pageCount, fetchedAt)
        execute(
            "INSERT INTO recommendation_pages (batchId,requestCursor,pageIndex) VALUES (?,?,?)",
            batchId, requestCursor, batch.pageCount.toString()
        )
        val candidate = nextCursor?.takeIf { it.isNotBlank() && it != requestCursor }
        val cursor = candidate?.takeIf {
            query("SELECT pageIndex FROM recommendation_pages WHERE batchId=? AND requestCursor=?", batchId, it).isEmpty()
        }
        execute(
            "UPDATE recommendation_batches SET itemCount=?,pageCount=?,updatedAt=?,lastFetchedAt=?,status=?,nextCursor=? WHERE id=? AND accountId=?",
            count.toString(), (batch.pageCount + 1).toString(), maxOf(batch.updatedAt, fetchedAt).toString(), fetchedAt.toString(),
            (if (nextCursor.isNullOrBlank()) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL).name,
            cursor, batchId, accountId.toString()
        )
        get(accountId, batchId)
    }.also { if (it != null) syncChanges.tryEmit(accountId) }

    override suspend fun insertItemsAfter(
        accountId: Long,
        batchId: String,
        anchorArtworkId: Long,
        items: List<IllustSummaryDto>,
        insertedAt: Long
    ) = store.write {
        val batch = get(accountId, batchId) ?: return@write null
        require(batch.schemaVersion == 1) { "Unsupported recommendation history schema" }
        val anchorRow = query(
            "SELECT position,pageIndex FROM recommendation_items WHERE batchId=? AND artworkId=?",
            batchId, anchorArtworkId.toString()
        ).firstOrNull() ?: return@write batch
        val anchorPos = anchorRow[0]!!.toInt()
        val anchorPage = anchorRow[1]!!.toInt()

        val fresh = items.distinctBy { it.id }.filter { item ->
            query(
                "SELECT artworkId FROM recommendation_items WHERE batchId=? AND artworkId=?",
                batchId, item.id.toString()
            ).isEmpty()
        }
        if (fresh.isEmpty()) return@write batch

        // 两段式负区间平移，确保在 (batchId, position) 唯一索引下安全将锚点之后的作品整体后移
        val delta = fresh.size
        execute(
            "UPDATE recommendation_items SET position=-(position+?+1) WHERE batchId=? AND position>?",
            delta.toString(), batchId, anchorPos.toString()
        )
        execute(
            "UPDATE recommendation_items SET position=-(position+1) WHERE batchId=? AND position<0",
            batchId
        )

        fresh.forEachIndexed { idx, item ->
            val pos = anchorPos + 1 + idx
            execute(
                "INSERT INTO recommendation_items (batchId,artworkId,position,pageIndex,snapshot,savedAt,schemaVersion) VALUES (?,?,?,?,?,?,?)",
                batchId, item.id.toString(), pos.toString(), anchorPage.toString(),
                json.encodeToString(IllustSummaryDto.serializer(), item), insertedAt.toString(), "1"
            )
        }
        execute(
            "UPDATE recommendation_batches SET itemCount=?,updatedAt=? WHERE id=? AND accountId=?",
            (batch.itemCount + delta).toString(), maxOf(batch.updatedAt, insertedAt).toString(),
            batchId, accountId.toString()
        )
        get(accountId, batchId)
    }.also { if (it != null) syncChanges.tryEmit(accountId) }

    override suspend fun getBatch(accountId: Long, batchId: String) = store.read { get(accountId, batchId) }

    override suspend fun latestBatch(accountId: Long, recommendationType: String) = store.read {
        query(
            "SELECT $batchColumns FROM recommendation_batches WHERE accountId=? AND recommendationType=? ORDER BY createdAt DESC,id DESC LIMIT 1",
            accountId.toString(), recommendationType
        ).firstOrNull()?.let(::decodeBatch)
    }

    override suspend fun listBatches(accountId: Long, limit: Int, offset: Int) = store.read {
        query(
            "SELECT $batchColumns FROM recommendation_batches WHERE accountId=? ORDER BY createdAt DESC,id DESC LIMIT ? OFFSET ?",
            accountId.toString(), limit.coerceIn(1, 100).toString(), offset.coerceAtLeast(0).toString()
        ).map(::decodeBatch)
    }

    override suspend fun searchBatches(accountId: Long, lookup: RecommendationBatchLookup, limit: Int, offset: Int) = store.read {
        val (condition, parameters) = when (lookup) {
            is RecommendationBatchLookup.IdPrefix ->
                "substr(id,1,length(?))=? COLLATE NOCASE" to listOf(lookup.value, lookup.value)
            is RecommendationBatchLookup.CreatedBetween ->
                "createdAt>=? AND createdAt<?" to listOf(lookup.fromInclusive.toString(), lookup.untilExclusive.toString())
        }
        query(
            "SELECT $batchColumns FROM recommendation_batches WHERE accountId=? AND $condition ORDER BY createdAt DESC,id DESC LIMIT ? OFFSET ?",
            *(listOf(accountId.toString()) + parameters + listOf(limit.coerceIn(1, 100).toString(), offset.coerceAtLeast(0).toString())).toTypedArray()
        ).map(::decodeBatch)
    }

    override suspend fun listItems(accountId: Long, batchId: String, limit: Int, offset: Int) = store.read {
        query(
            """SELECT i.batchId,i.artworkId,i.position,i.pageIndex,i.snapshot,i.savedAt,i.schemaVersion
                FROM recommendation_items i JOIN recommendation_batches b ON b.id=i.batchId
                WHERE b.accountId=? AND b.id=? ORDER BY i.position LIMIT ? OFFSET ?""".trimIndent(),
            accountId.toString(), batchId, limit.coerceIn(1, 200).toString(), offset.coerceAtLeast(0).toString()
        ).map { row ->
            val version = row[6]!!.toInt()
            require(version == 1) { "Unsupported recommendation snapshot schema: $version" }
            RecommendationHistoryItem(row[0]!!, row[1]!!.toLong(), row[2]!!.toInt(), row[3]!!.toInt(),
                json.decodeFromString(IllustSummaryDto.serializer(), row[4]!!), row[5]!!.toLong(), version)
        }
    }

    override suspend fun deleteBatch(accountId: Long, batchId: String) = store.write {
        if (get(accountId, batchId) != null) recordRecommendationDeletion(accountId.toString(), batchId)
        delete(accountId, batchId)
    }.also { syncChanges.tryEmit(accountId) }

    override suspend fun mergeRecommendationArchive(accountId: Long, remote: RecommendationSyncArchive, now: Long) = store.write {
        mergeArchive(accountId.toString(), remote, now, json) { id -> delete(accountId, id) }
    }

    override suspend fun clear(accountId: Long) = store.write {
        recordRecommendationClear(accountId.toString())
        query("SELECT id FROM recommendation_batches WHERE accountId=?", accountId.toString()).forEach {
            val id = requireNotNull(it[0])
            recordRecommendationDeletion(accountId.toString(), id)
            delete(accountId, id)
        }
    }.also { syncChanges.tryEmit(accountId) }

    override suspend fun prune(accountId: Long, retention: RecommendationRetention, now: Long) = store.write {
        val cutoff = if (retention.maxAgeDays == 0) Long.MIN_VALUE else now - retention.maxAgeDays * 86_400_000L
        query(
            """SELECT id FROM recommendation_batches WHERE accountId=? AND
                (createdAt<? OR id IN (SELECT id FROM recommendation_batches WHERE accountId=?
                ORDER BY createdAt DESC,id DESC LIMIT -1 OFFSET ?))""".trimIndent(),
            accountId.toString(), cutoff.toString(), accountId.toString(), retention.maxBatches.toString()
        ).forEach { delete(accountId, it[0]!!) }
    }

    private suspend fun RecommendationHistoryConnection.get(accountId: Long, batchId: String) = query(
        "SELECT $batchColumns FROM recommendation_batches WHERE id=? AND accountId=?", batchId, accountId.toString()
    ).firstOrNull()?.let(::decodeBatch)

    private fun decodeBatch(r: List<String?>) = RecommendationBatch(
        r[0]!!, r[1]!!.toLong(), r[2]!!, r[3]!!.toLong(), r[4]!!.toLong(), r[5]?.toLong(),
        RecommendationStatus.valueOf(r[6]!!), r[7], r[8]!!.toInt(), r[9]!!.toInt(), r[10]!!.toInt(), r[11]!!
    )

    private suspend fun RecommendationHistoryConnection.insertItems(
        batchId: String, items: List<IllustSummaryDto>, start: Int, pageIndex: Int, savedAt: Long
    ): Int {
        // Query only this incoming page's ids, not the entire growing batch.
        var position = start
        items.distinctBy { it.id }.forEach { item ->
            if (query("SELECT artworkId FROM recommendation_items WHERE batchId=? AND artworkId=?", batchId, item.id.toString()).isEmpty()) {
                execute(
                    "INSERT INTO recommendation_items (batchId,artworkId,position,pageIndex,snapshot,savedAt,schemaVersion) VALUES (?,?,?,?,?,?,?)",
                    batchId, item.id.toString(), position.toString(), pageIndex.toString(),
                    json.encodeToString(IllustSummaryDto.serializer(), item), savedAt.toString(), "1"
                )
                position++
            }
        }
        return position
    }

    private suspend fun RecommendationHistoryConnection.delete(accountId: Long, batchId: String) {
        if (get(accountId, batchId) == null) return
        // Explicit children deletion also works with pre-existing JDBC connections without foreign_keys enabled.
        execute("DELETE FROM recommendation_items WHERE batchId=?", batchId)
        execute("DELETE FROM recommendation_pages WHERE batchId=?", batchId)
        execute("DELETE FROM recommendation_batches WHERE id=? AND accountId=?", batchId, accountId.toString())
    }
}
