package org.nsh07.pomodoro.ui.spatial

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 图片在空间画布中的连续展示阶段（由展开进度连续推导，而非硬切档位）。
 */
enum class ImagePresentationStage {
    /** 完整图片最大化 Fit 显示，剩余空间自然填充基础信息（零黑边浪费）。 */
    FULL,
    /** 保留大部分画面并露出边缘，信息区同步扩张。 */
    PEEK,
    /** 图片进一步缩小并停靠在画布可用角落。 */
    DOCK,
    /** 图片翻折/收拢为缩略图条并融进当前面板，主体空间完整让给信息与操作。 */
    THUMBNAIL
}

/**
 * 基于“图片边界 vs 画布边界”实时计算出的剩余空间几何分区。
 */
enum class ResidualRegion {
    /** 图片本体区域：横向完全留给多图轮播翻页，向下拉触发翻折收起，向上推可渐进展开。 */
    IMAGE_CORE,
    /** 左右横向剩余空间。 */
    HORIZONTAL_RESIDUAL,
    /** 底部信息/剩余空间区域：支持上滑展开 / 下滑收起 Y 轴，以及右滑展开 / 左滑收起 X 轴侧栏。 */
    VERTICAL_RESIDUAL,
    /** 横纵剩余空间交汇区。 */
    INTERSECTION
}

/**
 * 手势方向锁定（Directional Lock），避免单次手势同时拉扯多轴或与轮播翻页冲突。
 */
enum class SpatialAxisLock {
    NONE,
    HORIZONTAL_X,
    VERTICAL_Y,
    FLIP_FOLD,
    /** 底部可操作区域在侧栏未展开时直接左滑进入全屏大图阅读器（横竖图通用）。 */
    OPEN_VIEWER
}

/**
 * 跨平台轻量矩形（单位与输入画布一致，通常为 dp 或 px）。
 */
data class SpatialRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width * 0.5f
    val centerY: Float get() = top + height * 0.5f

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom
}

/**
 * 桌面端与宽画布下的自适应便当拓扑：
 * - [FLANKING_THREE_COLUMN]：竖图/方图在宽余量下画作居中，左右两侧各浮一列无外框独立便当卡片（方案 A）；
 * - [LEFT_HERO_DUAL_BENTO]：中等宽余量或宽屏多图时画作贴左，右侧释放全部剩余宽度排两列独立便当卡片（方案 B 双栏）；
 * - [LEFT_HERO_SINGLE_BENTO]：常规横图（4:3 / 3:2）或较窄桌面窗口时画作贴左，右侧单列独立便当浮卡（方案 B 单栏）；
 * - [STACKED_BOTTOM]：超宽横图或移动端/紧凑侧栏时主图置顶，下方展开双列/单列便当信息区。
 */
enum class SpatialBentoTopology {
    STACKED_BOTTOM,
    FLANKING_THREE_COLUMN,
    LEFT_HERO_DUAL_BENTO,
    LEFT_HERO_SINGLE_BENTO
}

/**
 * 空间画布单帧几何布局解算结果。
 */
data class SpatialCanvasGeometry(
    val canvasWidth: Float,
    val canvasHeight: Float,
    val baseImageRect: SpatialRect,
    val mediaRect: SpatialRect,
    val sidePanelRect: SpatialRect,
    val bottomPanelRect: SpatialRect,
    val thumbnailDockAlpha: Float,
    val mediaContentAlpha: Float,
    val flipTiltDegrees: Float,
    val stage: ImagePresentationStage,
    val isDualAxisActive: Boolean,
    /** 任意方向展开（上滑、右滑或下拉翻折）时统一显示底部居中唯一一颗 Expressive 浮动收起胶囊。 */
    val showUnifiedCollapsePill: Boolean,
    /** 缩略图条是否已融进 X 轴侧栏顶部。 */
    val thumbnailMergedIntoSidePanel: Boolean,
    /** 桌面宽屏 + 竖图/方图/常规横图时自动采用侧边便当模式，不占用下方高度。 */
    val isSideFirstLayout: Boolean = false,
    /** 三栏翼式便当模式下的左侧独立便当列区域（非三栏模式时宽度为 0）。 */
    val leftWingPanelRect: SpatialRect = SpatialRect(0f, 0f, 0f, 0f),
    /** 当前生效的便当拓扑模式。 */
    val bentoTopology: SpatialBentoTopology = SpatialBentoTopology.STACKED_BOTTOM
)

