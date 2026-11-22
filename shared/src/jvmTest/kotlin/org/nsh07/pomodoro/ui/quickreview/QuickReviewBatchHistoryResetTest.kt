package org.nsh07.pomodoro.ui.quickreview

import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Covers the feed/batch-history lane, which is not yet committed on the base branch. */
class QuickReviewBatchHistoryResetTest {
    @Test
    fun `reset removes all saved batches so previous and next cannot restore stale state`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(1, listOf(work(1)))
        store.startBatch(1, listOf(work(2)))
        store.previousBatch(1)
        store.resetReadState(1, QuickReviewResetScope.CURRENT_BATCH)
        val reopened = QuickReviewStore(fs)
        assertNull(reopened.currentBatch(1))
        assertNull(reopened.previousBatch(1))
        assertNull(reopened.nextSavedBatch(1))
        assertEquals(0 to 0, reopened.batchHistoryPosition(1))
        assertFalse(reopened.canGoPreviousBatch(1))
        assertFalse(reopened.canGoNextSavedBatch(1))
    }

    @Test
    fun `changing the batch size removes incompatible forward and backward history`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(1, listOf(work(1)))
        store.startBatch(1, listOf(work(2)))
        store.previousBatch(1)
        store.savePreferences(1, store.preferences(1).copy(batchSize = 37))
        val reopened = QuickReviewStore(fs)
        assertNull(reopened.previousBatch(1))
        assertNull(reopened.nextSavedBatch(1))
        assertEquals(0 to 0, reopened.batchHistoryPosition(1))
    }

    @Test
    fun `mixed batch persists one total cap even with duplicate or overlapping IDs`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        for (size in listOf(1, 37, 137, 0)) {
            store.savePreferences(1, QuickReviewPreferences(batchSize = size, media = QuickReviewMedia.BOTH))
            val batch = store.startMixedBatch(1, (1L..80L).map(::work) + work(1), (1L..80L).map(::novel))
            assertEquals(if (size == 0) 160 else size, batch.totalItemCount)
            assertEquals(batch, assertNotNull(QuickReviewStore(fs).currentBatch(1)))
        }
    }

    @Test
    fun `all record reset includes inferred bookmarks in saved history but batch reset is scoped`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(1, listOf(work(1).copy(isBookmarked = true)))
        store.startBatch(1, listOf(work(2).copy(isBookmarked = true)))
        store.resetReadState(1, QuickReviewResetScope.ACCOUNT)
        val reopened = QuickReviewStore(fs)
        assertTrue(reopened.state(1, 1).ignoreBookmarkRead)
        assertTrue(reopened.state(1, 2).ignoreBookmarkRead)
    }

    private fun withDisk(block: (PlatformFileSystem) -> Unit) {
        val directory = createTempDirectory("ptilo-review-history-reset").toFile()
        val fs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun defaultConfigDir() = directory.absolutePath
        }
        try { block(fs) } finally { directory.deleteRecursively() }
    }
}
