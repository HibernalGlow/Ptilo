package org.ptilo.infrastructure.storage

import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * GUI 与 CLI 共享的 SQLite 持久化数据库（开启 WAL 模式支持跨进程/多连接并发读写）。
 */
object PtiloDatabase {

    @Volatile
    private var dbFile: File? = null

    @Volatile
    private var initialized = false

    fun initialize(directory: File) {
        directory.mkdirs()
        dbFile = File(directory, "ptilo.db")
        initialized = false
        getConnection().use { /* ensure schema */ }
    }

    fun getConnection(): Connection {
        val target = dbFile ?: File(System.getProperty("user.home"), ".ptilo/ptilo.db").also {
            it.parentFile?.mkdirs()
        }
        val conn = DriverManager.getConnection("jdbc:sqlite:${target.absolutePath}")
        conn.createStatement().use { it.execute("PRAGMA busy_timeout=5000;") }
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    conn.createStatement().use { stmt ->
                        stmt.execute("PRAGMA journal_mode=WAL;")
                        stmt.execute("PRAGMA busy_timeout=5000;")
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS accounts (
                                user_id INTEGER PRIMARY KEY,
                                user_name TEXT NOT NULL,
                                user_account TEXT NOT NULL,
                                avatar_url TEXT NOT NULL,
                                access_token TEXT NOT NULL,
                                refresh_token TEXT NOT NULL,
                                expires_at INTEGER NOT NULL,
                                is_premium INTEGER NOT NULL DEFAULT 0,
                                is_active INTEGER NOT NULL DEFAULT 0,
                                updated_at INTEGER NOT NULL
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS download_tasks (
                                task_id TEXT PRIMARY KEY,
                                work_id INTEGER NOT NULL,
                                title TEXT NOT NULL,
                                author_name TEXT NOT NULL,
                                work_type TEXT NOT NULL,
                                source_url TEXT NOT NULL,
                                dest_file_path TEXT NOT NULL,
                                format TEXT NOT NULL,
                                downloaded_bytes INTEGER NOT NULL,
                                total_bytes INTEGER NOT NULL,
                                state TEXT NOT NULL,
                                error_message TEXT,
                                created_at INTEGER NOT NULL,
                                completed_at INTEGER
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS app_preferences (
                                pref_key TEXT PRIMARY KEY,
                                pref_value TEXT NOT NULL,
                                updated_at INTEGER NOT NULL
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS browse_history (
                                work_id INTEGER PRIMARY KEY,
                                title TEXT NOT NULL,
                                author_id INTEGER NOT NULL,
                                author_name TEXT NOT NULL,
                                cover_url TEXT NOT NULL,
                                work_type TEXT NOT NULL,
                                visited_at INTEGER NOT NULL
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS muted_tags (
                                tag_name TEXT PRIMARY KEY,
                                created_at INTEGER NOT NULL
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS muted_users (
                                user_id INTEGER PRIMARY KEY,
                                user_name TEXT NOT NULL DEFAULT '',
                                created_at INTEGER NOT NULL
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS muted_works (
                                work_id INTEGER NOT NULL,
                                work_type TEXT NOT NULL,
                                title TEXT NOT NULL DEFAULT '',
                                created_at INTEGER NOT NULL,
                                PRIMARY KEY (work_id, work_type)
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS watch_later (
                                work_id INTEGER NOT NULL,
                                work_type TEXT NOT NULL,
                                title TEXT NOT NULL,
                                author_name TEXT NOT NULL,
                                cover_url TEXT NOT NULL,
                                added_at INTEGER NOT NULL,
                                PRIMARY KEY (work_id, work_type)
                            );
                        """.trimIndent())
                        stmt.execute("""
                            CREATE TABLE IF NOT EXISTS bookmark_states (
                                account_id INTEGER NOT NULL,
                                illust_id INTEGER NOT NULL,
                                bookmarked INTEGER NOT NULL,
                                updated_at INTEGER NOT NULL,
                                PRIMARY KEY (account_id, illust_id)
                            );
                        """.trimIndent())
                    }
                    conn.autoCommit = false
                    try {
                        conn.createStatement().use { statement ->
                            RecommendationHistorySchema.statements.forEach { statement.execute(it) }
                            BehaviorEventsSchema.statements.forEach { statement.execute(it) }
                            for (table in listOf("browse_history", "watch_later")) {
                                val hasPageColumn = statement.executeQuery("PRAGMA table_info($table)").use { columns ->
                                    generateSequence { if (columns.next()) columns.getString("name") else null }
                                        .any { it == "preview_pages_json" }
                                }
                                if (!hasPageColumn) {
                                    statement.execute("ALTER TABLE $table ADD COLUMN preview_pages_json TEXT NOT NULL DEFAULT '{}'")
                                }
                            }
                        }
                        conn.commit()
                    } catch (error: Throwable) {
                        conn.rollback()
                        throw error
                    } finally {
                        conn.autoCommit = true
                    }
                    initialized = true
                }
            }
        }
        return conn
    }
}