/**
 * 空间自适应画布核心几何与手势协调引擎（纯函数，支持全平台单元测试）。
 */
object SpatialAdaptiveEngine {

    const val SNAP_FULL = 0f
    const val SNAP_PEEK = 0.34f
    const val SNAP_DOCK = 0.68f
    const val SNAP_THUMBNAIL = 1f

    fun computeBaseImageRect(
        canvasWidth: Float,
        canvasHeight: Float,
        imageAspectRatio: Float,
        inset: Float = 8f
    ): SpatialRect {
        val safeW = max(canvasWidth - inset * 2f, 1f)
        val safeH = max(canvasHeight - inset * 2f, 1f)
        val ratio = imageAspectRatio.coerceIn(0.32f, 2.5f)
        val canvasRatio = safeW / safeH
        val fitW: Float
        val fitH: Float
        if (ratio > canvasRatio) {
            fitW = safeW
            fitH = (safeW / ratio).coerceAtMost(safeH)
        } else {
            fitH = safeH
            fitW = (safeH * ratio).coerceAtMost(safeW)
        }
        return SpatialRect(
            left = (canvasWidth - fitW) * 0.5f,
            top = (canvasHeight - fitH) * 0.5f,
            width = fitW,
            height = fitH
        )
    }

    fun hitTestResidualRegion(
        x: Float,
        y: Float,
        baseImageRect: SpatialRect,
        bottomPanelTop: Float = Float.MAX_VALUE,
        edgeTolerance: Float = 16f
    ): ResidualRegion {
        if (y >= bottomPanelTop - 4f) return ResidualRegion.VERTICAL_RESIDUAL
        // 图片区域上方或本体都属于图片交互区，避免顶部边缘漏判导致下拉翻折失效
        if (y < bottomPanelTop - 4f && x >= baseImageRect.left && x <= baseImageRect.right) {
            return ResidualRegion.IMAGE_CORE
        }
        val inHorizontalBand = x < baseImageRect.left + edgeTolerance || x > baseImageRect.right - edgeTolerance
        val inVerticalBand = y > baseImageRect.bottom - edgeTolerance
        return when {
            inHorizontalBand && inVerticalBand -> ResidualRegion.INTERSECTION
            inHorizontalBand -> ResidualRegion.HORIZONTAL_RESIDUAL
            inVerticalBand -> ResidualRegion.VERTICAL_RESIDUAL
            else -> ResidualRegion.IMAGE_CORE
        }
    }

