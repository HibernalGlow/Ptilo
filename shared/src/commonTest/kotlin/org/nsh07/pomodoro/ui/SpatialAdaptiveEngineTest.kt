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
        assertFalse(geom.showUnifiedCollapsePill)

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
                flipProgress = 0f,
                startedAboveBottomPanel = false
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
                flipProgress = 0f,
                startedAboveBottomPanel = true
            )
        )
    }

    @Test
    fun compactScreenSymmetricSnapOpensAndClosesLightly() {
        // 展开时：轻滑 16% 即一步展开
        assertEquals(1f, SpatialAdaptiveEngine.snapAxisProgress(0.16f, isCompactScreen = true, wasExpanded = false))
        assertEquals(0f, SpatialAdaptiveEngine.snapAxisProgress(0.08f, isCompactScreen = true, wasExpanded = false))
        // 收起时：反向轻滑 18%（进度降到 0.82）即一步收起回原图
        assertEquals(0f, SpatialAdaptiveEngine.snapAxisProgress(0.82f, isCompactScreen = true, wasExpanded = true))
        assertEquals(1f, SpatialAdaptiveEngine.snapAxisProgress(0.92f, isCompactScreen = true, wasExpanded = true))

        // 移动端侧栏展开时铺满全宽、缩略图融进侧栏，且只显示唯一收起胶囊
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
        assertEquals(ImagePresentationStage.THUMBNAIL, sideExpanded.stage)
        assertTrue(sideExpanded.showUnifiedCollapsePill)
    }

    @Test
    fun topToBottomSwipeAboveBottomPanelReliablyLocksToFlipFold() {
        val lock = SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion = ResidualRegion.IMAGE_CORE,
            dx = 4f,
            dy = 24f,
            isMultiPage = true,
            atFirstPage = true,
            atLastPage = false,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            startedAboveBottomPanel = true
        )
        assertEquals(SpatialAxisLock.FLIP_FOLD, lock)
        assertEquals(1f, SpatialAdaptiveEngine.snapFlipProgress(0.24f, wasFlipped = false))
        assertEquals(0f, SpatialAdaptiveEngine.snapFlipProgress(0.78f, wasFlipped = true))
    }
}
