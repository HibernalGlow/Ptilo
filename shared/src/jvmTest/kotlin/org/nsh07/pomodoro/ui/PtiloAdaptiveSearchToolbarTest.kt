package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloAdaptiveSearchToolbarTest {

    @Test
    fun staysInlineWhenRequiredWidthFits() {
        assertFalse(
            shouldPromoteSearchBarToOwnRow(
                inlineBarWidthPx = 480,
                requiredBarWidthPx = 380,
                currentlySplit = false,
                collapseHysteresisPx = 28
            )
        )
    }

    @Test
    fun promotesWhenQueryOrChromeExceedsInlineWidth() {
        assertTrue(
            shouldPromoteSearchBarToOwnRow(
                inlineBarWidthPx = 320,
                requiredBarWidthPx = 373,
                currentlySplit = false,
                collapseHysteresisPx = 28
            )
        )
    }

    @Test
    fun hysteresisPreventsFlickerNearThreshold() {
        // Already split: required width is slightly below inline width, but still inside hysteresis band
        assertTrue(
            shouldPromoteSearchBarToOwnRow(
                inlineBarWidthPx = 400,
                requiredBarWidthPx = 385,
                currentlySplit = true,
                collapseHysteresisPx = 28
            )
        )
        // Once required width clears the hysteresis margin (400 - 28 = 372), it collapses back inline
        assertFalse(
            shouldPromoteSearchBarToOwnRow(
                inlineBarWidthPx = 400,
                requiredBarWidthPx = 372,
                currentlySplit = true,
                collapseHysteresisPx = 28
            )
        )
    }

    @Test
    fun promotesWhenInlineWidthIsZeroOrNegative() {
        assertTrue(
            shouldPromoteSearchBarToOwnRow(
                inlineBarWidthPx = 0,
                requiredBarWidthPx = 200,
                currentlySplit = false,
                collapseHysteresisPx = 28
            )
        )
    }
}
