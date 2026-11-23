package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.infrastructure.sync.ReadingDecision
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickReviewResetTest {
    @Test
    fun `account reset survives reopen invalidates undo and does not reimport old views`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.importWorkViews(1, setOf(1, 2))
        store.recordSeenPage(1, 1, 2)
        val undo = store.markRead(1, 1)
        store.startBatch(1, listOf(work(1), work(2)))
        val generation = store.batchGeneration(1)
        store.resetReadState(1, QuickReviewResetScope.ACCOUNT)

        val reopened = QuickReviewStore(fs)
        assertNull(reopened.currentBatch(1))
        assertEquals(generation + 1, reopened.batchGeneration(1))
        assertEquals(QuickReviewReadState.UNREAD, reopened.state(1, 1).status)
        assertTrue(reopened.state(1, 1).seenPages.isEmpty())
        assertEquals(0, reopened.state(1, 1).lastPage)
        assertFalse(reopened.undo(undo))
        reopened.importWorkViews(1, setOf(1, 2, 3))
        assertTrue(reopened.hasImportedWorkViews(1))
        assertTrue(reopened.state(1, 2).seenPages.isEmpty())
        assertTrue(reopened.state(1, 3).seenPages.isEmpty())
        assertTrue(reopened.recordSeenPage(1, 1, 0))
        assertEquals(setOf(0), QuickReviewStore(fs).state(1, 1).seenPages)
    }

    @Test
    fun `reset produces mergeable tombstone metadata and re-stamps skipped`() = withDisk { fs ->
        val store = QuickReviewStore(fs, now = { 100 }, newId = { "dev" })
        store.recordSeenPage(1, 1, 0)
        store.markRead(1, 1)
        store.markSkipped(1, 2)
        store.startBatch(1, listOf(work(1), work(2)))
        store.resetReadState(1, QuickReviewResetScope.ACCOUNT)

        val cleared = QuickReviewStore(fs).state(1, 1)
        assertNull(cleared.decisionVersion)
        assertNotNull(cleared.clearedStamp)
        assertTrue(cleared.clearedStamp!!.tick > 0)
        assertTrue(cleared.version.tick > 0)
        val skipped = QuickReviewStore(fs).state(1, 2)
        assertEquals(QuickReviewReadState.SKIPPED, skipped.status)
        assertEquals(ReadingDecision.SKIP, skipped.decisionVersion?.decision)
        assertNotNull(skipped.clearedStamp)
        assertTrue(skipped.decisionVersion!!.version.tick > skipped.clearedStamp!!.tick)

        val cloud = QuickReviewStore(fs).mergeCloudMarks(1, org.ptilo.infrastructure.sync.ReadingMarks())
        assertTrue(cloud.clearedThrough.tick > 0)
        // Account reset is represented by the watermark; per-work tombstones are subsumed by it.
        assertTrue(cloud.works.isEmpty())
        val firstClear = cloud.clearedThrough.tick
        store.resetReadState(1, QuickReviewResetScope.ACCOUNT)
        assertTrue(QuickReviewStore(fs).mergeCloudMarks(1, org.ptilo.infrastructure.sync.ReadingMarks()).clearedThrough.tick > firstClear)
    }

    @Test
    fun `reset clears wire lastPage and review scroll`() = withDisk { fs ->
        val store = QuickReviewStore(fs, now = { 10 }, newId = { "a" })
        store.startBatch(1, listOf(work(1)))
        store.saveProgress(1, 1, 3)
        store.saveViewport(1, 0, 4, 90)
        store.resetReadState(1, QuickReviewResetScope.CURRENT_BATCH)
        val marks = store.mergeCloudMarks(1, org.ptilo.infrastructure.sync.ReadingMarks())
        val review = store.mergeCloudReview(1, org.ptilo.infrastructure.sync.ReadingReviewState())
        assertTrue(marks.works.isEmpty() || marks.works.all { it.lastPage == 0 })
        assertNull(review.batch)
    }

    @Test
    fun `reset inferred bookmark read marks does not cancel bookmarks and new visits still count`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val bookmarked = work(1).copy(isBookmarked = true)
        val preferences = QuickReviewPreferences(includePartialImages = false)
        store.savePreferences(1, preferences)
        store.startBatch(1, listOf(bookmarked))
        assertFalse(preferences.acceptsImage(bookmarked, null))
        store.resetReadState(1, QuickReviewResetScope.CURRENT_BATCH)
        val mark = QuickReviewStore(fs).state(1, 1)
        assertTrue(mark.ignoreBookmarkRead)
        assertEquals(0, preferences.startImagePage(bookmarked, mark))
        assertEquals(QuickReviewReadState.UNREAD, mark.displayStatus(bookmarked))
        assertTrue(followingImageBadges(listOf(bookmarked), mapOf(1L to mark)).isEmpty())
        assertTrue(bookmarked.isBookmarked)
        assertTrue(store.recordSeenPage(1, 1, 0))
        assertFalse(preferences.acceptsImage(bookmarked, store.state(1, 1)))
    }

    @Test
    fun `current batch reset preserves other marks accounts guests preferences and skipped status`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.markRead(1, 1)
        store.markRead(1, 2)
        store.markSkipped(1, 3)
        store.recordSeenPage(1, 3, 0)
        store.markRead(2, 1)
        store.markRead(null, 1)
        val prefs = QuickReviewPreferences(batchSize = 37)
        store.savePreferences(1, prefs)
        store.startBatch(1, listOf(work(1), work(3)))
        store.startBatch(2, listOf(work(1)))
        store.resetReadState(1, QuickReviewResetScope.CURRENT_BATCH)
        val reopened = QuickReviewStore(fs)
        assertEquals(QuickReviewReadState.UNREAD, reopened.state(1, 1).status)
        assertEquals(QuickReviewReadState.READ, reopened.state(1, 2).status)
        assertEquals(QuickReviewReadState.SKIPPED, reopened.state(1, 3).status)
        assertEquals(QuickReviewReadState.READ, reopened.state(2, 1).status)
        assertEquals(QuickReviewReadState.READ, reopened.state(null, 1).status)
        assertNotNull(reopened.currentBatch(2))
        assertEquals(prefs, reopened.preferences(1))
    }

    @Test
    fun `novel reset is typed and permits bookmarked novels to be selected again`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val novel = novel(1).copy(isBookmarked = true)
        store.markRead(1, 1)
        store.markRead(1, 1, media = QuickReviewMedia.NOVELS)
        store.startNovelBatch(1, listOf(novel))
        store.resetReadState(1, QuickReviewResetScope.CURRENT_BATCH)
        val marks = QuickReviewStore(fs).marks(1, QuickReviewMedia.NOVELS)
        assertTrue(QuickReviewPreferences().acceptsNovel(novel, marks[1]))
        assertEquals(QuickReviewReadState.READ, store.state(1, 1).status)
        store.recordSeenPage(1, 1, 0, QuickReviewMedia.NOVELS)
        assertFalse(QuickReviewPreferences().acceptsNovel(novel, store.marks(1, QuickReviewMedia.NOVELS)[1]))
    }

    @Test
    fun `recovery backup cannot resurrect explicitly reset read records or batches`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.markRead(1, 1)
        store.startBatch(1, listOf(work(1)))
        store.resetReadState(1, QuickReviewResetScope.ACCOUNT)
        fs.writeText(fs.joinPath(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"), "state.json"), "broken")
        val recovered = QuickReviewStore(fs)
        assertNull(recovered.currentBatch(1))
        assertEquals(QuickReviewReadState.UNREAD, recovered.state(1, 1).status)
    }

    @Test
    fun `reset without a batch is safe and a new batch has a fresh identity and zero viewport`() = withDisk { fs ->
        var id = 0
        val store = QuickReviewStore(fs, newId = { "batch-${++id}" })
        store.resetReadState(1, QuickReviewResetScope.CURRENT_BATCH)
        assertEquals(0, store.batchGeneration(1))
        val old = store.startBatch(1, listOf(work(1), work(2)))
        store.saveViewport(1, 1, 5, 90)
        store.markRead(1, 1)
        store.resetReadState(1, QuickReviewResetScope.ACCOUNT)
        val reopened = QuickReviewStore(fs, newId = { "fresh" })
        val next = assertNotNull(reopened.resumeOrStartBatch(1, listOf(work(1), work(2))))
        assertNotEquals(old.id, next.id)
        assertEquals(0, next.currentIndex)
        assertEquals(0, next.scrollOffset)
        assertEquals(0, next.scrollIndex)
        assertTrue(next.lastPageByWork.isEmpty())
    }

    private fun withDisk(block: (PlatformFileSystem) -> Unit) {
        val directory = createTempDirectory("ptilo-review-reset").toFile()
        val fs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun defaultConfigDir() = directory.absolutePath
        }
        try { block(fs) } finally { directory.deleteRecursively() }
    }
}

internal fun work(id: Long) = IllustSummaryDto(
    id = id, title = "Synthetic artwork $id", authorId = 1, authorName = "Fixture", width = 600, height = 800,
    pageCount = 3, totalBookmarks = 0, totalViews = 0, isBookmarked = false, isAi = false, isR18 = false,
    tags = emptyList(), previewUrl = "https://example.test/$id.jpg"
)

internal fun novel(id: Long) = NovelSummaryDto(
    id, "Synthetic novel $id", 1, "Fixture", 5000, 0, false, tags = emptyList(), coverUrl = ""
)
