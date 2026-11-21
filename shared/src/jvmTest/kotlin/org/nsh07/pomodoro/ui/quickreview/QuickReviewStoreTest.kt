package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.IllustSummaryDto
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

    @Test
    fun `preferences survive restart and affect only new batches`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val saved = store.startBatch(1L, listOf(work(1), work(3), work(2)))
        val choices = QuickReviewPreferences(QuickReviewLayout.FOCUSED, QuickReviewSource.HISTORY, batchSize = 12)
        store.savePreferences(1L, choices)
        val reopened = QuickReviewStore(fs)

        assertEquals(choices, reopened.preferences(1L))
        assertEquals(QuickReviewPreferences(), reopened.preferences(null))
        assertEquals(QuickReviewPreferences(), reopened.preferences(2L))
        assertEquals(saved, reopened.resumeOrStartBatch(1L, listOf(work(4))))
        reopened.clearBatch(1L)
        assertEquals(choices, reopened.preferences(1L))
    }

    @Test
    fun `batches written before preferences default to grid without losing progress`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(null, listOf(work(1), work(3)))
        store.saveViewport(null, currentIndex = 1, scrollIndex = 0, scrollOffset = 0)
        val path = fs.joinPath(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"), "state.json")
        val legacy = fs.readText(path).replace(
            ""","preferences":{"layout":"GRID","source":"BOTH","batchSize":100}""", ""
        )
        assertFalse("preferences" in legacy)
        fs.writeText(path, legacy)

        val restored = QuickReviewStore(fs)
        assertEquals(QuickReviewLayout.GRID, restored.preferences(null).layout)
        assertEquals(1, restored.currentBatch(null)?.currentIndex)
    }

    @Test
    fun `sources are interleaved deduplicated and bounded with richer bookmark metadata`() {
        val bookmarks = listOf(work(1).copy(pageUrls = listOf("cover", "second", "third")), work(2), work(3))
        val history = listOf(work(4), work(1), work(5))
        val preferences = QuickReviewPreferences(batchSize = 3)
        assertEquals(listOf(1L, 4L, 2L), preferences.batchItems(bookmarks, history).map { it.id })
        assertEquals(bookmarks.first(), preferences.batchItems(bookmarks, listOf(work(1))).first())
        assertEquals(history, preferences.copy(source = QuickReviewSource.HISTORY).batchItems(bookmarks, history))
        assertEquals(bookmarks, preferences.copy(source = QuickReviewSource.BOOKMARKS).batchItems(bookmarks, history))
    }

    @Test
    fun `fetching missing preview pages updates only the matching saved batch and preserves position`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val original = work(1).copy(width = 0, pageCount = 1, previewUrl = "cover")
        val batch = store.startBatch(null, listOf(original, work(2)))
        assertTrue(original.needsReviewPages())
        assertEquals(listOf("cover"), original.reviewPageUrls())
        val updated = original.copy(width = 900, pageCount = 3, pageUrls = listOf("cover", "second", "third"))
        assertFalse(updated.needsReviewPages())
        store.updatePreview(null, "different", updated)
        assertEquals(original, store.currentBatch(null)?.works?.first())
        store.updatePreview(null, batch.id, updated)
        store.saveProgress(null, updated.id, 2)

        val restored = assertNotNull(QuickReviewStore(fs).currentBatch(null))
        assertEquals(batch.workIds, restored.workIds)
        assertEquals(updated, restored.works.first())
        assertEquals("third", restored.works.first().reviewPageUrls()[restored.lastPageByWork.getValue(updated.id)])
    }

    @Test
    fun `bookmark pagination follows cursor and fills the limit with distinct works`() = runBlocking {
        val calls = mutableListOf<Long?>()
        val result = collectReviewBookmarks(limit = 3) { cursor ->
            calls += cursor
            if (cursor == null) {
                PagedResult(listOf(work(1), work(1)), "https://example.test/?restrict=public&max_bookmark_id=5")
            } else {
                PagedResult(listOf(work(1), work(2), work(3), work(4)), "?max_bookmark_id=6")
            }
        }
        assertEquals(listOf(null, 5L), calls)
        assertEquals(listOf(1L, 2L, 3L), result.map { it.id })
    }

    @Test
    fun `bookmark pagination stops at a repeated cursor`() = runBlocking {
        val calls = mutableListOf<Long?>()
        val result = collectReviewBookmarks(limit = 12) { cursor ->
            calls += cursor
            PagedResult(listOf(work(1)), "?max_bookmark_id=5")
        }
        assertEquals(listOf(null, 5L), calls)
        assertEquals(listOf(1L), result.map { it.id })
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
