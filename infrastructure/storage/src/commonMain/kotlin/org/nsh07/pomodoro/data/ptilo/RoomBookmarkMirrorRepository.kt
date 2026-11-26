package org.nsh07.pomodoro.data.ptilo

import androidx.room3.PooledConnection
import androidx.room3.immediateTransaction
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteStatement
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import org.ptilo.core.domain.mirror.BookmarkAuthorFacet
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorItem
import org.ptilo.core.domain.mirror.BookmarkMirrorQueryBuilder
import org.ptilo.core.domain.mirror.BookmarkMirrorRepository
import org.ptilo.core.domain.mirror.BookmarkMirrorState
import org.ptilo.core.domain.mirror.BookmarkMirrorTag
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.BookmarkTagFacet
import org.ptilo.core.domain.mirror.BookmarkYearFacet
import org.ptilo.core.domain.mirror.MirrorIdSeq

internal class RoomBookmarkMirrorRepository(
    private val db: PtiloRoomDatabase
) : BookmarkMirrorRepository {

    private val stateChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val rowChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private suspend fun <T> write(block: suspend PooledConnection.() -> T): T = db.useWriterConnection { writer ->
        writer.immediateTransaction { block(this) }
    }

    override suspend fun writePage(rows: List<BookmarkMirrorItem>, tags: List<BookmarkMirrorTag>) {
        if (rows.isEmpty()) return
        val shelfKey = rows.first().shelfKey
        write {
            val targetIds = rows.map { it.targetId }.distinct()
            targetIds.chunked(900).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                execList(
                    "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ? AND targetId IN ($placeholders)",
                    listOf<Any?>(shelfKey) + chunk
                )
            }
            for (r in rows) {
                exec(
                    """INSERT OR REPLACE INTO bookmark_mirror_table (
                        shelfKey, targetId, ownerUid, contentType, restrictCode, bookmarkSeq, payloadJson,
                        title, authorId, authorName, workType, pageCount, width, height, aspectRatio,
                        orientation, totalBookmarks, totalView, textLength, createDateMs, aiType, xRestrict,
                        sanityLevel, isVisible, isMuted, seriesId, tagCount, searchText, syncedAt, generation
                    ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                    r.shelfKey, r.targetId, r.ownerUid, r.contentType, r.restrictCode, r.bookmarkSeq, r.payloadJson,
                    r.title, r.authorId, r.authorName, r.workType, r.pageCount, r.width, r.height, r.aspectRatio.toDouble(),
                    r.orientation, r.totalBookmarks, r.totalView, r.textLength, r.createDateMs, r.aiType, r.xRestrict,
                    r.sanityLevel, if (r.isVisible) 1 else 0, if (r.isMuted) 1 else 0, r.seriesId, r.tagCount, r.searchText,
                    r.syncedAt, r.generation
                )
            }
            for (t in tags) {
                exec(
                    """INSERT OR REPLACE INTO bookmark_mirror_tag_table (
                        shelfKey, targetId, tagName, displayName, translatedName
                    ) VALUES (?,?,?,?,?)""",
                    t.shelfKey, t.targetId, t.tagName, t.displayName, t.translatedName
                )
            }
        }
        rowChanges.tryEmit(Unit)
    }

    override suspend fun existingSeqs(shelfKey: String, targetIds: List<Long>): List<MirrorIdSeq> {
        if (targetIds.isEmpty()) return emptyList()
        return db.useReaderConnection { conn ->
            targetIds.distinct().chunked(900).flatMap { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                conn.rowsList(
                    "SELECT targetId, bookmarkSeq FROM bookmark_mirror_table WHERE shelfKey = ? AND targetId IN ($placeholders)",
                    listOf<Any?>(shelfKey) + chunk
                ) { MirrorIdSeq(it.getLong(0), it.getLong(1)) }
            }
        }
    }

    override suspend fun deleteStaleRows(shelfKey: String, generation: Int): Int {
        val removed = write {
            exec("DELETE FROM bookmark_mirror_table WHERE shelfKey = ? AND generation < ?", shelfKey, generation)
            changesCount()
        }
        if (removed > 0) rowChanges.tryEmit(Unit)
        return removed
    }

    override suspend fun deleteOrphanTags(shelfKey: String): Int = write {
        exec(
            "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ? AND targetId NOT IN (SELECT targetId FROM bookmark_mirror_table WHERE shelfKey = ?)",
            shelfKey, shelfKey
        )
        changesCount()
    }

    override suspend fun reconcileHeadWindow(
        shelfKey: String,
        maxRemoteSeq: Long?,
        minRemoteSeq: Long?,
        ceilingSeq: Long,
        retainedIds: List<Long>
    ): Int {
        val removed = write {
            var total = 0
            if (maxRemoteSeq != null) {
                exec(
                    "DELETE FROM bookmark_mirror_table WHERE shelfKey = ? AND bookmarkSeq > ? AND bookmarkSeq <= ?",
                    shelfKey, maxRemoteSeq, ceilingSeq
                )
                total += changesCount()
            }
            if (minRemoteSeq != null && maxRemoteSeq != null && retainedIds.isNotEmpty()) {
                val bottom = minOf(minRemoteSeq, maxRemoteSeq)
                val top = maxOf(minRemoteSeq, maxRemoteSeq)
                val distinctRetained = retainedIds.distinct()
                if (distinctRetained.size <= 900) {
                    val placeholders = distinctRetained.joinToString(",") { "?" }
                    execList(
                        "DELETE FROM bookmark_mirror_table WHERE shelfKey = ? AND bookmarkSeq BETWEEN ? AND ? AND targetId NOT IN ($placeholders)",
                        listOf<Any?>(shelfKey, bottom, top) + distinctRetained
                    )
                    total += changesCount()
                }
            }
            if (total > 0) {
                exec(
                    "DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ? AND targetId NOT IN (SELECT targetId FROM bookmark_mirror_table WHERE shelfKey = ?)",
                    shelfKey, shelfKey
                )
            }
            total
        }
        if (removed > 0) rowChanges.tryEmit(Unit)
        return removed
    }

    override suspend fun deleteTarget(ownerUid: Long, contentType: Int, targetId: Long): Int {
        val removed = write {
            exec(
                "DELETE FROM bookmark_mirror_table WHERE ownerUid = ? AND contentType = ? AND targetId = ?",
                ownerUid, contentType, targetId
            )
            changesCount()
        }
        if (removed > 0) rowChanges.tryEmit(Unit)
        return removed
    }

    override suspend fun deleteTargetTags(shelfKeys: List<String>, targetId: Long): Int {
        if (shelfKeys.isEmpty()) return 0
        return write {
            val placeholders = shelfKeys.joinToString(",") { "?" }
            execList(
                "DELETE FROM bookmark_mirror_tag_table WHERE targetId = ? AND shelfKey IN ($placeholders)",
                listOf<Any?>(targetId) + shelfKeys
            )
            changesCount()
        }
    }

    override suspend fun clearShelf(shelfKey: String) {
        write {
            exec("DELETE FROM bookmark_mirror_table WHERE shelfKey = ?", shelfKey)
            exec("DELETE FROM bookmark_mirror_tag_table WHERE shelfKey = ?", shelfKey)
        }
        rowChanges.tryEmit(Unit)
    }

    override suspend fun purgeOwner(ownerUid: Long) {
        val keys = BookmarkShelf.allOf(ownerUid).map { it.key }
        write {
            exec("DELETE FROM bookmark_mirror_table WHERE ownerUid = ?", ownerUid)
            if (keys.isNotEmpty()) {
                val placeholders = keys.joinToString(",") { "?" }
                execList("DELETE FROM bookmark_mirror_tag_table WHERE shelfKey IN ($placeholders)", keys)
            }
            exec("DELETE FROM bookmark_mirror_state_table WHERE ownerUid = ?", ownerUid)
        }
        rowChanges.tryEmit(Unit)
        stateChanges.tryEmit(Unit)
    }

    override suspend fun upsertState(state: BookmarkMirrorState) {
        write {
            exec(
                """INSERT OR REPLACE INTO bookmark_mirror_state_table (
                    shelfKey, ownerUid, contentType, restrictCode, phase, nextUrl, generation,
                    nextBackfillSeq, headSeqCursor, headBlockCeiling, pagesThisRun, itemsThisRun,
                    firstCompletedAt, lastSyncedAt, lastFullSweepAt, lastErrorAt, lastError,
                    consecutiveFailures, cooldownUntil, updatedAt
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
                state.shelfKey, state.ownerUid, state.contentType, state.restrictCode, state.phase,
                state.nextUrl, state.generation, state.nextBackfillSeq, state.headSeqCursor,
                state.headBlockCeiling, state.pagesThisRun, state.itemsThisRun, state.firstCompletedAt,
                state.lastSyncedAt, state.lastFullSweepAt, state.lastErrorAt, state.lastError,
                state.consecutiveFailures, state.cooldownUntil, state.updatedAt
            )
        }
        stateChanges.tryEmit(Unit)
    }

    override suspend fun findState(shelfKey: String): BookmarkMirrorState? = db.useReaderConnection {
        it.rows("SELECT * FROM bookmark_mirror_state_table WHERE shelfKey = ? LIMIT 1", shelfKey) { row ->
            row.toMirrorState()
        }.singleOrNull()
    }

    override suspend fun allStates(): List<BookmarkMirrorState> = db.useReaderConnection {
        it.rows("SELECT * FROM bookmark_mirror_state_table") { row -> row.toMirrorState() }
    }

    override suspend fun deleteState(shelfKey: String) {
        write { exec("DELETE FROM bookmark_mirror_state_table WHERE shelfKey = ?", shelfKey) }
        stateChanges.tryEmit(Unit)
    }

    override fun observeStates(ownerUid: Long): Flow<List<BookmarkMirrorState>> =
        stateChanges
            .onStart { emit(Unit) }
            .mapLatest {
                db.useReaderConnection {
                    it.rows("SELECT * FROM bookmark_mirror_state_table WHERE ownerUid = ?", ownerUid) { row ->
                        row.toMirrorState()
                    }
                }
            }
            .distinctUntilChanged()

    override fun observeOwnerCount(ownerUid: Long): Flow<Int> =
        rowChanges
            .onStart { emit(Unit) }
            .mapLatest {
                db.useReaderConnection {
                    it.rows("SELECT COUNT(*) FROM bookmark_mirror_table WHERE ownerUid = ?", ownerUid) { row ->
                        row.getInt(0)
                    }.firstOrNull() ?: 0
                }
            }
            .distinctUntilChanged()

    override suspend fun countOf(shelfKey: String): Int = db.useReaderConnection {
        it.rows("SELECT COUNT(*) FROM bookmark_mirror_table WHERE shelfKey = ?", shelfKey) { row ->
            row.getInt(0)
        }.firstOrNull() ?: 0
    }

    override suspend fun findRow(shelfKey: String, targetId: Long): BookmarkMirrorItem? = db.useReaderConnection {
        it.rows(
            "SELECT * FROM bookmark_mirror_table WHERE shelfKey = ? AND targetId = ? LIMIT 1",
            shelfKey, targetId
        ) { row -> row.toMirrorItem() }.singleOrNull()
    }

    override suspend fun followedUserIds(publicKey: String, privateKey: String): List<Long> = db.useReaderConnection {
        it.rows(
            "SELECT targetId FROM bookmark_mirror_table WHERE shelfKey IN (?, ?) " +
                "AND (SELECT COUNT(*) FROM bookmark_mirror_state_table WHERE shelfKey IN (?, ?) AND firstCompletedAt > 0) = 2",
            publicKey, privateKey, publicKey, privateKey
        ) { row -> row.getLong(0) }
    }

    override suspend fun mirroredAmong(ownerUid: Long, contentType: Int, targetIds: List<Long>): List<Long> {
        if (targetIds.isEmpty()) return emptyList()
        return db.useReaderConnection { conn ->
            targetIds.distinct().chunked(900).flatMap { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                conn.rowsList(
                    "SELECT DISTINCT targetId FROM bookmark_mirror_table WHERE ownerUid = ? AND contentType = ? AND targetId IN ($placeholders)",
                    listOf<Any?>(ownerUid, contentType) + chunk
                ) { it.getLong(0) }
            }
        }
    }

    override suspend fun queryRows(filter: BookmarkFilter, limit: Int, offset: Int): List<BookmarkMirrorItem> {
        val q = BookmarkMirrorQueryBuilder.rows(filter, limit, offset)
        return db.useReaderConnection { conn -> conn.rowsList(q.sql, q.args) { it.toMirrorItem() } }
    }

    override suspend fun queryCount(filter: BookmarkFilter): Int {
        val q = BookmarkMirrorQueryBuilder.count(filter)
        return db.useReaderConnection { conn ->
            conn.rowsList(q.sql, q.args) { it.getInt(0) }.firstOrNull() ?: 0
        }
    }

    override suspend fun queryTagFacets(filter: BookmarkFilter, limit: Int): List<BookmarkTagFacet> {
        val q = BookmarkMirrorQueryBuilder.tagFacets(filter, limit)
        return db.useReaderConnection { conn ->
            conn.rowsList(q.sql, q.args) {
                BookmarkTagFacet(
                    tagName = it.getText(0),
                    displayName = it.getText(1),
                    translatedName = it.getText(2),
                    hitCount = it.getInt(3)
                )
            }
        }
    }

    override suspend fun queryAuthorFacets(filter: BookmarkFilter, limit: Int): List<BookmarkAuthorFacet> {
        val q = BookmarkMirrorQueryBuilder.authorFacets(filter, limit)
        return db.useReaderConnection { conn ->
            conn.rowsList(q.sql, q.args) {
                BookmarkAuthorFacet(
                    authorId = it.getLong(0),
                    authorName = it.getText(1),
                    hitCount = it.getInt(2)
                )
            }
        }
    }

    override suspend fun queryYearFacets(shelfKey: String): List<BookmarkYearFacet> = db.useReaderConnection { conn ->
        conn.rows(
            "SELECT CAST(strftime('%Y', createDateMs / 1000, 'unixepoch', 'localtime') AS INTEGER) AS year, COUNT(*) AS hitCount " +
                "FROM bookmark_mirror_table WHERE shelfKey = ? AND createDateMs > 0 " +
                "GROUP BY year ORDER BY year DESC",
            shelfKey
        ) { BookmarkYearFacet(year = it.getInt(0), hitCount = it.getInt(1)) }
    }
}

private suspend fun PooledConnection.changesCount(): Int =
    rows("SELECT changes()") { it.getInt(0) }.firstOrNull() ?: 0

private fun SQLiteStatement.bindList(args: List<Any?>) {
    args.forEachIndexed { index, value ->
        when (value) {
            null -> bindNull(index + 1)
            is Long -> bindLong(index + 1, value)
            is Int -> bindLong(index + 1, value.toLong())
            is Float -> bindDouble(index + 1, value.toDouble())
            is Double -> bindDouble(index + 1, value)
            is Boolean -> bindLong(index + 1, if (value) 1L else 0L)
            is String -> bindText(index + 1, value)
            else -> error("Unsupported SQL argument: ${value::class}")
        }
    }
}

private suspend fun PooledConnection.execList(sql: String, args: List<Any?>) = usePrepared(sql) {
    it.bindList(args)
    it.step()
    Unit
}

private suspend fun <T> PooledConnection.rowsList(sql: String, args: List<Any?>, read: (SQLiteStatement) -> T): List<T> =
    usePrepared(sql) {
        it.bindList(args)
        buildList { while (it.step()) add(read(it)) }
    }

private fun SQLiteStatement.toMirrorItem() = BookmarkMirrorItem(
    shelfKey = getText(0),
    targetId = getLong(1),
    ownerUid = getLong(2),
    contentType = getInt(3),
    restrictCode = getInt(4),
    bookmarkSeq = getLong(5),
    payloadJson = getText(6),
    title = getText(7),
    authorId = getLong(8),
    authorName = getText(9),
    workType = getText(10),
    pageCount = getInt(11),
    width = getInt(12),
    height = getInt(13),
    aspectRatio = getDouble(14).toFloat(),
    orientation = getInt(15),
    totalBookmarks = getInt(16),
    totalView = getInt(17),
    textLength = getInt(18),
    createDateMs = getLong(19),
    aiType = getInt(20),
    xRestrict = getInt(21),
    sanityLevel = getInt(22),
    isVisible = getInt(23) != 0,
    isMuted = getInt(24) != 0,
    seriesId = getLong(25),
    tagCount = getInt(26),
    searchText = getText(27),
    syncedAt = getLong(28),
    generation = getInt(29)
)

private fun SQLiteStatement.toMirrorState() = BookmarkMirrorState(
    shelfKey = getText(0),
    ownerUid = getLong(1),
    contentType = getInt(2),
    restrictCode = getInt(3),
    phase = getInt(4),
    nextUrl = nullText(5),
    generation = getInt(6),
    nextBackfillSeq = getLong(7),
    headSeqCursor = getLong(8),
    headBlockCeiling = getLong(9),
    pagesThisRun = getInt(10),
    itemsThisRun = getInt(11),
    firstCompletedAt = getLong(12),
    lastSyncedAt = getLong(13),
    lastFullSweepAt = getLong(14),
    lastErrorAt = getLong(15),
    lastError = nullText(16),
    consecutiveFailures = getInt(17),
    cooldownUntil = getLong(18),
    updatedAt = getLong(19)
)
