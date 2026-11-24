package org.nsh07.pomodoro.ui.spatial

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 图片在空间画布中的连续展示阶段（由展开进度连续推导，而非硬切档位）。
 */
enum class ImagePresentationStage {
    /** 完整图片，最大 Fit 显示。 */
    FULL,
    /** 保留大部分画面并露出边缘，信息区同步扩张。 */
    PEEK,
    /** 图片进一步缩小并停靠在画布可用角落。 */
    DOCK,
    /** 图片翻折/收拢为顶部可恢复缩略图条，主体空间完整让给评论与操作。 */
    THUMBNAIL
}

/**
 * 基于“图片边界 vs 画布边界”实时计算出的剩余空间几何分区。
 */
enum class ResidualRegion {
    /** 图片本体区域：横向优先切图（多图），向下拉触发翻折收起，向上推可渐进展开。 */
    IMAGE_CORE,
    /** 左右横向剩余空间：允许 X 轴侧栏展开。 */
    HORIZONTAL_RESIDUAL,
    /** 上下纵向剩余空间：允许 Y 轴底栏展开。 */
    VERTICAL_RESIDUAL,
    /** 横纵剩余空间交汇区：由手势方向锁定决定展开 X 轴还是 Y 轴。 */
    INTERSECTION
}

/**
 * 手势方向锁定（Directional Lock），避免单次手势同时拉扯多轴或与轮播翻页冲突。
 */
enum class SpatialAxisLock {
    NONE,
    HORIZONTAL_X,
    VERTICAL_Y,
    FLIP_FOLD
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
 * 空间画布单帧几何布局解算结果。
 */
data class SpatialCanvasGeometry(
    val canvasWidth: Float,
    val canvasHeight: Float,
    /** Full 态下的最大 Fit 基准图片区域（用于剩余空间分区命中判定）。 */
    val baseImageRect: SpatialRect,
    /** 当前展开进度下的实时图片容器区域（Full → Peek → Dock → Thumbnail 连续过渡）。 */
    val mediaRect: SpatialRect,
    /** X 轴侧边信息区（作者 / 相关推荐 / 作品属性），width == 0 表示收起。 */
    val sidePanelRect: SpatialRect,
    /** Y 轴底部信息区（评论 / 收藏操作 / 标签），height == 0 表示收起。 */
    val bottomPanelRect: SpatialRect,
    /** 顶部停靠缩略图条可见度（0f..1f，在接近 Thumbnail 或翻折态时平滑浮现）。 */
    val thumbnailDockAlpha: Float,
    /** 图片本体可见度（在完全翻折为缩略图条后淡出，避免重叠）。 */
    val mediaContentAlpha: Float,
    /** 下拉翻折动效中的 3D 后仰透视角（单位：度，前段后仰，收拢时回正）。 */
    val flipTiltDegrees: Float,
    /** 当前连续展示阶段。 */
    val stage: ImagePresentationStage,
    /** 当前是否处于 X + Y 组合展开态。 */
    val isDualAxisActive: Boolean,
    /** 左右是否有可感知的横向剩余空间（用于桌面悬停露头提示）。 */
    val hasHorizontalResidual: Boolean,
    /** 上下是否有可感知的纵向剩余空间（用于桌面悬停露头提示）。 */
    val hasVerticalResidual: Boolean
)

/**
 * 空间自适应画布核心几何与手势协调引擎（纯函数，支持全平台单元测试）。
 */
object SpatialAdaptiveEngine {

    const val SNAP_FULL = 0f
    const val SNAP_PEEK = 0.34f
    const val SNAP_DOCK = 0.68f
    const val SNAP_THUMBNAIL = 1f

    /**
     * 计算图片在 Full 态下的最大 Fit 居中矩形（预留极小呼吸边距）。
     */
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

    /**
     * 依据图片基准边界与画布边界，动态判定落点 (x, y) 属于哪个剩余空间分区。
     */
    fun hitTestResidualRegion(
        x: Float,
        y: Float,
        baseImageRect: SpatialRect,
        edgeTolerance: Float = 18f
    ): ResidualRegion {
        val inHorizontalBand = x < baseImageRect.left + edgeTolerance || x > baseImageRect.right - edgeTolerance
        val inVerticalBand = y < baseImageRect.top + edgeTolerance || y > baseImageRect.bottom - edgeTolerance
        return when {
            inHorizontalBand && inVerticalBand -> ResidualRegion.INTERSECTION
            inHorizontalBand -> ResidualRegion.HORIZONTAL_RESIDUAL
            inVerticalBand -> ResidualRegion.VERTICAL_RESIDUAL
            else -> ResidualRegion.IMAGE_CORE
        }
    }

