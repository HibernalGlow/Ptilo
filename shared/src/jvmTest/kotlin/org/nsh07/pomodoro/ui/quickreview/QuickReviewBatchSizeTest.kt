package org.nsh07.pomodoro.ui.quickreview

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class QuickReviewBatchSizeTest {
    @Test
    fun `size changes invalidate old batches across reopen and new batches obey the saved limit`() = withDisk { fs ->
        var id = 0
        val store = QuickReviewStore(fs, newId = { "batch-${++id}" })
        val old = store.startBatch(1, (1L..100L).map(::work))
        store.savePreferences(1, store.preferences(1).copy(batchSize = 37))
        val reopened = QuickReviewStore(fs, newId = { "new" })
        assertNull(reopened.currentBatch(1))
        val fresh = assertNotNull(reopened.resumeOrStartBatch(1, (1L..100L).map(::work)))
        assertNotEquals(old.id, fresh.id)
        assertEquals(37, fresh.works.size)
        assertEquals(1, reopened.batchGeneration(1))
    }

    @Test
    fun `oversized batches saved by old versions are invalidated on reopen without losing read marks`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(1, (1L..100L).map(::work))
        store.markRead(1, 1)
        val path = fs.joinPath(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"), "state.json")
        val legacy = Json.decodeFromString<QuickReviewFileSnapshot>(fs.readText(path))
        val key = quickReviewAccountKey(1)
        val account = legacy.accounts.getValue(key)
        fs.writeText(path, Json.encodeToString(legacy.copy(accounts = legacy.accounts +
            (key to account.copy(preferences = account.preferences.copy(batchSize = 37))))))

        val reopened = QuickReviewStore(fs)
        assertNull(reopened.currentBatch(1))
        assertEquals(QuickReviewReadState.READ, reopened.state(1, 1).status)
        assertEquals(1, reopened.batchGeneration(1))
        assertEquals(37, reopened.startBatch(1, (1L..100L).map(::work)).works.size)
    }

    @Test
    fun `unchanged preferences and layout only changes do not discard the current batch`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val batch = store.startBatch(1, listOf(work(1)))
        store.savePreferences(1, store.preferences(1))
        assertEquals(batch, store.currentBatch(1))
        store.savePreferences(1, store.preferences(1).copy(layout = QuickReviewLayout.FOCUSED))
        assertEquals(batch, QuickReviewStore(fs).currentBatch(1))
        assertEquals(0, store.batchGeneration(1))
    }

    @Test
    fun `selection changes invalidate batches without clearing read marks or other accounts`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val changes: List<(QuickReviewPreferences) -> QuickReviewPreferences> = listOf(
            { it.copy(source = QuickReviewSource.HISTORY) },
            { it.copy(media = QuickReviewMedia.NOVELS) },
            { it.copy(filterRead = false) },
            { it.copy(includePartialImages = false) }
        )
        store.markRead(1, 1)
        val other = store.startBatch(2, listOf(work(2)))
        for (change in changes) {
            store.startBatch(1, listOf(work(1)))
            store.savePreferences(1, change(store.preferences(1)))
            assertNull(QuickReviewStore(fs).currentBatch(1))
            assertEquals(QuickReviewReadState.READ, store.state(1, 1).status)
            assertEquals(other, store.currentBatch(2))
        }
    }

    @Test
    fun `arbitrary sizes and unlimited apply at persistence boundary for images and novels`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        for (size in listOf(1, 37, 137, 0)) {
            store.savePreferences(1, QuickReviewPreferences(batchSize = size))
            val expected = if (size == 0) 150 else size
            assertEquals(expected, store.startBatch(1, (1L..150L).map(::work)).works.size)
            assertEquals(expected, store.startNovelBatch(1, (1L..150L).map(::novel)).novels.size)
        }
    }

    @Test
    fun `mixed selection uses one total budget fills scarce media and supports unlimited`() {
        val items = (1..100).toList()
        for (size in listOf(1, 37, 100, 137, Int.MAX_VALUE)) {
            val (images, novels) = selectReviewBatchItems(items, items, size)
            assertEquals(minOf(size, 200), images.size + novels.size)
        }
        assertEquals(1 to 36, selectReviewBatchItems(listOf(1), items, 37).let { it.first.size to it.second.size })
        assertEquals(37 to 0, selectReviewBatchItems(items, emptyList<Int>(), 37).let { it.first.size to it.second.size })
        assertEquals(2 to 2, selectReviewBatchItems(listOf(1, 2), listOf(1, 2), 37).let { it.first.size to it.second.size })
    }

    private fun withDisk(block: (PlatformFileSystem) -> Unit) {
        val directory = createTempDirectory("ptilo-review-size").toFile()
        val fs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun defaultConfigDir() = directory.absolutePath
        }
        try { block(fs) } finally { directory.deleteRecursively() }
    }
}
