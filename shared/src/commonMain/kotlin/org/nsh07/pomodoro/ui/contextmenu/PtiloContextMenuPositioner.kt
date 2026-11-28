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
    private val avoidRect: IntRect? = null,
    private val marginPx: Int = 20,
    private val verticalGapPx: Int = 10,
    private val horizontalGapPx: Int = 12,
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
        val contentW = popupContentSize.width
        val contentH = popupContentSize.height
        val maxSafeX = (windowW - marginPx - contentW).coerceAtLeast(marginPx)
        val maxSafeY = (windowH - marginPx - contentH).coerceAtLeast(marginPx)

        // 若提供了避让矩形（如作品卡片外框），优先将菜单贴靠卡片右侧或左侧，避免遮挡插画主体
        if (avoidRect != null && avoidRect.width > 0 && avoidRect.height > 0) {
            val cardRect = IntRect(
                left = anchorBounds.left + avoidRect.left,
                top = anchorBounds.top + avoidRect.top,
                right = anchorBounds.left + avoidRect.right,
                bottom = anchorBounds.top + avoidRect.bottom
            )
            val spaceRightOfCard = windowW - marginPx - (cardRect.right + horizontalGapPx)
            val spaceLeftOfCard = (cardRect.left - horizontalGapPx) - marginPx

            val (x, isAligningToLeft) = when {
                spaceRightOfCard >= contentW -> Pair(cardRect.right + horizontalGapPx, false)
                spaceLeftOfCard >= contentW -> Pair(cardRect.left - horizontalGapPx - contentW, true)
                spaceRightOfCard >= spaceLeftOfCard -> Pair(maxSafeX, false)
                else -> Pair(marginPx, true)
            }

            val preferredTop = if (pressOffset != null && pressOffset != Offset.Zero) {
                (anchorBounds.top + pressOffset.y.toInt() - 28).coerceIn(cardRect.top, cardRect.bottom)
            } else {
                cardRect.top
            }
            val y = preferredTop.coerceIn(marginPx, maxSafeY)
            val isPoppingUpward = y + contentH / 2 < preferredTop

            onPlacementDecided?.invoke(
                PtiloMenuPlacementDecision(
                    isPoppingUpward = isPoppingUpward,
                    isAligningToLeft = isAligningToLeft
                )
            )
            return IntOffset(x, y)
        }

        // 无避让矩形时，以手势落点为锚点自适应展开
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
        val spaceRight = windowW - marginPx - baseRect.left
        val spaceLeft = baseRect.right - marginPx

        val (x, isAligningToLeft) = when {
            spaceRight >= contentW -> Pair(baseRect.left, false)
            spaceLeft >= contentW -> Pair(baseRect.right - contentW, true)
            else -> {
                val clampedX = if (spaceRight >= spaceLeft) {
                    baseRect.left.coerceIn(marginPx, maxSafeX)
                } else {
                    (baseRect.right - contentW).coerceIn(marginPx, maxSafeX)
                }
                Pair(clampedX, spaceRight < spaceLeft)
            }
        }

        // --- 2. Y 轴自适应展开方向判断 ---
        val spaceBelow = windowH - marginPx - (baseRect.bottom + verticalGapPx)
        val spaceAbove = (baseRect.top - verticalGapPx) - marginPx

        val (y, isPoppingUpward) = when {
            spaceBelow >= contentH -> Pair(baseRect.bottom + verticalGapPx, false)
            spaceAbove >= contentH -> Pair(baseRect.top - verticalGapPx - contentH, true)
            spaceBelow >= spaceAbove -> Pair(
                (baseRect.bottom + verticalGapPx).coerceAtMost(maxSafeY).coerceAtLeast(marginPx),
                false
            )
            else -> Pair(
                (baseRect.top - verticalGapPx - contentH).coerceAtLeast(marginPx),
                true
            )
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
