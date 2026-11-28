package org.nsh07.pomodoro.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

internal const val FEED_SWIPE_STEP_THRESHOLD_MIN = 36
internal const val FEED_SWIPE_STEP_THRESHOLD_MAX = 180
internal const val FEED_SWIPE_STEP_THRESHOLD_DEFAULT = 72

internal data class StepScrollVisibleItem(
    val index: Int,
    val topY: Int
)

/**
 * 纯函数计算轻滑平滑翻项的目标索引：
 * - 上滑（dragDeltaPx <= -thresholdPx）：平滑滚向下一条（多列瀑布流/网格自动跳过同行并列项，定位到下一行首项）；
 * - 下滑（dragDeltaPx >= thresholdPx）：若当前顶部项已滚出一段距离则先平滑回正，否则平滑返回上一项/上一行；
 * - 未达阈值返回 null，保持普通自由滚动。
 */
internal fun resolveStepScrollTargetIndex(
    anchorIndex: Int,
    anchorOffsetPx: Int,
    totalCount: Int,
    visibleItems: List<StepScrollVisibleItem>,
    dragDeltaPx: Float,
    thresholdPx: Float
): Int? {
    if (totalCount <= 1 || thresholdPx <= 0f) return null
    val lastIndex = totalCount - 1
    val safeAnchor = anchorIndex.coerceIn(0, lastIndex)
    val anchorTopY = visibleItems.firstOrNull { it.index == safeAnchor }?.topY
        ?: visibleItems.minOfOrNull { it.topY }
        ?: 0

    return when {
        dragDeltaPx <= -thresholdPx -> {
            val nextBelow = visibleItems
                .filter { it.index > safeAnchor && it.topY > anchorTopY + 16 }
                .minByOrNull { it.topY }
                ?.index
            val candidate = nextBelow ?: (safeAnchor + 1)
            candidate.coerceAtMost(lastIndex).takeIf { it != safeAnchor || anchorOffsetPx > 0 }
        }
        dragDeltaPx >= thresholdPx -> {
            if (anchorOffsetPx > 32) {
                safeAnchor
            } else {
                val topRowCount = visibleItems
                    .count { abs(it.topY - anchorTopY) <= 16 }
                    .coerceAtLeast(1)
                (safeAnchor - topRowCount).coerceAtLeast(0).takeIf { it != safeAnchor }
            }
        }
        else -> null
    }
}

private fun createFeedStepScrollConnection(
    enabled: Boolean,
    thresholdPx: Float,
    scope: CoroutineScope,
    readFirstVisibleIndex: () -> Int,
    readFirstVisibleOffset: () -> Int,
    readTotalCount: () -> Int,
    readVisibleItems: () -> List<StepScrollVisibleItem>,
    animateTo: suspend (Int) -> Unit
): NestedScrollConnection = object : NestedScrollConnection {
    private var tracking = false
    private var anchorIndex = 0
    private var anchorOffset = 0
    private var accumulatedY = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!enabled) {
            tracking = false
            accumulatedY = 0f
            return Offset.Zero
        }
        if (source == NestedScrollSource.UserInput && available.y != 0f) {
            if (!tracking) {
                tracking = true
                anchorIndex = readFirstVisibleIndex()
                anchorOffset = readFirstVisibleOffset()
                accumulatedY = 0f
            }
            accumulatedY += available.y
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!enabled || !tracking) {
            tracking = false
            accumulatedY = 0f
            return Velocity.Zero
        }
        val delta = accumulatedY
        val startIdx = anchorIndex
        val startOff = anchorOffset
        tracking = false
        accumulatedY = 0f

        val target = resolveStepScrollTargetIndex(
            anchorIndex = startIdx,
            anchorOffsetPx = startOff,
            totalCount = readTotalCount(),
            visibleItems = readVisibleItems(),
            dragDeltaPx = delta,
            thresholdPx = thresholdPx
        ) ?: return Velocity.Zero

        scope.launch {
            animateTo(target)
        }
        // 消费剩余惯性速度，由平滑 animateScrollToItem 精准落位至目标项
        return available
    }
}

