package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.spatial.ImagePresentationStage
import org.nsh07.pomodoro.ui.spatial.ResidualRegion
import org.nsh07.pomodoro.ui.spatial.SpatialAdaptiveEngine
import org.nsh07.pomodoro.ui.spatial.SpatialAxisLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpatialAdaptiveEngineTest {

    @Test
    fun residualHitTestRoutesBottomAreaForRightSwipeAndKeepsImageCoreForCarousel() {
        val geom = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 400f,
            canvasHeight = 800f,
            imageAspectRatio = 0.7f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            isMultiPage = true
        )
        assertEquals(400f, geom.mediaRect.width)
        assertTrue(geom.bottomPanelRect.height >= 116f)
        assertFalse(geom.showCollapseYButton)

        val bottomRegion = SpatialAdaptiveEngine.hitTestResidualRegion(
            x = 120f,
            y = geom.bottomPanelRect.top + 30f,
            baseImageRect = geom.baseImageRect,
            bottomPanelTop = geom.bottomPanelRect.top
        )
        assertEquals(ResidualRegion.VERTICAL_RESIDUAL, bottomRegion)
        assertEquals(
            SpatialAxisLock.HORIZONTAL_X,
            SpatialAdaptiveEngine.resolveDirectionLock(
                startRegion = bottomRegion,
                dx = 40f,
                dy = 4f,
                isMultiPage = true,
                atFirstPage = true,
                atLastPage = false,
                expandX = 0f,
                expandY = 0f,
                flipProgress = 0f
            )
        )

        assertEquals(
            SpatialAxisLock.NONE,
            SpatialAdaptiveEngine.resolveDirectionLock(
                startRegion = ResidualRegion.IMAGE_CORE,
                dx = -45f,
                dy = 3f,
                isMultiPage = true,
                atFirstPage = false,
                atLastPage = true,
                expandX = 0f,
                expandY = 0f,
                flipProgress = 0f
            )
        )
    }

    @Test
    fun compactScreenSwipeSnapsLightlyAndMergesThumbnailIntoSidePanel() {
        // 移动端轻轻一滑（16% 位移）即一步展开到 1f，避免卡在半截
        assertEquals(1f, SpatialAdaptiveEngine.snapAxisProgress(0.16f, isCompactScreen = true))
        assertEquals(0f, SpatialAdaptiveEngine.snapAxisProgress(0.08f, isCompactScreen = true))

        // 移动端侧栏展开时直接铺满全宽并将图片缩略图融进侧栏顶部，不留黑边
        val sideExpanded = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 400f,
            canvasHeight = 800f,
            imageAspectRatio = 1.5f,
            expandX = 1f,
            expandY = 0f,
            flipProgress = 0f,
            isCompactScreen = true,
            isMultiPage = false
        )
        assertEquals(400f, sideExpanded.sidePanelRect.width)
        assertTrue(sideExpanded.thumbnailMergedIntoSidePanel)
        assertEquals(1f, sideExpanded.thumbnailDockAlpha)
        assertEquals(ImagePresentationStage.THUMBNAIL, sideExpanded.stage)
        assertTrue(sideExpanded.showCollapseXButton)
    }

    @Test
    fun topToBottomSwipeOnImageCoreLocksToFlipFoldAndShowsQuickCollapseButtons() {
        val lock = SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion = ResidualRegion.IMAGE_CORE,
            dx = 4f,
            dy = 28f,
            isMultiPage = true,
            atFirstPage = true,
            atLastPage = false,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f
        )
        assertEquals(SpatialAxisLock.FLIP_FOLD, lock)

        val flipped = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 400f,
            canvasHeight = 800f,
            imageAspectRatio = 0.75f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 1f,
            isMultiPage = true
        )
        assertEquals(ImagePresentationStage.THUMBNAIL, flipped.stage)
        assertTrue(flipped.showCollapseYButton)
        assertFalse(flipped.showCollapseXButton)
    }
}
