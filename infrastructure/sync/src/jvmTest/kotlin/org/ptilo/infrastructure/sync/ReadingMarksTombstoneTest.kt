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
