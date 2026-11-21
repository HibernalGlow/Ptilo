package org.ptilo.infrastructure.storage

import androidx.room3.PooledConnection
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import java.io.File

private const val IMPORT_MARKER = "ptilo_unified_jvm_import_v1"
private const val SQLITE_READ_ONLY = 0x00000001 // SQLITE_OPEN_READONLY in sqlite3.h


// Case-sensitive physical column mappings. Missing optional columns are allowed only for known old schemas.
private data class LegacyTable(val source: String, val target: String, val columns: List<String>, val optional: Boolean)

private fun mapping(source: String, target: String, columns: String, optional: Boolean = false) =
    LegacyTable(source, target, columns.split(' '), optional)

private val legacyTables = listOf(
    mapping("accounts", "ptilo_accounts", "user_id user_name:s user_account:s avatar_url:s access_token:s refresh_token:s expires_at is_premium is_active updated_at"),
    mapping("download_tasks", "ptilo_download_tasks", "task_id:s work_id title:s author_name:s work_type:s source_url:s dest_file_path:s format:s downloaded_bytes total_bytes state:s error_message:s created_at completed_at", true),
    mapping("app_preferences", "ptilo_preferences", "pref_key:s pref_value:s updated_at", true),
    mapping("browse_history", "ptilo_browse_history", "work_id title:s author_id author_name:s cover_url:s work_type:s visited_at preview_pages_json:s?", true),
    mapping("muted_tags", "ptilo_muted_tags", "tag_name:s created_at", true),
    mapping("muted_users", "ptilo_muted_users", "user_id user_name:s? created_at", true),
    mapping("muted_works", "ptilo_muted_works", "work_id work_type:s title:s created_at", true),
    mapping("watch_later", "ptilo_watch_later", "work_id work_type:s title:s author_name:s cover_url:s added_at preview_pages_json:s?", true),
    mapping("bookmark_states", "ptilo_bookmark_states", "account_id illust_id bookmarked updated_at", true),
    mapping("recommendation_batches", "recommendation_batches", "id:s accountId recommendationType:s createdAt updatedAt lastFetchedAt status:s nextCursor:s itemCount pageCount schemaVersion source:s", true),
    mapping("recommendation_items", "recommendation_items", "batchId:s artworkId position pageIndex snapshot:s savedAt schemaVersion", true),
    mapping("recommendation_pages", "recommendation_pages", "batchId:s requestCursor:s pageIndex", true),
    mapping("recommendation_imports", "recommendation_imports", "accountId importKey:s", true),
    mapping("behavior_events", "ptilo_behavior_events", "event_id:s account_id event_type:s work_id work_type:s author_id author_name:s tags_json:s source:s query_text:s page_count file_format:s file_bytes duration_ms is_r18 is_ai session_id:s occurred_at", true)
)

internal suspend fun importLegacyPtiloDatabase(database: PtiloRoomDatabase, legacy: File) {
    database.useWriterConnection { writer ->
        writer.immediateTransaction<Unit> {
            val migrated = usePrepared("SELECT 1 FROM ptilo_preferences WHERE prefKey='$IMPORT_MARKER'") { it.step() }
            if (migrated) return@immediateTransaction
            if (legacy.exists()) {
                check(legacy.isFile) { "Ptilo legacy database is not a regular file" }
                BundledSQLiteDriver().open(legacy.absolutePath, SQLITE_READ_ONLY).use { source ->
                    source.execSQL("PRAGMA busy_timeout=5000")
                    source.execSQL("BEGIN")
                    source.prepare("PRAGMA quick_check").use { check(it.step() && it.getText(0) == "ok" && !it.step()) { "Ptilo legacy database integrity check failed" } }
                    val tables = source.prepare("SELECT name FROM sqlite_master WHERE type='table'").use { statement ->
                        buildSet { while (statement.step()) add(statement.getText(0)) }
                    }
                    for (table in legacyTables) {
                        check(usePrepared("SELECT 1 FROM ${table.target} LIMIT 1") { !it.step() }) {
                            "The new Ptilo database contains data without a migration marker; not overwriting it"
                        }
                        if (table.source in tables) copyLegacyTable(source, table)
                        else check(table.optional) { "Missing required legacy Ptilo table: ${table.source}" }
                    }
                    check(usePrepared("PRAGMA foreign_key_check") { !it.step() }) { "Ptilo import has broken references" }
                }
            }
            usePrepared("INSERT INTO ptilo_preferences(prefKey,prefValue,updatedAt) VALUES('$IMPORT_MARKER','1',0)") { it.step() }
        }
    }
}

private suspend fun PooledConnection.copyLegacyTable(source: SQLiteConnection, table: LegacyTable) {
    val physicalColumns = source.prepare("PRAGMA table_info(${table.source})").use { statement ->
        buildSet { while (statement.step()) add(statement.getText(1)) }
    }
    val columns = table.columns.filter { spec ->
        val name = spec.substringBefore(':')
        if (name in physicalColumns) true
        else {
            check(spec.endsWith('?')) { "Missing column $name in legacy ${table.source}" }
            // Older muted user rows had no display name. Room requires an empty string rather than NULL.
            if (name == "user_name") true else false
        }
    }
    val sourceColumns = columns.map { it.substringBefore(':') }
    val select = sourceColumns.joinToString { if (it in physicalColumns) "`$it`" else "''" }
    val targetColumns = sourceColumns.joinToString { "`${it.snakeToCamel()}`" }
    val bindMarkers = List(columns.size) { "?" }.joinToString()
    var count = 0L
    source.prepare("SELECT $select FROM ${table.source}").use { rows ->
        usePrepared("INSERT INTO ${table.target}($targetColumns) VALUES ($bindMarkers)") { output ->
            while (rows.step()) {
                columns.forEachIndexed { index, spec ->
                    when {
                        rows.isNull(index) -> output.bindNull(index + 1)
                        ":s" in spec -> output.bindText(index + 1, rows.getText(index))
                        else -> output.bindLong(index + 1, rows.getLong(index))
                    }
                }
                output.step()
                output.reset()
                count++
            }
        }
    }
    check(usePrepared("SELECT count(*) FROM ${table.target}") { it.step() && it.getLong(0) == count }) {
        "Ptilo import row count mismatch for ${table.target}"
    }
}

private fun String.snakeToCamel() = split('_').let { parts -> parts.first() + parts.drop(1).joinToString("") { it.replaceFirstChar(Char::uppercaseChar) } }
