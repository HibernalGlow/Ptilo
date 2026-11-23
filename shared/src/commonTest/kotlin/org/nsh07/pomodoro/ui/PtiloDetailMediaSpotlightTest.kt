package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertTrue

class PtiloDetailMediaSpotlightTest {

    @Test
    fun endSpotlightKeepsPortraitAtTheLargestProportionalFit() {
        val metrics = computeDetailSpotlightMetrics(
            containerWidthDp = 1100f,
            containerHeightDp = 760f,
            imageAspectRatio = 0.72f,
            normalMediaSizeDp = 640f,
            edge = DetailSpotlightEdge.END,
            gapDp = 12f
        )
        assertTrue(metrics.edgePeekDp in 56f..76f, "Edge peek must stay visible and clickable: ${metrics.edgePeekDp}")
        assertTrue(metrics.expandedMediaSizeDp < 1100f - 50f, "Media must not fill 100% of container width")
        assertTrue(
            metrics.expandedMediaSizeDp == 640f,
            "When the image already fits its available height, hover must not enlarge the slot blindly"
        )
    }

    @Test
    fun endSpotlightExpandsLandscapeOnlyToTheAvailableProportionalWidth() {
        val metrics = computeDetailSpotlightMetrics(
            containerWidthDp = 1100f,
            containerHeightDp = 760f,
            imageAspectRatio = 1.6f,
            normalMediaSizeDp = 420f,
            edge = DetailSpotlightEdge.END,
            gapDp = 12f
        )
        assertTrue(metrics.expandedMediaSizeDp > 420f, "Landscape media should grow beyond its normal width")
        assertTrue(
            metrics.expandedMediaSizeDp <= 1100f - metrics.edgePeekDp - 12f + 0.01f,
            "Expanded width must leave the edge strip and gap visible"
        )
        assertTrue(
            metrics.expandedMediaSizeDp <= 760f * 1.6f + 0.01f,
            "Expanded width must stay within the image's proportional fit"
        )
    }

    @Test
    fun endSpotlightClampsAnOversizedNormalSlotToTheVisibleContainer() {
        val metrics = computeDetailSpotlightMetrics(
            containerWidthDp = 360f,
            containerHeightDp = 420f,
            imageAspectRatio = 1f,
            normalMediaSizeDp = 900f,
            edge = DetailSpotlightEdge.END,
            gapDp = 8f
        )
        assertTrue(
            metrics.expandedMediaSizeDp <= 360f - metrics.edgePeekDp - 8f + 0.01f,
            "Spotlight width must never exceed the visible container"
        )
    }

    @Test
    fun bottomSpotlightExpandsPortraitProportionallyWhileKeepingBottomEdgeVisible() {
        val metrics = computeDetailSpotlightMetrics(
            containerWidthDp = 360f,
            containerHeightDp = 760f,
            imageAspectRatio = 0.65f,
            normalMediaSizeDp = 320f,
            edge = DetailSpotlightEdge.BOTTOM,
            gapDp = 8f
        )
        assertTrue(metrics.edgePeekDp in 52f..68f, "Bottom peek strip must remain visible: ${metrics.edgePeekDp}")
        assertTrue(metrics.expandedMediaSizeDp > 320f, "Portrait media should grow proportionally taller")
        assertTrue(
            metrics.expandedMediaSizeDp <= 760f - metrics.edgePeekDp - 8f + 0.01f,
            "Expanded height must leave full edge peek band visible"
        )
    }

    @Test
    fun bottomSpotlightRespectsLandscapeNaturalRatioWithoutOverExpanding() {
        val metrics = computeDetailSpotlightMetrics(
            containerWidthDp = 360f,
            containerHeightDp = 780f,
            imageAspectRatio = 1.8f,
            normalMediaSizeDp = 200f,
            edge = DetailSpotlightEdge.BOTTOM,
            gapDp = 8f
        )
        // Natural height at full width 360dp for 1.8 aspect ratio is 200dp.
        assertTrue(metrics.expandedMediaSizeDp <= 220f, "Landscape image should stay proportional without giant blank voids")
        assertTrue(metrics.edgePeekDp >= 52f)
    }

    @Test
    fun spotlightStateSupportsDefaultOpenAndEdgeCollapse() {
        val state = DetailMediaSpotlightState(initialExpanded = true)
        assertTrue(state.expanded)
        assertTrue(state.pinnedOpen)

        state.collapseFromEdge()
        assertTrue(!state.expanded, "Clicking edge strip should collapse spotlight")
        assertTrue(!state.pinnedOpen, "Clicking edge strip should release default pin")

        state.syncDefaultExpanded(true)
        assertTrue(state.expanded)
        assertTrue(state.pinnedOpen)
    }

    @Test
    fun contextDefaultsDistinguishBrowsingScenesAndPersistOverrides() {
        val defaults = org.ptilo.core.domain.ArtworkDetailSettings()
        assertTrue(!defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.DISCOVER))
        assertTrue(!defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.SEARCH))
        assertTrue(!defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.LIBRARY))
        assertTrue(defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.FOLLOWING))
        assertTrue(defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.RECOMMENDED_ARTISTS))
        assertTrue(defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.QUICK_REVIEW))
        assertTrue(defaults.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.ARTIST_WORKSPACE))

        val customized = defaults
            .withMediaSpotlightForContext(org.ptilo.core.domain.DetailSpotlightContext.DISCOVER, true)
            .withMediaSpotlightForContext(org.ptilo.core.domain.DetailSpotlightContext.FOLLOWING, false)
        assertTrue(customized.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.DISCOVER))
        assertTrue(!customized.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.FOLLOWING))
        assertTrue(customized.isMediaSpotlightDefault(org.ptilo.core.domain.DetailSpotlightContext.QUICK_REVIEW))
    }

    @Test
    fun spotlightProfilesIsolateDesktopAndMobileSettingsAndSeamlessExit() {
        val base = org.ptilo.core.domain.ArtworkDetailSettings()
        val updated = base
            .withSpotlightProfile(
                org.ptilo.core.domain.DockPlatform.DESKTOP,
                base.spotlightProfile(org.ptilo.core.domain.DockPlatform.DESKTOP).copy(
                    seamlessExit = false,
                    overflowSidebar = true,
                    toolbarDock = org.ptilo.core.domain.DetailSpotlightToolbarDock.RIGHT
                )
            )
            .withMediaSpotlightForContext(
                org.ptilo.core.domain.DetailSpotlightContext.DISCOVER,
                true,
                org.ptilo.core.domain.DockPlatform.MOBILE
            )

        val desktop = updated.spotlightProfile(org.ptilo.core.domain.DockPlatform.DESKTOP)
        val mobile = updated.spotlightProfile(org.ptilo.core.domain.DockPlatform.MOBILE)
        assertTrue(!desktop.seamlessExit)
        assertTrue(desktop.overflowSidebar)
        assertTrue(!desktop.isDefaultFor(org.ptilo.core.domain.DetailSpotlightContext.DISCOVER))
        assertTrue(mobile.seamlessExit)
        assertTrue(!mobile.overflowSidebar)
        assertTrue(mobile.isDefaultFor(org.ptilo.core.domain.DetailSpotlightContext.DISCOVER))
    }
}
