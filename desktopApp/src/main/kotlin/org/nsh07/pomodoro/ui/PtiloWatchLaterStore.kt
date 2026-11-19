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
 * 稍后再看 (Watch Later) 本地离线存储中心：
 * - 纯本地 SQLite 存储，不向 Pixiv 发起公开/私密收藏
 * - 用户随时暂存心仪插画，支持离线回溯、标签聚合与批量下载
 */
object PtiloWatchLaterStore {
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _items = MutableStateFlow<List<IllustSummaryDto>>(emptyList())
    val items: StateFlow<List<IllustSummaryDto>> = _items.asStateFlow()

    init {
        initTableAndLoad()
    }

    private fun initTableAndLoad() {
        try {
            PtiloDatabase.getConnection().use { conn ->
                conn.createStatement().use { stmt ->
                    stmt.execute(
                        """
                        CREATE TABLE IF NOT EXISTS watch_later (
                            work_id INTEGER PRIMARY KEY,
                            title TEXT NOT NULL,
                            author_id INTEGER NOT NULL,
                            author_name TEXT NOT NULL,
                            cover_url TEXT NOT NULL,
                            work_type TEXT NOT NULL DEFAULT 'illust',
                            width INTEGER NOT NULL DEFAULT 0,
                            height INTEGER NOT NULL DEFAULT 0,
                            page_count INTEGER NOT NULL DEFAULT 1,
                            total_bookmarks INTEGER NOT NULL DEFAULT 0,
                            total_views INTEGER NOT NULL DEFAULT 0,
                            is_bookmarked INTEGER NOT NULL DEFAULT 0,
                            is_ai INTEGER NOT NULL DEFAULT 0,
                            is_r18 INTEGER NOT NULL DEFAULT 0,
                            tags TEXT NOT NULL DEFAULT '',
                            series_id INTEGER,
                            series_title TEXT,
                            added_at INTEGER NOT NULL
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
                val list = mutableListOf<IllustSummaryDto>()
                conn.createStatement().use { stmt ->
                    val sql = "SELECT * FROM watch_later ORDER BY added_at DESC"
                    val rs: ResultSet = stmt.executeQuery(sql)
                    while (rs.next()) {
                        val tagsRaw = rs.getString("tags") ?: ""
                        val tagsList = if (tagsRaw.isNotBlank()) tagsRaw.split(",") else emptyList()
                        val seriesIdRaw = rs.getLong("series_id")
                        val seriesId = if (rs.wasNull() || seriesIdRaw <= 0) null else seriesIdRaw
                        val seriesTitle = rs.getString("series_title")

                        list.add(
                            IllustSummaryDto(
                                id = rs.getLong("work_id"),
                                title = rs.getString("title"),
                                authorId = rs.getLong("author_id"),
                                authorName = rs.getString("author_name"),
                                previewUrl = rs.getString("cover_url"),
                                width = rs.getInt("width"),
                                height = rs.getInt("height"),
                                pageCount = rs.getInt("page_count"),
                                totalBookmarks = rs.getInt("total_bookmarks"),
                                totalViews = rs.getInt("total_views"),
                                isBookmarked = rs.getInt("is_bookmarked") == 1,
                                isAi = rs.getInt("is_ai") == 1,
                                isR18 = rs.getInt("is_r18") == 1,
                                tags = tagsList,
                                seriesId = seriesId,
                                seriesTitle = seriesTitle
                            )
                        )
                    }
                }
                _items.value = list
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isSaved(illustId: Long): Boolean {
        return _items.value.any { it.id == illustId }
    }

    fun add(illust: IllustSummaryDto) {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = """
                        INSERT OR REPLACE INTO watch_later (
                            work_id, title, author_id, author_name, cover_url,
                            width, height, page_count, total_bookmarks, total_views,
                            is_bookmarked, is_ai, is_r18, tags, series_id, series_title, added_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setLong(1, illust.id)
                        pstmt.setString(2, illust.title)
                        pstmt.setLong(3, illust.authorId)
                        pstmt.setString(4, illust.authorName)
                        pstmt.setString(5, illust.previewUrl)
                        pstmt.setInt(6, illust.width)
                        pstmt.setInt(7, illust.height)
                        pstmt.setInt(8, illust.pageCount)
                        pstmt.setInt(9, illust.totalBookmarks)
                        pstmt.setInt(10, illust.totalViews)
                        pstmt.setInt(11, if (illust.isBookmarked) 1 else 0)
                        pstmt.setInt(12, if (illust.isAi) 1 else 0)
                        pstmt.setInt(13, if (illust.isR18) 1 else 0)
                        pstmt.setString(14, illust.tags.joinToString(","))
                        if (illust.seriesId != null) pstmt.setLong(15, illust.seriesId!!) else pstmt.setNull(15, java.sql.Types.INTEGER)
                        pstmt.setString(16, illust.seriesTitle)
                        pstmt.setLong(17, System.currentTimeMillis())
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun remove(illustId: Long) {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    val sql = "DELETE FROM watch_later WHERE work_id = ?"
                    conn.prepareStatement(sql).use { pstmt ->
                        pstmt.setLong(1, illustId)
                        pstmt.executeUpdate()
                    }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun toggle(illust: IllustSummaryDto) {
        if (isSaved(illust.id)) {
            remove(illust.id)
        } else {
            add(illust)
        }
    }

    fun clearAll() {
        scope.launch {
            try {
                PtiloDatabase.getConnection().use { conn ->
                    conn.createStatement().use { it.execute("DELETE FROM watch_later") }
                }
                reloadAll()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
