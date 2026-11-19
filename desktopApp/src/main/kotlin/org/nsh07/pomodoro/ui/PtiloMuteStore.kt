package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.infrastructure.storage.PtiloDatabase
import java.sql.ResultSet

/**
 * 屏蔽规则原因
 */
sealed class MuteReason {
    abstract val description: String

    data class TagMuted(val tag: String) : MuteReason() {
        override val description: String = "标签「$tag」"
    }

    data class UserMuted(val userId: Long, val userName: String) : MuteReason() {
        override val description: String = "画师「$userName」(UID: $userId)"
    }

    data class WorkMuted(val workId: Long, val title: String) : MuteReason() {
        override val description: String = "作品「${title.ifBlank { "ID: $workId" }}」"
    }
}

data class MutedTag(
    val tag: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class MutedUser(
    val userId: Long,
    val userName: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class MutedWork(
    val workId: Long,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Ptilo 统一屏蔽管理中心（Mute Store）：
 * - 基于 ~/.ptilo/ptilo.db SQLite 持久化
 * - 内存保持实时 StateFlow，毫秒级响应瀑布流卡片屏蔽判定
 * - 支持标签屏蔽、画师屏蔽、作品屏蔽
 */
object PtiloMuteStore {
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _mutedTags = MutableStateFlow<List<MutedTag>>(emptyList())
    val mutedTags: StateFlow<List<MutedTag>> = _mutedTags.asStateFlow()

    private val _mutedUsers = MutableStateFlow<List<MutedUser>>(emptyList())
    val mutedUsers: StateFlow<List<MutedUser>> = _mutedUsers.asStateFlow()

    private val _mutedWorks = MutableStateFlow<List<MutedWork>>(emptyList())
    val mutedWorks: StateFlow<List<MutedWork>> = _mutedWorks.asStateFlow()

    init {
        initTablesAndLoad()
    }

    private fun initTablesAndLoad() {
        try {
            PtiloDatabase.getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute(
                        """
                        CREATE TABLE IF NOT EXISTS muted_tags (
                            tag TEXT PRIMARY KEY,
                            created_at INTEGER NOT NULL
                        );
                        """.trimIndent()
                    )
                    stmt.execute(
                        """
                        CREATE TABLE IF NOT EXISTS muted_users (
                            user_id INTEGER PRIMARY KEY,
                            user_name TEXT NOT NULL,
                            created_at INTEGER NOT NULL
                        );
                        """.trimIndent()
                    )
                    stmt.execute(
                        """
                        CREATE TABLE IF NOT EXISTS muted_works (
                            work_id INTEGER PRIMARY KEY,
                            title TEXT NOT NULL,
                            created_at INTEGER NOT NULL
                        );
                        """.trimIndent()
                    )
                }
            }
            reloadAll()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun reloadAll() {
        try {
            PtiloDatabase.getConnection().use { conn ->
                val tags = mutableListOf<MutedTag>()
                conn.createStatement().use { stmt ->
                    val rs: ResultSet = stmt.executeQuery("SELECT tag, created_at FROM muted_tags ORDER BY created_at DESC")
                    while (rs.next()) {
                        tags.add(MutedTag(rs.getString("tag"), rs.getLong("created_at")))
                    }
                }
                _mutedTags.value = tags

                val users = mutableListOf<MutedUser>()
                conn.createStatement().use { stmt ->
                    val rs: ResultSet = stmt.executeQuery("SELECT user_id, user_name, created_at FROM muted_users ORDER BY created_at DESC")
                    while (rs.next()) {
                        users.add(MutedUser(rs.getLong("user_id"), rs.getString("user_name"), rs.getLong("created_at")))
                    }
                }
                _mutedUsers.value = users

                val works = mutableListOf<MutedWork>()
                conn.createStatement().use { stmt ->
                    val rs: ResultSet = stmt.executeQuery("SELECT work_id, title, created_at FROM muted_works ORDER BY created_at DESC")
                    while (rs.next()) {
                        works.add(MutedWork(rs.getLong("work_id"), rs.getString("title"), rs.getLong("created_at")))
                    }
                }
                _mutedWorks.value = works
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isTagMuted(tag: String): Boolean {
        val trimmed = tag.trim().lowercase()
        return _mutedTags.value.any { it.tag.trim().lowercase() == trimmed }
    }

    fun isUserMuted(userId: Long): Boolean {
        return _mutedUsers.value.any { it.userId == userId }
    }

    fun isWorkMuted(workId: Long): Boolean {
        return _mutedWorks.value.any { it.workId == workId }
    }

    /**
     * 判定插画是否命中屏蔽规则
     */
    fun checkMuteReason(illust: IllustSummaryDto): MuteReason? {
        if (isWorkMuted(illust.id)) {
            val title = _mutedWorks.value.find { it.workId == illust.id }?.title ?: illust.title
            return MuteReason.WorkMuted(illust.id, title)
        }
        if (isUserMuted(illust.authorId)) {
            val name = _mutedUsers.value.find { it.userId == illust.authorId }?.userName ?: illust.authorName
            return MuteReason.UserMuted(illust.authorId, name)
        }
        for (tag in illust.tags) {
            if (isTagMuted(tag)) {
                return MuteReason.TagMuted(tag)
            }
        }
        return null
    }

    fun muteTag(tag: String) {
        val cleanTag = tag.trim()
        if (cleanTag.isBlank()) return
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "INSERT OR REPLACE INTO muted_tags (tag, created_at) VALUES (?, ?)"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setString(1, cleanTag)
                        pstmt.setLong(2, System.currentTimeMillis())
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun unmuteTag(tag: String) {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "DELETE FROM muted_tags WHERE LOWER(TRIM(tag)) = LOWER(TRIM(?))"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setString(1, tag)
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun muteUser(userId: Long, userName: String) {
        if (userId <= 0) return
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "INSERT OR REPLACE INTO muted_users (user_id, user_name, created_at) VALUES (?, ?, ?)"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setLong(1, userId)
                        pstmt.setString(2, userName.ifBlank { "User #$userId" })
                        pstmt.setLong(3, System.currentTimeMillis())
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun unmuteUser(userId: Long) {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "DELETE FROM muted_users WHERE user_id = ?"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setLong(1, userId)
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun muteWork(workId: Long, title: String) {
        if (workId <= 0) return
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "INSERT OR REPLACE INTO muted_works (work_id, title, created_at) VALUES (?, ?, ?)"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setLong(1, workId)
                        pstmt.setString(2, title.ifBlank { "Work #$workId" })
                        pstmt.setLong(3, System.currentTimeMillis())
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun unmuteWork(workId: Long) {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "DELETE FROM muted_works WHERE work_id = ?"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setLong(1, workId)
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearAllTags() {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    conn.createStatement().use { it.execute("DELETE FROM muted_tags") }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearAllUsers() {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    conn.createStatement().use { it.execute("DELETE FROM muted_users") }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun clearAllWorks() {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    conn.createStatement().use { it.execute("DELETE FROM muted_works") }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
