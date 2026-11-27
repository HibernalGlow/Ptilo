package org.nsh07.pomodoro.ui.quickreview.stack

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class TestFrameClock : MonotonicFrameClock {
    private var frameTimeNanos = 0L
    override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
        frameTimeNanos += 16_000_000L
        return onFrame(frameTimeNanos)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StackReviewEngineTest {

    @Test
    fun metricsRespectMinOfCardAndViewportFormula() {
        val config = StackReviewConfig(
            switchThresholdFraction = 0.18f,
            expandThresholdFraction = 0.68f
        )
        val metrics = StackGeometry.computeMetrics(
            viewportHeightPx = 1000f,
            cardHeightPx = 800f,
            config = config
        )
        // min(0.95 * 800 = 760, 0.68 * 1000 = 680) = 680
        assertEquals(680f, metrics.maxDragPx, 0.01f)
        assertEquals(680f * 0.18f, metrics.switchThresholdPx, 0.01f)
        assertEquals(680f * 0.68f, metrics.expandThresholdPx, 0.01f)
    }

    @Test
    fun collapsedOffsetConvergesAsGeometricSeries() {
        val peek = 12f
        val r = 0.5f
        val y1 = StackGeometry.collapsedOffsetY(1, peek, r)
        val y2 = StackGeometry.collapsedOffsetY(2, peek, r)
        val y3 = StackGeometry.collapsedOffsetY(3, peek, r)
        val y10 = StackGeometry.collapsedOffsetY(10, peek, r)

        assertEquals(12f, y1, 0.01f)
        assertEquals(18f, y2, 0.01f)
        assertEquals(21f, y3, 0.01f)
        assertTrue(y10 < 24f, "Geometric series must converge below P/(1-r)=24, got $y10")
    }

    @Test
    fun fastFlingTriggersSwitchOnlyAndNeverAccidentalExpand() {
        val config = StackReviewConfig()
        val metrics = StackGeometry.computeMetrics(1000f, 800f, config)

        // Small distance + very high downward velocity -> Switch, NOT Expand
        val fastTarget = StackGeometry.resolveSettleTarget(
            distancePx = 40f,
            velocityY = 3000f,
            metrics = metrics,
            config = config,
            hasNext = true
        )
        assertEquals(SettleTarget.Switch, fastTarget)

        // Below switch threshold + low velocity -> Return
        val returnTarget = StackGeometry.resolveSettleTarget(
            distancePx = 40f,
            velocityY = 200f,
            metrics = metrics,
            config = config,
            hasNext = true
        )
        assertEquals(SettleTarget.Return, returnTarget)

        // Reaching expand threshold -> Expand
        val expandTarget = StackGeometry.resolveSettleTarget(
            distancePx = metrics.expandThresholdPx,
            velocityY = 0f,
            metrics = metrics,
            config = config,
            hasNext = true
        )
        assertEquals(SettleTarget.Expand, expandTarget)

        // Last card cannot switch or expand
        val lastCardTarget = StackGeometry.resolveSettleTarget(
            distancePx = metrics.maxDragPx,
            velocityY = 2500f,
            metrics = metrics,
            config = config,
            hasNext = false
        )
        assertEquals(SettleTarget.Return, lastCardTarget)
    }

    @Test
    fun rubberBandDampsOvershootAndNegativePull() {
        val maxDrag = 500f
        val neg = StackGeometry.applyRubberBand(-300f, maxDrag, enabled = true)
        assertTrue(neg < 0f && neg > -70f, "Negative drag should be softly damped, got $neg")

        val over = StackGeometry.applyRubberBand(1000f, maxDrag, enabled = true)
        assertTrue(over > maxDrag && over < maxDrag * 1.28f, "Overshoot should converge asymptotically, got $over")
    }

    @Test
    fun stateMachineHandlesSwitchUndoExpandAndSelectCard() = runTest {
        val testScope = TestScope(StandardTestDispatcher(testScheduler) + TestFrameClock())
        val items = listOf(
            StackReviewItem("A", "Card A"),
            StackReviewItem("B", "Card B"),
            StackReviewItem("C", "Card C"),
            StackReviewItem("D", "Card D"),
        )
        val committed = mutableListOf<String>()
        val state = StackReviewState(
            initialItems = items,
            initialConfig = StackReviewConfig(),
            scope = testScope,
            onCommitHistory = { committed += it.id }
        )
        state.updateMetrics(viewportHeightPx = 1000f, cardHeightPx = 800f)

        assertEquals(ReviewPhase.Collapsed, state.phase)
        assertEquals("A", state.currentItem?.id)

        // 1. Short drag -> Switch A to history, promote B
        assertTrue(state.onDragStart())
        assertEquals(ReviewPhase.Dragging, state.phase)
        state.onDragDelta(state.metrics.switchThresholdPx + 20f)
        testScope.advanceUntilIdle()
        state.onDragEnd(velocityY = 0f)
        testScope.advanceUntilIdle()

        assertEquals(ReviewPhase.Collapsed, state.phase)
        assertEquals("B", state.currentItem?.id)
        assertEquals(listOf("A"), state.historyIds)
        assertEquals(listOf("A"), committed)

        // 2. Undo restores A
        assertTrue(state.undo())
        testScope.advanceUntilIdle()
        assertEquals(ReviewPhase.Collapsed, state.phase)
        assertEquals("A", state.currentItem?.id)
        assertTrue(state.historyIds.isEmpty())

        // 3. Long drag -> Expand commits A to history, enters Expanded with B first
        assertTrue(state.onDragStart())
        state.onDragDelta(state.metrics.expandThresholdPx + 30f)
        testScope.advanceUntilIdle()
        state.onDragEnd(velocityY = 0f)
        testScope.advanceUntilIdle()

        assertEquals(ReviewPhase.Expanded, state.phase)
        assertEquals("B", state.currentItem?.id)
        assertEquals(listOf("A"), state.historyIds)

        // 4. Selecting C in Expanded promotes C and collapses back
        state.selectCardInExpanded("C")
        testScope.advanceUntilIdle()
        assertEquals(ReviewPhase.Collapsed, state.phase)
        assertEquals("C", state.currentItem?.id)

        // 5. Syncing items preserves stable ID even if list is reordered/filtered
        state.syncItems(listOf(StackReviewItem("D", "Card D"), StackReviewItem("C", "Card C")))
        assertEquals(1, state.currentIndex)
        assertEquals("C", state.currentItem?.id)
        assertFalse(state.hasNext)
    }

    @Test
    fun switchGeometryKeepsUnifiedCornerRadiusAndSeamlessPromotion() {
        val config = StackReviewConfig()
        val metrics = StackGeometry.computeMetrics(1000f, 700f, config)
        val density = 2f
        val fullExit = (metrics.cardHeightPx + 64f * density).coerceAtLeast(metrics.maxDragPx * 1.15f)

        val leavingAtEnd = StackGeometry.computeCardGeometry(
            relativeIndex = 0,
            dragDistancePx = fullExit,
            progress = 1f,
            metrics = metrics,
            config = config,
            density = density,
            phase = ReviewPhase.SettlingSwitch
        )
        val promotedB = StackGeometry.computeCardGeometry(
            relativeIndex = 1,
            dragDistancePx = fullExit,
            progress = 1f,
            metrics = metrics,
            config = config,
            density = density,
            phase = ReviewPhase.SettlingSwitch
        )
        val promotedC = StackGeometry.computeCardGeometry(
            relativeIndex = 2,
            dragDistancePx = fullExit,
            progress = 1f,
            metrics = metrics,
            config = config,
            density = density,
            phase = ReviewPhase.SettlingSwitch
        )
        val restingB = StackGeometry.computeCardGeometry(
            relativeIndex = 1,
            dragDistancePx = 0f,
            progress = 0f,
            metrics = metrics,
            config = config,
            density = density,
            phase = ReviewPhase.Collapsed
        )

        assertEquals(24f, leavingAtEnd.cornerRadiusDp, 0.01f)
        assertEquals(24f, promotedB.cornerRadiusDp, 0.01f)
        assertEquals(24f, promotedC.cornerRadiusDp, 0.01f)
        assertEquals(24f, restingB.cornerRadiusDp, 0.01f)

        assertEquals(0f, leavingAtEnd.alpha, 0.01f)
        assertEquals(0f, promotedB.offsetY, 0.01f)
        assertEquals(1f, promotedB.scale, 0.01f)
        assertEquals(1f, promotedB.alpha, 0.01f)
        assertEquals(0f, promotedB.rotationZ, 0.01f)
        assertEquals(restingB.offsetY, promotedC.offsetY, 0.01f)
        assertEquals(restingB.scale, promotedC.scale, 0.01f)
        assertEquals(restingB.alpha, promotedC.alpha, 0.01f)
    }
}
