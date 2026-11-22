package org.ptilo.infrastructure.sync

import org.ptilo.core.domain.reader.ReaderAnchor
import org.ptilo.core.domain.reader.ReaderMark
import org.ptilo.core.domain.reader.ReaderPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReaderSyncArchiveTest {
    private fun mark(id: String, note: String = "") = ReaderMark(id, ReaderAnchor(1), 2, "quote", note)

    @Test fun `progress is last-write-wins per novel and deterministic`() {
        val a = ReaderSyncArchive(
            listOf(SyncedReaderProgress(1, ReaderAnchor(10), ReadingStamp(5, "a")), SyncedReaderProgress(3, ReaderAnchor(1), ReadingStamp(2, "a")))
        )
        val b = ReaderSyncArchive(
            listOf(SyncedReaderProgress(1, ReaderAnchor(20), ReadingStamp(7, "b")), SyncedReaderProgress(2, ReaderAnchor(4), ReadingStamp(3, "b")))
        )
        val merged = a.merge(b)
        assertEquals(listOf(1L, 2L, 3L), merged.progress.map { it.novelId })
        assertEquals(20, merged.progress.first { it.novelId == 1L }.anchor.offset)
        assertEquals(a.merge(b), b.merge(a))
    }

    @Test fun `marks union by id with newest source winning on collision`() {
        val older = ReaderSyncArchive(marks = listOf(SyncedReaderMarks(1, listOf(mark("x", "old"), mark("onlyOld")), ReadingStamp(3, "a"))))
        val newer = ReaderSyncArchive(marks = listOf(SyncedReaderMarks(1, listOf(mark("x", "new")), ReadingStamp(9, "b"))))
        val merged = newer.merge(older)
        val marks = merged.marks.single().marks
        assertEquals(setOf("x", "onlyOld"), marks.map { it.id }.toSet())
        assertEquals("new", marks.first { it.id == "x" }.note)
    }

    @Test fun `preferences are last-write-wins and values are capped`() {
        val a = ReaderSyncArchive(preferences = ReaderPreferences(fontSize = 18f), preferencesVersion = ReadingStamp(4, "a"))
        val b = ReaderSyncArchive(preferences = ReaderPreferences(fontSize = 26f), preferencesVersion = ReadingStamp(8, "b"))
        assertEquals(26f, a.merge(b).preferences?.fontSize)
        assertEquals(8L, a.merge(b).preferencesVersion.tick)

        val huge = ReaderSyncArchive(marks = listOf(SyncedReaderMarks(1, listOf(mark("x", "n".repeat(5000))), ReadingStamp(1))))
        val clamped = huge.merge(ReaderSyncArchive())
        assertEquals(ReaderSyncArchive.MAX_NOTE, clamped.marks.single().marks.single().note.length)
        assertTrue(clamped.marks.single().marks.single().note.length <= ReaderSyncArchive.MAX_NOTE)
    }

    @Test fun `empty archive is neutral`() {
        val state = ReaderSyncArchive(
            listOf(SyncedReaderProgress(1, ReaderAnchor(3), ReadingStamp(2))),
            listOf(SyncedReaderMarks(1, listOf(mark("x")), ReadingStamp(2))),
            ReaderPreferences(), ReadingStamp(2)
        )
        assertEquals(state, state.merge(ReaderSyncArchive()))
    }
}
