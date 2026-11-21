package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.DetailSidebarSide
import kotlin.math.abs
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.list_view

internal const val DETAIL_SIDEBAR_MIN_WIDTH_DP = 280
internal const val DETAIL_SIDEBAR_MAX_WIDTH_DP = 820

/**
 * 侧栏停靠模式下的调宽手柄：横向拖动改变侧栏宽度，轻点中间的握把条则收起侧栏。
 * 手势放在同一个 pointerInput 里处理，避免点击与拖拽互相抢事件。
 */
@Composable
internal fun IllustSidebarResizeHandle(
    side: DetailSidebarSide,
    onResize: (Float) -> Unit,
    onResizeFinished: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val currentOnResize by rememberUpdatedState(onResize)
    val currentOnResizeFinished by rememberUpdatedState(onResizeFinished)
    val currentOnCollapse by rememberUpdatedState(onCollapse)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(14.dp)
            .pointerInput(side) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragged = false
                    var accumulated = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!dragged) currentOnCollapse()
                            break
                        }
                        val dragX = change.position.x - change.previousPosition.x
                        accumulated += dragX
                        if (!dragged && abs(accumulated) > viewConfiguration.touchSlop) dragged = true
                        if (dragged) {
                            val deltaDp = with(density) { dragX.toDp().value }
                            // 右栏向右拖动应收窄，左栏向右拖动应加宽
                            currentOnResize(if (side == DetailSidebarSide.RIGHT) -deltaDp else deltaDp)
                            change.consume()
                        }
                    }
                    if (dragged) currentOnResizeFinished()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(52.dp)
                .clip(CircleShape)
                .background(colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
        )
    }
}

/**
 * 未选中作品时的侧栏占位面板：在左右侧栏模式下始终保留详情栏位宽，
 * 避免首次点击作品时内容区发生跳变，同时提示用户点击任意插画查看详情。
 */
@Composable
internal fun IllustInspectorPlaceholder(
    sidebarSide: DetailSidebarSide,
    widthDp: Int,
    bottomPadding: Dp,
    onWidthChange: (Int) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    var liveWidthDp by remember(widthDp) {
        mutableFloatStateOf(widthDp.toFloat().coerceIn(DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat(), DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat()))
    }

    Surface(
        modifier = modifier
            .width(liveWidthDp.dp)
            .fillMaxHeight()
            .padding(
                start = if (sidebarSide == DetailSidebarSide.LEFT) 16.dp else 0.dp,
                end = if (sidebarSide == DetailSidebarSide.RIGHT) 16.dp else 0.dp,
                bottom = bottomPadding
            ),
        shape = shapes.extraLargeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(Res.drawable.list_view),
                            contentDescription = null,
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
                Text(
                    text = "尚未选择作品",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface
                )
                Text(
                    text = "点击任意插画，就在这里查看标题、画师、标签与评论。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "拖拽边缘调宽 · 轻点握把收起",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            IllustSidebarResizeHandle(
                side = sidebarSide,
                onResize = { delta ->
                    liveWidthDp = (liveWidthDp + delta).coerceIn(
                        DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat(),
                        DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat()
                    )
                },
                onResizeFinished = { onWidthChange(liveWidthDp.roundToInt()) },
                onCollapse = onCollapse,
                modifier = Modifier.align(
                    if (sidebarSide == DetailSidebarSide.RIGHT) Alignment.CenterStart else Alignment.CenterEnd
                )
            )
        }
    }
}
