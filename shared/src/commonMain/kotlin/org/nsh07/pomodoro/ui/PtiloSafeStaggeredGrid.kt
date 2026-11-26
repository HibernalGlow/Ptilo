package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridLayoutInfo
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 自适应瀑布流安全状态持有器：
 * Compose Foundation 的 [LazyVerticalStaggeredGrid] 在 [StaggeredGridCells.Adaptive] 跨列数变化时
 * （例如侧栏固定/收起、切换悬浮居中详情或窗口缩放，尤其处于 `SharedTransitionLayout` / `LookaheadScope` 内），
 * 其内部 `LazyStaggeredGridLaneInfo` 为 `FullLine` 跨列项缓存的旧列数 `gaps` 数组不会随新列数重建，
 * 导致 `LazyStaggeredGridMeasure.measure` 抛出 `ArrayIndexOutOfBoundsException: Index N out of bounds for length N`。
 *
 * 通过在 [PtiloSafeLazyVerticalStaggeredGrid] 中按解析后的整数列数 `key(laneCount)` 绑定
 * `StaggeredGridCells.Fixed(laneCount)` 与独立的 [LazyStaggeredGridState]，保证每个 state 实例
 * 生命周期内列数恒定不变，并在列数变化时无缝延续当前滚动位置。
 */
@Stable
class PtiloSafeStaggeredGridState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0
) {
    internal var savedIndex: Int = initialFirstVisibleItemIndex
    internal var savedOffset: Int = initialFirstVisibleItemScrollOffset

    var activeState: LazyStaggeredGridState? by mutableStateOf(null)
        internal set

    val firstVisibleItemIndex: Int
        get() = activeState?.firstVisibleItemIndex ?: savedIndex

    val firstVisibleItemScrollOffset: Int
        get() = activeState?.firstVisibleItemScrollOffset ?: savedOffset

    val isScrollInProgress: Boolean
        get() = activeState?.isScrollInProgress ?: false

    val layoutInfo: LazyStaggeredGridLayoutInfo?
        get() = activeState?.layoutInfo

    suspend fun animateScrollToItem(index: Int, scrollOffset: Int = 0) {
        savedIndex = index
        savedOffset = scrollOffset
        activeState?.animateScrollToItem(index, scrollOffset)
    }

    suspend fun scrollToItem(index: Int, scrollOffset: Int = 0) {
        savedIndex = index
        savedOffset = scrollOffset
        activeState?.scrollToItem(index, scrollOffset)
    }

    internal fun capturePosition(state: LazyStaggeredGridState) {
        savedIndex = state.firstVisibleItemIndex
        savedOffset = state.firstVisibleItemScrollOffset
    }
}

@Composable
fun rememberPtiloSafeStaggeredGridState(
    initialFirstVisibleItemIndex: Int = 0,
    initialFirstVisibleItemScrollOffset: Int = 0
): PtiloSafeStaggeredGridState = remember {
    PtiloSafeStaggeredGridState(initialFirstVisibleItemIndex, initialFirstVisibleItemScrollOffset)
}

/**
 * 根据可用宽度、最小列宽与列间距解析稳定的瀑布流列数（至少 1 列）。
 */
internal fun resolveAdaptiveStaggeredLaneCount(
    availableWidth: Dp,
    minCellWidth: Dp,
    horizontalSpacing: Dp
): Int {
    val safeMin = minCellWidth.coerceAtLeast(1.dp)
    val safeSpacing = horizontalSpacing.coerceAtLeast(0.dp)
    val safeWidth = availableWidth.coerceAtLeast(0.dp)
    return ((safeWidth + safeSpacing) / (safeMin + safeSpacing)).toInt().coerceAtLeast(1)
}

/**
 * 安全的自适应列数瀑布流容器：替代直接使用 `LazyVerticalStaggeredGrid(columns = StaggeredGridCells.Adaptive(...))`。
 */
@Composable
fun PtiloSafeLazyVerticalStaggeredGrid(
    minCellWidth: Dp,
    modifier: Modifier = Modifier,
    state: PtiloSafeStaggeredGridState = rememberPtiloSafeStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalSpacing: Dp = 0.dp,
    verticalItemSpacing: Dp = 0.dp,
    content: LazyStaggeredGridScope.() -> Unit
) {
    val layoutDirection = LocalLayoutDirection.current
    BoxWithConstraints(modifier = modifier) {
        val horizontalPadding = contentPadding.calculateStartPadding(layoutDirection) +
            contentPadding.calculateEndPadding(layoutDirection)
        val laneCount = resolveAdaptiveStaggeredLaneCount(
            availableWidth = (maxWidth - horizontalPadding).coerceAtLeast(0.dp),
            minCellWidth = minCellWidth,
            horizontalSpacing = horizontalSpacing
        )
        key(laneCount) {
            val seedIndex = remember { state.activeState?.firstVisibleItemIndex ?: state.savedIndex }
            val seedOffset = remember { state.activeState?.firstVisibleItemScrollOffset ?: state.savedOffset }
            val gridState = rememberLazyStaggeredGridState(seedIndex, seedOffset)
            DisposableEffect(gridState) {
                state.activeState = gridState
                onDispose {
                    state.capturePosition(gridState)
                    if (state.activeState === gridState) {
                        state.activeState = null
                    }
                }
            }
            LazyVerticalStaggeredGrid(
                state = gridState,
                columns = StaggeredGridCells.Fixed(laneCount),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                verticalItemSpacing = verticalItemSpacing,
                modifier = Modifier.fillMaxSize(),
                content = content
            )
        }
    }
}
