package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider

/**
 * 菜单弹出方位决策结果：
 * 可用于指导容器 TransformOrigin、箭头指示等视觉联动。
 */
@Immutable
data class PtiloMenuPlacementDecision(
    val isPoppingUpward: Boolean,
    val isAligningToLeft: Boolean
)

/**
 * 自适应窗口与空间感知的 [PopupPositionProvider]：
 * 1. 动态感知屏幕边界、安全留白与窗口尺寸；
 * 2. 靠右自动向左对齐、靠底自动向上弹出；
 * 3. 绝不被屏幕裁切，确保长菜单在可视安全区内完整可用。
 */
class PtiloAdaptivePopupPositioner(
    private val pressOffset: Offset? = null,
    private val marginPx: Int = 32,
    private val verticalGapPx: Int = 12,
    private val onPlacementDecided: ((PtiloMenuPlacementDecision) -> Unit)? = null
) : PopupPositionProvider {

    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val windowW = windowSize.width
        val windowH = windowSize.height

        // 确定锚点基准矩形（将手势局部坐标叠加到 anchorBounds 窗口坐标系）
        val baseRect = if (pressOffset != null && pressOffset != Offset.Zero) {
            val winX = anchorBounds.left + pressOffset.x.toInt()
            val winY = anchorBounds.top + pressOffset.y.toInt()
            IntRect(
                left = winX,
                top = winY,
                right = winX + 1,
                bottom = winY + 1
            )
        } else {
            anchorBounds
        }

        // --- 1. X 轴自适应对齐与空间判断 ---
        val contentW = popupContentSize.width
        val spaceRight = windowW - marginPx - baseRect.left
        val spaceLeft = baseRect.right - marginPx

        val (x, isAligningToLeft) = when {
            // 右侧空间足够向右展示
            spaceRight >= contentW -> {
                Pair(baseRect.left, false)
            }
            // 右侧不足但左侧空间更宽裕，改为向左展开
            spaceLeft >= contentW -> {
                Pair(baseRect.right - contentW, true)
            }
            // 两侧都受限时，选择空间更大的一侧并限制在屏幕安全区
            else -> {
                val clampedX = if (spaceRight >= spaceLeft) {
                    baseRect.left.coerceIn(marginPx, (windowW - marginPx - contentW).coerceAtLeast(marginPx))
                } else {
                    (baseRect.right - contentW).coerceIn(marginPx, (windowW - marginPx - contentW).coerceAtLeast(marginPx))
                }
                Pair(clampedX, spaceRight < spaceLeft)
            }
        }

        // --- 2. Y 轴自适应展开方向判断 ---
        val contentH = popupContentSize.height
        val spaceBelow = windowH - marginPx - (baseRect.bottom + verticalGapPx)
        val spaceAbove = (baseRect.top - verticalGapPx) - marginPx

        val (y, isPoppingUpward) = when {
            // 下方空间充足，默认向下弹出
            spaceBelow >= contentH -> {
                Pair(baseRect.bottom + verticalGapPx, false)
            }
            // 下方不足但上方空间充足，向上弹出
            spaceAbove >= contentH -> {
                Pair(baseRect.top - verticalGapPx - contentH, true)
            }
            // 上下都无法完全容纳，选择空间更大的一方并贴紧安全区边缘
            spaceBelow >= spaceAbove -> {
                // 下方空间稍大
                val safeY = (baseRect.bottom + verticalGapPx).coerceAtMost(windowH - marginPx - contentH)
                    .coerceAtLeast(marginPx)
                Pair(safeY, false)
            }
            else -> {
                // 上方空间更大
                val safeY = (baseRect.top - verticalGapPx - contentH).coerceAtLeast(marginPx)
                Pair(safeY, true)
            }
        }

        onPlacementDecided?.invoke(
            PtiloMenuPlacementDecision(
                isPoppingUpward = isPoppingUpward,
                isAligningToLeft = isAligningToLeft
            )
        )

        return IntOffset(x, y)
    }
}