    /**
     * 结合起始空间区域、滑动矢量与当前展开状态，锁定唯一控制轴：
     * - 位于底栏以上（图片区/顶部区）向下滑（dy > 0 且未展开底栏）：始终锁定 [SpatialAxisLock.FLIP_FOLD] 下拉翻折；
     * - 翻折态或底栏展开态向下滑（列表在顶部时）：锁定对应轴以顺滑下滑收起；
     * - 底部面板区域右滑（dx > 0）/ 侧栏已开时左滑（dx < 0）：锁定 [SpatialAxisLock.HORIZONTAL_X]；
     * - 图片区横向滑动：永远返回 [SpatialAxisLock.NONE]，100% 留给 Expressive 轮播翻页。
     */
    fun resolveDirectionLock(
        startRegion: ResidualRegion,
        dx: Float,
        dy: Float,
        @Suppress("UNUSED_PARAMETER") isMultiPage: Boolean,
        @Suppress("UNUSED_PARAMETER") atFirstPage: Boolean,
        @Suppress("UNUSED_PARAMETER") atLastPage: Boolean,
        expandX: Float,
        expandY: Float,
        flipProgress: Float,
        startedAboveBottomPanel: Boolean = startRegion != ResidualRegion.VERTICAL_RESIDUAL,
        slop: Float = 9f
    ): SpatialAxisLock {
        val absX = abs(dx)
        val absY = abs(dy)
        if (absX < slop && absY < slop) return SpatialAxisLock.NONE

        val horizontalDominant = absX > absY * 1.15f
        val verticalDominant = absY > absX * 1.15f

        // 1. 位于底栏以上区域从上往下拉：优先触发 3D 下拉翻折
        if (startedAboveBottomPanel && verticalDominant && dy > 0f && expandY < 0.15f && flipProgress < 0.95f) {
            return SpatialAxisLock.FLIP_FOLD
        }
        // 2. 处于翻折展开态时，在顶部区域向上推或列表顶部向下拉回，均可顺滑解开翻折
        if (verticalDominant && flipProgress > 0.12f && dy > 0f && !startedAboveBottomPanel) {
            return SpatialAxisLock.FLIP_FOLD
        }
        if (verticalDominant && flipProgress > 0.12f && dy < 0f && startedAboveBottomPanel) {
            return SpatialAxisLock.FLIP_FOLD
        }

        return when (startRegion) {
            ResidualRegion.VERTICAL_RESIDUAL, ResidualRegion.INTERSECTION -> {
                when {
                    // 侧栏未展开时，底部操作区左滑直接进入阅读器（横竖图通用）；右滑保持打开侧栏
                    horizontalDominant && dx < 0f && expandX < 0.04f -> SpatialAxisLock.OPEN_VIEWER
                    horizontalDominant && (dx > 0f || expandX >= 0.04f) -> SpatialAxisLock.HORIZONTAL_X
                    verticalDominant -> SpatialAxisLock.VERTICAL_Y
                    else -> SpatialAxisLock.NONE
                }
            }
            ResidualRegion.HORIZONTAL_RESIDUAL -> {
                when {
                    horizontalDominant && (dx > 0f || expandX > 0.04f) -> SpatialAxisLock.HORIZONTAL_X
                    verticalDominant -> SpatialAxisLock.VERTICAL_Y
                    else -> SpatialAxisLock.NONE
                }
            }
            ResidualRegion.IMAGE_CORE -> {
                when {
                    verticalDominant -> SpatialAxisLock.VERTICAL_Y
                    // 图片本体横向滑动绝不拦截，完全留给 HorizontalMultiBrowseCarousel
                    else -> SpatialAxisLock.NONE
                }
            }
        }
    }

