package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.BookmarkStateRepository

/**
 * Desktop/CLI 的收藏态快照存储，与 Android Room 版语义一致：按账号隔离，只保存明确结论。
 */
class SqliteBookmarkStateRepository : BookmarkStateRepository {

    override fun get(accountId: Long, illustId: Long): Boolean? {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(
                "SELECT bookmarked FROM bookmark_states WHERE account_id = ? AND illust_id = ? LIMIT 1;"
            ).use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setLong(2, illustId)
                val rs = stmt.executeQuery()
                if (rs.next()) return rs.getInt("bookmarked") == 1
            }
        }
        return null
    }

    override fun list(accountId: Long): Map<Long, Boolean> {
        val result = mutableMapOf<Long, Boolean>()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT illust_id, bookmarked FROM bookmark_states WHERE account_id = ?;").use { stmt ->
                stmt.setLong(1, accountId)
                val rs = stmt.executeQuery()
                while (rs.next()) result[rs.getLong("illust_id")] = rs.getInt("bookmarked") == 1
            }
        }
        return result
    }

    override fun set(accountId: Long, illustId: Long, bookmarked: Boolean) {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(
                """
                    INSERT INTO bookmark_states (account_id, illust_id, bookmarked, updated_at)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT(account_id, illust_id) DO UPDATE SET
                        bookmarked = excluded.bookmarked,
                        updated_at = excluded.updated_at;
                """.trimIndent()
            ).use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setLong(2, illustId)
                stmt.setInt(3, if (bookmarked) 1 else 0)
                stmt.setLong(4, System.currentTimeMillis())
                stmt.executeUpdate()
            }
        }
    }

    override fun remove(accountId: Long, illustId: Long): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement(
                "DELETE FROM bookmark_states WHERE account_id = ? AND illust_id = ?;"
            ).use { stmt ->
                stmt.setLong(1, accountId)
                stmt.setLong(2, illustId)
                stmt.executeUpdate() > 0
            }
        }
    }

    override fun clearAccount(accountId: Long) {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("DELETE FROM bookmark_states WHERE account_id = ?;").use { stmt ->
                stmt.setLong(1, accountId)
                stmt.executeUpdate()
            }
        }
    }
}
