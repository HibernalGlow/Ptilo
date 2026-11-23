package org.nsh07.pomodoro.ui.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
        val cardHeightDp: Dp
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
 * - 所有拖拽重排与右下角缩放均由外层静止画布在 Grid 局部坐标系下统一追踪，光标 1:1 严格跟随零漂移；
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
    val visibleItems = remember(placements, descriptors) {
        placements.filter { it.visible && it.id in descriptors }
    }
    val hiddenItems = remember(placements, descriptors) {
        placements.filter { !it.visible && it.id in descriptors }
    }

    var interaction by remember { mutableStateOf<GridInteraction>(GridInteraction.Idle) }

    val effectiveVisibleItems = remember(visibleItems, interaction) {
        val resizing = interaction as? GridInteraction.Resizing ?: return@remember visibleItems
        visibleItems.map { item ->
            if (item.id == resizing.id) item.withSpan(resizing.previewSpan) else item
        }
    }

    val packResult = remember(effectiveVisibleItems, columns) {
        packWidgetSlots(effectiveVisibleItems, columns)
    }

    fun moveVisibleItem(fromVisibleIdx: Int, toVisibleIdx: Int) {
        if (fromVisibleIdx == toVisibleIdx) return
        if (fromVisibleIdx !in visibleItems.indices || toVisibleIdx !in visibleItems.indices) return
        val fromId = visibleItems[fromVisibleIdx].id
        val toId = visibleItems[toVisibleIdx].id
        val mutable = placements.toMutableList()
        val rawFrom = mutable.indexOfFirst { it.id == fromId }
        val rawTo = mutable.indexOfFirst { it.id == toId }
        if (rawFrom < 0 || rawTo < 0 || rawFrom == rawTo) return
        val moved = mutable.removeAt(rawFrom)
        mutable.add(rawTo, moved)
        onPlacementsChange(mutable, false)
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

        // 外层静止画布：负责坐标稳定的拖拽重排与右下角缩放手势
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val haptic = LocalHapticFeedback.current
            val safeCols = columns.coerceAtLeast(1)
            val totalSpacing = spacing * (safeCols - 1)
            val cellWidthDp = ((maxWidth - totalSpacing) / safeCols).coerceAtLeast(100.dp)
            val cellWidthPx = with(density) { cellWidthDp.toPx() }
            val cellHeightPx = with(density) { cellHeight.toPx() }
            val spacingPx = with(density) { spacing.toPx() }
            val topBarPx = with(density) { WIDGET_EDIT_TOP_BAR_HEIGHT.toPx() }
            val resizeHitPx = with(density) { WIDGET_RESIZE_HANDLE_HIT_SIZE.toPx() }

            val measuredHeights = remember { mutableStateMapOf<String, Float>() }
            val totalRows = packResult.totalRows.coerceAtLeast(1)
            val rowHasFixed = BooleanArray(totalRows)
            val rowHasMeasuredFlexible = BooleanArray(totalRows)
            packResult.rects.forEach { rect ->
                val desc = descriptors[rect.id] ?: return@forEach
                val endRow = (rect.row + rect.rowSpan).coerceAtMost(totalRows)
                if (desc.flexibleHeight && rect.rowSpan >= 2) {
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
                if (desc.flexibleHeight && rect.rowSpan >= 2) {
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

            val latestRects by rememberUpdatedState(packResult.rects)
            val latestPlacements by rememberUpdatedState(placements)
            val latestDescriptors by rememberUpdatedState(descriptors)
            val latestCellW by rememberUpdatedState(cellWidthPx)
            val latestCellH by rememberUpdatedState(cellHeightPx)
            val latestSpacing by rememberUpdatedState(spacingPx)
            val latestCols by rememberUpdatedState(safeCols)
            val latestCellWidthDp by rememberUpdatedState(cellWidthDp)
            val latestRowTops by rememberUpdatedState(rowTopsPx)
            val latestRowHeights by rememberUpdatedState(rowHeightsPx)

            fun slotBoundsPx(rect: WidgetSlotRect): FloatArray {
                val left = rect.col * (latestCellW + latestSpacing)
                val top = latestRowTops.getOrElse(rect.row) { rect.row * (latestCellH + latestSpacing) }
                val w = rect.colSpan * latestCellW + (rect.colSpan - 1) * latestSpacing
                val h = rectHeightPx(rect, latestRowHeights, latestSpacing)
                return floatArrayOf(left, top, left + w, top + h, w, h)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(animatedCanvasHeight)
                    .then(
                        if (isEditing) {
                            Modifier.pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val px = startOffset.x
                                        val py = startOffset.y
                                        val hit = latestRects.firstOrNull { rect ->
                                            val b = slotBoundsPx(rect)
                                            px in b[0]..b[2] && py in b[1]..b[3]
                                        } ?: return@detectDragGestures

                                        val b = slotBoundsPx(hit)
                                        val desc = latestDescriptors[hit.id] ?: return@detectDragGestures
                                        val available = availableSpansForColumns(desc.supportedSpans, latestCols)

                                        // 命中顶部编辑按钮条时不劫持拖拽，让点击尺寸胶囊 / 隐藏按钮顺畅触发
                                        if (py <= b[1] + topBarPx) return@detectDragGestures

                                        val inResizeCorner = available.size > 1 &&
                                            px >= b[2] - resizeHitPx &&
                                            py >= b[3] - resizeHitPx

                                        if (inResizeCorner) {
                                            val curSpan = WidgetSpan(hit.colSpan, hit.rowSpan)
                                            interaction = GridInteraction.Resizing(
                                                id = hit.id,
                                                originLeft = b[0],
                                                originTop = b[1],
                                                startSpan = curSpan,
                                                previewSpan = curSpan
                                            )
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } else {
                                            val cardW = latestCellWidthDp * hit.colSpan + spacing * (hit.colSpan - 1)
                                            val cardH = with(density) { b[5].toDp() }
                                            interaction = GridInteraction.Dragging(
                                                id = hit.id,
                                                grabOffsetX = px - b[0],
                                                grabOffsetY = py - b[1],
                                                pointerX = px,
                                                pointerY = py,
                                                cardWidthDp = cardW,
                                                cardHeightDp = cardH
                                            )
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                    },
                                    onDragEnd = {
                                        when (val state = interaction) {
                                            is GridInteraction.Dragging -> {
                                                interaction = GridInteraction.Idle
                                                onPlacementsChange(latestPlacements, true)
                                            }
                                            is GridInteraction.Resizing -> {
                                                interaction = GridInteraction.Idle
                                                if (state.previewSpan != state.startSpan) {
                                                    updateSpan(state.id, state.previewSpan)
                                                }
                                            }
                                            GridInteraction.Idle -> Unit
                                        }
                                    },
                                    onDragCancel = {
                                        interaction = GridInteraction.Idle
                                    }
                                ) { change, _ ->
                                    when (val state = interaction) {
                                        is GridInteraction.Dragging -> {
                                            change.consume()
                                            val px = change.position.x
                                            val py = change.position.y
                                            interaction = state.copy(pointerX = px, pointerY = py)

                                            val curRect = latestRects.firstOrNull { it.id == state.id }
                                                ?: return@detectDragGestures
                                            val b = slotBoundsPx(curRect)
                                            val draggedCenterX = (px - state.grabOffsetX) + b[4] * 0.5f
                                            val draggedCenterY = (py - state.grabOffsetY) + b[5] * 0.5f

                                            val targetIdx = resolveWidgetDragTargetIndex(
                                                dragCenterX = draggedCenterX,
                                                dragCenterY = draggedCenterY,
                                                rects = latestRects,
                                                cellWidthPx = latestCellW,
                                                cellHeightPx = latestCellH,
                                                spacingPx = latestSpacing,
                                                currentIndex = curRect.index,
                                                rowTopsPx = latestRowTops,
                                                rowHeightsPx = latestRowHeights
                                            )
                                            if (targetIdx != curRect.index) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                moveVisibleItem(curRect.index, targetIdx)
                                            }
                                        }

                                        is GridInteraction.Resizing -> {
                                            change.consume()
                                            val desc = latestDescriptors[state.id] ?: return@detectDragGestures
                                            val available = availableSpansForColumns(desc.supportedSpans, latestCols)
                                            val stepX = (latestCellW + latestSpacing).coerceAtLeast(48f)
                                            val stepY = (latestCellH + latestSpacing).coerceAtLeast(48f)
                                            val desiredCols = ((change.position.x - state.originLeft + latestSpacing * 0.5f) / stepX)
                                                .coerceAtLeast(0.6f)
                                            val desiredRows = ((change.position.y - state.originTop + latestSpacing * 0.5f) / stepY)
                                                .coerceAtLeast(0.6f)

                                            val snapped = available.minByOrNull { candidate ->
                                                val dc = candidate.cols - desiredCols
                                                val dr = candidate.rows - desiredRows
                                                dc * dc + (dr * 1.25f) * (dr * 1.25f)
                                            } ?: state.startSpan

                                            if (snapped != state.previewSpan) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                interaction = state.copy(previewSpan = snapped)
                                            }
                                        }

                                        GridInteraction.Idle -> Unit
                                    }
                                }
                            }
                        } else Modifier
                    )
            ) {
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
                    val dragState = (interaction as? GridInteraction.Dragging)?.takeIf { it.id == rect.id }
                    val resizeState = (interaction as? GridInteraction.Resizing)?.takeIf { it.id == rect.id }
                    val isDraggingThis = dragState != null
                    val isResizingThis = resizeState != null

                    val isFlexible = descriptor.flexibleHeight && rect.rowSpan >= 2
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

                    key(rect.id) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(drawX.roundToInt(), drawY.roundToInt()) }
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
                                    currentSpan = effectiveSpan,
                                    availableSpans = availableSpans,
                                    isCompactWidth = effectiveSpan.cols == 1,
                                    onSelectSpan = { span -> updateSpan(rect.id, span) },
                                    onHide = { toggleVisibility(rect.id, false) },
                                    modifier = Modifier.align(Alignment.TopCenter)
                                )
                                if (availableSpans.size > 1) {
                                    WidgetResizeCornerVisual(
                                        isActive = isResizingThis,
                                        modifier = Modifier.align(Alignment.BottomEnd)
                                    )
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
            text = "拖动排序 · 点击顶部胶囊或拉动右下角改尺寸",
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
