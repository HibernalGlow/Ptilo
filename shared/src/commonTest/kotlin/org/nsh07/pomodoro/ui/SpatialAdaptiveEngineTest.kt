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

    @Test
    fun desktopSidebarPortraitArtworkFillsWidthWithoutHorizontalBlackBars() {
        // 420x820 桌面侧栏展示 0.65 比例竖图时，顶部预留高度按自然满宽放开，左右无黑边浪费
        val geom = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 420f,
            canvasHeight = 820f,
            imageAspectRatio = 0.65f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            isCompactScreen = true,
            isMultiPage = false
        )
        assertFalse(geom.isSideFirstLayout)
        assertTrue(geom.mediaRect.width >= 400f, "Expected full-width portrait fit, got ${geom.mediaRect.width}")
        assertTrue(geom.bottomPanelRect.height >= 116f)
    }

    @Test
    fun desktopWideCanvasUsesAreaFirstSupportingPaneForPortraitRegularLandscapeAndUltrawide() {
        // 1. 竖图宽余量：方案 A 左右翼三栏便当，画作居中、左右独立便当翼回收全部余宽
        val portrait = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f,
            canvasHeight = 800f,
            imageAspectRatio = 0.7f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            isCompactScreen = false,
            isMultiPage = false
        )
        assertTrue(portrait.isSideFirstLayout)
        assertEquals(org.nsh07.pomodoro.ui.spatial.SpatialBentoTopology.FLANKING_THREE_COLUMN, portrait.bentoTopology)
        assertEquals(0f, portrait.bottomPanelRect.height)
        assertTrue(portrait.leftWingPanelRect.width >= 270f)
        assertTrue(portrait.sidePanelRect.width >= 270f)
        assertTrue(portrait.mediaRect.height >= 760f)
        assertTrue(kotlin.math.abs(portrait.mediaRect.centerX - 640f) < 2f)

        // 1b. 收起三栏翼后画作占满画布，左右翼宽度归零
        val portraitCollapsed = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f,
            canvasHeight = 800f,
            imageAspectRatio = 0.7f,
            expandX = 1f,
            expandY = 0f,
            flipProgress = 0f,
            isCompactScreen = false,
            isMultiPage = false
        )
        assertEquals(0f, portraitCollapsed.leftWingPanelRect.width)
        assertEquals(0f, portraitCollapsed.sidePanelRect.width)

        // 2. 中等余量方图（1:1）：方案 B 贴左 + 右侧双栏便当，取消 440dp 限宽
        val square = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f,
            canvasHeight = 800f,
            imageAspectRatio = 1.0f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            isCompactScreen = false,
            isMultiPage = false
        )
        assertTrue(square.isSideFirstLayout)
        assertEquals(org.nsh07.pomodoro.ui.spatial.SpatialBentoTopology.LEFT_HERO_DUAL_BENTO, square.bentoTopology)
        assertEquals(0f, square.leftWingPanelRect.width)
        assertTrue(square.sidePanelRect.width >= 520f)
        assertTrue(square.mediaRect.left <= 16f)

        // 3. 常规横图（4:3、3:2）：方案 B 贴左 + 右侧单栏独立浮卡
        for (ratio in listOf(4f / 3f, 1.5f)) {
            val regularLandscape = SpatialAdaptiveEngine.computeLayout(
                canvasWidth = 1280f,
                canvasHeight = 800f,
                imageAspectRatio = ratio,
                expandX = 0f,
                expandY = 0f,
                flipProgress = 0f,
                isCompactScreen = false,
                isMultiPage = false
            )
            assertTrue(regularLandscape.isSideFirstLayout, "Expected side-first supporting pane for ratio=$ratio")
            assertEquals(org.nsh07.pomodoro.ui.spatial.SpatialBentoTopology.LEFT_HERO_SINGLE_BENTO, regularLandscape.bentoTopology)
            assertEquals(0f, regularLandscape.bottomPanelRect.height)
            assertTrue(regularLandscape.mediaRect.width >= 800f)
        }

        // 4. 超宽全景图（2.2:1）：自动切换为上下堆叠，下方释放宽幅无外框双列 Bento 空间
        val ultrawide = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f,
            canvasHeight = 800f,
            imageAspectRatio = 2.2f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            isCompactScreen = false,
            isMultiPage = false
        )
        assertFalse(ultrawide.isSideFirstLayout)
        assertEquals(org.nsh07.pomodoro.ui.spatial.SpatialBentoTopology.STACKED_BOTTOM, ultrawide.bentoTopology)
        assertTrue(ultrawide.bottomPanelRect.height >= 180f)
        assertTrue(ultrawide.mediaRect.width >= 1200f)
    }

    @Test
    fun hoverPeekDoesNotShiftBottomOrSidePanels() {
        val baseline = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f,
            canvasHeight = 800f,
            imageAspectRatio = 2.2f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            hoverPeekX = 0f,
            hoverPeekY = 0f,
            isCompactScreen = false,
            isMultiPage = false
        )
        val hovered = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f,
            canvasHeight = 800f,
            imageAspectRatio = 2.2f,
            expandX = 0f,
            expandY = 0f,
            flipProgress = 0f,
            hoverPeekX = 1f,
            hoverPeekY = 1f,
            isCompactScreen = false,
            isMultiPage = false
        )
        assertEquals(baseline.bottomPanelRect, hovered.bottomPanelRect)
        assertEquals(baseline.sidePanelRect, hovered.sidePanelRect)
        assertEquals(baseline.mediaRect, hovered.mediaRect)
    }

    @Test
    fun bottomPanelLeftSwipeOpensViewerForBothPortraitAndLandscapeWithoutConflictingWithRightSwipe() {
        for (ratio in listOf(0.7f, 1.6f)) {
            val leftLock = SpatialAdaptiveEngine.resolveDirectionLock(
                startRegion = ResidualRegion.VERTICAL_RESIDUAL,
                dx = -36f,
                dy = 4f,
                isMultiPage = false,
                atFirstPage = true,
                atLastPage = true,
                expandX = 0f,
                expandY = 0f,
                flipProgress = 0f,
                startedAboveBottomPanel = false
            )
            assertEquals(SpatialAxisLock.OPEN_VIEWER, leftLock, "Expected OPEN_VIEWER on left swipe for ratio=$ratio")

            val rightLock = SpatialAdaptiveEngine.resolveDirectionLock(
                startRegion = ResidualRegion.VERTICAL_RESIDUAL,
                dx = 36f,
                dy = 4f,
                isMultiPage = false,
                atFirstPage = true,
                atLastPage = true,
                expandX = 0f,
                expandY = 0f,
                flipProgress = 0f,
                startedAboveBottomPanel = false
            )
            assertEquals(SpatialAxisLock.HORIZONTAL_X, rightLock, "Expected HORIZONTAL_X on right swipe for ratio=$ratio")
        }

        // 侧栏已展开时，左滑依然走 HORIZONTAL_X 收起侧栏，不误触阅读器
        val closeSideLock = SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion = ResidualRegion.VERTICAL_RESIDUAL,
            dx = -36f,
            dy = 4f,
            isMultiPage = false,
            atFirstPage = true,
            atLastPage = true,
            expandX = 1f,
            expandY = 0f,
            flipProgress = 0f,
            startedAboveBottomPanel = false
        )
        assertEquals(SpatialAxisLock.HORIZONTAL_X, closeSideLock)
        assertTrue(SpatialAdaptiveEngine.shouldTriggerOpenViewer(0.45f))
        assertFalse(SpatialAdaptiveEngine.shouldTriggerOpenViewer(0.15f))
    }

    @Test
    fun relatedFocusBoostElasticallyWidensSideBentoAcrossDesktopTopologies() {
        val flankingRest = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f, canvasHeight = 800f, imageAspectRatio = 0.7f,
            expandX = 0f, expandY = 0f, flipProgress = 0f, isCompactScreen = false, relatedFocusBoost = 0f
        )
        val flankingBoosted = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f, canvasHeight = 800f, imageAspectRatio = 0.7f,
            expandX = 0f, expandY = 0f, flipProgress = 0f, isCompactScreen = false, relatedFocusBoost = 1f
        )
        assertTrue(flankingBoosted.sidePanelRect.width > flankingRest.sidePanelRect.width + 60f)
        assertTrue(flankingBoosted.leftWingPanelRect.width < flankingRest.leftWingPanelRect.width)

        val dualRest = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f, canvasHeight = 800f, imageAspectRatio = 1.0f,
            expandX = 0f, expandY = 0f, flipProgress = 0f, isCompactScreen = false, relatedFocusBoost = 0f
        )
        val dualBoosted = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f, canvasHeight = 800f, imageAspectRatio = 1.0f,
            expandX = 0f, expandY = 0f, flipProgress = 0f, isCompactScreen = false, relatedFocusBoost = 1f
        )
        assertTrue(dualBoosted.sidePanelRect.width > dualRest.sidePanelRect.width + 40f)

        val singleRest = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f, canvasHeight = 800f, imageAspectRatio = 1.5f,
            expandX = 0f, expandY = 0f, flipProgress = 0f, isCompactScreen = false, relatedFocusBoost = 0f
        )
        val singleBoosted = SpatialAdaptiveEngine.computeLayout(
            canvasWidth = 1280f, canvasHeight = 800f, imageAspectRatio = 1.5f,
            expandX = 0f, expandY = 0f, flipProgress = 0f, isCompactScreen = false, relatedFocusBoost = 1f
        )
        assertTrue(singleBoosted.sidePanelRect.width > singleRest.sidePanelRect.width + 60f)
    }

    @Test
    fun scrollBorrowHysteresisPreventsBoundaryJitter() {
        assertFalse(SpatialAdaptiveEngine.resolveScrollBorrowTarget(scrollPx = 30, currentlyBoosted = false, enterThresholdPx = 48, exitThresholdPx = 12))
        assertTrue(SpatialAdaptiveEngine.resolveScrollBorrowTarget(scrollPx = 50, currentlyBoosted = false, enterThresholdPx = 48, exitThresholdPx = 12))
        assertTrue(SpatialAdaptiveEngine.resolveScrollBorrowTarget(scrollPx = 28, currentlyBoosted = true, enterThresholdPx = 48, exitThresholdPx = 12))
        assertFalse(SpatialAdaptiveEngine.resolveScrollBorrowTarget(scrollPx = 10, currentlyBoosted = true, enterThresholdPx = 48, exitThresholdPx = 12))
    }
}
