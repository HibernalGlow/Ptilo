package org.nsh07.pomodoro.ui.stats

import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import org.ptilo.core.domain.statistics.StatisticsRepository
import org.ptilo.infrastructure.sync.StatisticsSyncArchive
import org.ptilo.infrastructure.sync.SyncedBehaviorEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class FakeStatsRepository : StatisticsRepository {
    val events = mutableMapOf<String, BehaviorEvent>()
    private val clearMarks = mutableMapOf<Long, Long>()

    override fun recordEvent(event: BehaviorEvent) { events.putIfAbsent(event.eventId, event) }
    override fun recordEvents(events: List<BehaviorEvent>) = events.forEach(::recordEvent)
    override fun listEvents(accountId: Long, fromEpochMs: Long?, toEpochMs: Long?, limit: Int, offset: Int): List<BehaviorEvent> =
        events.values.filter { it.accountId == accountId && (fromEpochMs == null || it.occurredAt >= fromEpochMs) && (toEpochMs == null || it.occurredAt <= toEpochMs) }
            .sortedByDescending { it.occurredAt }.drop(offset).take(limit)
    override fun countEvents(accountId: Long): Int = events.values.count { it.accountId == accountId }
    override fun deleteEventsOlderThan(accountId: Long, cutoffEpochMs: Long): Int {
        val ids = events.filterValues { it.accountId == accountId && it.occurredAt < cutoffEpochMs }.keys.toList()
        ids.forEach { events.remove(it) }
        clearMarks[accountId] = maxOf(clearMarks[accountId] ?: 0L, cutoffEpochMs)
        return ids.size
    }
    override fun clearEvents(accountId: Long): Int {
        val ids = events.filterValues { it.accountId == accountId }.keys.toList()
        ids.forEach { events.remove(it) }
        clearMarks[accountId] = maxOf(clearMarks[accountId] ?: 0L, System.currentTimeMillis())
        return ids.size
    }
    override fun statisticsClearedThrough(accountId: Long): Long = clearMarks[accountId] ?: 0L
}

class StatisticsSyncAdapterTest {
    private val now = System.currentTimeMillis()

    private fun event(id: String, at: Long, type: BehaviorEventType = BehaviorEventType.WORK_VIEW) = BehaviorEvent(
        eventId = id, accountId = 7L, eventType = type, occurredAt = at, source = DiscoverySource.RECOMMENDED
    )

    @Test fun `import adds remote events without duplicating or deleting local ones`() {
        val repo = FakeStatsRepository()
        val localOnly = event("local-heartbeat", now - 10_000, BehaviorEventType.SESSION_HEARTBEAT)
        repo.recordEvents(listOf(event("shared", now - 20_000), localOnly))
        val remote = StatisticsSyncArchive(listOf(
            SyncedBehaviorEvent.from(event("shared", now - 20_000)),
            SyncedBehaviorEvent.from(event("remote", now - 30_000))
        ))
        val merged = StatisticsSyncAdapter(repo).mergeArchive(7L, remote, now)

        assertEquals(setOf("shared", "local-heartbeat", "remote"), repo.events.keys)
        assertEquals(3, merged.events.size)
        // Re-import is a no-op, not a duplicate.
        assertEquals(merged, StatisticsSyncAdapter(repo).mergeArchive(7L, remote, now))
    }

    @Test fun `local clear tombstone prevents stale remote events from resurrecting`() {
        val repo = FakeStatsRepository()
        repo.recordEvents(listOf(event("old", now - 100_000)))
        repo.deleteEventsOlderThan(7L, now - 50_000)
        val staleRemote = StatisticsSyncArchive(listOf(
            SyncedBehaviorEvent.from(event("old", now - 100_000)),
            SyncedBehaviorEvent.from(event("fresh", now - 1_000))
        ))
        val merged = StatisticsSyncAdapter(repo).mergeArchive(7L, staleRemote, now)
        assertEquals(setOf("fresh"), repo.events.keys)
        assertEquals(now - 50_000, merged.clearedThrough)
        assertTrue(repo.events.values.all { it.accountId == 7L })
    }

    @Test fun `remote clear watermark deletes local events below the cutoff`() {
        val repo = FakeStatsRepository()
        repo.recordEvents(listOf(event("old", now - 100_000), event("fresh", now - 1_000)))
        StatisticsSyncAdapter(repo).mergeArchive(
            7L, StatisticsSyncArchive(clearedThrough = now - 50_000), now
        )
        assertEquals(setOf("fresh"), repo.events.keys)
    }
}
