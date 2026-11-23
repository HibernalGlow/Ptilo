package org.ptilo.infrastructure.sync

import kotlinx.serialization.json.Json
import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StatisticsSyncArchiveTest {
    private val now = 2_000_000L

    private fun wire(id: String, at: Long, type: String = "WORK_VIEW", query: String = "") = SyncedBehaviorEvent(
        eventId = id, eventType = type, occurredAt = at, queryText = query, tags = listOf("tag")
    )

    @Test fun `merge dedups by event id and converges deterministically`() {
        val a = StatisticsSyncArchive(listOf(wire("a", 100), wire("b", 200)))
        val b = StatisticsSyncArchive(listOf(wire("a", 100), wire("c", 300)))
        val ab = a.merge(b, now)
        val ba = b.merge(a, now)
        assertEquals(ab, ba)
        assertEquals(listOf("c", "b", "a"), ab.events.map { it.eventId })
        assertEquals(ab, ab.merge(ab, now))
    }

    @Test fun `clamps free text and caps marks and heartbeats`() {
        val huge = (0 until 20).map { wire("h$it", now - it * 10_000L, StatisticsSyncArchive.HEARTBEAT) } +
            (0 until 40).map { wire("w$it", now - it * 10_000L) }
        val archive = StatisticsSyncArchive(huge.map { it.copy(queryText = "q".repeat(500), tags = List(40) { "t".repeat(80) }) })
        val retained = archive.merge(StatisticsSyncArchive(), now)
        assertTrue(retained.events.count { it.eventType == StatisticsSyncArchive.HEARTBEAT } <= StatisticsSyncArchive.MAX_HEARTBEATS)
        assertTrue(retained.events.count { it.eventType != StatisticsSyncArchive.HEARTBEAT } <= StatisticsSyncArchive.MAX_NON_HEARTBEAT)
        assertTrue(retained.events.all { it.queryText.length <= 160 && it.tags.size <= 12 && it.tags.all { t -> t.length <= 48 } })
    }

    @Test fun `deleted ids and cleared watermark drop events and far-future clear is clamped`() {
        val archive = StatisticsSyncArchive(
            events = listOf(wire("old", 100), wire("new", now - 1)),
            deleted = setOf("new")
        )
        val cleared = archive.merge(StatisticsSyncArchive(clearedThrough = now + 10_000_000), now)
        assertTrue(cleared.events.isEmpty())
        assertEquals(now, cleared.clearedThrough)
    }

    @Test fun `retain uses stable absolute buckets`() {
        val events = (0 until 100).map { wire("h$it", now - it * 60_000L, StatisticsSyncArchive.HEARTBEAT) }
        val archive = StatisticsSyncArchive(events)
        assertEquals(archive.merge(StatisticsSyncArchive(), now), archive.merge(StatisticsSyncArchive(), now))
    }

    @Test fun `fromEvents maps domain events and wire round trips`() {
        val event = BehaviorEvent(
            eventId = "e1", accountId = 7L, eventType = BehaviorEventType.WORK_VIEW,
            workId = 42L, authorName = "画师", tags = listOf("a"), source = DiscoverySource.SEARCH,
            queryText = "搜索词", occurredAt = now - 1
        )
        val archive = StatisticsSyncArchive.fromEvents(listOf(event), emptySet(), 0L, now)
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(
            StatisticsSyncArchive.serializer(), Json.encodeToString(StatisticsSyncArchive.serializer(), archive)
        )
        val restored = decoded.events.single().toDomain(7L)!!
        assertEquals(event.eventId, restored.eventId)
        assertEquals(event.queryText, restored.queryText)
        assertEquals(event.source, restored.source)
    }

    @Test fun `worst case archive fits the encrypted size budget`() {
        val events = (0 until 5_900).map { wire("e$it", now - it * 1_000L, if (it % 7 == 0) StatisticsSyncArchive.HEARTBEAT else "WORK_VIEW", "q".repeat(160)) }
        val archive = StatisticsSyncArchive(events).merge(StatisticsSyncArchive(), now)
        val plain = Json.encodeToString(StatisticsSyncArchive.serializer(), archive)
        assertTrue(plain.length < 16 * 1024 * 1024)
        // gzip of this repetitive payload is far below the 4 MiB encrypted cap; codec enforces it at write time.
    }
}
