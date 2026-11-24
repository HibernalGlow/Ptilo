package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.spatial.ImagePresentationStage
import org.nsh07.pomodoro.ui.spatial.ResidualRegion
import org.nsh07.pomodoro.ui.spatial.SpatialAdaptiveEngine
import org.nsh07.pomodoro.ui.spatial.SpatialAxisLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpatialAdaptiveEngineTest {

    @Test
    fun residualHitTestSeparatesHorizontalVerticalAndIntersectionRegions() {
        // 竖图在宽屏画布下两侧有大面积横向剩余空间
        val basePortrait = SpatialAdaptiveEngine.computeBaseImageRect(
            canvasWidth = 1000f,
            canvasHeight = 700f,
            imageAspectRatio = 0.6f
        )
        assertEquals(
            ResidualRegion.HORIZONTAL_RESIDUAL,
            SpatialAdaptiveEngine.hitTestResidualRegion(50f, 350f, basePortrait)
        )
        assertEquals(
            ResidualRegion.IMAGE_CORE,
            SpatialAdaptiveEngine.hitTestResidualRegion(500f, 350f, basePortrait)
        )
        assertEquals(
            ResidualRegion.INTERSECTION,
            SpatialAdaptiveEngine.hitTestResidualRegion(20f, 10f, basePortrait)
        )

        // 横图在竖屏画布下上下有大面积纵向剩余空间
        val baseLandscape = SpatialAdaptiveEngine.computeBaseImageRect(
            canvasWidth = 400f,
            canvasHeight = 800f,
            imageAspectRatio = 1.8f
        )
        assertEquals(
            ResidualRegion.VERTICAL_RESIDUAL,
            SpatialAdaptiveEngine.hitTestResidualRegion(200f, 740f, baseLandscape)
        )
    }

    @Test
    fun continuousStagesProgressFromFullToThumbnailAndSupportDualAxis() {
        val full = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 960f,
            canvasHeight = 720f,
            imageAspectRatio = 0.75f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f
        )
        assertEquals(ImagePresentationStage.FULL, full.stage)
        assertEquals(0f, full.sidePanelRect.width)
        assertEquals(0f, full.bottomPanelRect.height)

        val peek = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 960f,
            canvasHeight = 720f,
            imageAspectRatio = 0.75f,
            expandX = 0f,
            expandY = 0.34f,
            flipProgress = 0f
        )
        assertEquals(ImagePresentationStage.PEEK, peek.stage)
        assertTrue(peek.mediaRect.height < full.mediaRect.height)
        assertTrue(peek.bottomPanelRect.height > 100f)

        val dual = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 960f,
            canvasHeight = 720f,
            imageAspectRatio = 0.75f,
            expandX = 0.68f,
            expandY = 0.68f,
            flipProgress = 0f
        )
        assertEquals(ImagePresentationStage.DOCK, dual.stage)
        assertTrue(dual.isDualAxisActive)
        assertTrue(dual.sidePanelRect.width > 150f)
        assertTrue(dual.bottomPanelRect.height > 200f)

        val flipped = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 400f,
            canvasHeight = 800f,
            imageAspectRatio = 0.75f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 1f
        )
        assertEquals(ImagePresentationStage.THUMBNAIL, flipped.stage)
        assertEquals(1f, flipped.thumbnailDockAlpha)
        assertEquals(0f, flipped.flipTiltDegrees)
    }

    @Test
    fun topToBottomSwipeOnImageCoreLocksToFlipFoldAndMidFlipHas3DTilt() {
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

        val midFlip = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 400f,
            canvasHeight = 800f,
            imageAspectRatio = 0.75f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0.5f
        )
        assertTrue(midFlip.flipTiltDegrees > 15f)
        assertEquals(1f, SpatialAdaptiveEngine.snapFlipProgress(0.32f))
        assertEquals(0f, SpatialAdaptiveEngine.snapFlipProgress(0.15f))
    }
}
