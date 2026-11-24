package org.nsh07.pomodoro.ui.danmaku

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.DanmakuCustomRegion
import org.ptilo.core.domain.DanmakuDisplayArea
import org.ptilo.core.domain.DanmakuSettings
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 叠加在弹幕预览画布上的多块自定义显示区域编辑器：
 * - 支持直接手指/鼠标拖拽画框，连续添加多块独立弹幕区域；
 * - 每块区域左上角显示序号，右上角可直接点击删除；
 * - 拖拽时实时绘制虚线预览框并显示百分比范围。
 */
@Composable
fun DanmakuCustomRegionEditorOverlay(
    danmaku: DanmakuSettings,
    onUpdate: (DanmakuSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurrent by remember { mutableStateOf<Offset?>(null) }

    val activeRegions = danmaku.normalizedCustomRegions()
    val hasExplicitRegions = danmaku.customRegions.isNotEmpty()
    val primaryColor = colorScheme.primary
    val tertiaryColor = colorScheme.tertiary
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
            .pointerInput(danmaku.customRegions, canvasSize) {
                detectDragGestures(
                    onDragStart = { start ->
                        dragStart = start
                        dragCurrent = start
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        dragCurrent = change.position
                    },
                    onDragEnd = {
                        val s = dragStart
                        val e = dragCurrent
                        dragStart = null
                        dragCurrent = null
                        val w = canvasSize.width.toFloat()
                        val h = canvasSize.height.toFloat()
                        if (s != null && e != null && w > 1f && h > 1f) {
                            val dx = abs(e.x - s.x) / w
                            val dy = abs(e.y - s.y) / h
                            if (dx >= 0.08f && dy >= 0.08f) {
                                val nextRegion = DanmakuCustomRegion(
                                    left = (minOf(s.x, e.x) / w).coerceIn(0f, 1f),
                                    top = (minOf(s.y, e.y) / h).coerceIn(0f, 1f),
                                    right = (maxOf(s.x, e.x) / w).coerceIn(0f, 1f),
                                    bottom = (maxOf(s.y, e.y) / h).coerceIn(0f, 1f),
                                ).normalized()
                                val updated = (danmaku.customRegions + nextRegion).takeLast(8)
                                onUpdate(
                                    danmaku.copy(
                                        displayArea = DanmakuDisplayArea.CUSTOM,
                                        customRegions = updated,
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        dragStart = null
                        dragCurrent = null
                    },
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())

            activeRegions.forEach { region ->
                val left = region.left * w
                val top = region.top * h
                val rw = (region.right - region.left) * w
                val rh = (region.bottom - region.top) * h
                drawRoundRect(
                    color = primaryColor.copy(alpha = if (hasExplicitRegions) 0.18f else 0.10f),
                    topLeft = Offset(left, top),
                    size = Size(rw, rh),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = primaryColor.copy(alpha = if (hasExplicitRegions) 0.85f else 0.55f),
                    topLeft = Offset(left, top),
                    size = Size(rw, rh),
                    cornerRadius = corner,
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = if (hasExplicitRegions) null else dashEffect,
                    ),
                )
            }

            val s = dragStart
            val e = dragCurrent
            if (s != null && e != null) {
                val left = minOf(s.x, e.x).coerceIn(0f, w)
                val top = minOf(s.y, e.y).coerceIn(0f, h)
                val right = maxOf(s.x, e.x).coerceIn(0f, w)
                val bottom = maxOf(s.y, e.y).coerceIn(0f, h)
                drawRoundRect(
                    color = tertiaryColor.copy(alpha = 0.24f),
                    topLeft = Offset(left, top),
                    size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = tertiaryColor,
                    topLeft = Offset(left, top),
                    size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                    cornerRadius = corner,
                    style = Stroke(width = 2.dp.toPx(), pathEffect = dashEffect),
                )
            }
        }

        // 每块区域的序号与单独删除按钮
        if (canvasSize.width > 0 && canvasSize.height > 0 && hasExplicitRegions) {
            val badgeOffsetPx = with(density) { 4.dp.roundToPx() }
            val deleteSizePx = with(density) { 20.dp.roundToPx() }
            activeRegions.forEachIndexed { index, region ->
                val leftPx = (region.left * canvasSize.width).roundToInt()
                val topPx = (region.top * canvasSize.height).roundToInt()
                val rightPx = (region.right * canvasSize.width).roundToInt()

                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    modifier = Modifier.offset {
                        IntOffset(
                            x = (leftPx + badgeOffsetPx).coerceAtLeast(0),
                            y = (topPx + badgeOffsetPx).coerceAtLeast(0),
                        )
                    },
                ) {
                    Text(
                        text = "#${index + 1}",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    modifier = Modifier
                        .size(20.dp)
                        .offset {
                            IntOffset(
                                x = (rightPx - deleteSizePx - badgeOffsetPx).coerceAtLeast(0),
                                y = (topPx + badgeOffsetPx).coerceAtLeast(0),
                            )
                        }
                        .clip(CircleShape)
                        .clickable {
                            val next = danmaku.customRegions.filterIndexed { i, _ -> i != index }
                            onUpdate(danmaku.copy(customRegions = next))
                        },
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text("×", style = typography.labelSmall)
                    }
                }
            }
        }
    }
}

/**
 * 自定义多块区域编辑器工具条：展示已画区域数量与「撤销 / 清空」快捷操作。
 */
@Composable
fun DanmakuCustomRegionToolbar(
    danmaku: DanmakuSettings,
    onUpdate: (DanmakuSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = danmaku.customRegions.size
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (count == 0) {
                "在上方画布拖拽画框，可添加多块显示区域"
            } else {
                "已画 $count 块区域（可继续拖拽添加，点 × 删除单块）"
            },
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count > 0) {
            PtiloDisableSelection {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            onUpdate(danmaku.copy(customRegions = danmaku.customRegions.dropLast(1)))
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text("撤销", style = typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            onUpdate(danmaku.copy(customRegions = emptyList()))
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text("清空", style = typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DanmakuCustomRegionEditorLightPreview() {
    TomatoTheme(darkTheme = false) {
        Surface(color = colorScheme.surface) {
            Column(
                modifier = Modifier.width(360.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val sample = DanmakuSettings(
                    displayArea = DanmakuDisplayArea.CUSTOM,
                    customRegions = listOf(
                        DanmakuCustomRegion(0.04f, 0.06f, 0.56f, 0.42f),
                        DanmakuCustomRegion(0.46f, 0.56f, 0.96f, 0.92f),
                    ),
                )
                PtiloDanmakuLivePreviewStrip(
                    danmaku = sample,
                    onUpdate = {},
                    editableArea = true,
                    height = 148.dp,
                )
                DanmakuCustomRegionToolbar(danmaku = sample, onUpdate = {})
            }
        }
    }
}

@Preview
@Composable
private fun DanmakuCustomRegionEditorDarkPreview() {
    TomatoTheme(darkTheme = true) {
        Surface(color = colorScheme.surface) {
            Column(
                modifier = Modifier.width(360.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val sample = DanmakuSettings(
                    displayArea = DanmakuDisplayArea.CUSTOM,
                    customRegions = emptyList(),
                )
                PtiloDanmakuLivePreviewStrip(
                    danmaku = sample,
                    onUpdate = {},
                    editableArea = true,
                    height = 148.dp,
                )
                DanmakuCustomRegionToolbar(danmaku = sample, onUpdate = {})
            }
        }
    }
}
