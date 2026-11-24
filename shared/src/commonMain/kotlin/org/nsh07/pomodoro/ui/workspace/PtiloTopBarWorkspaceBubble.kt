package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import kotlin.math.roundToInt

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

/**
 * 标题栏工作区气泡入口（支持原地自适应展开）：
 * - 收起态：紧凑展示画师头像叠放与数量角标，左右滑动可在工作区间直接快切；
 * - 原地展开：点击后不再跳到屏幕底栏，而在气泡下方就地弹出 Expressive 工具条；
 * - 自适应方向：
 *   - 竖屏 (Portrait, 高度 > 宽度 且宽度 < 600dp)：自适应纵向展开（Column），占宽仅 ~58dp，完全不遮挡顶栏主体；
 *   - 横屏 (Landscape, 宽度 > 高度 或宽度 >= 600dp)：自适应横向展开（Row），沿顶栏向左展开，高度仅 ~56dp；
 * - 工具条包含：各工作区头像卡（带关闭 × 按钮）、溢出折叠 +N、新建工作区（+）与收起按钮。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloTopBarInPlaceWorkspaceBubble(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    modifier: Modifier = Modifier,
    allowInPlaceExpand: Boolean = true,
    onOpenDiscoverFeed: () -> Unit = { manager.collapseToFeed() },
    onSelectWorkspace: (String) -> Unit = { manager.selectWorkspace(it, collapseBar = true) },
    onDismissWorkspace: (String) -> Unit = { manager.dismissWorkspace(it) }
) {
    if (manager.workspaces.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val motion = motionScheme
    val windowInfo = LocalWindowInfo.current

    val screenWidth = with(density) { windowInfo.containerSize.width.toDp() }
    val screenHeight = with(density) { windowInfo.containerSize.height.toDp() }
    val isHorizontal = (screenWidth >= 600.dp) || (screenWidth > screenHeight)

    val swipeThresholdPx = with(density) { 24.dp.toPx() }
    val visible = manager.visibleCollapsedBubbles()
    val extra = (manager.workspaces.size - visible.size).coerceAtLeast(0)

    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }
    var swipeTriggered by remember { mutableStateOf(false) }

    val isExpanded = allowInPlaceExpand && manager.barState == BubbleBarVisualState.EXPANDED

    Box(modifier = modifier) {
        // 1. 标题栏常驻紧凑气泡胶囊
        Row(
            modifier = Modifier
                .height(40.dp)
                .pointerInput(manager.workspaces.size, manager.selectedWorkspaceId, manager.isWorkspaceFocused) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragAccumulatedX = 0f
                            swipeTriggered = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            if (swipeTriggered) return@detectHorizontalDragGestures
                            dragAccumulatedX += dragAmount
                            if (kotlin.math.abs(dragAccumulatedX) >= swipeThresholdPx) {
                                swipeTriggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val list = manager.workspaces
                                if (list.size > 1) {
                                    val currentIdx = list.indexOfFirst { it.workspaceId == manager.selectedWorkspaceId }.coerceAtLeast(0)
                                    val step = if (dragAccumulatedX < 0f) 1 else -1
                                    val nextIdx = (currentIdx + step + list.size) % list.size
                                    manager.selectWorkspace(list[nextIdx].workspaceId, collapseBar = true)
                                } else if (list.size == 1) {
                                    if (manager.isWorkspaceFocused) manager.collapseToFeed()
                                    else manager.selectWorkspace(list.first().workspaceId, collapseBar = true)
                                }
                            }
                        }
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = false, radius = 22.dp),
                    role = Role.Button
                ) {
                    val nextState = if (isExpanded) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
                    manager.setBarState(nextState)
                }
                .semantics {
                    role = Role.Button
                    contentDescription = if (manager.workspaces.size == 1) {
                        "画师工作区入口（点击原地展开工具条，滑动切换）：${manager.workspaces.first().displayTitle}"
                    } else "画师工作区入口（点击原地展开工具条，滑动切换），共 ${manager.workspaces.size} 个"
                }
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visible.forEachIndexed { idx, ws ->
                val isCurrent = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                    BubbleAvatarImage(workspace = ws, settings = settings, selected = isCurrent, sizeDp = 34.dp)
                }
            }
            if (extra > 0) {
                Spacer(Modifier.width((2 - visible.size * 3).coerceAtLeast(2).dp))
                Surface(shape = CircleShape, color = colorScheme.primary, contentColor = colorScheme.onPrimary) {
                    Text(
                        text = "+$extra",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // 2. 原地自适应展开浮动工具条
        if (isExpanded) {
            Popup(
                popupPositionProvider = remember(density) { TopBarBubbleToolbarPositionProvider(density) },
                onDismissRequest = { manager.setBarState(BubbleBarVisualState.COLLAPSED) },
                properties = PopupProperties(
                    focusable = true,
                    dismissOnClickOutside = true,
                    dismissOnBackPress = true
                )
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.88f),
                    exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastEffectsSpec(), targetScale = 0.88f)
                ) {
                    PtiloTopBarInPlaceWorkspaceBubbleContent(
                        manager = manager,
                        settings = settings,
                        isHorizontal = isHorizontal,
                        screenWidth = screenWidth,
                        screenHeight = screenHeight,
                        onOpenDiscoverFeed = {
                            manager.setBarState(BubbleBarVisualState.COLLAPSED)
                            onOpenDiscoverFeed()
                        },
                        onSelectWorkspace = { wsId ->
                            manager.setBarState(BubbleBarVisualState.COLLAPSED)
                            onSelectWorkspace(wsId)
                        },
                        onDismissWorkspace = { wsId ->
                            onDismissWorkspace(wsId)
                            if (manager.workspaces.isEmpty()) {
                                manager.setBarState(BubbleBarVisualState.COLLAPSED)
                            }
                        },
                        onCollapse = { manager.setBarState(BubbleBarVisualState.COLLAPSED) }
                    )
                }
            }
        }
    }
}

/**
 * 原地气泡工具条内容区（独立组件方便在 Preview 中离线无 Popup 渲染与测试）：
 * - 支持水平（Row）与垂直（Column）自适应排版；
 * - 集成溢出后台工作区抽屉卡片。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloTopBarInPlaceWorkspaceBubbleContent(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    isHorizontal: Boolean,
    screenWidth: Dp = 400.dp,
    screenHeight: Dp = 890.dp,
    onOpenDiscoverFeed: () -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val overflowCount = manager.overflowWorkspaces().size
    val motion = motionScheme
    var draggingBubbleId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dropHot by remember { mutableStateOf(false) }
    var closeZoneCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val dragState = TopBarBubbleDragState(
        draggingBubbleId = draggingBubbleId,
        dragOffsetX = dragOffsetX,
        dragOffsetY = dragOffsetY,
        dropHot = dropHot,
        closeZoneCoordinates = closeZoneCoordinates,
        onDragStart = { wsId ->
            draggingBubbleId = wsId
            dragOffsetX = 0f
            dragOffsetY = 0f
            dropHot = false
        },
        onDragDelta = { dx, dy, isHit ->
            dragOffsetX += dx
            dragOffsetY += dy
            dropHot = isHit
        },
        onDragEnd = { wsId, shouldDismiss ->
            draggingBubbleId = null
            dragOffsetX = 0f
            dragOffsetY = 0f
            dropHot = false
            if (shouldDismiss) onDismissWorkspace(wsId)
        },
        onDragCancel = {
            draggingBubbleId = null
            dragOffsetX = 0f
            dragOffsetY = 0f
            dropHot = false
        }
    )

    val deleteZone: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = draggingBubbleId != null,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.85f),
            modifier = Modifier.zIndex(50f)
        ) {
            val zoneContainer by animateColorAsState(if (dropHot) colorScheme.error else colorScheme.errorContainer)
            val zoneContent by animateColorAsState(if (dropHot) colorScheme.onError else colorScheme.onErrorContainer)
            val zoneScale by animateFloatAsState(if (dropHot) 1.06f else 1f)
            Surface(
                shape = CircleShape,
                color = zoneContainer,
                contentColor = zoneContent,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = zoneScale
                        scaleY = zoneScale
                    }
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) closeZoneCoordinates = coords
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(painter = painterResource(Res.drawable.clear), contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (dropHot) "松手关闭该工作区" else "拖到此处关闭工作区",
                        style = typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (isHorizontal) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            PtiloTopBarInPlaceWorkspaceToolbar(
                manager = manager,
                settings = settings,
                isHorizontal = true,
                maxDimension = (screenWidth - 24.dp).coerceAtLeast(180.dp),
                dragState = dragState,
                onOpenDiscoverFeed = onOpenDiscoverFeed,
                onSelectWorkspace = onSelectWorkspace,
                onCollapse = onCollapse
            )
            deleteZone()
            if (manager.overflowOpen && overflowCount > 0) {
                PtiloTopBarWorkspaceOverflowCard(
                    manager = manager,
                    settings = settings,
                    onSelectWorkspace = onSelectWorkspace,
                    onDismissWorkspace = onDismissWorkspace
                )
            }
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                deleteZone()
                if (manager.overflowOpen && overflowCount > 0) {
                    PtiloTopBarWorkspaceOverflowCard(
                        manager = manager,
                        settings = settings,
                        onSelectWorkspace = onSelectWorkspace,
                        onDismissWorkspace = onDismissWorkspace
                    )
                }
            }
            PtiloTopBarInPlaceWorkspaceToolbar(
                manager = manager,
                settings = settings,
                isHorizontal = false,
                maxDimension = (screenHeight - 120.dp).coerceAtLeast(200.dp),
                dragState = dragState,
                onOpenDiscoverFeed = onOpenDiscoverFeed,
                onSelectWorkspace = onSelectWorkspace,
                onCollapse = onCollapse
            )
        }
    }
}

private class TopBarBubbleDragState(
    val draggingBubbleId: String?,
    val dragOffsetX: Float,
    val dragOffsetY: Float,
    val dropHot: Boolean,
    val closeZoneCoordinates: LayoutCoordinates?,
    val onDragStart: (String) -> Unit,
    val onDragDelta: (Float, Float, Boolean) -> Unit,
    val onDragEnd: (String, Boolean) -> Unit,
    val onDragCancel: () -> Unit
)

@Composable
private fun DraggableTopBarBubbleTile(
    ws: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    showInstanceBadge: Boolean,
    dragState: TopBarBubbleDragState,
    onSelect: () -> Unit
) {
    val density = LocalDensity.current
    val isBeingDragged = dragState.draggingBubbleId == ws.workspaceId
    var bubbleBoxCoords by remember(ws.workspaceId) { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier = Modifier
            .then(
                if (isBeingDragged) {
                    Modifier
                        .offset { IntOffset(dragState.dragOffsetX.roundToInt(), dragState.dragOffsetY.roundToInt()) }
                        .graphicsLayer {
                            scaleX = if (dragState.dropHot) 0.90f else 1.08f
                            scaleY = if (dragState.dropHot) 0.90f else 1.08f
                            alpha = if (dragState.dropHot) 0.65f else 0.95f
                        }
                        .zIndex(60f)
                } else {
                    Modifier
                }
            )
            .onGloballyPositioned { coords ->
                if (coords.isAttached && dragState.draggingBubbleId != ws.workspaceId) {
                    bubbleBoxCoords = coords
                }
            }
            .pointerInput(ws.workspaceId) {
                detectDragGestures(
                    onDragStart = { dragState.onDragStart(ws.workspaceId) },
                    onDragEnd = { dragState.onDragEnd(ws.workspaceId, dragState.dropHot) },
                    onDragCancel = { dragState.onDragCancel() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val nextX = dragState.dragOffsetX + dragAmount.x
                        val nextY = dragState.dragOffsetY + dragAmount.y
                        val closeCoords = dragState.closeZoneCoordinates
                        val bubbleCoords = bubbleBoxCoords
                        val isHit = if (closeCoords != null && closeCoords.isAttached && bubbleCoords != null && bubbleCoords.isAttached) {
                            val closeRect = closeCoords.boundsInRoot()
                            val bubbleInitialRect = bubbleCoords.boundsInRoot()
                            val currentBubbleRect = bubbleInitialRect.translate(Offset(nextX, nextY))
                            val expandedCloseRect = Rect(
                                left = closeRect.left - with(density) { 18.dp.toPx() },
                                top = closeRect.top - with(density) { 18.dp.toPx() },
                                right = closeRect.right + with(density) { 18.dp.toPx() },
                                bottom = closeRect.bottom + with(density) { 18.dp.toPx() }
                            )
                            expandedCloseRect.overlaps(currentBubbleRect)
                        } else {
                            false
                        }
                        dragState.onDragDelta(dragAmount.x, dragAmount.y, isHit)
                    }
                )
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
private fun PtiloTopBarInPlaceWorkspaceToolbar(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    isHorizontal: Boolean,
    maxDimension: Dp,
    dragState: TopBarBubbleDragState,
    onOpenDiscoverFeed: () -> Unit,
    onSelectWorkspace: (String) -> Unit,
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
                    .widthIn(max = maxDimension)
                    .let { if (dragState.draggingBubbleId == null) it.horizontalScroll(rememberScrollState()) else it },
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
                        dragState = dragState,
                        onSelect = { onSelectWorkspace(ws.workspaceId) }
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
                    .heightIn(max = maxDimension)
                    .let { if (dragState.draggingBubbleId == null) it.verticalScroll(rememberScrollState()) else it },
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
                        dragState = dragState,
                        onSelect = { onSelectWorkspace(ws.workspaceId) }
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
private fun PtiloTopBarWorkspaceOverflowCard(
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
