package org.ptilo.infrastructure.storage

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import org.ptilo.core.domain.statistics.StatisticsRepository
import java.sql.PreparedStatement

class SqliteStatisticsRepository : StatisticsRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override fun recordEvent(event: BehaviorEvent) {
        recordEvents(listOf(event))
    }

    override fun recordEvents(events: List<BehaviorEvent>) {
        if (events.isEmpty()) return
        PtiloDatabase.getConnection().use { conn ->
            conn.autoCommit = false
            try {
                conn.prepareStatement(
                    """
                    INSERT OR IGNORE INTO behavior_events (
                        event_id, account_id, event_type, work_id, work_type,
                        author_id, author_name, tags_json, source, query_text,
                        page_count, file_format, file_bytes, duration_ms,
                        is_r18, is_ai, session_id, occurred_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                ).use { ps ->
                    for (event in events) {
                        bindEvent(ps, event)
                        ps.addBatch()
                    }
                    ps.executeBatch()
                }
                conn.commit()
            } catch (error: Throwable) {
                conn.rollback()
                throw error
            } finally {
                conn.autoCommit = true
            }
        }
    }

    override fun listEvents(
        accountId: Long,
        fromEpochMs: Long?,
        toEpochMs: Long?,
        limit: Int,
        offset: Int
    ): List<BehaviorEvent> {
        val sql = buildString {
            append("SELECT * FROM behavior_events WHERE account_id = ?")
            if (fromEpochMs != null) append(" AND occurred_at >= ?")
            if (toEpochMs != null) append(" AND occurred_at <= ?")
            append(" ORDER BY occurred_at DESC LIMIT ? OFFSET ?")
        }
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement(sql).use { ps ->
                var idx = 1
                ps.setLong(idx++, accountId)
                if (fromEpochMs != null) ps.setLong(idx++, fromEpochMs)
                if (toEpochMs != null) ps.setLong(idx++, toEpochMs)
                ps.setInt(idx++, limit)
                ps.setInt(idx, offset)
                ps.executeQuery().use { rs ->
                    val list = mutableListOf<BehaviorEvent>()
                    while (rs.next()) {
                        val tagsRaw = rs.getString("tags_json").orEmpty()
                        val tags = runCatching { json.decodeFromString<List<String>>(tagsRaw) }.getOrDefault(emptyList())
                        val eventType = BehaviorEventType.entries.find { it.name == rs.getString("event_type") }
                            ?: BehaviorEventType.WORK_VIEW
                        val source = DiscoverySource.entries.find { it.name == rs.getString("source") }
                            ?: DiscoverySource.UNKNOWN
                        list.add(
                            BehaviorEvent(
                                eventId = rs.getString("event_id"),
                                accountId = rs.getLong("account_id"),
                                eventType = eventType,
                                workId = rs.getLong("work_id"),
                                workType = rs.getString("work_type").orEmpty(),
                                authorId = rs.getLong("author_id"),
                                authorName = rs.getString("author_name").orEmpty(),
                                tags = tags,
                                source = source,
                                queryText = rs.getString("query_text").orEmpty(),
                                pageCount = rs.getInt("page_count"),
                                fileFormat = rs.getString("file_format").orEmpty(),
                                fileBytes = rs.getLong("file_bytes"),
                                durationMs = rs.getLong("duration_ms"),
                                isR18 = rs.getInt("is_r18") != 0,
                                isAi = rs.getInt("is_ai") != 0,
                                sessionId = rs.getString("session_id").orEmpty(),
                                occurredAt = rs.getLong("occurred_at")
                            )
                        )
                    }
                    return list
                }
            }
        }
    }

    override fun countEvents(accountId: Long): Int {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT COUNT(*) FROM behavior_events WHERE account_id = ?").use { ps ->
                ps.setLong(1, accountId)
                ps.executeQuery().use { rs ->
                    return if (rs.next()) rs.getInt(1) else 0
                }
            }
        }
    }

    private fun raiseClear(accountId: Long, value: Long) {
        val key = "statistics_cleared_through_$accountId"
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT pref_value FROM app_preferences WHERE pref_key = ?").use { ps ->
                ps.setString(1, key)
                ps.executeQuery().use { rs ->
                    val old = if (rs.next()) rs.getString(1).toLongOrNull() ?: 0L else 0L
                    if (value <= old) return
                }
            }
            conn.prepareStatement("INSERT OR REPLACE INTO app_preferences(pref_key, pref_value, updated_at) VALUES(?, ?, ?)").use { ps ->
                ps.setString(1, key)
                ps.setString(2, value.toString())
                ps.setLong(3, System.currentTimeMillis())
                ps.executeUpdate()
            }
        }
    }

    override fun statisticsClearedThrough(accountId: Long): Long {
        PtiloDatabase.getConnection().use { conn ->
            conn.prepareStatement("SELECT pref_value FROM app_preferences WHERE pref_key = ?").use { ps ->
                ps.setString(1, "statistics_cleared_through_$accountId")
                ps.executeQuery().use { rs -> return if (rs.next()) rs.getString(1).toLongOrNull() ?: 0L else 0L }
            }
        }
    }

    override fun deleteEventsOlderThan(accountId: Long, cutoffEpochMs: Long): Int {
        PtiloDatabase.getConnection().use { conn ->
            val deleted = conn.prepareStatement("DELETE FROM behavior_events WHERE account_id = ? AND occurred_at < ?").use { ps ->
                ps.setLong(1, accountId)
                ps.setLong(2, cutoffEpochMs)
                ps.executeUpdate()
            }
            raiseClear(accountId, cutoffEpochMs)
            return deleted
        }
    }

    override fun clearEvents(accountId: Long): Int {
        PtiloDatabase.getConnection().use { conn ->
            val deleted = conn.prepareStatement("DELETE FROM behavior_events WHERE account_id = ?").use { ps ->
                ps.setLong(1, accountId)
                ps.executeUpdate()
            }
            raiseClear(accountId, System.currentTimeMillis())
            return deleted
        }
    }

    private fun bindEvent(ps: PreparedStatement, event: BehaviorEvent) {
        ps.setString(1, event.eventId)
        ps.setLong(2, event.accountId)
        ps.setString(3, event.eventType.name)
        ps.setLong(4, event.workId)
        ps.setString(5, event.workType)
        ps.setLong(6, event.authorId)
        ps.setString(7, event.authorName)
        ps.setString(8, json.encodeToString(event.tags))
        ps.setString(9, event.source.name)
        ps.setString(10, event.queryText)
        ps.setInt(11, event.pageCount)
        ps.setString(12, event.fileFormat)
        ps.setLong(13, event.fileBytes)
        ps.setLong(14, event.durationMs)
        ps.setInt(15, if (event.isR18) 1 else 0)
        ps.setInt(16, if (event.isAi) 1 else 0)
        ps.setString(17, event.sessionId)
        ps.setLong(18, event.occurredAt)
    }
}
