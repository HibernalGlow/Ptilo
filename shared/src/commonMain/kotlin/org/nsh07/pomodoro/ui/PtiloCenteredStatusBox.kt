package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 自适应视口净空间的居中状态容器：
 * 用于放置加载指示器（[ContainedLoadingIndicator]）、空状态卡片（[ExpressiveEmptyCard]）等。
 *
 * 解决痛点：
 * 手机端具有可收起顶栏（[PtiloMobileCollapsibleTopBarContainer]）与滚动让位页头（[PtiloScrollAwayHeader]），
 * 它们为了防止拖拽滚动时频繁重排引起卡顿，通常将内容区测量为满屏高度并施加 Y 轴平移放置。
 * 此时如果子组件简单使用 `Box(Modifier.fillMaxSize(), Alignment.Center)`，会导致测量高度虚高，
 * 在屏幕坐标上被严重推向下半部（加上底部悬浮 Dock 遮挡后下移可达 100~140dp）。
 *
 * 本容器通过 [onGloballyPositioned] 读取自身在窗口中的实际起始绝对 Y 坐标，
 * 结合 [LocalWindowInfo] 窗口高度与传入的 [bottomPadding]（悬浮底栏高度），
 * 精准计算出去除顶部所有标题栏、页头以及底部 Dock 后的真实可视空白区域，并将子内容放置在该区域的正中心。
 */
@Composable
fun PtiloCenteredStatusBox(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val windowHeightPx = windowInfo.containerSize.height
    val bottomPadPx = with(density) { bottomPadding.roundToPx() }

    var topInWindowPx by remember { mutableIntStateOf(-1) }

    Layout(
        content = {
            Box {
                content()
            }
        },
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val top = coordinates.positionInWindow().y.roundToInt()
                if (top != topInWindowPx) {
                    topInWindowPx = top
                }
            }
    ) { measurables, constraints ->
        val placeable = measurables.firstOrNull()?.measure(
            constraints.copy(minWidth = 0, minHeight = 0)
        )
        val layoutWidth = constraints.maxWidth
        val layoutHeight = constraints.maxHeight

        layout(layoutWidth, layoutHeight) {
            if (placeable != null) {
                val x = ((layoutWidth - placeable.width) / 2).coerceAtLeast(0)
                val y = if (topInWindowPx >= 0 && windowHeightPx > 0) {
                    val visibleBottomInWindow = (windowHeightPx - bottomPadPx).coerceAtLeast(topInWindowPx)
                    val visibleHeight = (visibleBottomInWindow - topInWindowPx).coerceAtLeast(0)
                    ((visibleHeight - placeable.height) / 2).coerceIn(0, (layoutHeight - placeable.height).coerceAtLeast(0))
                } else {
                    val fallbackHeight = (layoutHeight - bottomPadPx).coerceAtLeast(0)
                    ((fallbackHeight - placeable.height) / 2).coerceIn(0, (layoutHeight - placeable.height).coerceAtLeast(0))
                }
                placeable.place(x, y)
            }
        }
    }
}
