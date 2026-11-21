package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class QuickReviewRecoveryTest {
    @Test
    fun `a constructor linkage error exits loading and calls for a restart`() = runBlocking {
        val state = reviewOperation {
            withContext(Dispatchers.IO) { throw NoSuchMethodError("BrowseHistoryEntry.<init>") }
        }
        assertFalse(state.busy)
        assertTrue(state.requiresRestart)
        assertEquals(QUICK_REVIEW_RESTART_MESSAGE, state.error)
    }

    @Test
    fun `an unavailable source keeps its message and allows retry`() = runBlocking {
        val state = reviewOperation { throw QuickReviewSourceException("无法读取近期收藏") }
        assertFalse(state.busy)
        assertFalse(state.requiresRestart)
        assertEquals("无法读取近期收藏", state.error)
    }

    @Test
    fun `an IO error clears busy without discarding review state`() = runBlocking {
        val state = reviewOperation { throw IOException("unavailable") }
        assertFalse(state.busy)
        assertFalse(state.requiresRestart)
        assertEquals(3, state.reviewedCount)
        assertTrue(state.canUndo)
        assertEquals("请重试。", state.error)
    }

    @Test
    fun `cancellation and unrelated JVM errors still propagate`() {
        assertFailsWith<CancellationException> {
            runBlocking { reviewOperation { throw CancellationException("navigation") } }
        }
        assertFailsWith<AssertionError> {
            runBlocking { reviewOperation { throw AssertionError("not a linkage failure") } }
        }
    }

    @Test
    fun `successful work returns the loaded state`() = runBlocking {
        val loaded = QuickReviewPageState()
        assertSame(loaded, reviewOperation { loaded })
    }

    private suspend fun reviewOperation(load: suspend () -> QuickReviewPageState): QuickReviewPageState =
        recoverQuickReviewOperation(
            previous = QuickReviewPageState(busy = true, canUndo = true, reviewedCount = 3),
            fallback = "请重试。",
            onFailure = { it },
            operation = load
        )
}
