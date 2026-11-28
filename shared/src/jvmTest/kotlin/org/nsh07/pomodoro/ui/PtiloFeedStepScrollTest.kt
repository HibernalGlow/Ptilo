package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PtiloFeedStepScrollTest {

    @Test
    fun singleColumnSocialFeedAdvancesNextAndReturnsPrevious() {
        val visible = listOf(
            StepScrollVisibleItem(index = 2, topY = 0),
            StepScrollVisibleItem(index = 3, topY = 480),
            StepScrollVisibleItem(index = 4, topY = 960),
        )

        // Swipe UP (negative delta) past threshold -> smooth scroll to item 3
        val next = resolveStepScrollTargetIndex(
            anchorIndex = 2,
            anchorOffsetPx = 0,
            totalCount = 10,
            visibleItems = visible,
            dragDeltaPx = -120f,
            thresholdPx = 100f
        )
        assertEquals(3, next)

        // Swipe DOWN (positive delta) at top of item 2 -> smooth scroll back to item 1
        val prev = resolveStepScrollTargetIndex(
            anchorIndex = 2,
            anchorOffsetPx = 0,
            totalCount = 10,
            visibleItems = visible,
            dragDeltaPx = 120f,
            thresholdPx = 100f
        )
        assertEquals(1, prev)

        // Swipe DOWN when item 2 is already scrolled down -> align back to top of item 2 first
        val align = resolveStepScrollTargetIndex(
            anchorIndex = 2,
            anchorOffsetPx = 160,
            totalCount = 10,
            visibleItems = visible,
            dragDeltaPx = 120f,
            thresholdPx = 100f
        )
        assertEquals(2, align)

        // Below threshold -> null (regular free scroll)
        assertNull(
            resolveStepScrollTargetIndex(
                anchorIndex = 2,
                anchorOffsetPx = 0,
                totalCount = 10,
                visibleItems = visible,
                dragDeltaPx = -40f,
                thresholdPx = 100f
            )
        )
    }

    @Test
    fun multiColumnWaterfallSkipsSameRowSiblingAndStepsByRow() {
        val twoColVisible = listOf(
            StepScrollVisibleItem(index = 4, topY = 0),
            StepScrollVisibleItem(index = 5, topY = 0),
            StepScrollVisibleItem(index = 6, topY = 260),
            StepScrollVisibleItem(index = 7, topY = 290),
        )

        // Swipe UP skips sibling #5 (same topY=0) and targets #6 (first item strictly below)
        val nextRow = resolveStepScrollTargetIndex(
            anchorIndex = 4,
            anchorOffsetPx = 0,
            totalCount = 20,
            visibleItems = twoColVisible,
            dragDeltaPx = -150f,
            thresholdPx = 100f
        )
        assertEquals(6, nextRow)

        // Swipe DOWN steps back by 2 (top row width) to #2
        val prevRow = resolveStepScrollTargetIndex(
            anchorIndex = 4,
            anchorOffsetPx = 0,
            totalCount = 20,
            visibleItems = twoColVisible,
            dragDeltaPx = 150f,
            thresholdPx = 100f
        )
        assertEquals(2, prevRow)
    }
}
