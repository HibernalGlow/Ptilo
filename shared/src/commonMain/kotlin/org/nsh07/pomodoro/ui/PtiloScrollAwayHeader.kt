package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val PTILO_SCROLL_AWAY_HEADER_TAG = "ptilo_scroll_away_header"
internal const val PTILO_SCROLL_AWAY_CONTENT_TAG = "ptilo_scroll_away_content"

/**
 * 可复用的"滚动让位头部"：header 随内容向下滚动而上移出屏，content 同时平滑上移填满视口；
 * 默认采用 enterAlways 行为（[revealOnScrollUp] = true）：列表任意位置往回滚即可随时平滑唤出头部；
 * 若显式传入 [revealOnScrollUp] = false，则仅在内容滚回顶部后 header 才回落到原位（exitUntilCollapsed）。
 *
 * 性能与流畅度优化：
 * - 开启滚动让位（[enabled] = true）时，`content` 按完整视口高度测量，拖拽过程中仅平移放置坐标，
 *   避免 `LazyVerticalStaggeredGrid` / `HorizontalPager` 随每一帧 `collapsePx` 变化而反复重排卡顿；
 * - 松手惯性结束后若停留在半收起态，自动使用 `motionScheme.defaultSpatialSpec()` 弹簧吸附至完全展开或完全收起。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloScrollAwayHeader(
    enabled: Boolean,
    modifier: Modifier = Modifier,
    revealOnScrollUp: Boolean = true,
    resetKey: Any? = null,
    state: PtiloScrollAwayState = rememberPtiloScrollAwayState(),
    header: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val motion = motionScheme
    LaunchedEffect(enabled) {
        if (!enabled) {
            state.cancelSettle()
            state.collapsePx = 0f
        }
    }
    LaunchedEffect(resetKey) {
        state.cancelSettle()
        state.collapsePx = 0f
    }
    PtiloScrollToTopEffect(enabled = enabled && org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive.current) {
        state.requestSettle(0f)
    }
    LaunchedEffect(state.settleRequestId) {
        val target = state.settleTargetPx ?: return@LaunchedEffect
        val start = state.collapsePx
        if (abs(start - target) <= 0.5f) {
            state.collapsePx = target
            state.clearSettle()
            return@LaunchedEffect
        }
        animate(
            initialValue = start,
            targetValue = target,
            animationSpec = motion.defaultSpatialSpec()
        ) { value, _ ->
            state.collapsePx = value.coerceIn(0f, state.headerHeightPx.toFloat().coerceAtLeast(0f))
        }
        state.clearSettle()
    }
    val connection = remember(state, enabled, revealOnScrollUp) {
        PtiloScrollAwayConnection(state, enabled, revealOnScrollUp)
    }
    Layout(
        content = {
            // 两个槽位各自包一层 Box，保证 measurables 的索引稳定
            Box(modifier = Modifier.testTag(PTILO_SCROLL_AWAY_HEADER_TAG)) { header() }
            Box(modifier = Modifier.testTag(PTILO_SCROLL_AWAY_CONTENT_TAG)) { content() }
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
        // enabled 时保持 content 视口高度稳定，仅移动 place 位置，消除逐帧重排卡顿；
        // disabled（桌面固定头部）时保留减去 headerHeight 的精确高度，不裁切底部内容。
        val contentMaxHeight = if (enabled) {
            constraints.maxHeight
        } else {
            (constraints.maxHeight - headerHeight).coerceAtLeast(0)
        }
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
    internal var settleTargetPx by mutableStateOf<Float?>(null)
    internal var settleRequestId by mutableIntStateOf(0)

    internal fun requestSettle(targetPx: Float) {
        settleTargetPx = targetPx.coerceIn(0f, headerHeightPx.toFloat().coerceAtLeast(0f))
        settleRequestId += 1
    }

    internal fun cancelSettle() {
        if (settleTargetPx != null) {
            settleTargetPx = null
            settleRequestId += 1
        }
    }

    internal fun clearSettle() {
        settleTargetPx = null
    }
}

@Composable
internal fun rememberPtiloScrollAwayState(): PtiloScrollAwayState =
    remember { PtiloScrollAwayState() }

/**
 * 滚动换算的纯函数版本，便于单元测试。
 *
 * - [PtiloCollapsePhase.PRE]：内容尚未消费的位移；向下滚（[deltaY] < 0）时收起 header，
 *   当 [revealOnScrollUp] 为 true 时，向上滚（[deltaY] > 0）也会在 PRE 阶段即时展开 header（enterAlways）。
 * - [PtiloCollapsePhase.POST]：内容已消费后的剩余位移；向上滚（[deltaY] > 0）时展开 header。
 *
 * 返回值始终被钳制在 `0..headerHeight`。
 */
internal fun ptiloCollapseTarget(
    current: Float,
    deltaY: Float,
    headerHeight: Float,
    phase: PtiloCollapsePhase,
    revealOnScrollUp: Boolean = false
): Float {
    if (headerHeight <= 0f) return 0f
    val clampedCurrent = current.coerceIn(0f, headerHeight)
    val active = when (phase) {
        PtiloCollapsePhase.PRE -> deltaY < 0f || (revealOnScrollUp && deltaY > 0f)
        PtiloCollapsePhase.POST -> deltaY > 0f
    }
    if (!active) return clampedCurrent
    return (clampedCurrent - deltaY).coerceIn(0f, headerHeight)
}

internal enum class PtiloCollapsePhase { PRE, POST }

private class PtiloScrollAwayConnection(
    private val state: PtiloScrollAwayState,
    private val enabled: Boolean,
    private val revealOnScrollUp: Boolean
) : NestedScrollConnection {

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!enabled) return Offset.Zero
        val height = state.headerHeightPx.toFloat()
        if (height <= 0f) return Offset.Zero
        val target = ptiloCollapseTarget(
            current = state.collapsePx,
            deltaY = available.y,
            headerHeight = height,
            phase = PtiloCollapsePhase.PRE,
            revealOnScrollUp = revealOnScrollUp
        )
        val consumed = target - state.collapsePx
        if (consumed == 0f) return Offset.Zero
        state.cancelSettle()
        state.collapsePx = target
        // PRE 阶段：向下滚时 consumed > 0 返回负值，revealOnScrollUp 向上滚时 consumed < 0 返回正值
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
        state.cancelSettle()
        state.collapsePx = target
        // POST 只在向上滚时变化，delta > 0，返回正值表示被本连接消费
        return Offset(0f, delta)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val height = state.headerHeightPx.toFloat()
        if (!enabled || height <= 0f) return Velocity.Zero
        if (state.collapsePx > 0.5f && state.collapsePx < height - 0.5f) {
            val totalVelocityY = consumed.y + available.y
            val target = when {
                totalVelocityY < -300f -> height
                totalVelocityY > 300f -> 0f
                state.collapsePx >= height * 0.5f -> height
                else -> 0f
            }
            state.requestSettle(target)
        }
        return Velocity.Zero
    }
}
