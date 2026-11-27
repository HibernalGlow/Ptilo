package org.nsh07.pomodoro.data.ptilo

import androidx.room3.PooledConnection
import androidx.room3.immediateTransaction
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.ptilo.core.domain.*
import kotlin.uuid.Uuid

internal class RoomPresetCollectionRepository(private val db: PtiloRoomDatabase) : PresetCollectionRepository, PresetCollectionSyncRepository {
    private val ranks = RoomPresetRanking(db)
    private val changes = MutableSharedFlow<Long>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val presetCollectionSyncChanges: Flow<Long> = changes

    private suspend fun <T> write(block: suspend PooledConnection.() -> T): T = db.useWriterConnection { writer ->
        writer.immediateTransaction { block(this) }
    }

    override suspend fun activate(accountId: Long, presetId: String, fingerprint: String, now: Long): PresetCollectionRevision = write {
        val previous = rows("SELECT * FROM preset_collection_versions WHERE accountId=? AND presetId=? AND archivedAt IS NULL", accountId, presetId) { it.revision() }.singleOrNull()
        if (previous?.fingerprint == fingerprint) return@write previous
        if (previous != null) {
            exec("UPDATE preset_collection_versions SET archivedAt=? WHERE id=?", now, previous.id)
            exec("""UPDATE preset_work_links AS l SET
               (frozenPayload,frozenDay,frozenPublishedAt,frozenBookmarks,frozenViews,frozenObservedAt) =
               (SELECT payload,publishedDay,publishedAt,bookmarks,views,observedAt FROM collected_works w
                WHERE w.source=l.source AND w.workId=l.workId) WHERE l.revisionId=?""", previous.id)
            rows("SELECT payload FROM preset_collection_runs WHERE revisionId=?", previous.id) { it.runPayload() }
                .filter { it.status in unfinished }.forEach { saveRun(it.copy(status = PresetRunStatus.CANCELLED, reason = "archived", updatedAt = now)) }
        }
        val id = Uuid.random().toString()
        exec("INSERT INTO preset_collection_versions VALUES(?,?,?,?,?,NULL,?,NULL,NULL)", id, accountId, presetId, fingerprint, now, now)
        changes.tryEmit(accountId)
        PresetCollectionRevision(id, accountId, presetId, fingerprint, now, null, now, null)
    }

    override suspend fun versions(accountId: Long, presetId: String) = db.useReaderConnection {
        it.rows("SELECT * FROM preset_collection_versions WHERE accountId=? AND presetId=? ORDER BY createdAt DESC,rowid DESC", accountId, presetId) { row -> row.revision() }
    }

    override suspend fun deleteMissing(accountId: Long, presetIds: Set<String>, now: Long) = write {
        val removed = rows("SELECT id,presetId FROM preset_collection_versions WHERE accountId=?", accountId) { it.getText(0) to it.getText(1) }
            .filter { it.second !in presetIds }
        for ((revision, presetId) in removed) {
            // Tombstone first: a pure union merge would otherwise resurrect the preset from another device.
            exec(
                "INSERT OR REPLACE INTO preset_collection_removals VALUES(?,?,?,?,?,?)",
                accountId, revision, "", -1L, presetId, now
            )
            exec("DELETE FROM preset_work_links WHERE revisionId=?", revision)
            exec("DELETE FROM preset_collection_runs WHERE revisionId=?", revision)
            exec("DELETE FROM preset_collection_versions WHERE id=?", revision)
        }
        if (removed.isNotEmpty()) changes.tryEmit(accountId)
    }

    override suspend fun markSeen(accountId: Long, revisionId: String, now: Long) = write {
        exec("UPDATE preset_collection_versions SET seenAt=? WHERE id=? AND accountId=? AND archivedAt IS NULL", now, revisionId, accountId)
    }