@Composable
internal fun Modifier.ptiloStepScroll(
    enabled: Boolean,
    thresholdDp: Int,
    state: LazyListState
): Modifier {
    if (!enabled) return this
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) {
        thresholdDp.coerceIn(FEED_SWIPE_STEP_THRESHOLD_MIN, FEED_SWIPE_STEP_THRESHOLD_MAX).dp.toPx()
    }
    val connection = remember(state, thresholdPx, scope) {
        createFeedStepScrollConnection(
            enabled = true,
            thresholdPx = thresholdPx,
            scope = scope,
            readFirstVisibleIndex = { state.firstVisibleItemIndex },
            readFirstVisibleOffset = { state.firstVisibleItemScrollOffset },
            readTotalCount = { state.layoutInfo.totalItemsCount },
            readVisibleItems = { state.layoutInfo.visibleItemsInfo.map { StepScrollVisibleItem(it.index, it.offset) } },
            animateTo = { target -> state.animateScrollToItem(target, 0) }
        )
    }
    return this.nestedScroll(connection)
}

@Composable
internal fun Modifier.ptiloStepScroll(
    enabled: Boolean,
    thresholdDp: Int,
    state: LazyGridState
): Modifier {
    if (!enabled) return this
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) {
        thresholdDp.coerceIn(FEED_SWIPE_STEP_THRESHOLD_MIN, FEED_SWIPE_STEP_THRESHOLD_MAX).dp.toPx()
    }
    val connection = remember(state, thresholdPx, scope) {
        createFeedStepScrollConnection(
            enabled = true,
            thresholdPx = thresholdPx,
            scope = scope,
            readFirstVisibleIndex = { state.firstVisibleItemIndex },
            readFirstVisibleOffset = { state.firstVisibleItemScrollOffset },
            readTotalCount = { state.layoutInfo.totalItemsCount },
            readVisibleItems = { state.layoutInfo.visibleItemsInfo.map { StepScrollVisibleItem(it.index, it.offset.y) } },
            animateTo = { target -> state.animateScrollToItem(target, 0) }
        )
    }
    return this.nestedScroll(connection)
}

@Composable
internal fun Modifier.ptiloStepScroll(
    enabled: Boolean,
    thresholdDp: Int,
    state: LazyStaggeredGridState
): Modifier {
    if (!enabled) return this
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) {
        thresholdDp.coerceIn(FEED_SWIPE_STEP_THRESHOLD_MIN, FEED_SWIPE_STEP_THRESHOLD_MAX).dp.toPx()
    }
    val connection = remember(state, thresholdPx, scope) {
        createFeedStepScrollConnection(
            enabled = true,
            thresholdPx = thresholdPx,
            scope = scope,
            readFirstVisibleIndex = { state.firstVisibleItemIndex },
            readFirstVisibleOffset = { state.firstVisibleItemScrollOffset },
            readTotalCount = { state.layoutInfo.totalItemsCount },
            readVisibleItems = { state.layoutInfo.visibleItemsInfo.map { StepScrollVisibleItem(it.index, it.offset.y) } },
            animateTo = { target -> state.animateScrollToItem(target, 0) }
        )
    }
    return this.nestedScroll(connection)
}

@Composable
internal fun Modifier.ptiloStepScroll(
    enabled: Boolean,
    thresholdDp: Int,
    state: PtiloSafeStaggeredGridState
): Modifier {
    if (!enabled) return this
    val scope = rememberCoroutineScope()
    val thresholdPx = with(LocalDensity.current) {
        thresholdDp.coerceIn(FEED_SWIPE_STEP_THRESHOLD_MIN, FEED_SWIPE_STEP_THRESHOLD_MAX).dp.toPx()
    }
    val connection = remember(state, thresholdPx, scope) {
        createFeedStepScrollConnection(
            enabled = true,
            thresholdPx = thresholdPx,
            scope = scope,
            readFirstVisibleIndex = { state.firstVisibleItemIndex },
            readFirstVisibleOffset = { state.firstVisibleItemScrollOffset },
            readTotalCount = { state.layoutInfo?.totalItemsCount ?: 0 },
            readVisibleItems = {
                state.layoutInfo?.visibleItemsInfo?.map { StepScrollVisibleItem(it.index, it.offset.y) }.orEmpty()
            },
            animateTo = { target -> state.animateScrollToItem(target, 0) }
        )
    }
    return this.nestedScroll(connection)
}
