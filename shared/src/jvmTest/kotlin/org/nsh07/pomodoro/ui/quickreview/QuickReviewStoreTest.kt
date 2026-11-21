package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickReviewStoreTest {
    @Test
    fun `resuming keeps the batch ID and order even when sources change`() = withDisk { fs ->
        val store = QuickReviewStore(fs, newId = { "saved-batch" })
        assertNull(store.resumeOrStartBatch(1L, emptyList()))
        val original = assertNotNull(store.resumeOrStartBatch(1L, listOf(work(3), work(1), work(3), work(2))))
        val reopened = QuickReviewStore(fs, newId = { "new-batch" })
        val resumed = assertNotNull(reopened.resumeOrStartBatch(1L, listOf(work(5), work(2), work(1))))
        assertEquals("saved-batch", resumed.id)
        assertEquals(listOf(3L, 1L, 2L), resumed.workIds)
        assertEquals(original, resumed)
    }

    @Test
    fun `reopening restores work status page and current position`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(1L, listOf(work(4), work(5)))
        store.markViewed(1L, 4)
        store.markSkipped(1L, 5)
        store.saveProgress(1L, 4, 2)
        store.saveViewport(1L, currentIndex = 1, scrollIndex = 1, scrollOffset = 24)

        val reopened = QuickReviewStore(fs)
        val batch = assertNotNull(reopened.currentBatch(1L))
        assertEquals(1, batch.currentIndex)
        assertEquals(1, batch.scrollIndex)
        assertEquals(24, batch.scrollOffset)
        assertEquals(2, batch.lastPageByWork[4L])
        assertEquals(2, reopened.state(1L, 4).lastPage)
        assertEquals(QuickReviewReadState.VIEWED, reopened.state(1L, 4).status)
        assertEquals(QuickReviewReadState.SKIPPED, reopened.state(1L, 5).status)
    }

    @Test
    fun `undo restores the prior status once and does not overwrite later actions`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.markViewed(1L, 4)
        val change = store.markRead(1L, 4)
        assertEquals(QuickReviewReadState.READ, store.state(1L, 4).status)
        assertTrue(store.undo(change))
        assertEquals(QuickReviewReadState.VIEWED, store.state(1L, 4).status)
        assertFalse(store.undo(change))

        val stale = store.markRead(1L, 4)
        store.markSkipped(1L, 4)
        assertFalse(store.undo(stale))
        assertEquals(QuickReviewReadState.SKIPPED, store.state(1L, 4).status)
    }

    @Test
    fun `guest and two accounts do not share batch progress or read marks`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(null, listOf(work(4), work(5)))
        store.startBatch(1L, listOf(work(5), work(4)))
        store.startBatch(2L, listOf(work(4)))
        store.markRead(1L, 4)
        store.saveViewport(1L, currentIndex = 1, scrollIndex = 0, scrollOffset = 0)

        val reopened = QuickReviewStore(fs)
        assertEquals(listOf(4L, 5L), reopened.currentBatch(null)?.workIds)
        assertEquals(listOf(5L, 4L), reopened.currentBatch(1L)?.workIds)
        assertEquals(listOf(4L), reopened.currentBatch(2L)?.workIds)
        assertEquals(QuickReviewReadState.READ, reopened.state(1L, 4).status)
        assertEquals(QuickReviewReadState.UNREAD, reopened.state(null, 4).status)
        assertEquals(QuickReviewReadState.UNREAD, reopened.state(2L, 4).status)
        assertEquals(0, reopened.currentBatch(null)?.currentIndex)
        assertEquals(1, reopened.currentBatch(1L)?.currentIndex)
    }

    @Test
    fun `a corrupt primary falls back to the previous batch snapshot`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val original = store.startBatch(null, listOf(work(4), work(5)))
        store.saveViewport(null, currentIndex = 1, scrollIndex = 1, scrollOffset = 24)
        val storeDir = fs.joinPath(fs.defaultConfigDir(), "quick-review-v1")
        fs.writeText(fs.joinPath(storeDir, "state.json"), "{invalid")

        assertEquals(original, QuickReviewStore(fs).currentBatch(null))
    }

    @Test
    fun `ending a batch keeps read marks for the next batch`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val original = store.startBatch(null, listOf(work(4)))
        store.markRead(null, 4)
        store.clearBatch(null)

        val reopened = QuickReviewStore(fs)
        assertNull(reopened.currentBatch(null))
        val next = assertNotNull(reopened.resumeOrStartBatch(null, listOf(work(4))))
        assertTrue(original.id != next.id)
        assertEquals(QuickReviewReadState.READ, reopened.state(null, 4).status)
    }

    private fun withDisk(block: (PlatformFileSystem) -> Unit) {
        val directory = createTempDirectory("ptilo-quick-review").toFile()
        try {
            block(object : PlatformFileSystem by defaultPlatformFileSystem() {
                override fun defaultConfigDir() = directory.absolutePath
            })
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun work(id: Long) = IllustSummaryDto(
        id = id,
        title = "Work $id",
        authorId = 1,
        authorName = "Author",
        width = 900,
        height = 1200,
        pageCount = 3,
        totalBookmarks = 0,
        totalViews = 0,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = ""
    )
}
