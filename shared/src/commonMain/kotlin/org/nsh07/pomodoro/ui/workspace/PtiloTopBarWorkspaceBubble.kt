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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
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

/**
 * 标题栏工作区气泡入口（支持原地自适应展开）：
 * - 收起态：紧凑展示画师头像叠放与数量角标，左右滑动可在工作区间直接快切；
 * - 原地展开：点击后不再跳到屏幕底栏，而在气泡下方就地弹出 Expressive 工具条；
 * - 自适应方向：
 *   - 竖屏 (Portrait, 高度 > 宽度 且宽度 < 600dp)：自适应纵向展开（Column），占宽仅 ~58dp，完全不遮挡顶栏主体；
 *   - 横屏 (Landscape, 宽度 > 高度 或宽度 >= 600dp)：自适应横向展开（Row），沿顶栏向左展开，高度仅 ~56dp；
 * - 关闭方式：长按/拖出气泡到删除区松手关闭，避免小角标 × 遮挡与误触。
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
    val layoutDirection = LocalLayoutDirection.current
    val motion = motionScheme
    val windowInfo = LocalWindowInfo.current

    val windowSize = windowInfo.containerSize
    val screenWidth = with(density) { windowSize.width.toDp() }
    val screenHeight = with(density) { windowSize.height.toDp() }
    val isHorizontal = (screenWidth >= 600.dp) || (screenWidth > screenHeight)

    val swipeThresholdPx = with(density) { 24.dp.toPx() }
    val visible = manager.visibleCollapsedBubbles()
    val extra = (manager.workspaces.size - visible.size).coerceAtLeast(0)

    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }
    var swipeTriggered by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf(IntRect.Zero) }

    val isExpanded = allowInPlaceExpand && manager.barState == BubbleBarVisualState.EXPANDED

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
                val b = coords.boundsInWindow()
                anchorBounds = IntRect(
                    left = b.left.roundToInt(),
                    top = b.top.roundToInt(),
                    right = b.right.roundToInt(),
                    bottom = b.bottom.roundToInt()
                )
            }
        }
    ) {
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

        // 2. 原地自适应展开浮动工具条（全屏透明 Popup 承载，保证拖拽气泡飞出工具条与出现删除区时窗口不重排、不裁剪）
        if (isExpanded) {
            val positionProvider = remember(density) { TopBarBubbleToolbarPositionProvider(density) }
            val dragState = remember { TopBarBubbleDragState() }
            var toolbarContentSize by remember { mutableStateOf(IntSize.Zero) }
            var deleteZoneSize by remember { mutableStateOf(IntSize.Zero) }

            Popup(
                alignment = Alignment.TopStart,
                onDismissRequest = {
                    dragState.reset()
                    manager.setBarState(BubbleBarVisualState.COLLAPSED)
                },
                properties = PopupProperties(
                    focusable = true,
                    dismissOnClickOutside = true,
                    dismissOnBackPress = true,
                    clippingEnabled = false
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) dragState.overlayCoordinates = coords
                        }
                ) {
                    // 点击空白区域收起工具条
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                dragState.reset()
                                manager.setBarState(BubbleBarVisualState.COLLAPSED)
                            }
                    )

                    val toolbarOffset = remember(anchorBounds, windowSize, layoutDirection, toolbarContentSize, positionProvider) {
                        if (anchorBounds == IntRect.Zero) {
                            IntOffset(
                                x = (windowSize.width - toolbarContentSize.width - with(density) { 8.dp.roundToPx() }).coerceAtLeast(0),
                                y = with(density) { 56.dp.roundToPx() }
                            )
                        } else {
                            positionProvider.calculatePosition(anchorBounds, windowSize, layoutDirection, toolbarContentSize)
                        }
                    }

                    // 工具条主体
                    Box(
                        modifier = Modifier
                            .offset { toolbarOffset }
                            .onSizeChanged { toolbarContentSize = it }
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
                                dragState = dragState,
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

                    // 拖拽删除区：独立悬浮于工具条外侧（竖屏左侧、横屏下方），不挤压工具条也不改变 Popup 尺寸
                    val gapPx = with(density) { 12.dp.roundToPx() }
                    val marginPx = with(density) { 12.dp.roundToPx() }
                    val deleteZoneOffset = if (isHorizontal) {
                        val targetX = toolbarOffset.x + toolbarContentSize.width - deleteZoneSize.width
                        val targetY = toolbarOffset.y + toolbarContentSize.height + gapPx
                        IntOffset(
                            x = targetX.coerceIn(marginPx, (windowSize.width - deleteZoneSize.width - marginPx).coerceAtLeast(marginPx)),
                            y = targetY.coerceIn(marginPx, (windowSize.height - deleteZoneSize.height - marginPx).coerceAtLeast(marginPx))
                        )
                    } else {
                        val targetX = toolbarOffset.x - deleteZoneSize.width - gapPx
                        val targetY = toolbarOffset.y + with(density) { 12.dp.roundToPx() }
                        IntOffset(
                            x = targetX.coerceIn(marginPx, (windowSize.width - deleteZoneSize.width - marginPx).coerceAtLeast(marginPx)),
                            y = targetY.coerceIn(marginPx, (windowSize.height - deleteZoneSize.height - marginPx).coerceAtLeast(marginPx))
                        )
                    }

                    AnimatedVisibility(
                        visible = dragState.draggingWorkspace != null,
                        enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
                        exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.85f),
                        modifier = Modifier
                            .offset { deleteZoneOffset }
                            .onSizeChanged { deleteZoneSize = it }
                            .zIndex(50f)
                    ) {
                        val zoneContainer by animateColorAsState(if (dragState.dropHot) colorScheme.error else colorScheme.errorContainer)
                        val zoneContent by animateColorAsState(if (dragState.dropHot) colorScheme.onError else colorScheme.onErrorContainer)
                        val zoneScale by animateFloatAsState(if (dragState.dropHot) 1.06f else 1f)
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
                                    if (coords.isAttached) dragState.closeZoneCoordinates = coords
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(painter = painterResource(Res.drawable.clear), contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (dragState.dropHot) "松手关闭该工作区" else "拖到此处关闭工作区",
                                    style = typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // 拖拽中的浮动气泡幻影：位于顶层，无任何容器裁剪
                    dragState.draggingWorkspace?.let { draggingWs ->
                        val isSelected = manager.isWorkspaceFocused && draggingWs.workspaceId == manager.selectedWorkspaceId
                        val sameArtistCount = manager.workspaces.count { it.artistId == draggingWs.artistId }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = (dragState.dragOriginInOverlay.x + dragState.dragOffsetX).roundToInt(),
                                        y = (dragState.dragOriginInOverlay.y + dragState.dragOffsetY).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = if (dragState.dropHot) 0.90f else 1.12f
                                    scaleY = if (dragState.dropHot) 0.90f else 1.12f
                                    alpha = if (dragState.dropHot) 0.72f else 0.96f
                                }
                                .zIndex(60f)
                        ) {
                            BubbleItemTile(
                                workspace = draggingWs,
                                settings = settings,
                                selected = isSelected,
                                showInstanceBadge = sameArtistCount > 1,
                                onClick = {}
                            )
                        }
                    }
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
    val dragState = remember { TopBarBubbleDragState() }
    PtiloTopBarInPlaceWorkspaceBubbleContent(
        manager = manager,
        settings = settings,
        isHorizontal = isHorizontal,
        screenWidth = screenWidth,
        screenHeight = screenHeight,
        dragState = dragState,
        onOpenDiscoverFeed = onOpenDiscoverFeed,
        onSelectWorkspace = onSelectWorkspace,
        onDismissWorkspace = onDismissWorkspace,
        onCollapse = onCollapse,
        modifier = modifier
    )
}

@Composable
internal fun PtiloTopBarInPlaceWorkspaceBubbleContent(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    isHorizontal: Boolean,
    screenWidth: Dp = 400.dp,
    screenHeight: Dp = 890.dp,
    dragState: TopBarBubbleDragState,
    onOpenDiscoverFeed: () -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val overflowCount = manager.overflowWorkspaces().size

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
                onDismissWorkspace = onDismissWorkspace,
                onCollapse = onCollapse
            )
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
            if (manager.overflowOpen && overflowCount > 0) {
                PtiloTopBarWorkspaceOverflowCard(
                    manager = manager,
                    settings = settings,
                    onSelectWorkspace = onSelectWorkspace,
                    onDismissWorkspace = onDismissWorkspace
                )
            }
            PtiloTopBarInPlaceWorkspaceToolbar(
                manager = manager,
                settings = settings,
                isHorizontal = false,
                maxDimension = (screenHeight - 120.dp).coerceAtLeast(200.dp),
                dragState = dragState,
                onOpenDiscoverFeed = onOpenDiscoverFeed,
                onSelectWorkspace = onSelectWorkspace,
                onDismissWorkspace = onDismissWorkspace,
                onCollapse = onCollapse
            )
        }
    }
}

@Composable
private fun DraggableTopBarBubbleTile(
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
                detectDragGestures(
                    onDragStart = { dragState.startDrag(ws, bubbleBoxCoords) },
                    onDragEnd = { dragState.finishDrag(onDismiss) },
                    onDragCancel = { dragState.reset() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragState.updateDrag(dragAmount.x, dragAmount.y, isHorizontal, density)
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