    /**
     * 结合起始空间区域、滑动矢量与多图轮播边界，决定本次手势锁定的控制轴。
     */
    fun resolveDirectionLock(
        startRegion: ResidualRegion,
        dx: Float,
        dy: Float,
        isMultiPage: Boolean,
        atFirstPage: Boolean,
        atLastPage: Boolean,
        expandX: Float,
        expandY: Float,
        flipProgress: Float,
        slop: Float = 10f
    ): SpatialAxisLock {
        val absX = abs(dx)
        val absY = abs(dy)
        if (absX < slop && absY < slop) return SpatialAxisLock.NONE

        val horizontalDominant = absX > absY * 1.15f
        val verticalDominant = absY > absX * 1.15f

        return when (startRegion) {
            ResidualRegion.HORIZONTAL_RESIDUAL -> {
                if (horizontalDominant || absX >= absY) SpatialAxisLock.HORIZONTAL_X
                else SpatialAxisLock.VERTICAL_Y
            }
            ResidualRegion.VERTICAL_RESIDUAL -> {
                if (verticalDominant || absY >= absX) SpatialAxisLock.VERTICAL_Y
                else SpatialAxisLock.HORIZONTAL_X
            }
            ResidualRegion.INTERSECTION -> {
                if (horizontalDominant) SpatialAxisLock.HORIZONTAL_X else SpatialAxisLock.VERTICAL_Y
            }
            ResidualRegion.IMAGE_CORE -> {
                when {
                    // 图片本体从上往下滑：若当前尚未展开底栏（Full/Peek），触发“下拉翻折 → 缩略图列 + 评论/操作”
                    verticalDominant && dy > 0f && expandY < 0.15f && flipProgress < 0.95f ->
                        SpatialAxisLock.FLIP_FOLD
                    // 已经在翻折态向上推回：反向解开翻折
                    verticalDominant && dy < 0f && flipProgress > 0.05f ->
                        SpatialAxisLock.FLIP_FOLD
                    // 向上推：渐进驱动 Y 轴展开（Full → Peek → Dock → Thumbnail）
                    verticalDominant -> SpatialAxisLock.VERTICAL_Y
                    // 横向滑动：单图，或侧栏已展开，或多图已滑到边缘继续越界拖时，交由 X 轴侧栏接管
                    horizontalDominant && (
                        !isMultiPage ||
                            expandX > 0.05f ||
                            (dx < 0f && atLastPage) ||
                            (dx > 0f && atFirstPage && expandX > 0f)
                        ) -> SpatialAxisLock.HORIZONTAL_X
                    else -> SpatialAxisLock.NONE
                }
            }
        }
    }

