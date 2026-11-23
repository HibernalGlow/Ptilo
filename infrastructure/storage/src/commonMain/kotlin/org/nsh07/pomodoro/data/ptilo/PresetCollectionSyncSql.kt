package org.nsh07.pomodoro.data.ptilo

import androidx.room3.PooledConnection
import org.ptilo.core.domain.CollectedPresetWork
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.SyncedCollectedWork
import org.ptilo.core.domain.SyncedPopularitySnapshot
import org.ptilo.core.domain.SyncedPresetLink
import org.ptilo.core.domain.SyncedPresetRemoval
import org.ptilo.core.domain.SyncedPresetVersion

internal suspend fun PooledConnection.capturePresetCollectionArchive(
    accountId: Long,
    now: Long
): PresetCollectionSyncArchive {
    val removals = rows(
        "SELECT revisionId,presetId,source,workId,removedAt FROM preset_collection_removals WHERE accountId=?",
        accountId
    ) { r ->
        SyncedPresetRemoval(
            revisionId = r.getText(0),
            presetId = r.getText(1),
            source = r.getText(2),
            workId = r.getLong(3),
            removedAt = r.getLong(4)
        )
    }
    val rawVersions = rows(
        "SELECT id,presetId,fingerprint,createdAt,archivedAt,seenAt,waterTime,waterId FROM preset_collection_versions WHERE accountId=?",
        accountId
    ) { r ->
        SyncedPresetVersion(
            id = r.getText(0),
            presetId = r.getText(1),
            fingerprint = r.getText(2),
            createdAt = r.getLong(3),
            archivedAt = r.nullLong(4),
            seenAt = r.getLong(5),
            waterTime = r.nullLong(6),
            waterId = r.nullLong(7)
        )
    }
    if (rawVersions.isEmpty()) return PresetCollectionSyncArchive(removals = removals).merge(PresetCollectionSyncArchive(), now)

    val linksByVersion = mutableMapOf<String, MutableList<SyncedPresetLink>>()
    val referencedKeys = LinkedHashSet<Pair<String, Long>>()
    for (version in rawVersions) {
        val links = rows(
            "SELECT source,workId,linkedAt,frozenBookmarks,frozenViews,frozenObservedAt FROM preset_work_links WHERE revisionId=?",
            version.id
        ) { r ->
            val source = r.getText(0)
            val workId = r.getLong(1)
            referencedKeys.add(source to workId)
            SyncedPresetLink(
                source = source,
                workId = workId,
                linkedAt = r.getLong(2),
                frozenBookmarks = r.nullLong(3),
                frozenViews = r.nullLong(4),
                frozenObservedAt = r.nullLong(5)
            )
        }
        linksByVersion[version.id] = links.toMutableList()
    }

    val versions = rawVersions.map { it.copy(links = linksByVersion[it.id].orEmpty()) }
    if (referencedKeys.isEmpty()) {
        return PresetCollectionSyncArchive(versions = versions, removals = removals).merge(PresetCollectionSyncArchive(), now)
    }

    val works = rows("SELECT source,workId,payload,observedAt,unchanged FROM collected_works") { r ->
        val source = r.getText(0)
        val workId = r.getLong(1)
        if ((source to workId) !in referencedKeys) null
        else SyncedCollectedWork.from(r.workPayload(2), r.nullLong(3), r.getInt(4))
    }.filterNotNull()

    val snapshots = rows("SELECT source,workId,capturedAt,bookmarks,views FROM work_popularity_snapshots") { r ->
        val source = r.getText(0)
        val workId = r.getLong(1)
        if ((source to workId) !in referencedKeys) null
        else SyncedPopularitySnapshot(source, workId, r.getLong(2), r.getLong(3), r.getLong(4))
    }.filterNotNull()

    return PresetCollectionSyncArchive(versions, works, snapshots, removals).merge(PresetCollectionSyncArchive(), now)
}