    fun computeLayout(
        canvasWidth: Float,
        canvasHeight: Float,
        imageAspectRatio: Float,
        expandX: Float,
        expandY: Float,
        flipProgress: Float,
        hoverPeekX: Float = 0f,
        hoverPeekY: Float = 0f,
        isCompactScreen: Boolean = canvasWidth < 600f,
        isMultiPage: Boolean = false,
        thumbnailBarHeight: Float = 66f,
        relatedFocusBoost: Float = 0f
    ): SpatialCanvasGeometry {
        val safeW = max(canvasWidth, 1f)
        val safeH = max(canvasHeight, 1f)
        val clampedX = expandX.coerceIn(0f, 1f)
        val clampedY = expandY.coerceIn(0f, 1f)
        val clampedFlip = flipProgress.coerceIn(0f, 1f)
        val clampedBoost = relatedFocusBoost.coerceIn(0f, 1f)

        val ratioClamped = imageAspectRatio.coerceIn(0.32f, 2.5f)

        // 桌面宽屏 Supporting Pane 面积优先判定：
        // 比较「左右分栏的主窗格画作面积」与「上下堆叠的画作面积」；
        // 只要左右分栏面积 >= 上下堆叠面积 * 0.88f（覆盖竖图、方图及 4:3 / 3:2 常规横图），
        // 一律采用左主画布 + 右浮动便当辅助窗格；仅 16:9 / 2:1+ 超宽横图走上下堆叠（底栏切换 2 列 Bento）。
        val defaultSideW = (safeW * 0.34f).coerceIn(min(340f, safeW * 0.44f), 440f)
        val isSideFirstLayout = if (!isCompactScreen && safeW >= 720f) {
            val sideAvailableW = (safeW - defaultSideW).coerceAtLeast(160f)
            val sideFit = computeBaseImageRect(
                canvasWidth = sideAvailableW,
                canvasHeight = safeH,
                imageAspectRatio = ratioClamped,
                inset = if (isMultiPage) 8f else 12f
            )
            val stackedReserveH = (safeH * 0.70f).coerceAtLeast(240f)
            val stackedFit = computeBaseImageRect(
                canvasWidth = safeW,
                canvasHeight = stackedReserveH,
                imageAspectRatio = ratioClamped,
                inset = if (isMultiPage) 0f else 6f
            )
            val sideArea = sideFit.width * sideFit.height
            val stackedArea = stackedFit.width * stackedFit.height
            sideArea >= stackedArea * 0.88f
        } else {
            false
        }

        if (isSideFirstLayout) {
            // 按画布高度反算画作自然渲染宽度，优先回收左右/右侧剩余空间，不再硬限宽 440dp
            val naturalFitH = (safeH - 24f).coerceAtLeast(160f)
            val naturalFitW = (naturalFitH * ratioClamped).coerceAtMost(safeW)
            val rawResidualW = (safeW - naturalFitW - 16f).coerceAtLeast(0f)
            val collapseFactor = 1f - clampedX

            // 方案 A（左右翼三栏便当）：单图且总剩余宽度 >= 540dp（每侧 >= 270dp），画作居中、左右独立便当翼
            if (!isMultiPage && safeW >= 960f && rawResidualW >= 540f) {
                val targetWingW = (rawResidualW * 0.5f).coerceIn(270f, 380f)
                val narrowedLeftW = (targetWingW * 0.74f).coerceAtLeast(216f)
                val borrowedFromLeft = (targetWingW - narrowedLeftW).coerceAtLeast(0f)
                val boostedRightW = min(targetWingW + borrowedFromLeft + safeW * 0.05f, safeW * 0.42f)
                val leftW = lerp(targetWingW, narrowedLeftW, clampedBoost) * collapseFactor
                val rightW = lerp(targetWingW, boostedRightW, clampedBoost) * collapseFactor
                val centerAvailW = (safeW - leftW - rightW).coerceAtLeast(160f)
                val centerFit = computeBaseImageRect(
                    canvasWidth = centerAvailW,
                    canvasHeight = safeH,
                    imageAspectRatio = ratioClamped,
                    inset = 12f
                )
                val mediaRect = centerFit.copy(left = leftW + centerFit.left)
                return SpatialCanvasGeometry(
                    canvasWidth = safeW,
                    canvasHeight = safeH,
                    baseImageRect = mediaRect,
                    mediaRect = mediaRect,
                    sidePanelRect = SpatialRect(left = safeW - rightW, top = 0f, width = rightW, height = safeH),
                    bottomPanelRect = SpatialRect(left = leftW, top = safeH, width = centerAvailW, height = 0f),
                    thumbnailDockAlpha = 0f,
                    mediaContentAlpha = 1f,
                    flipTiltDegrees = 0f,
                    stage = ImagePresentationStage.FULL,
                    isDualAxisActive = false,
                    showUnifiedCollapsePill = false,
                    thumbnailMergedIntoSidePanel = false,
                    isSideFirstLayout = true,
                    leftWingPanelRect = SpatialRect(left = 0f, top = 0f, width = leftW, height = safeH),
                    bentoTopology = SpatialBentoTopology.FLANKING_THREE_COLUMN
                )
            }

            // 方案 B 双栏（画作贴左 + 右侧释放全部剩余宽做双栏便当）：中等余量方图/竖图或宽屏多图
            val canDualRightBento = (!isMultiPage && safeW >= 960f && rawResidualW >= 460f) ||
                (isMultiPage && safeW >= 1080f)
            if (canDualRightBento) {
                val targetSideW = if (isMultiPage) {
                    (safeW * 0.48f).coerceIn(520f, 640f)
                } else {
                    max(rawResidualW, 520f).coerceIn(520f, min(680f, safeW * 0.58f))
                }
                val boostedSideW = min(targetSideW + safeW * 0.08f, min(760f, safeW * 0.64f))
                val sideW = lerp(targetSideW, boostedSideW, clampedBoost) * collapseFactor
                val availableW = (safeW - sideW).coerceAtLeast(160f)
                val baseFit = computeBaseImageRect(
                    canvasWidth = availableW,
                    canvasHeight = safeH,
                    imageAspectRatio = ratioClamped,
                    inset = if (isMultiPage) 8f else 12f
                )
                val mediaRect = if (isMultiPage) {
                    SpatialRect(left = 0f, top = 8f, width = availableW, height = (safeH - 16f).coerceAtLeast(160f))
                } else {
                    baseFit.copy(left = lerp(12f, baseFit.left, clampedX))
                }
                return SpatialCanvasGeometry(
                    canvasWidth = safeW,
                    canvasHeight = safeH,
                    baseImageRect = mediaRect,
                    mediaRect = mediaRect,
                    sidePanelRect = SpatialRect(left = safeW - sideW, top = 0f, width = sideW, height = safeH),
                    bottomPanelRect = SpatialRect(left = 0f, top = safeH, width = availableW, height = 0f),
                    thumbnailDockAlpha = 0f,
                    mediaContentAlpha = 1f,
                    flipTiltDegrees = 0f,
                    stage = ImagePresentationStage.FULL,
                    isDualAxisActive = false,
                    showUnifiedCollapsePill = false,
                    thumbnailMergedIntoSidePanel = false,
                    isSideFirstLayout = true,
                    bentoTopology = SpatialBentoTopology.LEFT_HERO_DUAL_BENTO
                )
            }

            // 方案 B 单栏（常规横图 4:3 / 3:2 或较窄桌面窗口）：画作贴左 + 右侧单列无外框独立浮卡
            val boostedSingleSideW = min(defaultSideW * 1.28f, min(540f, safeW * 0.48f))
            val sideW = lerp(defaultSideW, boostedSingleSideW, clampedBoost) * collapseFactor
            val availableW = (safeW - sideW).coerceAtLeast(160f)
            val baseFit = computeBaseImageRect(
                canvasWidth = availableW,
                canvasHeight = safeH,
                imageAspectRatio = ratioClamped,
                inset = if (isMultiPage) 8f else 12f
            )
            val mediaRect = if (isMultiPage) {
                SpatialRect(left = 0f, top = 8f, width = availableW, height = (safeH - 16f).coerceAtLeast(160f))
            } else {
                baseFit
            }
            return SpatialCanvasGeometry(
                canvasWidth = safeW,
                canvasHeight = safeH,
                baseImageRect = mediaRect,
                mediaRect = mediaRect,
                sidePanelRect = SpatialRect(left = safeW - sideW, top = 0f, width = sideW, height = safeH),
                bottomPanelRect = SpatialRect(left = 0f, top = safeH, width = availableW, height = 0f),
                thumbnailDockAlpha = 0f,
                mediaContentAlpha = 1f,
                flipTiltDegrees = 0f,
                stage = ImagePresentationStage.FULL,
                isDualAxisActive = false,
                showUnifiedCollapsePill = false,
                thumbnailMergedIntoSidePanel = false,
                isSideFirstLayout = true,
                bentoTopology = SpatialBentoTopology.LEFT_HERO_SINGLE_BENTO
            )
        }

        // 禁用悬停自动露头偏移，避免鼠标移入边缘/底栏准备点击时面板弹跳造成误触
        val effectiveX = clampedX
        val effectiveY = max(clampedY, clampedFlip)

        // 紧凑画布（移动端 / 桌面侧栏）按图幅自然满宽高度动态放开顶部预留，消除竖图左右黑边；
        // 横图与超宽图只占用自然高度，把下方剩余高度完整释放给便当信息区。
        val baseInset = if (isMultiPage) 0f else 6f
        val naturalFullWidthH = ((safeW - baseInset * 2f).coerceAtLeast(1f) / ratioClamped) + baseInset * 2f
        val maxTopReserve = if (isCompactScreen) {
            (safeH - 132f).coerceAtLeast(240f)
        } else {
            (safeH - 180f).coerceAtLeast(safeH * 0.56f)
        }
        val minTopReserve = min(if (isCompactScreen) 220f else 240f, maxTopReserve)
        val baseTopReserve = naturalFullWidthH.coerceIn(minTopReserve, maxTopReserve)
        val baseFit = computeBaseImageRect(
            canvasWidth = safeW,
            canvasHeight = baseTopReserve,
            imageAspectRatio = ratioClamped,
            inset = baseInset
        )
        val initialMediaH = if (isMultiPage) {
            min(baseTopReserve, (safeW * 0.80f / ratioClamped.coerceIn(0.45f, 2.2f)).coerceIn(min(220f, baseTopReserve), baseTopReserve))
        } else {
            baseFit.height
        }
        // 图片贴顶排布，不人为在上方留黑边；横图下方释放的全部高度直接交给底栏展示信息
        val baseImageRect = if (isMultiPage) {
            SpatialRect(left = 0f, top = 0f, width = safeW, height = initialMediaH)
        } else {
            SpatialRect(
                left = baseFit.left,
                top = 4f,
                width = baseFit.width,
                height = baseFit.height
            )
        }

        val minInitialBottomH = (safeH - baseImageRect.bottom - 4f).coerceAtLeast(116f)

        val maxSideW = if (isCompactScreen) {
            safeW
        } else {
            (safeW * 0.42f).coerceIn(min(300f, safeW * 0.48f), 440f)
        }
        val sideW = maxSideW * effectiveX

        val maxBottomH = (safeH - thumbnailBarHeight - 8f).coerceAtLeast(safeH * 0.65f)
        val bottomH = lerp(minInitialBottomH, maxBottomH, effectiveY)

        val dominantCollapse = if (isCompactScreen) {
            max(clampedX, max(clampedY, clampedFlip))
        } else {
            max(clampedY, clampedFlip)
        }
        val thumbBlend = ((dominantCollapse - 0.56f) / 0.32f).coerceIn(0f, 1f)
        val thumbnailMergedIntoSidePanel = isCompactScreen && clampedX > max(clampedY, clampedFlip) && clampedX > 0.28f

        val availableW = (safeW - sideW).coerceAtLeast(72f)
        val availableH = (safeH - bottomH).coerceAtLeast(thumbnailBarHeight)

        val dockedFit = if (isMultiPage) {
            SpatialRect(
                left = sideW,
                top = 4f,
                width = availableW,
                height = (availableH - 8f).coerceAtLeast(120f)
            )
        } else {
            val fit = computeBaseImageRect(
                canvasWidth = availableW,
                canvasHeight = availableH,
                imageAspectRatio = imageAspectRatio,
                inset = lerp(6f, 4f, max(effectiveX, effectiveY))
            )
            // 紧贴顶部，避免横图在可用区中间上下各留一条黑边
            fit.copy(left = sideW + fit.left, top = 4f)
        }

        val thumbRect = if (thumbnailMergedIntoSidePanel) {
            SpatialRect(
                left = 14f,
                top = 48f,
                width = (sideW - 28f).coerceAtLeast(64f),
                height = thumbnailBarHeight - 8f
            )
        } else {
            SpatialRect(
                left = if (isCompactScreen) 12f else sideW + 12f,
                top = 6f,
                width = ((if (isCompactScreen) safeW else availableW) - 24f).coerceAtLeast(64f),
                height = thumbnailBarHeight - 8f
            )
        }

        val mediaRect = SpatialRect(
            left = lerp(dockedFit.left, thumbRect.left, thumbBlend),
            top = lerp(dockedFit.top, thumbRect.top, thumbBlend),
            width = lerp(dockedFit.width, thumbRect.width, thumbBlend),
            height = lerp(dockedFit.height, thumbRect.height, thumbBlend)
        )

        val sidePanelRect = SpatialRect(
            left = 0f,
            top = 0f,
            width = sideW,
            height = safeH
        )

        val bottomPanelW = if (!isCompactScreen && clampedX > 0.05f) {
            (safeW - sideW).coerceAtLeast(safeW * 0.48f)
        } else {
            max(safeW - sideW, 0f)
        }
        val bottomPanelRect = SpatialRect(
            left = sideW,
            top = safeH - bottomH,
            width = bottomPanelW,
            height = bottomH
        )

        val flipTilt = if (clampedFlip <= 0.001f) {
            0f
        } else if (clampedFlip < 0.55f) {
            (clampedFlip / 0.55f) * 26f
        } else {
            ((1f - clampedFlip) / 0.45f) * 26f
        }

        val combinedDominant = max(clampedY, max(clampedFlip, clampedX * 0.9f))
        val stage = when {
            dominantCollapse >= 0.72f -> ImagePresentationStage.THUMBNAIL
            combinedDominant >= 0.48f -> ImagePresentationStage.DOCK
            combinedDominant >= 0.14f -> ImagePresentationStage.PEEK
            else -> ImagePresentationStage.FULL
        }

        return SpatialCanvasGeometry(
            canvasWidth = safeW,
            canvasHeight = safeH,
            baseImageRect = baseImageRect,
            mediaRect = mediaRect,
            sidePanelRect = sidePanelRect,
            bottomPanelRect = bottomPanelRect,
            thumbnailDockAlpha = thumbBlend,
            mediaContentAlpha = (1f - thumbBlend * 1.15f).coerceIn(0f, 1f),
            flipTiltDegrees = flipTilt,
            stage = stage,
            isDualAxisActive = !isCompactScreen && clampedX > 0.15f && (clampedY > 0.15f || clampedFlip > 0.15f),
            showUnifiedCollapsePill = clampedX > 0.12f || clampedY > 0.12f || clampedFlip > 0.12f,
            thumbnailMergedIntoSidePanel = thumbnailMergedIntoSidePanel
        )
    }

