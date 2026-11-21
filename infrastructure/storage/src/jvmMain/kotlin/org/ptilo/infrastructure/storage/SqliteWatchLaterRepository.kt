package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.WatchLaterRepository

class SqliteWatchLaterRepository : WatchLaterRepository {

    override fun addWatchLater(entry: WatchLaterEntry) {
        val sql = """
            INSERT INTO watch_later (work_id, work_type, title, author_name, cover_url, added_at, preview_pages_json)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(work_id, work_type) DO UPDATE SET
                title = excluded.title,
                author_name = excluded.author_name,
                cover_url = excluded.cover_url,
                added_at = excluded.added_at,
                preview_pages_json = excluded.preview_pages_json;
        """.trimIndent()
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, entry.workId)
                stmt.setString(2, entry.workType)
                stmt.setString(3, entry.title)
                stmt.setString(4, entry.authorName)
                stmt.setString(5, entry.coverUrl)
                stmt.setLong(6, entry.addedAt)
                stmt.setString(7, IllustPreviewPagesJson.encode(entry.previewPages))
                stmt.executeUpdate()
            }
        }
    }

    override fun removeWatchLater(workId: Long, workType: String): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            return conn.prepareStatement("DELETE FROM watch_later WHERE work_id = ? AND work_type = ?;").use { stmt ->
                stmt.setLong(1, workId)
                stmt.setString(2, workType)
                stmt.executeUpdate() > 0
            }
        }
    }

    override fun listWatchLater(limit: Int, offset: Int): List<WatchLaterEntry> {
        val list = mutableListOf<WatchLaterEntry>()
        val sql = "SELECT work_id, work_type, title, author_name, cover_url, added_at, preview_pages_json FROM watch_later ORDER BY added_at DESC, rowid DESC LIMIT ? OFFSET ?;"
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { stmt ->
                stmt.setInt(1, limit)
                stmt.setInt(2, offset)
                val rs = stmt.executeQuery()
                while (rs.next()) {
                    list.add(
                        WatchLaterEntry(
                            workId = rs.getLong("work_id"),
                            workType = rs.getString("work_type"),
                            title = rs.getString("title"),
                            authorName = rs.getString("author_name"),
                            coverUrl = rs.getString("cover_url"),
                            addedAt = rs.getLong("added_at"),
                            previewPages = IllustPreviewPagesJson.decode(rs.getString("preview_pages_json"))
                        )
                    )
                }
            }
        }
        return list
    }

    override fun isWatchLater(workId: Long, workType: String): Boolean {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT 1 FROM watch_later WHERE work_id = ? AND work_type = ? LIMIT 1;").use { stmt ->
                stmt.setLong(1, workId)
                stmt.setString(2, workType)
                val rs = stmt.executeQuery()
                return rs.next()
            }
        }
    }

    override fun clearAll() {
        PtiloDatabase.getConnection().use { conn ->
            conn.createStatement().use { it.execute("DELETE FROM watch_later;") }
        }
    }
}
