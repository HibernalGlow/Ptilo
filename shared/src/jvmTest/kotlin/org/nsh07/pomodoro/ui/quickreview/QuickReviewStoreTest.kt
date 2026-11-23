package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.recall.RecallBatch
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallEvent
import org.ptilo.core.domain.recall.RecallEventType
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemSnapshot
import org.ptilo.core.domain.recall.RecallItemState
import org.ptilo.core.domain.recall.RecallReadScope
import org.ptilo.core.domain.recall.RecallReadState
import org.ptilo.core.domain.recall.RecallSession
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
    fun `preferences survive restart and invalidate incompatible saved batches`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val saved = store.startBatch(1L, listOf(work(1), work(3), work(2)))
        val choices = QuickReviewPreferences(QuickReviewLayout.FOCUSED, QuickReviewSource.HISTORY, batchSize = 12)
        store.savePreferences(1L, choices)
        val reopened = QuickReviewStore(fs)

        assertEquals(choices, reopened.preferences(1L))
        assertEquals(QuickReviewPreferences(), reopened.preferences(null))
        assertEquals(QuickReviewPreferences(), reopened.preferences(2L))
        assertNull(reopened.currentBatch(1L))
        assertTrue(saved.id != reopened.resumeOrStartBatch(1L, listOf(work(4)))?.id)
        reopened.clearBatch(1L)
        assertEquals(choices, reopened.preferences(1L))
    }

    @Test
    fun `complete marks the whole batch read and leaves other works alone`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(1L, listOf(work(1), work(2), work(3)))
        store.markSkipped(1L, 2)

        assertEquals(3, store.markBatchRead(1L))

        val reopened = QuickReviewStore(fs)
        assertEquals(QuickReviewReadState.READ, reopened.state(1L, 1).status)
        assertEquals(QuickReviewReadState.READ, reopened.state(1L, 2).status)
        assertEquals(QuickReviewReadState.READ, reopened.state(1L, 3).status)
        assertEquals(
            QuickReviewReadState.UNREAD,
            reopened.states(1L, listOf(99), QuickReviewMedia.ILLUSTRATIONS)[99]?.status
                ?: QuickReviewReadState.UNREAD
        )
    }

    @Test
    fun `detail tap preference defaults on and survives restart`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        assertTrue(store.preferences(null).openDetailOnImageTap)
        val updated = store.preferences(null).copy(openDetailOnImageTap = false)
        store.savePreferences(null, updated)
        assertEquals(updated, QuickReviewStore(fs).preferences(null))
    }

    @Test
    fun `batches written before preferences default to grid without losing progress`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        store.startBatch(null, listOf(work(1), work(3)))
        store.saveViewport(null, currentIndex = 1, scrollIndex = 0, scrollOffset = 0)
        val path = fs.joinPath(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"), "state.json")
        val legacy = fs.readText(path).replace(Regex(""","preferences":\{[^}]*}"""), "")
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
        val preferences = QuickReviewPreferences(source = QuickReviewSource.BOTH, batchSize = 3)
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

    @Test
    fun `following is the default with arbitrary and unlimited batch sizes`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        assertEquals(QuickReviewSource.FOLLOWING, store.preferences(7).source)
        for (size in listOf(1, 37, 305, 0)) {
            store.savePreferences(7, QuickReviewPreferences(batchSize = size))
            assertEquals(size, QuickReviewStore(fs).preferences(7).batchSize)
        }
        assertEquals(Int.MAX_VALUE, store.preferences(7).limit)
        assertEquals(0, parseReviewSize(""))
        assertEquals(137, parseReviewSize("137"))
        for (invalid in listOf("0", "-2", "cats", "2147483648")) assertNull(parseReviewSize(invalid))
    }

    @Test
    fun `following pages past seen works deduplicates and stops at the last cursor`() = runBlocking {
        val seen = QuickReviewWorkState(1, status = QuickReviewReadState.READ)
        val calls = mutableListOf<String?>()
        val result = collectUnseenFollowing(Int.MAX_VALUE, mapOf(1L to seen)) { cursor ->
            calls += cursor
            when (cursor) {
                null -> PagedResult(listOf(work(1)), "a")
                "a" -> PagedResult(listOf(work(2), work(2)), "b")
                else -> PagedResult(listOf(work(1), work(3)), "b")
            }
        }
        assertEquals(listOf(null, "a", "b"), calls)
        assertEquals(listOf(2L, 3L), result.map { it.id })
        var pages = 0
        val limited = collectUnseenFollowing(137, emptyMap()) {
            val offset = pages++ * 10
            PagedResult((1..10).map { work((it + offset).toLong()) }, "$pages")
        }
        assertEquals(137, limited.size)
        assertEquals(14, pages)
    }

    @Test
    fun `only seen images leave the backlog and timeline badges agree after restart`() = withDisk { fs ->
        val work = work(5).copy(previewUrl = "cover", pageUrls = listOf("p0", "p1", "p2"))
        val store = QuickReviewStore(fs)
        assertTrue(store.recordSeenPage(1, work.id, 1))
        assertFalse(store.recordSeenPage(1, work.id, 1))
        assertEquals(0, store.state(1, work.id).firstUnseen(work))
        assertEquals(mapOf("p1" to "这张已看"), followingImageBadges(listOf(work), store.marks(1)))
        assertTrue(followingImageBadges(listOf(work), store.marks(2)).isEmpty())
        store.recordSeenPage(1, work.id, 0)
        assertEquals(2, store.state(1, work.id).firstUnseen(work))
        store.startBatch(1, listOf(work), firstPages = mapOf(work.id to 2))
        assertEquals(2, store.currentBatch(1)?.lastPageByWork?.get(work.id))
        store.recordSeenPage(1, work.id, 2)
        store.clearBatch(1)
        val persisted = QuickReviewStore(fs)
        assertNull(persisted.state(1, work.id).firstUnseen(work))
        assertEquals(setOf("已看完"), followingImageBadges(listOf(work), persisted.marks(1)).values.toSet())
        assertEquals(0, persisted.state(2, work.id).firstUnseen(work))
    }

    @Test
    fun `old openings import just covers and manual marks and undo respect page visits`() = withDisk { fs ->
        val store = QuickReviewStore(fs)
        val work = work(8)
        store.importWorkViews(1, setOf(8))
        store.importWorkViews(1, setOf(9))
        assertEquals(1, store.state(1, 8).firstUnseen(work))
        assertEquals(0, store.state(1, 9).firstUnseen(work(9)))
        val token = store.markRead(1, 8)
        assertNull(store.state(1, 8).firstUnseen(work))
        store.recordSeenPage(1, 8, 1)
        assertTrue(store.undo(token))
        assertEquals(2, store.state(1, 8).firstUnseen(work))
        store.markSkipped(1, 8)
        assertNull(store.state(1, 8).firstUnseen(work))
    }

    @Test
    fun `two devices merge typed visits and newer undo without losing observed pages`() = withDisk { aFs -> withDisk { bFs ->
        val empty = org.ptilo.infrastructure.sync.ReadingMarks()
        val a = QuickReviewStore(aFs, now = { 10 }, newId = { "a" })
        val b = QuickReviewStore(bFs, now = { 20 }, newId = { "b" })
        a.recordSeenPage(42, 7, 0)
        b.recordSeenPage(42, 7, 2)
        b.recordSeenPage(42, 7, 0, QuickReviewMedia.NOVELS)
        val token = a.markRead(42, 7)
        b.mergeCloudMarks(42, a.mergeCloudMarks(42, empty))
        assertEquals(QuickReviewReadState.READ, b.state(42, 7).status)
        assertTrue(a.undo(token))
        val merged = b.mergeCloudMarks(42, a.mergeCloudMarks(42, b.mergeCloudMarks(42, empty)))
        assertEquals(setOf(0, 2), b.state(42, 7).seenPages)
        assertEquals(1, b.state(42, 7).firstUnseen(work(7)))
        assertEquals(setOf(0), b.marks(42, QuickReviewMedia.NOVELS).getValue(7).seenPages)
        assertEquals(QuickReviewReadState.UNREAD, b.state(43, 7).status)
        assertEquals(merged, QuickReviewStore(bFs).mergeCloudMarks(42, empty))
    } }

    @Test
    fun `reset beats offline marks and fresh reads survive the next sync`() = withDisk { aFs -> withDisk { bFs ->
        val empty = org.ptilo.infrastructure.sync.ReadingMarks()
        val a = QuickReviewStore(aFs, now = { 10 }, newId = { "a" })
        val b = QuickReviewStore(bFs, now = { 20 }, newId = { "b" })
        a.recordSeenPage(42, 7, 0)
        a.markRead(42, 7)
        a.recordSeenPage(42, 8, 0)
        b.mergeCloudMarks(42, a.mergeCloudMarks(42, empty))

        a.startBatch(42, listOf(work(7), work(8)))
        a.resetReadState(42, QuickReviewResetScope.CURRENT_BATCH)
        val reset = a.mergeCloudMarks(42, empty)
        b.mergeCloudMarks(42, reset)

        assertEquals(QuickReviewReadState.UNREAD, b.state(42, 7).status)
        assertTrue(b.state(42, 7).seenPages.isEmpty())
        assertTrue(b.state(42, 7).ignoreBookmarkRead)
        assertEquals(QuickReviewReadState.UNREAD, b.state(42, 8).status)

        // A fresh page on the formerly offline device must not be resurrected away.
        b.recordSeenPage(42, 7, 0)
        val roundTrip = a.mergeCloudMarks(42, b.mergeCloudMarks(42, empty))
        assertEquals(setOf(0), b.state(42, 7).seenPages)
        assertEquals(roundTrip, b.mergeCloudMarks(42, empty))
    } }

    @Test
    fun `account reset watermark clears marks the resetting device never saw`() = withDisk { aFs -> withDisk { bFs ->
        val empty = org.ptilo.infrastructure.sync.ReadingMarks()
        val a = QuickReviewStore(aFs, now = { 10 }, newId = { "a" })
        val b = QuickReviewStore(bFs, now = { 20 }, newId = { "b" })
        a.recordSeenPage(42, 7, 0)
        b.mergeCloudMarks(42, a.mergeCloudMarks(42, empty))
        b.recordSeenPage(42, 9, 0) // only B knows this work
        b.mergeCloudMarks(42, empty)

        // The reset happens later in real time on A; B's offline mark is older than the clear.
        val aLater = QuickReviewStore(aFs, now = { 30 }, newId = { "a" })
        aLater.resetReadState(42, QuickReviewResetScope.ACCOUNT)
        b.mergeCloudMarks(42, aLater.mergeCloudMarks(42, empty))
        assertTrue(b.state(42, 9).seenPages.isEmpty())
        assertTrue(b.state(42, 9).ignoreBookmarkRead)
    } }

    @Test
    fun `newer cursor moving backwards wins and closed batch never resurrects`() = withDisk { aFs -> withDisk { bFs ->
        val empty = org.ptilo.infrastructure.sync.ReadingReviewState()
        val a = QuickReviewStore(aFs, now = { 10 }, newId = { "a" })
        val b = QuickReviewStore(bFs, now = { 20 }, newId = { "b" })
        val prefs = QuickReviewPreferences(layout = QuickReviewLayout.FOCUSED, includePartialImages = false)
        a.savePreferences(42, prefs)
        a.startBatch(42, listOf(work(7), work(3))).also { assertEquals(listOf(7L, 3L), it.workIds) }
        a.saveProgress(42, 7, 2)
        a.saveViewport(42, 1, 0, 0)
        val fromA = a.mergeCloudReview(42, empty)
        b.mergeCloudReview(42, fromA)
        assertEquals(prefs, b.preferences(42))
        assertEquals(1, b.currentBatch(42)?.currentIndex)
        assertTrue(b.currentBatch(42)!!.works.all { it.previewUrl.isEmpty() && it.authorId == 0L })
        b.saveViewport(42, 0, 0, 0)
        b.saveProgress(42, 7, 1)
        val back = b.mergeCloudReview(42, fromA)
        a.mergeCloudReview(42, back)
        assertEquals(0, a.currentBatch(42)?.currentIndex)
        assertEquals(1, a.currentBatch(42)?.lastPageByWork?.get(7))
        a.clearBatch(42)
        val closed = QuickReviewStore(aFs).mergeCloudReview(42, back)
        assertNull(closed.batch)
        assertNull(b.mergeCloudReview(42, closed).batch)
        assertNull(QuickReviewStore(bFs).mergeCloudReview(42, fromA).batch)
    } }

    @Test
    fun `scroll viewport and lastPage survive two-device merge and stay idempotent`() = withDisk { aFs -> withDisk { bFs ->
        val emptyReview = org.ptilo.infrastructure.sync.ReadingReviewState()
        val emptyMarks = org.ptilo.infrastructure.sync.ReadingMarks()
        val a = QuickReviewStore(aFs, now = { 10 }, newId = { "a" })
        val b = QuickReviewStore(bFs, now = { 20 }, newId = { "b" })
        a.startBatch(42, listOf(work(7), work(3)))
        a.saveProgress(42, 7, 2)
        a.saveViewport(42, 0, 1, 120)

        val review = a.mergeCloudReview(42, emptyReview)
        val marks = a.mergeCloudMarks(42, emptyMarks)
        assertEquals(1, review.batch?.scrollIndex)
        assertEquals(120, review.batch?.scrollOffset)
        assertEquals(2, marks.works.single().lastPage)

        b.mergeCloudReview(42, review)
        b.mergeCloudMarks(42, marks)
        assertEquals(1, b.currentBatch(42)?.scrollIndex)
        assertEquals(120, b.currentBatch(42)?.scrollOffset)
        assertEquals(2, b.state(42, 7).lastPage)

        // Re-exporting must be byte-stable, otherwise every sync would PUT again.
        assertEquals(review, b.mergeCloudReview(42, review))
        assertEquals(marks, b.mergeCloudMarks(42, marks))
    } }

    @Test
    fun `recall activities sessions and batches survive reopening per account`() = withDisk { fs ->
        val key = RecallItemKey.artist(71)
        val session = RecallSession("session-1", "ranking.artists", 42L)
        val item = RecallItem("ranking.artists:artist:71", key, RecallItemSnapshot("Artist 71"))
        val batch = RecallBatch("recall-batch-1", session.sessionId, session.sourceId, 42L, listOf(item))
        val state = RecallItemState(key, RecallReadState.VIEWED, seenPages = setOf(0), revision = 3)
        val event = RecallEvent(42L, session.sourceId, session.sessionId, key, RecallEventType.VIEW)
        val bucket = "42|source:ranking.artists|artist:71"

        val store = QuickReviewStore(fs)
        store.setRecallActivityState(42L, bucket, state)
        store.appendRecallEvent(42L, event)
        store.saveRecallSession(session)
        store.saveRecallBatch(batch)

        val reopened = QuickReviewStore(fs)
        assertEquals(state, reopened.recallActivityState(42L, bucket, key))
        assertEquals(listOf(event), reopened.recallEvents(42L))
        assertEquals(session, reopened.recallSession(session.sessionId))
        assertEquals(batch, reopened.currentRecallBatch(42L, session.sessionId))
        assertEquals(null, reopened.recallActivityState(7L, bucket, key).takeIf { it.status != RecallReadState.UNREAD })
        assertEquals(RecallContentTypes.ARTIST, reopened.currentRecallBatch(42L, null)?.items?.single()?.key?.contentType)
    }

    @Test
    fun `extended recall state uses the existing backup recovery path`() = withDisk { fs ->
        val first = RecallItemKey.artist(81)
        val second = RecallItemKey.artist(82)
        val store = QuickReviewStore(fs)
        store.setRecallActivityState(1L, "first", RecallItemState(first, RecallReadState.READ))
        store.setRecallActivityState(1L, "second", RecallItemState(second, RecallReadState.SKIPPED))
        val statePath = fs.joinPath(fs.joinPath(fs.defaultConfigDir(), "quick-review-v1"), "state.json")
        fs.writeText(statePath, "{broken")

        val restored = QuickReviewStore(fs)
        assertEquals(RecallReadState.READ, restored.recallActivityState(1L, "first", first).status)
        assertEquals(RecallReadState.UNREAD, restored.recallActivityState(1L, "second", second).status)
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
