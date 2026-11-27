package org.nsh07.pomodoro.ui.quickreview.stack

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * StackReviewEngine 纯函数几何与阈值计算模块：
 * 单一拖动进度驱动整个卡片空间，便于离线单元测试与手感调优。
 */
internal object StackGeometry {

    fun computeMetrics(
        viewportHeightPx: Float,
        cardHeightPx: Float,
        config: StackReviewConfig
    ): StackMetrics {
        val safeViewport = viewportHeightPx.coerceAtLeast(1f)
        val safeCard = cardHeightPx.coerceAtLeast(1f)
        val normalized = config.normalized()
        val maxDrag = min(0.95f * safeCard, 0.68f * safeViewport).coerceAtLeast(1f)
        return StackMetrics(
            viewportHeightPx = safeViewport,
            cardHeightPx = safeCard,
            maxDragPx = maxDrag,
            switchThresholdPx = maxDrag * normalized.switchThresholdFraction,
            expandThresholdPx = maxDrag * normalized.expandThresholdFraction,
        )
    }

    fun computeDragProgress(dragDistancePx: Float, maxDragPx: Float): Float {
        if (maxDragPx <= 0f) return 0f
        return (dragDistancePx / maxDragPx).coerceIn(0f, 1f)
    }

    /**
     * 橡皮筋阻尼：
     * - 向上反向拉动（rawDragPx < 0）给予强阻尼回弹感；
     * - 向下超过 maxDragPx 后以渐近曲线平缓减速，避免卡片被无限拖出边界。
     */
    fun applyRubberBand(
        rawDragPx: Float,
        maxDragPx: Float,
        enabled: Boolean
    ): Float {
        if (maxDragPx <= 0f) return 0f
        if (!enabled) return rawDragPx.coerceIn(0f, maxDragPx * 1.15f)
        return when {
            rawDragPx < 0f -> {
                val limit = maxDragPx * 0.14f
                val d = abs(rawDragPx)
                -((d * limit) / (d + limit * 2.2f))
            }
            rawDragPx <= maxDragPx -> rawDragPx
            else -> {
                val extra = rawDragPx - maxDragPx
                val limit = maxDragPx * 0.28f
                maxDragPx + (extra * limit) / (extra + limit)
            }
        }
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun lerp(start: Float, stop: Float, fraction: Float): Float =
        start + (stop - start) * fraction

    /**
     * 根据释放距离与速度裁决目标状态：
     * 快速甩动仅触发短切换（Switch），展开（Expand）必须满足距离阈值，防止误展开。
     */
    fun resolveSettleTarget(
        distancePx: Float,
        velocityY: Float,
        metrics: StackMetrics,
        config: StackReviewConfig,
        hasNext: Boolean
    ): SettleTarget {
        if (!hasNext) return SettleTarget.Return
        val normalized = config.normalized()
        return when {
            distancePx >= metrics.expandThresholdPx -> SettleTarget.Expand
            distancePx >= metrics.switchThresholdPx ||
                (distancePx > 12f && velocityY >= normalized.switchVelocityPxPerSec) -> SettleTarget.Switch
            else -> SettleTarget.Return
        }
    }

    /**
     * 堆叠态几何级数露边偏移：y_i = P * (1 - r^i) / (1 - r)。
     */
    fun collapsedOffsetY(
        relativeIndex: Int,
        peekPx: Float,
        decayRatio: Float
    ): Float {
        if (relativeIndex <= 0) return 0f
        val r = decayRatio.coerceIn(0.05f, 0.95f)
        return peekPx * (1f - r.pow(relativeIndex)) / (1f - r)
    }

    /**
     * 展开态卡片偏移：y_i = (i - 1) * (h_e + g)（i >= 1，B 为展开首卡位于 y = 0）。
     */
    fun expandedOffsetY(
        relativeIndex: Int,
        expandedCardHeightPx: Float,
        spacingPx: Float
    ): Float {
        if (relativeIndex <= 1) return 0f
        return (relativeIndex - 1) * (expandedCardHeightPx + spacingPx)
    }

    private fun collapsedAlpha(relativeIndex: Int): Float = when (relativeIndex) {
        0 -> 1f
        1 -> 0.92f
        2 -> 0.72f
        3 -> 0.48f
        else -> 0.25f
    }

    private fun collapsedScale(relativeIndex: Int): Float =
        (1f - relativeIndex * 0.045f).coerceAtLeast(0.84f)

    private fun collapsedRotation(relativeIndex: Int, enableRotation: Boolean): Float {
        if (!enableRotation || relativeIndex <= 0) return 0f
        return if (relativeIndex % 2 == 1) -1.2f else 1.0f
    }

    private fun collapsedElevation(relativeIndex: Int): Float =
        if (relativeIndex <= 0) 8f else (7f - relativeIndex * 1.8f).coerceAtLeast(1.5f)

    /**
     * 计算第 relativeIndex 张卡片（0 = 当前卡 A，1 = B，2 = C...）在当前拖拽状态下的视觉几何。
     * 所有状态保持统一 24dp 圆角，避免切卡/展开过程中出现矩形与圆角的突兀跳变。
     */
    fun computeCardGeometry(
        relativeIndex: Int,
        dragDistancePx: Float,
        progress: Float,
        metrics: StackMetrics,
        config: StackReviewConfig,
        density: Float,
        phase: ReviewPhase = ReviewPhase.Collapsed,
    ): CardGeometry {
        val normalized = config.normalized()
        val p = progress.coerceIn(0f, 1f)
        val peekPx = normalized.peekDistanceDp * density
        val spacingPx = normalized.expandedCardSpacingDp * density
        val expandedCardH = metrics.viewportHeightPx * normalized.expandedCardHeightFraction
        val unifiedCornerDp = 24f

        if (phase == ReviewPhase.SettlingSwitch) {
            val exitDistance = (metrics.cardHeightPx + 64f * density).coerceAtLeast(metrics.maxDragPx * 1.15f)
            val switchT = (dragDistancePx / exitDistance).coerceIn(0f, 1f)
            val eased = smoothstep(0f, 1f, switchT)
            if (relativeIndex == 0) {
                val rotation = if (normalized.enableRotation) lerp(0f, 3.6f, eased) else 0f
                return CardGeometry(
                    offsetY = dragDistancePx,
                    scale = lerp(1f, 0.92f, eased),
                    alpha = lerp(1f, 0f, smoothstep(0.22f, 0.96f, switchT)),
                    rotationZ = rotation,
                    elevationDp = lerp(8f, 12f, eased),
                    cornerRadiusDp = unifiedCornerDp,
                )
            }
            val nextIdx = (relativeIndex - 1).coerceAtLeast(0)
            return CardGeometry(
                offsetY = lerp(
                    collapsedOffsetY(relativeIndex, peekPx, normalized.peekDecayRatio),
                    collapsedOffsetY(nextIdx, peekPx, normalized.peekDecayRatio),
                    eased
                ),
                scale = lerp(collapsedScale(relativeIndex), collapsedScale(nextIdx), eased),
                alpha = lerp(collapsedAlpha(relativeIndex), collapsedAlpha(nextIdx), eased),
                rotationZ = lerp(
                    collapsedRotation(relativeIndex, normalized.enableRotation),
                    collapsedRotation(nextIdx, normalized.enableRotation),
                    eased
                ),
                elevationDp = lerp(collapsedElevation(relativeIndex), collapsedElevation(nextIdx), eased),
                cornerRadiusDp = unifiedCornerDp,
            )
        }

        val q = smoothstep(normalized.expandSmoothstepStart, 1.0f, p)
        if (relativeIndex == 0) {
            val rotation = if (normalized.enableRotation) lerp(0f, 3.0f, p) else 0f
            val fadeAlpha = if (phase == ReviewPhase.SettlingExpand) {
                val exitDistance = (metrics.cardHeightPx + 64f * density).coerceAtLeast(metrics.maxDragPx * 1.15f)
                lerp(1f, 0f, smoothstep(0.20f, 0.92f, (dragDistancePx / exitDistance).coerceIn(0f, 1f)))
            } else {
                lerp(1f, 0.68f, smoothstep(0.58f, 1f, p))
            }
            return CardGeometry(
                offsetY = dragDistancePx,
                scale = lerp(1f, 0.94f, p),
                alpha = fadeAlpha,
                rotationZ = rotation,
                elevationDp = lerp(8f, 13f, p),
                cornerRadiusDp = unifiedCornerDp,
            )
        }

        val nextIdx = (relativeIndex - 1).coerceAtLeast(0)
        val switchPreviewT = smoothstep(0f, normalized.switchThresholdFraction.coerceAtLeast(0.12f), p)
        val yCollapsed = collapsedOffsetY(relativeIndex, peekPx, normalized.peekDecayRatio)
        val yPromoted = collapsedOffsetY(nextIdx, peekPx, normalized.peekDecayRatio)
        val yStepped = lerp(yCollapsed, yPromoted, switchPreviewT * 0.85f)
        val yExpanded = expandedOffsetY(relativeIndex, expandedCardH, spacingPx)
        val y = lerp(yStepped, yExpanded, q)

        val steppedScale = lerp(collapsedScale(relativeIndex), collapsedScale(nextIdx), switchPreviewT * 0.85f)
        val targetScale = lerp(steppedScale, 1f, q)

        val steppedAlpha = lerp(collapsedAlpha(relativeIndex), collapsedAlpha(nextIdx), switchPreviewT * 0.85f)
        val targetAlpha = lerp(steppedAlpha, 1f, q)

        val steppedRot = lerp(
            collapsedRotation(relativeIndex, normalized.enableRotation),
            collapsedRotation(nextIdx, normalized.enableRotation),
            switchPreviewT * 0.85f
        )
        val targetRot = lerp(steppedRot, 0f, q)

        val steppedElev = lerp(collapsedElevation(relativeIndex), collapsedElevation(nextIdx), switchPreviewT * 0.85f)
        val elevation = lerp(steppedElev, 4f, q)

        return CardGeometry(
            offsetY = y,
            scale = targetScale,
            alpha = targetAlpha,
            rotationZ = targetRot,
            elevationDp = elevation,
            cornerRadiusDp = unifiedCornerDp,
        )
    }
}
