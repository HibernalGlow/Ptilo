package org.nsh07.pomodoro.data.ptilo

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

@Entity(tableName = "preset_collection_versions", indices = [Index(value = ["accountId", "presetId", "archivedAt"])])
data class PresetVersionEntity(@PrimaryKey val id: String, val accountId: Long, val presetId: String, val fingerprint: String,
                               val createdAt: Long, val archivedAt: Long?, val seenAt: Long, val waterTime: Long?, val waterId: Long?)

@Entity(tableName = "collected_works", primaryKeys = ["source", "workId"])
data class CollectedWorkEntity(val source: String, val workId: Long, val payload: String, val publishedDay: String?,
                               val publishedAt: Long?, val bookmarks: Long?, val views: Long?, val observedAt: Long?, val unchanged: Int)

@Entity(tableName = "preset_work_links", primaryKeys = ["revisionId", "source", "workId"])
data class PresetWorkLinkEntity(val revisionId: String, val source: String, val workId: Long, val linkedAt: Long,
                                val frozenPayload: String?, val frozenDay: String?, val frozenPublishedAt: Long?,
                                val frozenBookmarks: Long?, val frozenViews: Long?, val frozenObservedAt: Long?)

@Entity(tableName = "work_popularity_snapshots", primaryKeys = ["source", "workId", "capturedAt"])
data class PresetSnapshotEntity(val source: String, val workId: Long, val capturedAt: Long, val bookmarks: Long, val views: Long)

@Entity(tableName = "preset_collection_runs", indices = [Index(value = ["revisionId", "startedAt"])])
data class PresetRunEntity(@PrimaryKey val id: String, val revisionId: String, val accountId: Long,
                           val mode: String, val status: String, val startedAt: Long, val payload: String)

@Entity(tableName = "preset_collection_lease")
data class PresetLeaseEntity(@PrimaryKey val id: Int, val runId: String, val token: String, val expiresAt: Long)

/** Removal tombstone: a blank [source] with [workId] -1 removes the whole revision. */
@Entity(tableName = "preset_collection_removals", primaryKeys = ["accountId", "revisionId", "source", "workId"])
data class PresetRemovalEntity(val accountId: Long, val revisionId: String, val source: String, val workId: Long,
                               val presetId: String, val removedAt: Long)

val PTILO_MIGRATION_5_6 = object : Migration(5, 6) {
    override suspend fun migrate(connection: SQLiteConnection) {
        listOf(
            """CREATE TABLE preset_collection_versions (id TEXT NOT NULL PRIMARY KEY, accountId INTEGER NOT NULL,
                presetId TEXT NOT NULL, fingerprint TEXT NOT NULL, createdAt INTEGER NOT NULL, archivedAt INTEGER,
                seenAt INTEGER NOT NULL, waterTime INTEGER, waterId INTEGER)""",
            "CREATE INDEX index_preset_collection_versions_accountId_presetId_archivedAt ON preset_collection_versions(accountId,presetId,archivedAt)",
            """CREATE TABLE collected_works (source TEXT NOT NULL, workId INTEGER NOT NULL, payload TEXT NOT NULL,
                publishedDay TEXT, publishedAt INTEGER, bookmarks INTEGER, views INTEGER, observedAt INTEGER,
                unchanged INTEGER NOT NULL, PRIMARY KEY(source,workId))""",
            """CREATE TABLE preset_work_links (revisionId TEXT NOT NULL, source TEXT NOT NULL, workId INTEGER NOT NULL,
                linkedAt INTEGER NOT NULL, frozenPayload TEXT, frozenDay TEXT, frozenPublishedAt INTEGER, frozenBookmarks INTEGER,
                frozenViews INTEGER, frozenObservedAt INTEGER, PRIMARY KEY(revisionId,source,workId))""",
            """CREATE TABLE work_popularity_snapshots (source TEXT NOT NULL, workId INTEGER NOT NULL, capturedAt INTEGER NOT NULL,
                bookmarks INTEGER NOT NULL, views INTEGER NOT NULL, PRIMARY KEY(source,workId,capturedAt))""",
            """CREATE TABLE preset_collection_runs (id TEXT NOT NULL PRIMARY KEY, revisionId TEXT NOT NULL, accountId INTEGER NOT NULL,
                mode TEXT NOT NULL, status TEXT NOT NULL, startedAt INTEGER NOT NULL, payload TEXT NOT NULL)""",
            "CREATE INDEX index_preset_collection_runs_revisionId_startedAt ON preset_collection_runs(revisionId,startedAt)",
            """CREATE TABLE preset_collection_lease (id INTEGER NOT NULL PRIMARY KEY, runId TEXT NOT NULL,
                token TEXT NOT NULL, expiresAt INTEGER NOT NULL)"""
        ).forEach { connection.execSQL(it) }
    }
}

val PTILO_MIGRATION_7_8 = object : Migration(7, 8) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """CREATE TABLE preset_collection_removals (accountId INTEGER NOT NULL, revisionId TEXT NOT NULL,
                source TEXT NOT NULL, workId INTEGER NOT NULL, presetId TEXT NOT NULL, removedAt INTEGER NOT NULL,
                PRIMARY KEY(accountId,revisionId,source,workId))"""
        )
    }
}
