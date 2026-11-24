package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down

/**
 * 标题栏气泡工具条原地弹出定位器：
 * - 紧贴标题栏气泡下边缘展开（TopEnd 对齐）；
 * - 保证在窄屏（360dp~400dp）与宽屏下均完整受控在屏幕内，不超出左右与上下安全边距。
 */
internal class TopBarBubbleToolbarPositionProvider(
    private val density: Density,
    private val gapDp: Dp = 6.dp,
    private val marginDp: Dp = 8.dp
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val gapPx = with(density) { gapDp.roundToPx() }
        val marginPx = with(density) { marginDp.roundToPx() }

        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)

        // 右边缘对齐气泡右边缘（使工具条向左/下就地展开）
        val targetX = anchorBounds.right - popupContentSize.width
        val targetY = anchorBounds.bottom + gapPx

        return IntOffset(
            x = targetX.coerceIn(marginPx, maxX),
            y = targetY.coerceIn(marginPx, maxY)
        )
    }
}

@Stable
internal class TopBarBubbleDragState {
    var draggingWorkspace by mutableStateOf<ArtistWorkspace?>(null)
    var dragOriginInOverlay by mutableStateOf(Offset.Zero)
    var dragOriginInRoot by mutableStateOf(Rect.Zero)
    var dragOffsetX by mutableFloatStateOf(0f)
    var dragOffsetY by mutableFloatStateOf(0f)
    var dropHot by mutableStateOf(false)
    var overlayCoordinates by mutableStateOf<LayoutCoordinates?>(null)
    var closeZoneCoordinates by mutableStateOf<LayoutCoordinates?>(null)

    val draggingBubbleId: String?
        get() = draggingWorkspace?.workspaceId

    fun startDrag(ws: ArtistWorkspace, bubbleCoords: LayoutCoordinates?) {
        draggingWorkspace = ws
        dragOffsetX = 0f
        dragOffsetY = 0f
        dropHot = false
        if (bubbleCoords != null && bubbleCoords.isAttached) {
            dragOriginInRoot = bubbleCoords.boundsInRoot()
            val overlay = overlayCoordinates
            dragOriginInOverlay = if (overlay != null && overlay.isAttached) {
                overlay.localPositionOf(bubbleCoords, Offset.Zero)
            } else {
                dragOriginInRoot.topLeft
            }
        }
    }

    fun updateDrag(dx: Float, dy: Float, isHorizontal: Boolean, density: Density) {
        dragOffsetX += dx
        dragOffsetY += dy
        val closeCoords = closeZoneCoordinates
        dropHot = if (closeCoords != null && closeCoords.isAttached && dragOriginInRoot != Rect.Zero) {
            val closeRect = closeCoords.boundsInRoot()
            val currentBubbleRect = dragOriginInRoot.translate(Offset(dragOffsetX, dragOffsetY))
            val padPx = with(density) { 20.dp.toPx() }
            val expandedCloseRect = Rect(
                left = closeRect.left - padPx,
                top = closeRect.top - padPx,
                right = closeRect.right + padPx,
                bottom = closeRect.bottom + padPx
            )
            expandedCloseRect.overlaps(currentBubbleRect)
        } else {
            val threshold = with(density) { 48.dp.toPx() }
            if (isHorizontal) dragOffsetY >= threshold else dragOffsetX <= -threshold
        }
    }

    fun finishDrag(onDismiss: (String) -> Unit) {
        val targetId = draggingWorkspace?.workspaceId
        val shouldDismiss = dropHot && targetId != null
        reset()
        if (shouldDismiss && targetId != null) {
            onDismiss(targetId)
        }
    }

    fun reset() {
        draggingWorkspace = null
        dragOriginInOverlay = Offset.Zero
        dragOriginInRoot = Rect.Zero
        dragOffsetX = 0f
        dragOffsetY = 0f
        dropHot = false
    }
}

