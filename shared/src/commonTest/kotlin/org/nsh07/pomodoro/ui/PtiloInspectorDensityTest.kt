package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloInspectorDensityTest {
    @Test
    fun hidesOnlyTheSingleTabWhenEnabled() {
        assertFalse(showArtworkTabPicker(0, hideSingle = false))
        assertFalse(showArtworkTabPicker(1, hideSingle = true))
        assertTrue(showArtworkTabPicker(1, hideSingle = false))
        assertTrue(showArtworkTabPicker(2, hideSingle = true))
    }

    @Test
    fun thumbnailColumnsFitWithTheirGapsAtNarrowWidths() {
        assertEquals(1, relatedPreviewColumns(72f))
        assertEquals(2, relatedPreviewColumns(231f))
        assertEquals(3, relatedPreviewColumns(232f))
        assertEquals(4, relatedPreviewColumns(340f))
        assertEquals(5, relatedPreviewColumns(620f))
    }

    @Test
    fun shortSidebarCanLayOutSingleAndMultiPageImagesWithSectionsPresent() {
        for (pageCount in listOf(1, 3)) {
            val layout = solveZeroScrollSidebarLayout(
                availableWidthDp = 300f,
                availableHeightDp = 400f,
                imageAspectRatio = 0.75f,
                pageCount = pageCount
            )
            assertTrue(layout.mediaSlotHeightDp > 0f)
            assertTrue(layout.mediaSlotWidthDp <= 300f)
        }
    }
}
