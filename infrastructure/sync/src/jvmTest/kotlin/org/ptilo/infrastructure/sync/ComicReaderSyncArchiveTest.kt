package org.ptilo.infrastructure.sync

import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.reader.ComicReaderBookmark
import org.ptilo.core.domain.reader.ComicReaderPreferences
import org.ptilo.core.domain.reader.ComicReaderProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ComicReaderSyncArchiveTest {

    @Test
    fun mergePrefersNewerProgressAndPreferences() {
        val local = ComicReaderSyncArchive(
            progress = listOf(
                SyncedComicProgress(
                    illustId = 1001L,
                    progress = ComicReaderProgress(pageIndex = 3, totalPages = 12, updatedAt = 1000L),
                    version = ReadingStamp(tick = 1000L, device = "dev-a")
                )
            ),
            bookmarks = listOf(
                SyncedComicBookmarks(
                    illustId = 1001L,
                    bookmarks = listOf(
                        ComicReaderBookmark(id = "bm-1", illustId = 1001L, pageIndex = 2, totalPages = 12, note = "old")
                    ),
                    version = ReadingStamp(tick = 1000L, device = "dev-a")
                )
            ),
            preferences = ComicReaderPreferences(readingMode = "Paged", pageDirection = "LTR"),
            preferencesVersion = ReadingStamp(tick = 1000L, device = "dev-a")
        )

        val remote = ComicReaderSyncArchive(
            progress = listOf(
                SyncedComicProgress(
                    illustId = 1001L,
                    progress = ComicReaderProgress(pageIndex = 8, totalPages = 12, updatedAt = 2000L),
                    version = ReadingStamp(tick = 2000L, device = "dev-b")
                ),
                SyncedComicProgress(
                    illustId = 2002L,
                    progress = ComicReaderProgress(pageIndex = 1, totalPages = 5, updatedAt = 1500L),
                    version = ReadingStamp(tick = 1500L, device = "dev-b")
                )
            ),
            bookmarks = listOf(
                SyncedComicBookmarks(
                    illustId = 1001L,
                    bookmarks = listOf(
                        ComicReaderBookmark(id = "bm-1", illustId = 1001L, pageIndex = 2, totalPages = 12, note = "old"),
                        ComicReaderBookmark(id = "bm-2", illustId = 1001L, pageIndex = 8, totalPages = 12, note = "new")
                    ),
                    version = ReadingStamp(tick = 2000L, device = "dev-b")
                )
            ),
            preferences = ComicReaderPreferences(readingMode = "Webtoon", pageDirection = "RTL"),
            preferencesVersion = ReadingStamp(tick = 2000L, device = "dev-b")
        )

        val merged = local.merge(remote)
        assertEquals(2, merged.progress.size)
        assertEquals(8, merged.progress.first { it.illustId == 1001L }.progress.pageIndex)
        assertEquals(1, merged.progress.first { it.illustId == 2002L }.progress.pageIndex)
        assertEquals(2, merged.bookmarks.single { it.illustId == 1001L }.bookmarks.size)
        assertEquals("Webtoon", merged.preferences?.readingMode)
        assertEquals("RTL", merged.preferences?.pageDirection)
    }

    @Test
    fun syncEnvelopeMergesComicReaderArchives() {
        val envA = PtiloSyncEnvelope(
            exportedAt = 100L,
            comicReaderArchive = ComicReaderSyncArchive(
                progress = listOf(
                    SyncedComicProgress(101L, ComicReaderProgress(2, 10, 100L), ReadingStamp(100L, "a"))
                )
            )
        )
        val envB = PtiloSyncEnvelope(
            exportedAt = 200L,
            comicReaderArchive = ComicReaderSyncArchive(
                progress = listOf(
                    SyncedComicProgress(202L, ComicReaderProgress(4, 8, 200L), ReadingStamp(200L, "b"))
                )
            )
        )
        val merged = PtiloSyncMergeEngine.merge(envA, envB, SyncConflictPolicy.MERGE_THREE_WAY, nowMs = 300L)
        val comic = merged.comicReaderArchive
        assertNotNull(comic)
        assertEquals(setOf(101L, 202L), comic.progress.map { it.illustId }.toSet())
    }
}
