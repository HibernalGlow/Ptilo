package org.nsh07.pomodoro.ui.novelfeed

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.*

class CursorFeedStateTest {
    @Test
    fun failedAppendRetriesSameCursorAndStopsCycles() = runBlocking {
        var attempts = 0
        val feed = CursorFeedState(this, { 1L }, { id: Long -> id }) { _: String, cursor ->
            if (cursor == null) FeedPage(listOf(1L), "second")
            else if (++attempts == 1) error("temporary failure")
            else FeedPage(listOf(1L, 2L), "second")
        }
        feed.load("search")
        yield()
        feed.loadMore()
        yield()
        assertEquals(listOf(1L), feed.snapshot.items)
        assertEquals("temporary failure", feed.snapshot.error)
        feed.retry()
        yield()
        assertEquals(listOf(1L, 2L), feed.snapshot.items)
        assertNull(feed.snapshot.nextCursor)
    }

    @Test
    fun rankPreviewIsDeduplicatedAndOnlyReplacedOnRefresh() = runBlocking {
        var initialRank = listOf(8L, 8L, 9L)
        val feed = CursorFeedState(this, { 1L }, { id: Long -> id }) { _: String, cursor ->
            if (cursor == null) FeedPage(listOf(1L), "next", initialRank)
            else FeedPage(listOf(2L), rankingPreview = listOf(99L))
        }
        feed.load("recommendations")
        yield()
        assertEquals(listOf(8L, 9L), feed.snapshot.rankingPreview)
        feed.loadMore()
        yield()
        assertEquals(listOf(1L, 2L), feed.snapshot.items)
        assertEquals(listOf(8L, 9L), feed.snapshot.rankingPreview)
        initialRank = emptyList()
        feed.refresh()
        yield()
        assertTrue(feed.snapshot.rankingPreview.isEmpty())
    }

    @Test
    fun accountChangeDuringAppendClearsOldFeedAndAllowsNewLoad() = runBlocking {
        withTimeout(2_000) {
            var account = 1L
            val wait = CompletableDeferred<Unit>()
            val feed = CursorFeedState(this, { account }, { id: Long -> id }) { _: String, cursor ->
                if (cursor != null) {
                    wait.await()
                    FeedPage(listOf(42L))
                } else {
                    FeedPage(listOf(account), "next", listOf(account + 10))
                }
            }
            feed.load("first")
            yield()
            feed.loadMore()
            yield()
            account = 2L
            wait.complete(Unit)
            yield()
            assertEquals(FeedSnapshot<Long>(), feed.snapshot)
            feed.load("first")
            yield()
            assertEquals(listOf(2L), feed.snapshot.items)
            assertEquals(listOf(12L), feed.snapshot.rankingPreview)
        }
    }

    @Test
    fun accountChangeClosesReaderAndCloudMarkerKeepsOriginalPage() {
        val router = NovelReaderRouter()
        router.open(42, 1, 8)
        assertEquals(8, router.target?.markerPage)
        router.resetAccount(2L)
        assertNull(router.target)
        router.open(null, 2L)
        assertNotNull(router.target)
    }
}