    override suspend fun start(run: PresetCollectionRun) = write {
        val previous = latest(run.accountId, run.revisionId, run.mode)
        if (previous != null && previous.status in unfinished && previous.reason != "coverage_incomplete") {
            val promoted = if (run.trigger == PresetCollectionTrigger.MANUAL && previous.trigger != PresetCollectionTrigger.MANUAL &&
                !exists("SELECT 1 FROM preset_collection_lease WHERE id=1 AND runId=? AND expiresAt>?", previous.id, run.updatedAt)) {
                previous.copy(trigger = PresetCollectionTrigger.MANUAL).also { saveRun(it) }
            } else previous
            return@write promoted
        }
        check(isCurrent(run)) { "Search preset version is archived" }
        saveRun(run)
        run
    }

    override suspend fun lastRun(accountId: Long, revisionId: String, mode: PresetCollectionMode?) = db.useReaderConnection {
        it.latest(accountId, revisionId, mode)
    }

    override suspend fun claim(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long) = write {
        if (!isCurrent(run) || exists("SELECT 1 FROM preset_collection_lease WHERE expiresAt>?", now)) return@write false
        if (run.trigger != PresetCollectionTrigger.MANUAL && manualWaiting(run)) return@write false
        val stored = runById(run.accountId, run.id) ?: return@write false
        if (stored.status !in unfinished || stored.reason == "coverage_incomplete" ||
            (stored.status == PresetRunStatus.PAUSED && stored.retryAt == null) || stored.retryAt?.let { it > now } == true) return@write false
        exec("INSERT OR REPLACE INTO preset_collection_lease VALUES(1,?,?,?)", run.id, token, expiresAt)
        if (stored.status == PresetRunStatus.PAUSED) saveRun(stored.copy(status = PresetRunStatus.QUEUED))
        true
    }

    override suspend fun renew(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long) = write {
        if (!owns(run, token, now) || runById(run.accountId, run.id)?.status !in runnable) return@write false
        exec("UPDATE preset_collection_lease SET expiresAt=? WHERE token=?", expiresAt, token)
        true
    }

    override suspend fun manualWorkWaiting(run: PresetCollectionRun) = db.useReaderConnection { it.manualWaiting(run) }

    override suspend fun release(run: PresetCollectionRun, token: String) = write {
        exec("DELETE FROM preset_collection_lease WHERE runId=? AND token=?", run.id, token)
    }

    override suspend fun control(accountId: Long, runId: String, status: PresetRunStatus, now: Long) = write {
        val old = runById(accountId, runId) ?: return@write
        if (!isCurrent(old) || old.status !in unfinished) return@write
        require(status in setOf(PresetRunStatus.QUEUED, PresetRunStatus.PAUSED, PresetRunStatus.CANCELLED))
        if (status == PresetRunStatus.QUEUED && old.retryAt?.let { it > now } == true) return@write
        saveRun(old.copy(status = status, updatedAt = now, reason = null, retryAt = null))
    }

    override suspend fun linkedIds(run: PresetCollectionRun, ids: Set<Long>) = db.useReaderConnection { r ->
        ids.filterTo(mutableSetOf()) { r.exists("SELECT 1 FROM preset_work_links WHERE revisionId=? AND source='pixiv' AND workId=?", run.revisionId, it) }
    }

    override suspend fun savePage(run: PresetCollectionRun, token: String, works: List<CollectedPresetWork>, capture: Boolean,
                                  discover: Boolean): PresetCollectionRun? = write {
        if (!owns(run, token, run.updatedAt) || runById(run.accountId, run.id)?.status !in runnable) return@write null
        var added = 0
        var updated = 0
        for (work in works.distinctBy { it.source to it.id }) {
            val linked = exists("SELECT 1 FROM preset_work_links WHERE revisionId=? AND source=? AND workId=?", run.revisionId, work.source, work.id)
            if (!discover && !linked) continue
            saveWork(work, run.updatedAt, capture)
            if (linked) updated++ else {
                added++
                exec("INSERT INTO preset_work_links(revisionId,source,workId,linkedAt) VALUES(?,?,?,?)", run.revisionId, work.source, work.id, run.updatedAt)
            }
        }
        if (added > 0 || updated > 0) changes.tryEmit(run.accountId)
        run.copy(newWorks = run.newWorks + added, updatedWorks = run.updatedWorks + updated).also { saveRun(it) }
    }