internal suspend fun PooledConnection.applyPresetCollectionArchive(
    accountId: Long,
    merged: PresetCollectionSyncArchive
) {
    // 0. Persist removal tombstones and drop local rows another device already deleted.
    for (removal in merged.removals) {
        exec(
            "INSERT OR REPLACE INTO preset_collection_removals VALUES(?,?,?,?,?,?)",
            accountId, removal.revisionId, removal.source, removal.workId, removal.presetId, removal.removedAt
        )
        if (removal.wholeRevision) {
            val createdAt = rows(
                "SELECT createdAt FROM preset_collection_versions WHERE id=? AND accountId=?",
                removal.revisionId, accountId
            ) { it.getLong(0) }.singleOrNull() ?: continue
            if (removal.removedAt < createdAt) continue
            exec("DELETE FROM preset_work_links WHERE revisionId=?", removal.revisionId)
            exec("DELETE FROM preset_collection_runs WHERE revisionId=?", removal.revisionId)
            exec("DELETE FROM preset_collection_versions WHERE id=?", removal.revisionId)
        } else {
            exec(
                "DELETE FROM preset_work_links WHERE revisionId=? AND source=? AND workId=? AND linkedAt<=?",
                removal.revisionId, removal.source, removal.workId, removal.removedAt
            )
        }
    }

    // 1. Upsert deduplicated works (preserving richer local metadata if already present).
    val worksByKey = HashMap<Pair<String, Long>, SyncedCollectedWork>(merged.works.size)
    for (work in merged.works) {
        worksByKey[work.key()] = work
        val existing = rows(
            "SELECT payload,observedAt,unchanged FROM collected_works WHERE source=? AND workId=?",
            work.source, work.id
        ) { r -> SyncedCollectedWork.from(r.workPayload(0), r.nullLong(1), r.getInt(2)) }.singleOrNull()
        val combined = if (existing != null) SyncedCollectedWork.mergePair(existing, work) else work
        val domain: CollectedPresetWork = combined.toCollectedWork()
        exec(
            "INSERT OR REPLACE INTO collected_works VALUES(?,?,?,?,?,?,?,?,?)",
            domain.source,
            domain.id,
            presetJson.encodeToString(CollectedPresetWork.serializer(), domain),
            domain.publishedDay,
            domain.publishedAt,
            domain.bookmarks,
            domain.views,
            combined.observedAt,
            combined.unchanged
        )
    }

    // 2. Converge any local duplicate active revision with the canonical merged active revision ID.
    val localActive = rows(
        "SELECT id,presetId,fingerprint FROM preset_collection_versions WHERE accountId=? AND archivedAt IS NULL",
        accountId
    ) { r -> Triple(r.getText(0), r.getText(1), r.getText(2)) }
    val canonicalActiveByKey = merged.versions
        .filter { it.archivedAt == null }
        .associateBy { it.presetId to it.fingerprint }
    for ((localId, presetId, fingerprint) in localActive) {
        val canonical = canonicalActiveByKey[presetId to fingerprint] ?: continue
        if (canonical.id != localId) {
            exec("UPDATE preset_collection_runs SET revisionId=? WHERE revisionId=?", canonical.id, localId)
            exec(
                """INSERT OR IGNORE INTO preset_work_links(revisionId,source,workId,linkedAt,frozenPayload,frozenDay,frozenPublishedAt,frozenBookmarks,frozenViews,frozenObservedAt)
                   SELECT ?,source,workId,linkedAt,frozenPayload,frozenDay,frozenPublishedAt,frozenBookmarks,frozenViews,frozenObservedAt
                   FROM preset_work_links WHERE revisionId=?""",
                canonical.id, localId
            )
            exec("DELETE FROM preset_work_links WHERE revisionId=?", localId)
            exec("DELETE FROM preset_collection_versions WHERE id=?", localId)
        }
    }

    // 3. Upsert versions and their work links.
    for (version in merged.versions) {
        exec(
            "INSERT OR REPLACE INTO preset_collection_versions VALUES(?,?,?,?,?,?,?,?,?)",
            version.id,
            accountId,
            version.presetId,
            version.fingerprint,
            version.createdAt,
            version.archivedAt,
            version.seenAt,
            version.waterTime,
            version.waterId
        )
        for (link in version.links) {
            val work = worksByKey[link.key()]
            val frozenPayload = if (version.archivedAt != null && work != null) {
                val frozenWork = work.toCollectedWork().copy(
                    bookmarks = link.frozenBookmarks ?: work.bookmarks,
                    views = link.frozenViews ?: work.views
                )
                presetJson.encodeToString(CollectedPresetWork.serializer(), frozenWork)
            } else null
            exec(
                """INSERT OR REPLACE INTO preset_work_links
                   (revisionId,source,workId,linkedAt,frozenPayload,frozenDay,frozenPublishedAt,frozenBookmarks,frozenViews,frozenObservedAt)
                   VALUES(?,?,?,?,?,?,?,?,?,?)""",
                version.id,
                link.source,
                link.workId,
                link.linkedAt,
                frozenPayload,
                if (version.archivedAt != null) work?.publishedDay else null,
                if (version.archivedAt != null) work?.publishedAt else null,
                link.frozenBookmarks,
                link.frozenViews,
                link.frozenObservedAt
            )
        }
    }

    // 4. Upsert popularity snapshots (additive, idempotent).
    for (snap in merged.snapshots) {
        exec(
            "INSERT OR IGNORE INTO work_popularity_snapshots VALUES(?,?,?,?,?)",
            snap.source,
            snap.workId,
            snap.capturedAt,
            snap.bookmarks,
            snap.views
        )
    }
}
