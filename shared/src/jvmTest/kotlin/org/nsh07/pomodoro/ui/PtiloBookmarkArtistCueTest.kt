package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloBookmarkArtistCueTest {
    @AfterTest
    fun tearDown() {
        PtiloBookmarkArtistCueStore.dismiss()
    }

    @Test
    fun `cue triggers only when transitioning from unbookmarked to bookmarked with an artist target`() {
        assertTrue(shouldTriggerBookmarkArtistCue(wasBookmarked = false, nowBookmarked = true, hasArtistTarget = true))
        assertFalse(shouldTriggerBookmarkArtistCue(wasBookmarked = true, nowBookmarked = false, hasArtistTarget = true))
        assertFalse(shouldTriggerBookmarkArtistCue(wasBookmarked = true, nowBookmarked = true, hasArtistTarget = true))
        assertFalse(shouldTriggerBookmarkArtistCue(wasBookmarked = false, nowBookmarked = true, hasArtistTarget = false))
    }

    @Test
    fun `global store keeps only one active cue and ignores stale dismissals`() {
        PtiloBookmarkArtistCueStore.show("masonry:101", 101L)
        assertTrue(PtiloBookmarkArtistCueStore.isActive("masonry:101", 101L))

        PtiloBookmarkArtistCueStore.show("social:202", 202L)
        assertFalse(PtiloBookmarkArtistCueStore.isActive("masonry:101", 101L))
        assertTrue(PtiloBookmarkArtistCueStore.isActive("social:202", 202L))

        // Dismissing previous card must not clear the newly active card
        PtiloBookmarkArtistCueStore.dismiss("masonry:101")
        assertTrue(PtiloBookmarkArtistCueStore.isActive("social:202", 202L))

        PtiloBookmarkArtistCueStore.dismiss("social:202")
        assertFalse(PtiloBookmarkArtistCueStore.isActive("social:202", 202L))
    }

    @Test
    fun `start attached placement anchors left of bookmark button and flips above near left edge`() {
        val normal = resolveBookmarkArtistPlacement(
            anchorBounds = IntRect(left = 300, top = 200, right = 340, bottom = 240),
            popupSize = IntSize(width = 160, height = 36),
            windowSize = IntSize(width = 800, height = 600),
            preferredPlacement = BookmarkArtistCuePlacement.START_ATTACHED,
            gapPx = 6,
            marginPx = 8
        )
        assertEquals(IntOffset(x = 134, y = 202), normal)

        val nearLeftEdge = resolveBookmarkArtistPlacement(
            anchorBounds = IntRect(left = 40, top = 200, right = 80, bottom = 240),
            popupSize = IntSize(width = 160, height = 36),
            windowSize = IntSize(width = 800, height = 600),
            preferredPlacement = BookmarkArtistCuePlacement.START_ATTACHED,
            gapPx = 6,
            marginPx = 8
        )
        assertEquals(IntOffset(x = 8, y = 158), nearLeftEdge)
    }

    @Test
    fun `above center placement floats above bookmark button and flips below near top edge`() {
        val normal = resolveBookmarkArtistPlacement(
            anchorBounds = IntRect(left = 360, top = 500, right = 400, bottom = 540),
            popupSize = IntSize(width = 180, height = 36),
            windowSize = IntSize(width = 800, height = 600),
            preferredPlacement = BookmarkArtistCuePlacement.ABOVE_CENTER,
            gapPx = 8,
            marginPx = 8
        )
        assertEquals(IntOffset(x = 290, y = 456), normal)

        val nearTopEdge = resolveBookmarkArtistPlacement(
            anchorBounds = IntRect(left = 360, top = 12, right = 400, bottom = 52),
            popupSize = IntSize(width = 180, height = 36),
            windowSize = IntSize(width = 800, height = 600),
            preferredPlacement = BookmarkArtistCuePlacement.ABOVE_CENTER,
            gapPx = 8,
            marginPx = 8
        )
        assertEquals(IntOffset(x = 290, y = 60), nearTopEdge)
    }
}