    override suspend fun finish(run: PresetCollectionRun, token: String, watermark: PresetWatermark?) = write {
        if (!owns(run, token, run.updatedAt) || runById(run.accountId, run.id)?.status !in runnable) return@write false
        saveRun(run)
        val until = run.retryAt
        if (run.reason == "rate_limit" && until != null) {
            exec("INSERT OR REPLACE INTO preset_collection_lease VALUES(2,?,?,?)", run.id, "rate_limit", until)
        }
        if (watermark != null) exec("""UPDATE preset_collection_versions SET waterTime=?,waterId=? WHERE id=?
          AND (waterTime IS NULL OR waterTime<? OR (waterTime=? AND waterId<?))""", watermark.publishedAt, watermark.workId,
            run.revisionId, watermark.publishedAt, watermark.publishedAt, watermark.workId)
        changes.tryEmit(run.accountId)
        true
    }

    override suspend fun captureCollectionArchive(accountId: Long, now: Long): PresetCollectionSyncArchive =
        db.useReaderConnection { it.capturePresetCollectionArchive(accountId, now) }

    override suspend fun mergeCollectionArchive(accountId: Long, remote: PresetCollectionSyncArchive, now: Long): PresetCollectionSyncArchive = write {
        val local = capturePresetCollectionArchive(accountId, now)
        val merged = local.merge(remote, now)
        if (merged != local) {
            applyPresetCollectionArchive(accountId, merged)
        }
        merged
    }

    override suspend fun mergeCollectionArchiveWithDelta(
        accountId: Long,
        remote: PresetCollectionSyncArchive,
        now: Long
    ): PresetCollectionMerge = write {
        val local = capturePresetCollectionArchive(accountId, now)
        val merged = local.merge(remote, now)
        if (merged != local) {
            applyPresetCollectionArchive(accountId, merged)
        }
        val delta = local.deltaAgainst(remote)
        PresetCollectionMerge(merged, delta)
    }

    override suspend fun pendingWorks(run: PresetCollectionRun, limit: Int, afterId: Long) = db.useReaderConnection {
        it.rows("""SELECT w.payload,w.observedAt,w.unchanged FROM preset_work_links l JOIN collected_works w USING(source,workId)
            JOIN preset_collection_versions v ON v.id=l.revisionId WHERE v.id=? AND v.accountId=? AND v.archivedAt IS NULL
            AND w.workId>? ORDER BY w.workId LIMIT ?""", run.revisionId, run.accountId, afterId, limit) { row ->
            PresetWorkUpdate(row.workPayload(), row.nullLong(1), row.getInt(2))
        }
    }

    override suspend fun rank(accountId: Long, revisionId: String, query: PresetRankQuery, now: Long) = ranks.rank(accountId, revisionId, query, now)
    override suspend fun totals(accountId: Long, revisionId: String, query: PresetRankQuery) = ranks.totals(accountId, revisionId, query)
    override suspend fun samples(accountId: Long, revisionId: String, workId: Long) = ranks.samples(accountId, revisionId, workId)
    override suspend fun insights(accountId: Long, revisionId: String) = ranks.insights(accountId, revisionId)
    override suspend fun overlap(accountId: Long, first: String, second: String) = ranks.overlap(accountId, first, second)
}

private val unfinished = setOf(PresetRunStatus.QUEUED, PresetRunStatus.DISCOVERING, PresetRunStatus.UPDATING, PresetRunStatus.PAUSED, PresetRunStatus.PARTIAL)
private val runnable = unfinished - PresetRunStatus.PAUSED

private suspend fun PooledConnection.isCurrent(run: PresetCollectionRun) = exists(
    "SELECT 1 FROM preset_collection_versions WHERE id=? AND accountId=? AND archivedAt IS NULL", run.revisionId, run.accountId)