    /**
     * 起止态对称吸附：
     * - 移动端（isCompactScreen = true）：
     *   - 展开时（!wasExpanded）：轻滑超过 14% 即一步到位展开到 1f；
     *   - 收起时（wasExpanded）：反方向轻滑超过 14%（即 <= 0.86f）即一步到位收起回 0f。
     * - 桌面宽屏：保留 Full / Peek / Dock / Thumbnail 四档连续停靠。
     */
    fun snapAxisProgress(
        progress: Float,
        velocityRatio: Float = 0f,
        isCompactScreen: Boolean = false,
        wasExpanded: Boolean = false
    ): Float {
        if (isCompactScreen) {
            val projected = (progress + velocityRatio * 0.24f).coerceIn(0f, 1f)
            return if (wasExpanded) {
                if (projected <= 0.86f) 0f else 1f
            } else {
                if (projected >= 0.14f) 1f else 0f
            }
        }
        val projected = (progress + velocityRatio * 0.16f).coerceIn(0f, 1f)
        val stops = floatArrayOf(SNAP_FULL, SNAP_PEEK, SNAP_DOCK, SNAP_THUMBNAIL)
        var best = SNAP_FULL
        var bestDist = Float.MAX_VALUE
        for (stop in stops) {
            val d = abs(projected - stop)
            if (d < bestDist) {
                bestDist = d
                best = stop
            }
        }
        return best
    }

    fun snapFlipProgress(
        progress: Float,
        velocityRatio: Float = 0f,
        wasFlipped: Boolean = false
    ): Float {
        val projected = (progress + velocityRatio * 0.24f).coerceIn(0f, 1f)
        return if (wasFlipped) {
            if (projected <= 0.82f) 0f else 1f
        } else {
            if (projected >= 0.18f) 1f else 0f
        }
    }

    fun shouldTriggerOpenViewer(progress: Float, velocityRatio: Float = 0f): Boolean =
        (progress + velocityRatio * 0.25f) >= 0.42f

    /**
     * 滚动意图弹性借空间滞回判定：超过进入阈值开启借宽，回退到退出阈值以内再复位，避免临界抖动。
     */
    fun resolveScrollBorrowTarget(
        scrollPx: Int,
        currentlyBoosted: Boolean,
        enterThresholdPx: Int,
        exitThresholdPx: Int
    ): Boolean = when {
        !currentlyBoosted && scrollPx >= enterThresholdPx -> true
        currentlyBoosted && scrollPx <= exitThresholdPx -> false
        else -> currentlyBoosted
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction
}
