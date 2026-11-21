package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import java.sql.ResultSet
import java.sql.Types

class SqliteAccountRepository : AccountRepository {

    override fun getActiveAccount(): AccountSession? {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT * FROM accounts WHERE is_active = 1 LIMIT 1;").use { stmt ->
                val rs = stmt.executeQuery()
                if (rs.next()) return mapAccount(rs)
            }
        }
        return null
    }

    override fun getAllAccounts(): List<AccountSession> {
        val list = mutableListOf<AccountSession>()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT * FROM accounts ORDER BY is_active DESC, updated_at DESC;").use { stmt ->
                val rs = stmt.executeQuery()
                while (rs.next()) list.add(mapAccount(rs))
            }
        }
        return list
    }

    override fun saveAndActivate(account: AccountSession) {
        PtiloDatabase.getConnection().use { conn ->
            conn.autoCommit = false
            try {
                conn.createStatement().use { it.executeUpdate("UPDATE accounts SET is_active = 0;") }
                val sql = """
                    INSERT INTO accounts (
                        user_id, user_name, user_account, avatar_url,
                        access_token, refresh_token, expires_at, is_premium, is_active, updated_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, ?)
                    ON CONFLICT(user_id) DO UPDATE SET
                        user_name = excluded.user_name,
                        user_account = excluded.user_account,
                        avatar_url = excluded.avatar_url,
                        access_token = excluded.access_token,
                        refresh_token = excluded.refresh_token,
                        expires_at = excluded.expires_at,
                        is_premium = excluded.is_premium,
                        is_active = 1,
                        updated_at = excluded.updated_at;
                """.trimIndent()
                conn.prepareStatement(sql).use { stmt ->
                    stmt.setLong(1, account.userId)
                    stmt.setString(2, account.userName)
                    stmt.setString(3, account.userAccount)
                    stmt.setString(4, account.avatarUrl)
                    stmt.setString(5, account.accessToken)
                    stmt.setString(6, account.refreshToken)
                    stmt.setLong(7, account.expiresAt)
                    stmt.setInt(8, if (account.isPremium) 1 else 0)
                    stmt.setLong(9, System.currentTimeMillis())
                    stmt.executeUpdate()
                }
                conn.commit()
            } catch (e: Exception) {
                conn.rollback()
                throw e
            } finally {
                conn.autoCommit = true
            }
        }
    }

    override fun switchAccount(userId: Long): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            conn.autoCommit = false
            try {
                conn.createStatement().use { it.executeUpdate("UPDATE accounts SET is_active = 0;") }
                val rows = conn.prepareStatement("UPDATE accounts SET is_active = 1, updated_at = ? WHERE user_id = ?;").use { stmt ->
                    stmt.setLong(1, System.currentTimeMillis())
                    stmt.setLong(2, userId)
                    stmt.executeUpdate()
                }
                conn.commit()
                return rows > 0
            } catch (e: Exception) {
                conn.rollback()
                throw e
            } finally {
                conn.autoCommit = true
            }
        }
    }

    override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(
                "UPDATE accounts SET access_token = ?, refresh_token = ?, expires_at = ?, updated_at = ? WHERE user_id = ?;"
            ).use { stmt ->
                stmt.setString(1, accessToken)
                stmt.setString(2, refreshToken)
                stmt.setLong(3, expiresAt)
                stmt.setLong(4, System.currentTimeMillis())
                stmt.setLong(5, userId)
                stmt.executeUpdate()
            }
        }
    }

    override fun removeAccount(userId: Long): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement("DELETE FROM accounts WHERE user_id = ?;").use { stmt ->
                stmt.setLong(1, userId)
                stmt.executeUpdate() > 0
            }
        }
    }

    private fun mapAccount(rs: ResultSet): AccountSession = AccountSession(
        userId = rs.getLong("user_id"),
        userName = rs.getString("user_name"),
        userAccount = rs.getString("user_account"),
        avatarUrl = rs.getString("avatar_url"),
        accessToken = rs.getString("access_token"),
        refreshToken = rs.getString("refresh_token"),
        expiresAt = rs.getLong("expires_at"),
        isPremium = rs.getInt("is_premium") == 1,
        isActive = rs.getInt("is_active") == 1,
        updatedAt = rs.getLong("updated_at")
    )
}

class SqliteTaskRepository : TaskRepository {