private suspend fun PooledConnection.manualWaiting(run: PresetCollectionRun) = exists(
    """SELECT 1 FROM preset_collection_runs WHERE accountId=? AND id<>? AND status='QUEUED'
       AND json_extract(payload,'$.trigger')='MANUAL' AND startedAt>=? LIMIT 1""", run.accountId, run.id, run.updatedAt - 120_000L)

private suspend fun PooledConnection.owns(run: PresetCollectionRun, token: String, now: Long) = isCurrent(run) && exists(
    "SELECT 1 FROM preset_collection_lease WHERE runId=? AND token=? AND expiresAt>?", run.id, token, now)

private suspend fun PooledConnection.latest(account: Long, revision: String, mode: PresetCollectionMode?) = rows(
    "SELECT payload FROM preset_collection_runs WHERE accountId=? AND revisionId=? AND (? IS NULL OR mode=?) ORDER BY startedAt DESC,rowid DESC LIMIT 1",
    account, revision, mode?.name, mode?.name) { it.runPayload() }.singleOrNull()

private suspend fun PooledConnection.runById(account: Long, id: String) = rows(
    "SELECT payload FROM preset_collection_runs WHERE id=? AND accountId=?", id, account) { it.runPayload() }.singleOrNull()

private suspend fun PooledConnection.saveRun(run: PresetCollectionRun) = exec(
    "INSERT OR REPLACE INTO preset_collection_runs VALUES(?,?,?,?,?,?,?)", run.id, run.revisionId, run.accountId,
    run.mode.name, run.status.name, run.startedAt, presetJson.encodeToString(PresetCollectionRun.serializer(), run))

private suspend fun PooledConnection.saveWork(work: CollectedPresetWork, now: Long, capture: Boolean) {
    val old = rows("SELECT payload,observedAt,unchanged FROM collected_works WHERE source=? AND workId=?", work.source, work.id) {
        PresetWorkUpdate(it.workPayload(), it.nullLong(1), it.getInt(2))
    }.singleOrNull()
    val combined = work.copy(
        publishedAt = work.publishedAt ?: old?.work?.publishedAt,
        publishedDay = work.publishedDay ?: old?.work?.publishedDay,
        bookmarks = work.bookmarks ?: old?.work?.bookmarks,
        views = work.views ?: old?.work?.views,
        width = work.width.takeIf { it > 0 } ?: old?.work?.width ?: 0,
        height = work.height.takeIf { it > 0 } ?: old?.work?.height ?: 0,
        pageCount = work.pageCount.takeIf { it > 1 } ?: old?.work?.pageCount ?: work.pageCount,
        authorAvatarUrl = work.authorAvatarUrl.ifBlank { old?.work?.authorAvatarUrl.orEmpty() },
        isBookmarked = work.isBookmarked || old?.work?.isBookmarked == true,
        type = work.type.ifBlank { old?.work?.type?.ifBlank { "illust" } ?: "illust" }
    )
    val complete = work.bookmarks != null && work.views != null
    val observed = if (complete || work.bookmarks != null || work.views != null) now else old?.observedAt
    val unchanged = if (complete && old?.work?.bookmarks == work.bookmarks && old?.work?.views == work.views) (old?.unchangedCount ?: 0) + 1 else 0
    exec("INSERT OR REPLACE INTO collected_works VALUES(?,?,?,?,?,?,?,?,?)", work.source, work.id,
        presetJson.encodeToString(CollectedPresetWork.serializer(), combined), combined.publishedDay, combined.publishedAt,
        combined.bookmarks, combined.views, observed, unchanged)
    if (capture && complete) exec("""INSERT OR IGNORE INTO work_popularity_snapshots
       SELECT ?,?,?,?,? WHERE NOT EXISTS (SELECT 1 FROM work_popularity_snapshots WHERE source=? AND workId=? AND capturedAt>?)""",
        work.source, work.id, now, work.bookmarks, work.views, work.source, work.id, now - 21_600_000L)
}
