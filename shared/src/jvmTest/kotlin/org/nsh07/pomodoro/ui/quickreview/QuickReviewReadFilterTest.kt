package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickReviewReadFilterTest {
    @Test
    fun `default filtering resumes a partially read group at its first unseen page`() {
        val preferences = QuickReviewPreferences()
        val group = work()
        val cover = QuickReviewWorkState(1).withSeenPage(0)
        assertEquals(1, preferences.startImagePage(group, cover))
        assertEquals(1, preferences.startImagePage(group, cover.withSeenPage(2)))
        assertEquals(1, preferences.startImagePage(group.copy(isBookmarked = true), null))
        assertNull(preferences.startImagePage(group.copy(pageCount = 1), cover))
        assertNull(preferences.startImagePage(group, cover.withSeenPage(1).withSeenPage(2)))
        assertNull(preferences.startImagePage(group, QuickReviewWorkState(1, status = QuickReviewReadState.READ)))
    }

    @Test
    fun `excluding cover read groups still allows works whose cover has not been seen`() {
        val preferences = QuickReviewPreferences(includePartialImages = false)
        assertNull(preferences.startImagePage(work(), QuickReviewWorkState(1).withSeenPage(0)))
        assertNull(preferences.startImagePage(work(isBookmarked = true), null))
        assertEquals(0, preferences.startImagePage(work(), QuickReviewWorkState(1).withSeenPage(2)))
        assertEquals(0, preferences.copy(filterRead = false).startImagePage(work(isBookmarked = true), null))
        assertNull(preferences.copy(filterRead = false).startImagePage(work(), QuickReviewWorkState(1, status = QuickReviewReadState.SKIPPED)))
    }

    @Test
    fun `filtering happens before the batch limit for local and remote sources`() = runBlocking {
        val seen = work(1, pageCount = 1)
        val unread = work(2)
        val marks = mapOf(seen.id to QuickReviewWorkState(seen.id).withSeenPage(0))
        val preferences = QuickReviewPreferences(source = QuickReviewSource.HISTORY, batchSize = 1)
        assertEquals(listOf(unread), preferences.batchItems(emptyList(), listOf(seen, unread), marks))
        assertEquals(listOf(unread), collectUnseenFollowing(1, marks, preferences) { cursor ->
            if (cursor == null) PagedResult(listOf(seen), "next") else PagedResult(listOf(unread), null)
        })
        val bookmarkGroup = unread.copy(isBookmarked = true)
        assertEquals(listOf(bookmarkGroup), collectReviewBookmarks(1, { preferences.acceptsImage(it, marks[it.id]) }) { cursor ->
            if (cursor == null) PagedResult(listOf(seen), "?max_bookmark_id=2") else PagedResult(listOf(bookmarkGroup), null)
        })
    }

    @Test
    fun `novel visits with the same ID as an image remain independent across restart and undo`() {
        val directory = createTempDirectory("ptilo-read-marks").toFile()
        val fs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun defaultConfigDir() = directory.absolutePath
        }
        try {
            val store = QuickReviewStore(fs)
            val media = QuickReviewMedia.NOVELS
            val novel = NovelSummaryDto(1, "Novel", 1, "Author", 5000, 0, false, tags = emptyList(), coverUrl = "cover")
            val preferences = QuickReviewPreferences(media = media, includePartialImages = false)
            store.savePreferences(1, preferences)
            store.startNovelBatch(1, listOf(novel, novel.copy(id = 2)))
            store.saveViewport(1, 1, 0, 0)
            val undo = store.markRead(1, novel.id, media = media)
            assertTrue(store.recordSeenPage(1, novel.id, 0, media))
            assertFalse(store.recordSeenPage(1, novel.id, 0, media))
            assertTrue(store.undo(undo))
            val reopened = QuickReviewStore(fs)
            assertEquals(preferences, reopened.preferences(1))
            assertEquals(setOf(0), reopened.marks(1, media)[novel.id]?.seenPages)
            assertEquals(QuickReviewReadState.UNREAD, reopened.state(1, novel.id).status)
            assertTrue(reopened.marks(2, media).isEmpty())
            assertFalse(preferences.acceptsNovel(novel, reopened.marks(1, media)[novel.id]))
            assertFalse(preferences.acceptsNovel(novel.copy(isBookmarked = true), null))
            assertTrue(preferences.copy(filterRead = false).acceptsNovel(novel, reopened.marks(1, media)[novel.id]))
            val batch = assertNotNull(reopened.currentBatch(1))
            assertEquals(media, batch.media)
            assertEquals(listOf(novel, novel.copy(id = 2)), batch.novels)
            assertEquals(listOf(1L, 2L), batch.displayWorks.map { it.id })
            assertEquals(1, batch.currentIndex)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun work(id: Long = 1, pageCount: Int = 3, isBookmarked: Boolean = false) = IllustSummaryDto(
        id = id, title = "Artwork", authorId = 1, authorName = "Author", width = 600, height = 800,
        pageCount = pageCount, totalBookmarks = 0, totalViews = 0, isBookmarked = isBookmarked,
        isAi = false, isR18 = false, tags = emptyList(), previewUrl = "cover"
    )
}