@Composable
internal fun DraggableTopBarBubbleTile(
    ws: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    showInstanceBadge: Boolean,
    isHorizontal: Boolean,
    dragState: TopBarBubbleDragState,
    onSelect: () -> Unit,
    onDismiss: (String) -> Unit
) {
    val density = LocalDensity.current
    val isBeingDragged = dragState.draggingBubbleId == ws.workspaceId
    var bubbleBoxCoords by remember(ws.workspaceId) { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier = Modifier
            .alpha(if (isBeingDragged) 0.25f else 1f)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    bubbleBoxCoords = coords
                }
            }
            .pointerInput(ws.workspaceId, isHorizontal) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragStarted = false
                    var totalDrag = Offset.Zero
                    val touchSlop = viewConfiguration.touchSlop
                    val pointerId = down.id

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null || change.isConsumed) {
                            if (dragStarted) {
                                dragState.reset()
                            }
                            break
                        }
                        if (!change.pressed) {
                            if (dragStarted) {
                                change.consume()
                                dragState.finishDrag(onDismiss)
                            } else {
                                onSelect()
                            }
                            break
                        }

                        val dragAmount = change.positionChange()
                        totalDrag += dragAmount

                        if (!dragStarted) {
                            if (totalDrag.getDistance() > touchSlop) {
                                dragStarted = true
                                dragState.startDrag(ws, bubbleBoxCoords)
                                change.consume()
                                dragState.updateDrag(totalDrag.x, totalDrag.y, isHorizontal, density)
                            }
                        } else {
                            change.consume()
                            dragState.updateDrag(dragAmount.x, dragAmount.y, isHorizontal, density)
                        }
                    }
                }
            }
    ) {
        BubbleItemTile(
            workspace = ws,
            settings = settings,
            selected = selected,
            showInstanceBadge = showInstanceBadge,
            onClick = onSelect
        )
    }
}

@Composable
internal fun PtiloTopBarInPlaceWorkspaceToolbar(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    isHorizontal: Boolean,
    maxDimension: Dp,
    dragState: TopBarBubbleDragState,
    onOpenDiscoverFeed: () -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onCollapse: () -> Unit
) {
    val visible = manager.visibleExpandedBubbles()
    val overflowCount = manager.overflowWorkspaces().size

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        if (isHorizontal) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .widthIn(max = maxDimension),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visible.forEach { ws ->
                    val isSelected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                    val sameArtistCount = manager.workspaces.count { it.artistId == ws.artistId }
                    DraggableTopBarBubbleTile(
                        ws = ws,
                        settings = settings,
                        selected = isSelected,
                        showInstanceBadge = sameArtistCount > 1,
                        isHorizontal = true,
                        dragState = dragState,
                        onSelect = { onSelectWorkspace(ws.workspaceId) },
                        onDismiss = onDismissWorkspace
                    )
                }

                if (overflowCount > 0) {
                    FilledTonalIconButton(
                        onClick = { manager.toggleOverflow() },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Text("+$overflowCount", style = typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                VerticalDivider(
                    color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.height(28.dp).padding(horizontal = 2.dp)
                )

                FilledTonalIconButton(
                    onClick = onOpenDiscoverFeed,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.add),
                        contentDescription = "返回发现流打开新画师",
                        modifier = Modifier.size(18.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onCollapse,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = "收起工作区工具条",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .heightIn(max = maxDimension),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visible.forEach { ws ->
                    val isSelected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                    val sameArtistCount = manager.workspaces.count { it.artistId == ws.artistId }
                    DraggableTopBarBubbleTile(
                        ws = ws,
                        settings = settings,
                        selected = isSelected,
                        showInstanceBadge = sameArtistCount > 1,
                        isHorizontal = false,
                        dragState = dragState,
                        onSelect = { onSelectWorkspace(ws.workspaceId) },
                        onDismiss = onDismissWorkspace
                    )
                }

                if (overflowCount > 0) {
                    FilledTonalIconButton(
                        onClick = { manager.toggleOverflow() },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Text("+$overflowCount", style = typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(
                    color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.width(32.dp).padding(vertical = 2.dp)
                )

                FilledTonalIconButton(
                    onClick = onOpenDiscoverFeed,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.add),
                        contentDescription = "返回发现流打开新画师",
                        modifier = Modifier.size(18.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = onCollapse,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = "收起工作区工具条",
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f }
                    )
                }
            }
        }
    }
}

@Composable
internal fun PtiloTopBarWorkspaceOverflowCard(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit
) {
    val overflowItems = manager.overflowWorkspaces()
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier.widthIn(min = 200.dp, max = 260.dp).heightIn(max = 240.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "更多后台工作区 (${overflowItems.size})",
                style = typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(overflowItems, key = { it.workspaceId }) { ws ->
                    Surface(
                        shape = shapes.medium,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.medium)
                            .clickable { onSelectWorkspace(ws.workspaceId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BubbleAvatarImage(workspace = ws, settings = settings, selected = false, sizeDp = 28.dp)
                            Text(
                                text = ws.displayTitle,
                                style = typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onDismissWorkspace(ws.workspaceId) }) {
                                Text("关闭", color = colorScheme.error, style = typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
