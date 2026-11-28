package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import sh.calvin.reorderable.ReorderableColumn
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down

/**
 * Pure list-move helper shared by [ReorderableColumn] settle callback and chevron up/down controls.
 */
internal fun <T> moveListItem(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) return items
    return items.toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }
}

/**
 * 基于 `sh.calvin.reorderable` 的 Material 3 Expressive 拖动排序列表：
 * - 使用成熟的 `ReorderableColumn` 驱动物理让位动画与手势仲裁，支持抓手直接拖与整行长按拖；
 * - 拖拽时自动抬升阴影、显示主题色描边并伴随系统触觉反馈；
 * - 右侧提供胶囊式圆角矢量上下微调按钮与自定义尾部控件（如 Switch）。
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

    ReorderableColumn(
        list = items,
        onSettle = { fromIndex, toIndex ->
            if (fromIndex != toIndex) {
                onReorder(moveListItem(items, fromIndex, toIndex))
            }
        },
        onMove = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) { index, item, isDragging ->
        val itemKey = keyOf(item)
        key(itemKey) {
            ReorderableItem {
                val label = labelOf(item)
                val subtitle = subtitleOf?.invoke(item)
                val iconRes = iconOf?.invoke(item)
                val active = isItemActive(item)
                val interactionSource = remember { MutableInteractionSource() }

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
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .longPressDraggableHandle(
                            onDragStarted = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            interactionSource = interactionSource
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        // 6 点拖拽抓手：使用 Reorderable 原生 draggableHandle，按下即拖
                        IconButton(
                            onClick = {},
                            modifier = Modifier
                                .size(34.dp)
                                .draggableHandle(
                                    onDragStarted = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    interactionSource = interactionSource
                                )
                                .semantics { contentDescription = "拖动调整${label}顺序" }
                        ) {
                            DragHandleDots(
                                color = if (isDragging) {
                                    colorScheme.primary
                                } else {
                                    colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                }
                            )
                        }

                        if (iconRes != null) {
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isDragging -> colorScheme.primary.copy(alpha = 0.16f)
                                    active -> colorScheme.secondaryContainer.copy(alpha = 0.72f)
                                    else -> colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(iconRes),
                                        contentDescription = null,
                                        tint = when {
                                            isDragging -> colorScheme.primary
                                            active -> colorScheme.onSecondaryContainer
                                            else -> colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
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
                                    color = if (isDragging) {
                                        colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 胶囊式圆角上下微调按钮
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
                                    enabled = index > 0 && !isDragging,
                                    contentDesc = "上移$label",
                                    onClick = { onReorder(moveListItem(items, index, index - 1)) }
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(14.dp)
                                        .alpha(0.35f)
                                )
                                ReorderChevronButton(
                                    up = false,
                                    enabled = index < items.lastIndex && !isDragging,
                                    contentDesc = "下移$label",
                                    onClick = { onReorder(moveListItem(items, index, index + 1)) }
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
