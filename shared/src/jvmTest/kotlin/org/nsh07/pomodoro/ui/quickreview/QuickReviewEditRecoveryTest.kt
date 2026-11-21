package org.nsh07.pomodoro.ui.quickreview

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.ui.refillEditedQuickReview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuickReviewEditRecoveryTest {
    @Test
    fun `a failed refill after reset leaves a clean retryable state not the old batch`() = runBlocking {
        val clean = QuickReviewPageState(preferences = QuickReviewPreferences(batchSize = 37))
        val result = refillEditedQuickReview(clean) { throw IllegalStateException("offline") }
        assertNull(result.batch)
        assertFalse(result.busy)
        assertEquals(clean.preferences, result.preferences)
        assertTrue(result.error.orEmpty().contains("旧批次不会恢复"))
    }

    @Test
    fun `layout only editing does not refetch an existing batch`() = runBlocking {
        val clean = QuickReviewPageState(batch = QuickReviewBatchSnapshot("keep", 1, 0, listOf(1), listOf(work(1))))
        assertEquals(clean, refillEditedQuickReview(clean) { error("Must not refetch") })
    }

    @Test
    fun `successful refill returns the new batch and cancellation is propagated`(): Unit = runBlocking {
        val clean = QuickReviewPageState()
        val fresh = clean.copy(batch = QuickReviewBatchSnapshot("fresh", 1, 0, listOf(1), listOf(work(1))))
        assertEquals(fresh, refillEditedQuickReview(clean) { fresh })
        assertFailsWith<CancellationException> { refillEditedQuickReview(clean) { throw CancellationException() } }
    }
}
