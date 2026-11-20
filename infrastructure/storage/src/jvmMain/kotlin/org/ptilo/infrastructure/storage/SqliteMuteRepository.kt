package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.MutedTag
import org.ptilo.core.domain.MutedUser
import org.ptilo.core.domain.MutedWork

class SqliteMuteRepository : MuteRepository {

    override fun addMuteTag(tag: String) {
        val cleanTag = tag.trim()
        if (cleanTag.isBlank()) return
        val sql = """
            INSERT INTO muted_tags (tag_name, created_at)
            VALUES (?, ?)
            ON CONFLICT(tag_name) DO UPDATE SET created_at = excluded.created_at;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, cleanTag)
                stmt.setLong(2, System.currentTimeMillis())
                stmt.executeUpdate()
            }
        }
    }

    override fun removeMuteTag(tag: String): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement("DELETE FROM muted_tags WHERE tag_name = ?;").use { stmt ->
                stmt.setString(1, tag.trim())
                stmt.executeUpdate() > 0
            }
        }
    }

    override fun getMutedTags(): List<MutedTag> {
        val list = mutableListOf<MutedTag>()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT tag_name, created_at FROM muted_tags ORDER BY created_at DESC;").use { stmt ->
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        MutedTag(
                            tagName = rs.getString("tag_name"),
                            createdAt = rs.getLong("created_at")
                        )
                    )
                }
            }
        }
        return list
    }

    override fun isTagMuted(tag: String): Boolean {
        val cleanTag = tag.trim()
        if (cleanTag.isBlank()) return false
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT 1 FROM muted_tags WHERE tag_name = ? LIMIT 1;").use { stmt ->
                stmt.setString(1, cleanTag)
                val rs = stmt.executeQuery()
                return rs.next()
            }
        }
    }

    override fun addMuteUser(userId: Long, userName: String) {
        val sql = """
            INSERT INTO muted_users (user_id, user_name, created_at)
            VALUES (?, ?, ?)
            ON CONFLICT(user_id) DO UPDATE SET
                user_name = excluded.user_name,
                created_at = excluded.created_at;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, userId)
                stmt.setString(2, userName.trim())
                stmt.setLong(3, System.currentTimeMillis())
                stmt.executeUpdate()
            }
        }
    }

    override fun removeMuteUser(userId: Long): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement("DELETE FROM muted_users WHERE user_id = ?;").use { stmt ->
                stmt.setLong(1, userId)
                stmt.executeUpdate() > 0
            }
        }
    }

    override fun getMutedUsers(): List<MutedUser> {
        val list = mutableListOf<MutedUser>()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT user_id, user_name, created_at FROM muted_users ORDER BY created_at DESC;").use { stmt ->
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        MutedUser(
                            userId = rs.getLong("user_id"),
                            userName = rs.getString("user_name"),
                            createdAt = rs.getLong("created_at")
                        )
                    )
                }
            }
        }
        return list
    }

    override fun isUserMuted(userId: Long): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT 1 FROM muted_users WHERE user_id = ? LIMIT 1;").use { stmt ->
                stmt.setLong(1, userId)
                val rs = stmt.executeQuery()
                return rs.next()
            }
        }
    }

    override fun addMuteWork(workId: Long, workType: String, title: String) {
        val sql = """
            INSERT INTO muted_works (work_id, work_type, title, created_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT(work_id, work_type) DO UPDATE SET
                title = excluded.title,
                created_at = excluded.created_at;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, workId)
                stmt.setString(2, workType)
                stmt.setString(3, title.trim())
                stmt.setLong(4, System.currentTimeMillis())
                stmt.executeUpdate()
            }
        }
    }

    override fun removeMuteWork(workId: Long, workType: String): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement("DELETE FROM muted_works WHERE work_id = ? AND work_type = ?;").use { stmt ->
                stmt.setLong(1, workId)
                stmt.setString(2, workType)
                stmt.executeUpdate() > 0
            }
        }
    }

    override fun getMutedWorks(workType: String?): List<MutedWork> {
        val list = mutableListOf<MutedWork>()
        val sql = if (workType.isNullOrBlank()) {
            "SELECT work_id, work_type, title, created_at FROM muted_works ORDER BY created_at DESC;"
        } else {
            "SELECT work_id, work_type, title, created_at FROM muted_works WHERE work_type = ? ORDER BY created_at DESC;"
        }
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                if (!workType.isNullOrBlank()) {
                    stmt.setString(1, workType)
                }
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        MutedWork(
                            workId = rs.getLong("work_id"),
                            workType = rs.getString("work_type"),
                            title = rs.getString("title"),
                            createdAt = rs.getLong("created_at")
                        )
                    )
                }
            }
        }
        return list
    }

    override fun isWorkMuted(workId: Long, workType: String): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT 1 FROM muted_works WHERE work_id = ? AND work_type = ? LIMIT 1;").use { stmt ->
                stmt.setLong(1, workId)
                stmt.setString(2, workType)
                val rs = stmt.executeQuery()
                return rs.next()
            }
        }
    }
}