    override fun saveTask(task: DownloadTask) {
        val sql = """
            INSERT INTO download_tasks (
                task_id, work_id, title, author_name, work_type, source_url, dest_file_path,
                format, downloaded_bytes, total_bytes, state, error_message, created_at, completed_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(task_id) DO UPDATE SET
                downloaded_bytes = excluded.downloaded_bytes,
                total_bytes = excluded.total_bytes,
                state = excluded.state,
                error_message = excluded.error_message,
                completed_at = excluded.completed_at;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, task.taskId)
                stmt.setLong(2, task.workId)
                stmt.setString(3, task.title)
                stmt.setString(4, task.authorName)
                stmt.setString(5, task.workType)
                stmt.setString(6, task.sourceUrl)
                stmt.setString(7, task.destFilePath)
                stmt.setString(8, task.format)
                stmt.setLong(9, task.downloadedBytes)
                stmt.setLong(10, task.totalBytes)
                stmt.setString(11, task.state.name)
                stmt.setString(12, task.errorMessage)
                stmt.setLong(13, task.createdAt)
                if (task.completedAt != null) stmt.setLong(14, task.completedAt!!) else stmt.setNull(14, Types.BIGINT)
                stmt.executeUpdate()
            }
        }
    }

    override fun getTask(taskId: String): DownloadTask? {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT * FROM download_tasks WHERE task_id = ? LIMIT 1;").use { stmt ->
                stmt.setString(1, taskId)
                val rs = stmt.executeQuery()
                if (rs.next()) return mapTask(rs)
            }
        }
        return null
    }

    override fun listTasks(limit: Int, offset: Int): List<DownloadTask> {
        val list = mutableListOf<DownloadTask>()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT * FROM download_tasks ORDER BY created_at DESC LIMIT ? OFFSET ?;").use { stmt ->
                stmt.setInt(1, limit)
                stmt.setInt(2, offset)
                val rs = stmt.executeQuery()
                while (rs.next()) list.add(mapTask(rs))
            }
        }
        return list
    }

    override fun deleteTask(taskId: String): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement("DELETE FROM download_tasks WHERE task_id = ?;").use { stmt ->
                stmt.setString(1, taskId)
                stmt.executeUpdate() > 0
            }
        }
    }

    private fun mapTask(rs: ResultSet): DownloadTask {
        val completedLong = rs.getLong("completed_at")
        val completedAt = if (rs.wasNull()) null else completedLong
        return DownloadTask(
            taskId = rs.getString("task_id"),
            workId = rs.getLong("work_id"),
            title = rs.getString("title"),
            authorName = rs.getString("author_name"),
            workType = rs.getString("work_type"),
            sourceUrl = rs.getString("source_url"),
            destFilePath = rs.getString("dest_file_path"),
            format = rs.getString("format"),
            downloadedBytes = rs.getLong("downloaded_bytes"),
            totalBytes = rs.getLong("total_bytes"),
            state = DownloadTaskState.valueOf(rs.getString("state")),
            errorMessage = rs.getString("error_message"),
            createdAt = rs.getLong("created_at"),
            completedAt = completedAt
        )
    }
}

class SqliteSettingsRepository : SettingsRepository {

    private val prefKey = "ptilo_settings_v2"

    override fun load(): PtiloSettings {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT pref_value FROM app_preferences WHERE pref_key = ?;").use { stmt ->
                stmt.setString(1, prefKey)
                val rs = stmt.executeQuery()
                if (rs.next()) {
                    return ShaftSettingsCompat.importFromJson(rs.getString("pref_value")).settings
                }
            }
        }
        return PtiloSettings()
    }

    override fun save(settings: PtiloSettings) {
        val json = ShaftSettingsCompat.exportToJson(settings, includeDesktopSection = true)
        val sql = """
            INSERT INTO app_preferences (pref_key, pref_value, updated_at)
            VALUES (?, ?, ?)
            ON CONFLICT(pref_key) DO UPDATE SET
                pref_value = excluded.pref_value,
                updated_at = excluded.updated_at;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, prefKey)
                stmt.setString(2, json)
                stmt.setLong(3, System.currentTimeMillis())
                stmt.executeUpdate()
            }
        }
    }
}

class SqliteHistoryRepository : HistoryRepository {

    override fun recordVisit(entry: BrowseHistoryEntry) {
        val sql = """
            INSERT INTO browse_history (work_id, title, author_id, author_name, cover_url, work_type, visited_at, preview_pages_json)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(work_id) DO UPDATE SET
                visited_at = excluded.visited_at,
                title = excluded.title,
                cover_url = excluded.cover_url,
                preview_pages_json = excluded.preview_pages_json;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, entry.workId)
                stmt.setString(2, entry.title)
                stmt.setLong(3, entry.authorId)
                stmt.setString(4, entry.authorName)
                stmt.setString(5, entry.coverUrl)
                stmt.setString(6, entry.workType)
                stmt.setLong(7, entry.visitedAt)
                stmt.setString(8, IllustPreviewPagesJson.encode(entry.previewPages))
                stmt.executeUpdate()
            }
        }
    }

    override fun listRecent(limit: Int): List<BrowseHistoryEntry> {
        val list = mutableListOf<BrowseHistoryEntry>()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT * FROM browse_history ORDER BY visited_at DESC LIMIT ?;").use { stmt ->
                stmt.setInt(1, limit)
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        BrowseHistoryEntry(
                            workId = rs.getLong("work_id"),
                            title = rs.getString("title"),
                            authorId = rs.getLong("author_id"),
                            authorName = rs.getString("author_name"),
                            coverUrl = rs.getString("cover_url"),
                            workType = rs.getString("work_type"),
                            visitedAt = rs.getLong("visited_at"),
                            previewPages = IllustPreviewPagesJson.decode(rs.getString("preview_pages_json"))
                        )
                    )
                }
            }
        }
        return list
    }

    override fun clearAll() {
        PtiloDatabase.getConnection().use { conn ->
            conn.createStatement().use { it.execute("DELETE FROM browse_history;") }
        }
    }
}
