package org.ptilo.infrastructure.sync

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReadingMarksTombstoneTest {
    private val image = ReadingWorkRef(ReadingWorkKind.IMAGE, 1)
    private val other = ReadingWorkRef(ReadingWorkKind.IMAGE, 2)
    private val novel = ReadingWorkRef(ReadingWorkKind.NOVEL, 1)

    private fun row(work: ReadingWorkRef, pages: Set<Int>, version: Long, decision: ReadingDecision? = null) = SeenWork(
        work, pages, decision?.let { ReadingDecisionVersion(it, ReadingStamp(version, "d")) }, ReadingStamp(version, "d")
    )

    @Test fun `reset watermark drops old rows but keeps newer ones and other work`() {
        val old = ReadingMarks(
            listOf(row(image, setOf(0, 1), 5), row(other, setOf(0), 5), row(novel, setOf(0), 5))
        )
        val reset = ReadingMarks(
            cleared = listOf(ReadingTombstone(image, ReadingStamp(10, "a")))
        )
        val merged = old.merge(reset)
        assertEquals(listOf(other, novel), merged.works.map { it.work })
        assertEquals(ReadingStamp(10, "a"), merged.cleared.single { it.work == image }.cleared)
        assertEquals(ReadingStamp(), merged.clearedThrough)

        val afterReset = ReadingMarks(listOf(row(image, setOf(0), 11, ReadingDecision.READ)))
        val withFresh = merged.merge(afterReset)
        assertEquals(setOf(image, other, novel), withFresh.works.map { it.work }.toSet())
        assertEquals(setOf(0), withFresh.works.single { it.work == image }.pages)
        assertEquals(ReadingDecision.READ, withFresh.works.single { it.work == image }.decision?.decision)
    }

    @Test fun `account watermark clears every work including those unknown to resetting device`() {
        val remote = ReadingMarks(
            listOf(row(image, setOf(0), 3), row(other, setOf(0), 40), row(novel, setOf(0), 5))
        )
        val reset = ReadingMarks(clearedThrough = ReadingStamp(20, "a"))
        val merged = remote.merge(reset)
        assertEquals(listOf(other), merged.works.map { it.work })
        assertEquals(ReadingStamp(20, "a"), merged.clearedThrough)
    }

    @Test fun `undated legacy rows survive when there is no reset`() {
        val legacy = ReadingMarks(listOf(SeenWork(image, setOf(0))))
        assertEquals(legacy, legacy.merge(ReadingMarks()))
    }

    @Test fun `merge is commutative idempotent and deterministic`() {
        val a = ReadingMarks(
            listOf(row(image, setOf(0), 5), row(other, setOf(2), 7)),
            listOf(ReadingTombstone(image, ReadingStamp(10, "a")))
        )
        val b = ReadingMarks(
            listOf(row(image, setOf(1), 4), row(novel, setOf(0), 6)),
            listOf(ReadingTombstone(other, ReadingStamp(8, "b")))
        )
        val ab = a.merge(b)
        assertEquals(ab, b.merge(a))
        assertEquals(ab, ab.merge(ab))
    }

    @Test fun `lastPage comes from the highest version row and is cleared by a tombstone`() {
        val old = ReadingMarks(listOf(row(image, setOf(0), 5).copy(lastPage = 2)))
        val newer = ReadingMarks(listOf(row(image, setOf(0), 9).copy(lastPage = 4)))
        assertEquals(4, old.merge(newer).works.single().lastPage)
        assertEquals(4, newer.merge(old).works.single().lastPage)

        val reset = ReadingMarks(cleared = listOf(ReadingTombstone(image, ReadingStamp(20, "a"))))
        assertTrue(reset.merge(ReadingMarks(listOf(row(image, setOf(0), 9).copy(lastPage = 4)))).works.isEmpty())
    }

    @Test fun `same millisecond edits are ordered by the logical counter`() {
        val first = ReadingStamp(100, "a").advance(100)
        val second = first.advance(100)
        val otherDevice = ReadingStamp(100, "b")
        assertTrue(second > first)
        // The counter outranks the device tie-break, so a second edit beats any same-tick first edit.
        assertTrue(second > otherDevice)
        assertEquals(100L, second.tick)
        assertEquals(1, first.counter)
        assertEquals(2, second.counter)
    }

    @Test fun `observing a remote stamp advances the local clock past it`() {
        val remote = ReadingStamp(500, "b", 3)
        val clock = ReadingStamp(100, "a").observe(remote).advance(120)
        assertTrue(clock > remote)
        assertEquals("a", clock.device)
        assertEquals(500L, clock.tick)
        assertEquals(4, clock.counter)
    }

    @Test fun `merge delta counts each winning side once per work`() {
        val local = ReadingMarks(listOf(row(image, setOf(0), 5), row(other, setOf(0), 3)))
        val remote = ReadingMarks(listOf(row(image, setOf(0), 4), row(novel, setOf(0), 7)))
        val delta = readingMergeDelta(local, remote)
        assertEquals(2, delta.localWins)
        assertEquals(1, delta.remoteWins)
    }

    @Test fun `missing new fields decode as defaults so old cloud files remain readable`() {
        val json = Json { ignoreUnknownKeys = true }
        val old = """{"works":[{"w":{"k":"i","i":1},"p":[0]}]}"""
        val decoded = json.decodeFromString(ReadingMarks.serializer(), old)
        assertEquals(setOf(0), decoded.works.single().pages)
        assertEquals(ReadingStamp(), decoded.works.single().version)
        assertEquals(emptyList<ReadingTombstone>(), decoded.cleared)
        assertEquals(ReadingStamp(), decoded.clearedThrough)
        assertTrue(decoded.works.single().pages.all { it >= 0 })
    }
}
