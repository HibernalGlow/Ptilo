package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down

/**
 * Pure list-move helper shared by drag-to-reorder and chevron up/down controls.
 */
internal fun <T> moveListItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) return items
    return items.toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }
}

/**
 * Computes whether a dragged item has crossed an adjacent row's midpoint, returning
 * the updated list, remaining visual offset, and whether a swap occurred.
 */
internal fun <T, K> stepDragReorder(
    items: List<T>,
    draggedKey: K,
    dragOffsetY: Float,
    itemHeightsPx: Map<K, Int>,
    spacingPx: Float,
    defaultHeightPx: Float,
    keyOf: (T) -> K
): Triple<List<T>, Float, Boolean> {
    var currentItems = items
    var currentIndex = currentItems.indexOfFirst { keyOf(it) == draggedKey }
    if (currentIndex < 0) return Triple(items, dragOffsetY, false)

    var offset = dragOffsetY
    var moved = false

    while (offset > 0f && currentIndex < currentItems.lastIndex) {
        val nextKey = keyOf(currentItems[currentIndex + 1])
        val stepPx = (itemHeightsPx[nextKey]?.toFloat() ?: defaultHeightPx) + spacingPx
        if (stepPx <= 0f || offset < stepPx * 0.5f) break
        currentItems = moveListItem(currentItems, currentIndex, currentIndex + 1)
        offset -= stepPx
        currentIndex += 1
        moved = true
    }

    while (offset < 0f && currentIndex > 0) {
        val prevKey = keyOf(currentItems[currentIndex - 1])
        val stepPx = (itemHeightsPx[prevKey]?.toFloat() ?: defaultHeightPx) + spacingPx
        if (stepPx <= 0f || offset > -stepPx * 0.5f) break
        currentItems = moveListItem(currentItems, currentIndex, currentIndex - 1)
        offset += stepPx
        currentIndex -= 1
        moved = true
    }

    return Triple(currentItems, offset, moved)
}

