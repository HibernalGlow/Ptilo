package org.nsh07.pomodoro.ui.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.edit
import tomato.shared.generated.resources.restore_default
import kotlin.math.abs
import kotlin.math.roundToInt

private sealed interface GridInteraction {
    data object Idle : GridInteraction
    data class Dragging(
        val id: String,
        val grabOffsetX: Float,
        val grabOffsetY: Float,
        val pointerX: Float,
        val pointerY: Float,
        val cardWidthDp: Dp,
        val cardHeightDp: Dp,
        val previewOrder: List<WidgetPlacement>
    ) : GridInteraction

    data class Resizing(
        val id: String,
        val originLeft: Float,
        val originTop: Float,
        val startSpan: WidgetSpan,
        val previewSpan: WidgetSpan
    ) : GridInteraction
}

/**
 * 通用 Ptilo 响应式小组件网格引擎：
 * - 标题栏与右下角分别接收重排和缩放手势，统一使用静止画布的局部坐标；
 * - 拖拽与缩放过程中均实时显示桌面级的半透明虚线落位色块预览（Ghost Placeholder），周围卡片弹性实时避让；
 * - 支持顶部快捷尺寸胶囊 + 右下角直接拉动缩放双模式。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloWidgetGrid(
    placements: List<WidgetPlacement>,
    descriptors: Map<String, PtiloWidgetDescriptor>,
    columns: Int,
    isEditing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onPlacementsChange: (List<WidgetPlacement>, persist: Boolean) -> Unit,
    onResetDefault: () -> Unit,
    modifier: Modifier = Modifier,
    cellHeight: Dp = 144.dp,
    spacing: Dp = 12.dp,
    headerTitle: String? = null,
    showHeaderBar: Boolean = true
) {
    var interaction by remember(isEditing, placements) { mutableStateOf<GridInteraction>(GridInteraction.Idle) }
    val dedupedPlacements = remember(placements) { placements.distinctBy { it.id } }
    val displayOrder = (interaction as? GridInteraction.Dragging)?.previewOrder ?: dedupedPlacements
    val visibleItems = remember(displayOrder, descriptors) {
        displayOrder.filter { it.visible && it.id in descriptors }.distinctBy { it.id }
    }
    val hiddenItems = remember(placements, descriptors) {
        placements.filter { !it.visible && it.id in descriptors }
    }

    val effectiveVisibleItems = remember(visibleItems, interaction) {
        val resizing = interaction as? GridInteraction.Resizing ?: return@remember visibleItems
        visibleItems.map { item ->
            if (item.id == resizing.id) item.withSpan(resizing.previewSpan) else item
        }
    }

    val packResult = remember(effectiveVisibleItems, columns) {
        packWidgetSlots(effectiveVisibleItems, columns)
    }

    fun updateSpan(id: String, span: WidgetSpan) {
        val next = placements.map { if (it.id == id) it.withSpan(span) else it }
        onPlacementsChange(next, true)
    }

    fun toggleVisibility(id: String, visible: Boolean) {
        val next = placements.map { if (it.id == id) it.copy(visible = visible) else it }
        onPlacementsChange(next, true)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showHeaderBar) {
            WidgetGridHeaderBar(
                title = headerTitle ?: if (isEditing) "自定义小组件布局" else "我的工作台",
                isEditing = isEditing,
                onResetDefault = {
                    interaction = GridInteraction.Idle
                    onResetDefault()
                },
                onToggleEditing = {
                    val nextEditing = !isEditing
                    if (!nextEditing) interaction = GridInteraction.Idle
                    onEditingChange(nextEditing)
                }
            )
        }

        // 静止画布：所有手柄共用同一坐标系。
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val haptic = LocalHapticFeedback.current
            val safeCols = columns.coerceAtLeast(1)
            val totalSpacing = spacing * (safeCols - 1)
            val cellWidthDp = ((maxWidth - totalSpacing) / safeCols).coerceAtLeast(100.dp)
            val cellWidthPx = with(density) { cellWidthDp.toPx() }
            val cellHeightPx = with(density) { cellHeight.toPx() }
            val spacingPx = with(density) { spacing.toPx() }

            val measuredHeights = remember { mutableStateMapOf<String, Float>() }
            val totalRows = packResult.totalRows.coerceAtLeast(1)
            val rowHasFixed = BooleanArray(totalRows)
            val rowHasMeasuredFlexible = BooleanArray(totalRows)
            packResult.rects.forEach { rect ->
                val desc = descriptors[rect.id] ?: return@forEach
                val endRow = (rect.row + rect.rowSpan).coerceAtMost(totalRows)
                if (desc.flexibleHeight) {
                    val mKey = "${rect.id}_${rect.colSpan}x${rect.rowSpan}_${safeCols}_${isEditing}"
                    if (measuredHeights[mKey] != null) {
                        for (r in rect.row until endRow) rowHasMeasuredFlexible[r] = true
                    }
                } else {
                    for (r in rect.row until endRow) rowHasFixed[r] = true
                }
            }
            val rowHeightsPx = FloatArray(totalRows) { r ->
                if (!rowHasFixed[r] && rowHasMeasuredFlexible[r]) 0f else cellHeightPx
            }
            packResult.rects.forEach { rect ->
                val desc = descriptors[rect.id] ?: return@forEach
                if (desc.flexibleHeight) {
                    val mKey = "${rect.id}_${rect.colSpan}x${rect.rowSpan}_${safeCols}_${isEditing}"
                    val measured = measuredHeights[mKey]?.coerceAtLeast(cellHeightPx)
                    if (measured != null) {
                        val endRow = (rect.row + rect.rowSpan).coerceAtMost(totalRows)
                        val spanRows = (endRow - rect.row).coerceAtLeast(1)
                        var currentSpanH = (spanRows - 1) * spacingPx
                        for (r in rect.row until endRow) {
                            currentSpanH += rowHeightsPx[r]
                        }
                        if (measured > currentSpanH && endRow > rect.row) {
                            val extra = measured - currentSpanH
                            val zeroRows = (rect.row until endRow).filter { rowHeightsPx[it] == 0f }
                            if (zeroRows.isNotEmpty()) {
                                val share = extra / zeroRows.size
                                zeroRows.forEach { rowHeightsPx[it] += share }
                            } else {
                                rowHeightsPx[endRow - 1] += extra
                            }
                        }
                    }
                }
            }
            for (r in 0 until totalRows) {
                if (rowHeightsPx[r] <= 0f) rowHeightsPx[r] = cellHeightPx
            }
            val rowTopsPx = FloatArray(totalRows)
            for (r in 1 until totalRows) {
                rowTopsPx[r] = rowTopsPx[r - 1] + rowHeightsPx[r - 1] + spacingPx
            }
            val totalCanvasPx = rowTopsPx[totalRows - 1] + rowHeightsPx[totalRows - 1]
            val canvasHeightDp = with(density) { totalCanvasPx.toDp() }
            val animatedCanvasHeight by animateDpAsState(
                targetValue = canvasHeightDp,
                animationSpec = motionScheme.defaultSpatialSpec(),
                label = "widget_grid_canvas_height"
            )

            fun rectHeightPx(rect: WidgetSlotRect, heights: FloatArray, gapPx: Float): Float {
                var sum = (rect.rowSpan - 1) * gapPx
                val endRow = (rect.row + rect.rowSpan).coerceAtMost(heights.size)
                for (r in rect.row until endRow) {
                    sum += heights[r]
                }
                return sum
            }

            var canvas by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val dragInput = if (!isEditing) null else WidgetGridDragInput(
                canvas = { canvas },
                start = start@{ id, resize, position ->
                    val rect = packResult.rects.firstOrNull { it.id == id } ?: return@start
                    val left = rect.col * (cellWidthPx + spacingPx)
                    val top = rowTopsPx[rect.row]
                    val span = WidgetSpan(rect.colSpan, rect.rowSpan)
                    interaction = if (resize) {
                        GridInteraction.Resizing(id, left, top, span, span)
                    } else {
                        val cardHeight = if (descriptors[id]?.flexibleHeight == true) {
                            with(density) { rectHeightPx(rect, rowHeightsPx, spacingPx).toDp() }
                        } else cellHeight * rect.rowSpan + spacing * (rect.rowSpan - 1)
                        GridInteraction.Dragging(
                            id, position.x - left, position.y - top, position.x, position.y,
                            cellWidthDp * rect.colSpan + spacing * (rect.colSpan - 1), cardHeight, placements
                        )
                    }
                    haptic.performHapticFeedback(if (resize) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
                },
                move = move@{ position ->
                    when (val state = interaction) {
                        is GridInteraction.Dragging -> {
                            val rect = packResult.rects.firstOrNull { it.id == state.id } ?: return@move
                            val target = resolveWidgetDragTargetIndex(
                                dragCenterX = position.x - state.grabOffsetX + with(density) { state.cardWidthDp.toPx() } / 2,
                                dragCenterY = position.y - state.grabOffsetY + with(density) { state.cardHeightDp.toPx() } / 2,
                                rects = packResult.rects,
                                cellWidthPx = cellWidthPx, cellHeightPx = cellHeightPx, spacingPx = spacingPx,
                                currentIndex = rect.index, rowTopsPx = rowTopsPx, rowHeightsPx = rowHeightsPx
                            )
                            val order = if (target == rect.index) displayOrder else {
                                displayOrder.moveWidgetTo(state.id, visibleItems[target].id)
                            }
                            if (order != state.previewOrder) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            interaction = state.copy(pointerX = position.x, pointerY = position.y, previewOrder = order)
                        }
                        is GridInteraction.Resizing -> {
                            val desc = descriptors[state.id] ?: return@move
                            val available = availableSpansForColumns(desc.supportedSpans, safeCols)
                            val desiredCols = ((position.x - state.originLeft + spacingPx * 0.5f) /
                                (cellWidthPx + spacingPx).coerceAtLeast(48f)).coerceAtLeast(0.6f)
                            val desiredRows = ((position.y - state.originTop + spacingPx * 0.5f) /
                                (cellHeightPx + spacingPx).coerceAtLeast(48f)).coerceAtLeast(0.6f)
                            val snapped = available.minByOrNull { span ->
                                val dc = span.cols - desiredCols
                                val dr = span.rows - desiredRows
                                dc * dc + dr * dr * 1.25f * 1.25f
                            } ?: state.startSpan
                            if (snapped != state.previewSpan) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                interaction = state.copy(previewSpan = snapped)
                            }
                        }
                        GridInteraction.Idle -> Unit
                    }
                },
                finish = { cancelled ->
                    val state = interaction
                    interaction = GridInteraction.Idle
                    if (!cancelled) when (state) {
                        is GridInteraction.Dragging -> if (state.previewOrder != placements) {
                            onPlacementsChange(state.previewOrder, true)
                        }
                        is GridInteraction.Resizing -> if (state.previewSpan != state.startSpan) {
                            updateSpan(state.id, state.previewSpan)
                        }
                        GridInteraction.Idle -> Unit
                    }
                }
            )

            CompositionLocalProvider(LocalWidgetGridDragInput provides dragInput) {
                Box(modifier = Modifier.fillMaxWidth().height(animatedCanvasHeight).onGloballyPositioned { canvas = it }) {
                    // 1. 落位 / 缩放实时色块预览层（Ghost Placeholder）
                    val activeId = when (val s = interaction) {
                        is GridInteraction.Dragging -> s.id
                        is GridInteraction.Resizing -> s.id
                        GridInteraction.Idle -> null
                    }
                    if (activeId != null) {
                        val ghostRect = packResult.rects.firstOrNull { it.id == activeId }
                        if (ghostRect != null) {
                            val ghostX by animateFloatAsState(
                                targetValue = ghostRect.col * (cellWidthPx + spacingPx),
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "ghost_x"
                            )
                            val ghostTargetY = rowTopsPx.getOrElse(ghostRect.row) { ghostRect.row * (cellHeightPx + spacingPx) }
                            val ghostTargetH = with(density) { rectHeightPx(ghostRect, rowHeightsPx, spacingPx).toDp() }
                            val ghostY by animateFloatAsState(
                                targetValue = ghostTargetY,
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "ghost_y"
                            )
                            val ghostW by animateDpAsState(
                                targetValue = cellWidthDp * ghostRect.colSpan + spacing * (ghostRect.colSpan - 1),
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "ghost_w"
                            )
                            val ghostH by animateDpAsState(
                                targetValue = ghostTargetH,
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "ghost_h"
                            )
                            PtiloWidgetGhostPlaceholder(
                                spanLabel = WidgetSpan(ghostRect.colSpan, ghostRect.rowSpan).label,
                                isResizing = interaction is GridInteraction.Resizing,
                                modifier = Modifier
                                    .offset { IntOffset(ghostX.roundToInt(), ghostY.roundToInt()) }
                                    .size(width = ghostW, height = ghostH)
                                    .zIndex(1f)
                            )
                        }
                    }

                    // 2. 实际小组件卡片层
                    packResult.rects.forEach { rect ->
                        val descriptor = descriptors[rect.id] ?: return@forEach
                        val placement = effectiveVisibleItems.getOrNull(rect.index) ?: return@forEach
                        key(rect.id) {
                            val dragState = (interaction as? GridInteraction.Dragging)?.takeIf { it.id == rect.id }
                            val resizeState = (interaction as? GridInteraction.Resizing)?.takeIf { it.id == rect.id }
                            val isDraggingThis = dragState != null
                            val isResizingThis = resizeState != null

                            val isFlexible = descriptor.flexibleHeight
                            val measureKey = "${rect.id}_${rect.colSpan}x${rect.rowSpan}_${safeCols}_${isEditing}"
                            val targetX = rect.col * (cellWidthPx + spacingPx)
                            val targetY = rowTopsPx.getOrElse(rect.row) { rect.row * (cellHeightPx + spacingPx) }
                            val targetW = cellWidthDp * rect.colSpan + spacing * (rect.colSpan - 1)
                            val minSpanH = cellHeight * rect.rowSpan + spacing * (rect.rowSpan - 1)
                            // 只有 flexible 组件才吃自适应行高；普通组件保持标称格高。
                            // 否则当某个 flexible 组件（如 Bento 图片墙）把所在行撑高时，
                            // 与该行重叠的普通组件（如 2×1 标签胶囊）会被一起拉成同样的高度，
                            // 出现「内容在底部、上方一大片空白」的拉伸。
                            val targetH = if (isFlexible) {
                                with(density) { rectHeightPx(rect, rowHeightsPx, spacingPx).toDp() }
                            } else {
                                minSpanH
                            }

                            val animatedX by animateFloatAsState(
                                targetValue = targetX,
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "widget_x_${rect.id}"
                            )
                            val animatedY by animateFloatAsState(
                                targetValue = targetY,
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "widget_y_${rect.id}"
                            )
                            val animatedW by animateDpAsState(
                                targetValue = targetW,
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "widget_w_${rect.id}"
                            )
                            val animatedH by animateDpAsState(
                                targetValue = targetH,
                                animationSpec = motionScheme.defaultSpatialSpec(),
                                label = "widget_h_${rect.id}"
                            )
                            val liftScale by animateFloatAsState(
                                targetValue = when {
                                    isDraggingThis -> 1.03f
                                    isResizingThis -> 1.015f
                                    else -> 1f
                                },
                                animationSpec = motionScheme.fastSpatialSpec(),
                                label = "widget_lift_${rect.id}"
                            )

                            val effectiveSpan = WidgetSpan(rect.colSpan, rect.rowSpan)
                            val availableSpans = remember(descriptor.supportedSpans, safeCols) {
                                availableSpansForColumns(descriptor.supportedSpans, safeCols)
                            }
                            val drawX = if (dragState != null) dragState.pointerX - dragState.grabOffsetX else animatedX
                            val drawY = if (dragState != null) dragState.pointerY - dragState.grabOffsetY else animatedY
                            val drawW = dragState?.cardWidthDp ?: animatedW
                            val drawH = dragState?.cardHeightDp ?: animatedH

                            val widgetScope = remember(
                                rect.id,
                                effectiveSpan,
                                placement.span,
                                targetW,
                                targetH,
                                isEditing,
                                isFlexible
                            ) {
                                PtiloWidgetScope(
                                    id = rect.id,
                                    effectiveSpan = effectiveSpan,
                                    declaredSpan = placement.span,
                                    sizeClass = resolveWidgetSizeClass(effectiveSpan),
                                    widthDp = targetW,
                                    heightDp = targetH,
                                    isEditing = isEditing,
                                    flexibleHeight = isFlexible
                                )
                            }

                            val boxSizeModifier = if (isFlexible && !isDraggingThis) {
                                Modifier
                                    .width(drawW)
                                    .heightIn(min = cellHeight)
                                    .onSizeChanged { sz ->
                                        val hPx = sz.height.toFloat()
                                        val prev = measuredHeights[measureKey]
                                        if (prev == null || abs(prev - hPx) > 1.5f) {
                                            measuredHeights[measureKey] = hPx
                                        }
                                    }
                            } else {
                                Modifier.size(width = drawW, height = drawH)
                            }

                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            if (drawX.isFinite()) drawX.roundToInt() else 0,
                                            if (drawY.isFinite()) drawY.roundToInt() else 0
                                        )
                                    }
                                    .then(boxSizeModifier)
                                    .zIndex(if (isDraggingThis) 20f else if (isResizingThis) 10f else 2f)
                                    .graphicsLayer {
                                        scaleX = liftScale
                                        scaleY = liftScale
                                        alpha = if (isDraggingThis) 0.94f else if (isResizingThis) 0.86f else 1f
                                    }
                                    .then(
                                        if (!isEditing) {
                                            Modifier.pointerInput(rect.id) {
                                                detectTapGestures(
                                                    onLongPress = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onEditingChange(true)
                                                    }
                                                )
                                            }
                                        } else Modifier
                                    )
                            ) {
                                descriptor.content(widgetScope)

                                if (isEditing) {
                                    WidgetEditTopOverlay(
                                        widgetTitle = descriptor.title,
                                        moveActions = listOf(-1, 1).mapNotNull { step ->
                                            val target = visibleItems.getOrNull(rect.index + step) ?: return@mapNotNull null
                                            CustomAccessibilityAction(if (step < 0) "向前移动" else "向后移动") {
                                                onPlacementsChange(placements.moveWidgetTo(rect.id, target.id), true)
                                                true
                                            }
                                        },
                                        currentSpan = effectiveSpan,
                                        availableSpans = availableSpans,
                                        isCompactWidth = effectiveSpan.cols == 1,
                                        onSelectSpan = { span -> updateSpan(rect.id, span) },
                                        onHide = { toggleVisibility(rect.id, false) },
                                        modifier = Modifier.align(Alignment.TopCenter).widgetGridDragHandle(rect.id)
                                    )
                                    if (availableSpans.size > 1) {
                                        Box(
                                            modifier = Modifier.align(Alignment.BottomEnd)
                                                .size(WIDGET_RESIZE_HANDLE_HIT_SIZE)
                                                .widgetGridDragHandle(rect.id, resize = true),
                                            contentAlignment = Alignment.BottomEnd
                                        ) {
                                            WidgetResizeCornerVisual(isActive = isResizingThis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 编辑态底部：恢复已隐藏的小组件
        AnimatedVisibility(
            visible = isEditing && hiddenItems.isNotEmpty(),
            enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.defaultSpatialSpec()),
            exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.defaultSpatialSpec())
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "已隐藏的小组件（点击放回面板）",
                        style = typography.labelMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        hiddenItems.forEach { hidden ->
                            val desc = descriptors[hidden.id] ?: return@forEach
                            AssistChip(
                                onClick = { toggleVisibility(hidden.id, true) },
                                label = { Text(desc.title, style = typography.labelMedium) },
                                leadingIcon = {
                                    Icon(
                                        painterResource(Res.drawable.add),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 网格标题栏。
 *
 * 窄屏（手机竖屏，约 360–420dp）里「标题 + 操作提示 + 恢复默认 + 完成」塞不进一行：
 * 旧实现直接 `SpaceBetween`，左侧文字把右侧按钮组整块挤出屏幕，导致「完成」点不到。
 * 这里在窄宽度把提示换到第二行、标题单行省略，保证操作按钮始终完整可见可点；
 * 宽屏保持原有的单行 SpaceBetween 排版。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WidgetGridHeaderBar(
    title: String,
    isEditing: Boolean,
    onResetDefault: () -> Unit,
    onToggleEditing: () -> Unit
) {
    val accentBar: @Composable () -> Unit = {
        Surface(
            shape = CircleShape,
            color = colorScheme.primary,
            modifier = Modifier.size(width = 6.dp, height = 16.dp)
        ) {}
    }
    val editHint: @Composable (Int) -> Unit = { maxLines ->
        Text(
            text = "按住标题栏拖动排序 · 点尺寸胶囊或拖右下角缩放",
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
    val resetButton: @Composable () -> Unit = {
        AnimatedVisibility(visible = isEditing) {
            FilledTonalButton(
                onClick = onResetDefault,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(painterResource(Res.drawable.restore_default), contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("恢复默认", style = typography.labelMedium, maxLines = 1, softWrap = false)
            }
        }
    }
    val toggleButton: @Composable () -> Unit = {
        FilledTonalButton(
            onClick = onToggleEditing,
            shape = CircleShape,
            colors = if (isEditing) {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                )
            } else {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface
                )
            },
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.height(34.dp)
        ) {
            Icon(
                painterResource(if (isEditing) Res.drawable.check else Res.drawable.edit),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(if (isEditing) "完成" else "定制布局", style = typography.labelMedium, maxLines = 1, softWrap = false)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        // 单行排版需要容纳标题、提示与两个按钮；低于该宽度改为标题行 + 提示行
        if (maxWidth < WIDGET_HEADER_INLINE_MIN_WIDTH) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        accentBar()
                        Text(
                            text = title,
                            style = typography.titleMediumEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        resetButton()
                        toggleButton()
                    }
                }
                if (isEditing) {
                    editHint(2)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accentBar()
                    Text(
                        text = title,
                        style = typography.titleMediumEmphasized,
                        color = colorScheme.onSurface
                    )
                    if (isEditing) {
                        editHint(1)
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    resetButton()
                    toggleButton()
                }
            }
        }
    }
}

/** 标题、操作提示与两个按钮能排在同一行的最小宽度。 */
private val WIDGET_HEADER_INLINE_MIN_WIDTH = 560.dp

private fun List<WidgetPlacement>.moveWidgetTo(id: String, targetId: String): List<WidgetPlacement> {
    val from = indexOfFirst { it.id == id }
    val to = indexOfFirst { it.id == targetId }
    return toMutableList().apply { add(to, removeAt(from)) }
}
