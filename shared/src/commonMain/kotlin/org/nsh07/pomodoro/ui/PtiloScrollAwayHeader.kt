package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * 可复用的"滚动让位头部"：header 随内容向下滚动而上移出屏，content 同时变高填满空间；
 * 内容滚回顶部后 header 再回落到原位（标准 exitUntilCollapsed 行为）。
 *
 * 只负责布局与嵌套滚动，不关心具体控件内容，因此可用于搜索筛选栏、回顾批次卡、发现/推荐头部等。
 * 桌面档建议关闭（[enabled] = false），保持原有固定头部。
 */
@Composable
internal fun PtiloScrollAwayHeader(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    state: PtiloScrollAwayState = rememberPtiloScrollAwayState(),
    header: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    LaunchedEffect(enabled) {
        if (!enabled) state.collapsePx = 0f
    }
    LaunchedEffect(resetKey) {
        state.collapsePx = 0f
    }
    val connection = remember(enabled) { PtiloScrollAwayConnection(state, enabled) }
    Layout(
        content = {
            // 两个槽位各自包一层 Box，保证 measurables 的索引稳定
            Box { header() }
            Box { content() }
        },
        modifier = modifier
            .clipToBounds()
            .then(if (enabled) Modifier.nestedScroll(connection) else Modifier)
    ) { measurables, constraints ->
        val headerPlaceable = measurables[0].measure(
            Constraints(
                minWidth = 0,
                maxWidth = constraints.maxWidth,
                minHeight = 0,
                maxHeight = constraints.maxHeight
            )
        )
        val headerHeight = headerPlaceable.height
        if (state.headerHeightPx != headerHeight) state.headerHeightPx = headerHeight

        val collapse = (if (enabled) state.collapsePx else 0f)
            .coerceIn(0f, headerHeight.toFloat())
        if (enabled && collapse != state.collapsePx) state.collapsePx = collapse

        val contentTop = (headerHeight - collapse).roundToInt().coerceIn(0, headerHeight)
        val contentMaxHeight = (constraints.maxHeight - contentTop).coerceAtLeast(0)
        val contentPlaceable = measurables[1].measure(
            Constraints(
                minWidth = 0,
                maxWidth = constraints.maxWidth,
                minHeight = 0,
                maxHeight = contentMaxHeight
            )
        )

        layout(constraints.maxWidth, constraints.maxHeight) {
            headerPlaceable.place(0, -collapse.roundToInt())
            contentPlaceable.place(0, contentTop)
        }
    }
}

@Stable
internal class PtiloScrollAwayState(initialCollapsePx: Float = 0f) {
    internal var collapsePx by mutableFloatStateOf(initialCollapsePx)
    internal var headerHeightPx by mutableIntStateOf(0)
}

@Composable
internal fun rememberPtiloScrollAwayState(): PtiloScrollAwayState =
    remember { PtiloScrollAwayState() }

/**
 * 滚动换算的纯函数版本，便于单元测试。
 *
 * - [PtiloCollapsePhase.PRE]：内容尚未消费的位移；只有向下滚（[deltaY] < 0）才收起 header。
 * - [PtiloCollapsePhase.POST]：内容已消费后的剩余位移；只有向上滚（[deltaY] > 0）才展开 header。
 *
 * 返回值始终被钳制在 `0..headerHeight`。
 */
internal fun ptiloCollapseTarget(
    current: Float,
    deltaY: Float,
    headerHeight: Float,
    phase: PtiloCollapsePhase
): Float {
    if (headerHeight <= 0f) return 0f
    val clampedCurrent = current.coerceIn(0f, headerHeight)
    val active = when (phase) {
        PtiloCollapsePhase.PRE -> deltaY < 0f
        PtiloCollapsePhase.POST -> deltaY > 0f
    }
    if (!active) return clampedCurrent
    return (clampedCurrent - deltaY).coerceIn(0f, headerHeight)
}

internal enum class PtiloCollapsePhase { PRE, POST }

private class PtiloScrollAwayConnection(
    private val state: PtiloScrollAwayState,
    private val enabled: Boolean
) : NestedScrollConnection {

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!enabled) return Offset.Zero
        val height = state.headerHeightPx.toFloat()
        if (height <= 0f) return Offset.Zero
        val target = ptiloCollapseTarget(state.collapsePx, available.y, height, PtiloCollapsePhase.PRE)
        val consumed = target - state.collapsePx
        if (consumed == 0f) return Offset.Zero
        state.collapsePx = target
        // PRE 只在向下滚时变化，consumed > 0，返回负值表示被本连接消费
        return Offset(0f, -consumed)
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset {
        if (!enabled) return Offset.Zero
        val height = state.headerHeightPx.toFloat()
        if (height <= 0f) return Offset.Zero
        val target = ptiloCollapseTarget(state.collapsePx, available.y, height, PtiloCollapsePhase.POST)
        val delta = state.collapsePx - target
        if (delta == 0f) return Offset.Zero
        state.collapsePx = target
        // POST 只在向上滚时变化，delta > 0，返回正值表示被本连接消费
        return Offset(0f, delta)
    }
}