/**
 * Material 3 Expressive 可拖动排序列表：
 * - 左侧 6 点抓手支持即时上下拖拽排序，整行也支持长按拖动；
 * - 拖拽时自动抬升阴影、强调描边与轻微缩放，跨过相邻行中线实时换位并触发触觉反馈；
 * - 右侧提供胶囊式圆角上下微调按钮（使用矢量圆角箭头替代纯文本 ↑/↓），并支持自定义尾部控件（如 Switch）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T, K : Any> PtiloReorderableOrderList(
    items: List<T>,
    keyOf: (T) -> K,
    labelOf: (T) -> String,
    onReorder: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    subtitleOf: ((T) -> String?)? = null,
    iconOf: ((T) -> DrawableResource?)? = null,
    isItemActive: (T) -> Boolean = { true },
    trailingContent: (@Composable (item: T) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val spacingDp = 6.dp
    val spacingPx = with(density) { spacingDp.toPx() }
    val defaultRowHeightPx = with(density) { 52.dp.toPx() }

    var localItems by remember { mutableStateOf(items) }
    var draggedKey by remember { mutableStateOf<K?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<K, Int>() }
    val latestOnReorder by rememberUpdatedState(onReorder)

    LaunchedEffect(items, draggedKey) {
        if (draggedKey == null) {
            localItems = items
        }
    }

    fun startDrag(key: K) {
        draggedKey = key
        dragOffsetY = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updateDrag(deltaY: Float) {
        val activeKey = draggedKey ?: return
        val (nextItems, nextOffset, swapped) = stepDragReorder(
            items = localItems,
            draggedKey = activeKey,
            dragOffsetY = dragOffsetY + deltaY,
            itemHeightsPx = itemHeights,
            spacingPx = spacingPx,
            defaultHeightPx = defaultRowHeightPx,
            keyOf = keyOf
        )
        localItems = nextItems
        dragOffsetY = nextOffset
        if (swapped) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun finishDrag() {
        val committed = localItems
        val hadActiveDrag = draggedKey != null
        draggedKey = null
        dragOffsetY = 0f
        if (hadActiveDrag && committed != items) {
            latestOnReorder(committed)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacingDp),
        modifier = modifier.fillMaxWidth()
    ) {
        localItems.forEachIndexed { index, item ->
            val itemKey = keyOf(item)
            val label = labelOf(item)
            val subtitle = subtitleOf?.invoke(item)
            val iconRes = iconOf?.invoke(item)
            val active = isItemActive(item)
            val isDragging = draggedKey == itemKey

            val containerColor by animateColorAsState(
                targetValue = when {
                    isDragging -> colorScheme.primaryContainer
                    active -> colorScheme.surfaceContainer
                    else -> colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
                },
                label = "reorderRowBg"
            )
            val scale by animateFloatAsState(
                targetValue = if (isDragging) 1.02f else 1f,
                animationSpec = motionScheme.fastSpatialSpec(),
                label = "reorderRowScale"
            )
            val elevation by animateDpAsState(
                targetValue = if (isDragging) 8.dp else 0.dp,
                animationSpec = motionScheme.fastSpatialSpec(),
                label = "reorderRowElevation"
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = containerColor,
                tonalElevation = if (isDragging) 4.dp else 0.dp,
                shadowElevation = elevation,
                border = if (isDragging) BorderStroke(1.5.dp, colorScheme.primary) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 10f else 0f)
                    .onGloballyPositioned { coords ->
                        itemHeights[itemKey] = coords.size.height
                    }
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        scaleX = scale
                        scaleY = scale
                    }
                    .pointerInput(itemKey) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startDrag(itemKey) },
                            onDragEnd = { finishDrag() },
                            onDragCancel = { finishDrag() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                updateDrag(dragAmount.y)
                            }
                        )
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    // 6 点拖拽抓手：按下直接拖即可排序，不与外层滚动冲突
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .semantics { contentDescription = "拖动调整${label}顺序" }
                            .pointerInput(itemKey) {
                                detectDragGestures(
                                    onDragStart = { startDrag(itemKey) },
                                    onDragEnd = { finishDrag() },
                                    onDragCancel = { finishDrag() },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        updateDrag(dragAmount.y)
                                    }
                                )
                            }
                    ) {
                        DragHandleDots(
                            color = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }

                    if (iconRes != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (isDragging) {
                                colorScheme.primary.copy(alpha = 0.16f)
                            } else if (active) {
                                colorScheme.secondaryContainer.copy(alpha = 0.72f)
                            } else {
                                colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    tint = if (isDragging) {
                                        colorScheme.primary
                                    } else if (active) {
                                        colorScheme.onSecondaryContainer
                                    } else {
                                        colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    },
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (active || isDragging) 1f else 0.58f)
                    ) {
                        Text(
                            text = label,
                            style = typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (isDragging) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = typography.labelSmall,
                                color = if (isDragging) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 胶囊式圆角上下微调按钮（替换原始 ↑ / ↓ 文本按钮）
                    Surface(
                        shape = CircleShape,
                        color = if (isDragging) {
                            colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
                        },
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                        ) {
                            ReorderChevronButton(
                                up = true,
                                enabled = index > 0 && draggedKey == null,
                                contentDesc = "上移$label",
                                onClick = {
                                    val next = moveListItem(localItems, index, index - 1)
                                    localItems = next
                                    latestOnReorder(next)
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(14.dp)
                                    .alpha(0.35f)
                            )
                            ReorderChevronButton(
                                up = false,
                                enabled = index < localItems.lastIndex && draggedKey == null,
                                contentDesc = "下移$label",
                                onClick = {
                                    val next = moveListItem(localItems, index, index + 1)
                                    localItems = next
                                    latestOnReorder(next)
                                }
                            )
                        }
                    }

                    if (trailingContent != null) {
                        Spacer(Modifier.width(2.dp))
                        trailingContent(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderChevronButton(
    up: Boolean,
    enabled: Boolean,
    contentDesc: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(30.dp)
            .semantics { contentDescription = contentDesc }
    ) {
        Icon(
            painter = painterResource(Res.drawable.arrow_down),
            contentDescription = null,
            tint = if (enabled) colorScheme.onSurfaceVariant else colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
            modifier = Modifier
                .size(18.dp)
                .rotate(if (up) 180f else 0f)
        )
    }
}

@Composable
private fun DragHandleDots(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 14.dp, height = 18.dp)) {
        val radius = 1.65.dp.toPx()
        val colOffsets = listOf(size.width * 0.28f, size.width * 0.72f)
        val rowOffsets = listOf(size.height * 0.2f, size.height * 0.5f, size.height * 0.8f)
        for (x in colOffsets) {
            for (y in rowOffsets) {
                drawCircle(color = color, radius = radius, center = Offset(x, y))
            }
        }
    }
}