    /**
     * 综合 X 轴展开、Y 轴展开、下拉翻折进度与桌面悬停露头，解算整张画布的连续布局。
     */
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
        thumbnailBarHeight: Float = 66f
    ): SpatialCanvasGeometry {
        val safeW = max(canvasWidth, 1f)
        val safeH = max(canvasHeight, 1f)
        val clampedX = expandX.coerceIn(0f, 1f)
        val clampedY = expandY.coerceIn(0f, 1f)
        val clampedFlip = flipProgress.coerceIn(0f, 1f)

        val effectiveX = max(clampedX, (hoverPeekX.coerceIn(0f, 1f) * 0.14f))
        val effectiveY = max(clampedY, max(clampedFlip, hoverPeekY.coerceIn(0f, 1f) * 0.12f))

        val baseImage = computeBaseImageRect(safeW, safeH, imageAspectRatio)
        val hasHorizontalResidual = (safeW - baseImage.width) * 0.5f >= 28f
        val hasVerticalResidual = (safeH - baseImage.height) * 0.5f >= 28f

        // 1) X 轴侧栏尺寸：宽屏最多占 42%（上限 440），窄屏最多占 78%
        val maxSideW = if (isCompactScreen) {
            (safeW * 0.78f).coerceAtMost(360f)
        } else {
            (safeW * 0.42f).coerceIn(min(300f, safeW * 0.48f), 440f)
        }
        val sideW = maxSideW * effectiveX

        // 2) Y 轴底栏尺寸：Thumbnail / Flip 态时让出顶部缩略图条高度，其余全部交给评论/收藏/标签
        val maxBottomH = (safeH - thumbnailBarHeight - 8f).coerceAtLeast(safeH * 0.62f)
        val bottomH = maxBottomH * effectiveY

        // 3) 连续计算图片在剩余空间里的目标区域（Full → Peek → Dock → Thumbnail）
        val availableW = (safeW - sideW).coerceAtLeast(72f)
        val availableH = (safeH - bottomH).coerceAtLeast(thumbnailBarHeight)

        // 当有效展开接近 Thumbnail 态时，图片平滑收拢到顶部缩略图条位置
        val thumbBlend = ((max(clampedY, clampedFlip) - 0.72f) / 0.28f).coerceIn(0f, 1f)
        val dockedFit = computeBaseImageRect(
            canvasWidth = availableW,
            canvasHeight = availableH,
            imageAspectRatio = imageAspectRatio,
            inset = lerp(8f, 4f, max(effectiveX, effectiveY))
        )

        val thumbRect = SpatialRect(
            left = 12f,
            top = 6f,
            width = (availableW - 24f).coerceAtLeast(64f),
            height = thumbnailBarHeight - 8f
        )

        val mediaRect = SpatialRect(
            left = lerp(dockedFit.left, thumbRect.left, thumbBlend),
            top = lerp(dockedFit.top, thumbRect.top, thumbBlend),
            width = lerp(dockedFit.width, thumbRect.width, thumbBlend),
            height = lerp(dockedFit.height, thumbRect.height, thumbBlend)
        )

        val sidePanelRect = SpatialRect(
            left = safeW - sideW,
            top = 0f,
            width = sideW,
            height = safeH
        )

        // 当 X + Y 同时展开时，底栏宽度自动适配左侧剩余宽度（宽屏）或全宽（窄屏翻折）
        val bottomPanelW = if (!isCompactScreen && clampedX > 0.05f) {
            (safeW - sideW).coerceAtLeast(safeW * 0.48f)
        } else {
            safeW
        }
        val bottomPanelRect = SpatialRect(
            left = 0f,
            top = safeH - bottomH,
            width = bottomPanelW,
            height = bottomH
        )

        // 翻折 3D 后仰曲线：前 55% 快速后仰至 ~26°，后 45% 回正贴合为顶部缩略图条
        val flipTilt = if (clampedFlip <= 0.001f) {
            0f
        } else if (clampedFlip < 0.55f) {
            (clampedFlip / 0.55f) * 26f
        } else {
            ((1f - clampedFlip) / 0.45f) * 26f
        }

        val combinedDominant = max(clampedY, max(clampedFlip, clampedX * 0.72f))
        val stage = when {
            clampedFlip >= 0.78f || clampedY >= 0.84f -> ImagePresentationStage.THUMBNAIL
            combinedDominant >= 0.52f -> ImagePresentationStage.DOCK
            combinedDominant >= 0.16f -> ImagePresentationStage.PEEK
            else -> ImagePresentationStage.FULL
        }

        return SpatialCanvasGeometry(
            canvasWidth = safeW,
            canvasHeight = safeH,
            baseImageRect = baseImage,
            mediaRect = mediaRect,
            sidePanelRect = sidePanelRect,
            bottomPanelRect = bottomPanelRect,
            thumbnailDockAlpha = thumbBlend,
            mediaContentAlpha = (1f - thumbBlend * 1.15f).coerceIn(0f, 1f),
            flipTiltDegrees = flipTilt,
            stage = stage,
            isDualAxisActive = clampedX > 0.15f && (clampedY > 0.15f || clampedFlip > 0.15f),
            hasHorizontalResidual = hasHorizontalResidual,
            hasVerticalResidual = hasVerticalResidual
        )
    }

    /**
     * 松手后根据当前进度与甩动速度，吸附到最自然的连续语义档位（Full / Peek / Dock / Thumbnail）。
     */
    fun snapAxisProgress(progress: Float, velocityRatio: Float = 0f): Float {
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

    /**
     * 下拉翻折松手吸附：过 28% 或带明显向下初速度即直达 Thumbnail（1f），否则弹回 Full（0f）。
     */
    fun snapFlipProgress(progress: Float, velocityRatio: Float = 0f): Float {
        val projected = (progress + velocityRatio * 0.22f).coerceIn(0f, 1f)
        return if (projected >= 0.28f) 1f else 0f
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction
}
