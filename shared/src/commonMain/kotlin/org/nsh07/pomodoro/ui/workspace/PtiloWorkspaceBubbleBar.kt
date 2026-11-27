package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.SidebarMetrics
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
import org.ptilo.core.domain.MobileBubblePlacement
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import kotlin.math.roundToInt

internal fun shouldTopBarHandleExpandedBubble(
    isPhone: Boolean,
    placement: MobileBubblePlacement,
    hideCollapsedPhoneBubble: Boolean,
    isWorkspaceFocused: Boolean
): Boolean = isPhone &&
    placement == MobileBubblePlacement.IN_TOP_BAR &&
    hideCollapsedPhoneBubble &&
    !isWorkspaceFocused

/**
 * Workspace Bubble Bar 浮层：
 * - 桌面/平板启用左侧栏（[hasSideRail] = true）时，平时收纳在左侧栏内；仅当展开悬浮态时浮出在**侧栏右侧旁边**（BottomStart）；
 * - 平板/桌面未启用左侧栏时，停靠在底部左侧（BottomStart），不再占用右下角；
 * - 手机端使用独立的悬浮按钮：收起态固定在底栏右上方，展开时底部居中弹出面板。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloWorkspaceBubbleBarOverlay(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    hasSideRail: Boolean = false,
    hideCollapsedPhoneBubble: Boolean = false,
    collapsedTopBarActions: PtiloCollapsedTopBarActions? = null,
    topBarCollapsed: Boolean = collapsedTopBarActions != null,
    topBarToolsExpanded: Boolean = false,
    onTopBarToolsExpandedChange: (Boolean) -> Unit = {},
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onOpenDiscoverFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET
    val sideRailInset = SidebarMetrics.contentInset(settings.activeDockProfile.sidebarExpanded, isTablet)
    val hasWorkspaces = manager.workspaces.isNotEmpty()
    val hasCollapsedTools = isPhone && !hideCollapsedPhoneBubble && topBarCollapsed && collapsedTopBarActions != null && collapsedTopBarActions.hasAnyTool
    if (!hasWorkspaces && !hasCollapsedTools) return

    // 手机端的气泡通常为独立悬浮按钮，但若当前界面底栏已内置工作区气泡芯片，收起态不再重复浮出；
    // 桌面/平板开启底栏融合时，收起态也不显示边缘悬浮球；
    // 手机端配置为标题栏气泡时，展开由顶栏原地接管，底栏不弹出。
    val mergeInBottomBar = settings.activeDockProfile.workspaceBubblesInBottomDock
    val inTopBarMode = isPhone && settings.activeDockProfile.mobileBubblePlacement == MobileBubblePlacement.IN_TOP_BAR
    // 仅当顶栏实际接管气泡（手机悬浮胶囊被抑制且当前未处于全屏工作区覆盖主顶栏）时，才跳过底部浮层展开；
    // 全屏工作区聚焦、详情页弹窗遮盖顶栏或顶栏折叠时，由底部浮层（zIndex=23）接管展开态，避免点击气泡按钮无响应。
    val topBarHandlesBubble = shouldTopBarHandleExpandedBubble(
        isPhone = isPhone,
        placement = settings.activeDockProfile.mobileBubblePlacement,
        hideCollapsedPhoneBubble = hideCollapsedPhoneBubble,
        isWorkspaceFocused = manager.isWorkspaceFocused
    )
    val isBarExpanded = hasWorkspaces && manager.barState == BubbleBarVisualState.EXPANDED && !topBarHandlesBubble
    val isToolsOnlyExpanded = !hasWorkspaces && hasCollapsedTools && topBarToolsExpanded
    val showCollapsedPhoneBubble = isPhone && !hideCollapsedPhoneBubble
    val showBubbleHost = hasCollapsedTools || showCollapsedPhoneBubble || isBarExpanded || (!hasSideRail && !mergeInBottomBar && !inTopBarMode)
    if (!showBubbleHost) return

    val density = LocalDensity.current
    var draggingWorkspace by remember { mutableStateOf<ArtistWorkspace?>(null) }
    var dragOriginInOverlay by remember { mutableStateOf(Offset.Zero) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dropHot by remember { mutableStateOf(false) }
    var barHeightDp by remember { mutableStateOf(58.dp) }
    var overlayCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var closeZoneCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // 定位策略：
    // 1. 手机收起态：独立按钮固定在底栏右上方（BottomEnd），不占用底栏槽位；
    // 2. 手机展开态：面板底部居中弹出；
    // 3. 桌面/平板：悬浮在左侧栏右侧旁边或底部左侧（BottomStart）。
    val isPhoneCollapsed = isPhone && !isBarExpanded
    val bubbleAlignment = when {
        !hasWorkspaces && isToolsOnlyExpanded -> Alignment.BottomEnd
        isPhoneCollapsed -> Alignment.BottomEnd
        isPhone -> Alignment.BottomCenter
        else -> Alignment.BottomStart
    }
    val barBottomPadding = if (isPhoneCollapsed) 80.dp else if (isPhone) 16.dp else 18.dp

    // Keep above the detail overlay (20) and foreground workspace (22), but below viewer (24).
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(23f)
            .onGloballyPositioned { coords -> if (coords.isAttached) overlayCoordinates = coords }
    ) {
        // 展开态外部遮罩：点击空白处收起为 Collapsed，不销毁工作区
        AnimatedVisibility(
            visible = isBarExpanded || isToolsOnlyExpanded,
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (isBarExpanded) manager.setBarState(BubbleBarVisualState.COLLAPSED)
                        if (topBarToolsExpanded) onTopBarToolsExpandedChange(false)
                    }
            )
        }

        // 拖拽关闭目标区域：悬浮在工具条的正上方（外部），留出清晰舒适的间距，绝不叠在工具条内部，且避免手指遮挡
        val closeZoneBottomPadding = barBottomPadding + barHeightDp + 14.dp
        AnimatedVisibility(
            visible = draggingWorkspace != null,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.85f),
            modifier = Modifier
                .align(bubbleAlignment)
                .navigationBarsPadding()
                .padding(
                    start = if (hasSideRail && !isPhone) sideRailInset else 14.dp,
                    end = 14.dp,
                    bottom = closeZoneBottomPadding
                )
                .zIndex(50f)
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
                        if (coords.isAttached) {
                            closeZoneCoordinates = coords
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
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

        // 溢出列表弹层（超出 5 个工作区时，跟随气泡栏停靠在侧栏右侧或手机底部）
        val overflowItems = manager.overflowWorkspaces()
        AnimatedVisibility(
            visible = isBarExpanded && manager.overflowOpen && overflowItems.isNotEmpty(),
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier
                .align(if (isPhone) Alignment.BottomCenter else Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(
                    start = if (hasSideRail && !isPhone) sideRailInset else 16.dp,
                    end = 16.dp,
                    bottom = 86.dp,
                )
                .zIndex(28f)
        ) {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.widthIn(min = 240.dp, max = 300.dp).heightIn(max = 280.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "更多后台工作区 (${overflowItems.size})",
                        style = typography.labelLarge,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(overflowItems, key = { it.workspaceId }) { ws ->
                            Surface(
                                shape = shapes.medium,
                                color = colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shapes.medium)
                                    .clickable { onSelectWorkspace(ws.workspaceId) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    BubbleAvatarImage(workspace = ws, settings = settings, selected = false, sizeDp = 32.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ws.displayTitle,
                                            style = typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val overflowSub = when (ws.kind) {
                                            WorkspaceKind.SPECIAL_PANEL -> ws.specialPanelKind?.subtitle ?: "特殊界面"
                                            WorkspaceKind.NOVEL -> "小说 · ${(ws.novelProgress * 100).toInt().coerceIn(0, 100)}%"
                                            WorkspaceKind.NOVEL_SERIES -> if (ws.novelSeriesChapterCount > 0) "小说系列 · ${ws.novelSeriesChapterCount} 章" else "小说系列"
                                            WorkspaceKind.ARTIST -> "${ws.artworkTabs.size} 个作品"
                                        }
                                        val statusSuffix = when {
                                            ws.dormant -> " · 休眠"
                                            ws.backgroundLoading -> " · 加载中"
                                            else -> ""
                                        }
                                        Text(
                                            text = "$overflowSub$statusSuffix",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onDismissWorkspace(ws.workspaceId) }) {
                                        Text("关闭", color = colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(bubbleAlignment)
                .then(
                    if (isPhoneCollapsed) {
                        Modifier
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 80.dp)
                    } else {
                        Modifier
                            .navigationBarsPadding()
                            .padding(
                                start = if (hasSideRail && !isPhone) sideRailInset else 14.dp,
                                end = 14.dp,
                                bottom = if (isPhone) 16.dp else 18.dp
                            )
                    }
                )
        ) {
            if (!hasWorkspaces && hasCollapsedTools && collapsedTopBarActions != null) {
                AnimatedContent(
                    targetState = topBarToolsExpanded,
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.88f))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastEffectsSpec(), targetScale = 0.88f))
                    },
                    label = "phone_collapsed_topbar_tools"
                ) { expanded ->
                    if (expanded) {
                        PtiloExpandedTopBarToolsStrip(
                            actions = collapsedTopBarActions,
                            settings = settings,
                            fused = false,
                            onDismiss = { onTopBarToolsExpandedChange(false) }
                        )
                    } else {
                        PtiloFloatingToolsBubble(
                            actions = collapsedTopBarActions,
                            onExpand = { onTopBarToolsExpandedChange(true) }
                        )
                    }
                }
            } else {
            AnimatedContent(
                targetState = manager.barState,
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.9f))
                        .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastEffectsSpec(), targetScale = 0.9f))
                }
            ) { currentBarState ->
                when (currentBarState) {
                    BubbleBarVisualState.STASHED -> {
                        val returnDirectly = manager.workspaces.size == 1 && !hasCollapsedTools
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.inverseSurface.copy(alpha = 0.9f),
                            contentColor = colorScheme.inverseOnSurface,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (returnDirectly) onSelectWorkspace(manager.workspaces.first().workspaceId)
                                    else manager.setBarState(BubbleBarVisualState.COLLAPSED)
                                }
                                .semantics {
                                    contentDescription = if (returnDirectly) {
                                        "点击返回 ${manager.workspaces.first().displayTitle}"
                                    } else "展开画师工作区气泡栏"
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(26.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.inverseOnSurface.copy(alpha = 0.78f))
                                )
                                Text(text = "${manager.workspaces.size}", style = typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    BubbleBarVisualState.COLLAPSED -> {
                        if (isPhone) {
                            PtiloFusedCornerCapsule(
                                manager = manager,
                                settings = settings,
                                collapsedTopBarActions = collapsedTopBarActions.takeIf { hasCollapsedTools },
                                onExpand = { manager.setBarState(BubbleBarVisualState.EXPANDED) },
                                onSelectWorkspace = onSelectWorkspace
                            )
                        } else {
                            val visible = manager.visibleCollapsedBubbles()
                            val extra = (manager.workspaces.size - visible.size).coerceAtLeast(0)
                            val returnDirectly = manager.workspaces.size == 1 && !hasCollapsedTools
                            Row(
                                modifier = Modifier
                                    .clickable {
                                        if (returnDirectly) onSelectWorkspace(visible.first().workspaceId)
                                        else manager.setBarState(BubbleBarVisualState.EXPANDED)
                                    }
                                    .semantics {
                                        contentDescription = if (returnDirectly) {
                                            "点击返回 ${visible.first().displayTitle}"
                                        } else "展开画师工作区列表，当前共 ${manager.workspaces.size} 个"
                                    }
                                    .padding(horizontal = 2.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                visible.forEachIndexed { idx, ws ->
                                    Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                                        BubbleAvatarImage(
                                            workspace = ws,
                                            settings = settings,
                                            selected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId,
                                            sizeDp = 42.dp
                                        )
                                    }
                                }
                                if (extra > 0) {
                                    Spacer(Modifier.width((2 - visible.size * 4).coerceAtLeast(2).dp))
                                    Surface(shape = CircleShape, color = colorScheme.primaryContainer, contentColor = colorScheme.onPrimaryContainer) {
                                        Text(
                                            text = "+$extra",
                                            style = typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BubbleBarVisualState.EXPANDED -> {
                        val visible = manager.visibleExpandedBubbles()
                        val overflowCount = manager.overflowWorkspaces().size
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = colorScheme.surfaceContainer,
                            tonalElevation = 8.dp,
                            shadowElevation = 12.dp,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant),
                            modifier = Modifier.onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    val measuredDp = with(density) { coords.size.height.toDp() }
                                    if (measuredDp > 20.dp && measuredDp != barHeightDp) {
                                        barHeightDp = measuredDp
                                    }
                                }
                            }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (hasCollapsedTools && collapsedTopBarActions != null) {
                                    PtiloExpandedTopBarToolsStrip(
                                        actions = collapsedTopBarActions,
                                        settings = settings,
                                        fused = true,
                                        onDismiss = { manager.setBarState(BubbleBarVisualState.COLLAPSED) }
                                    )
                                    HorizontalDivider(
                                        color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                visible.forEach { ws ->
                                    val isSelected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                                    val isBeingDragged = draggingWorkspace?.workspaceId == ws.workspaceId
                                    val sameArtistCount = manager.workspaces.count { it.artistId == ws.artistId }
                                    var bubbleBoxCoords by remember(ws.workspaceId) { mutableStateOf<LayoutCoordinates?>(null) }
                                    Box(
                                        modifier = Modifier
                                            .alpha(if (isBeingDragged) 0.25f else 1f)
                                            .onGloballyPositioned { coords ->
                                                if (coords.isAttached) {
                                                    bubbleBoxCoords = coords
                                                }
                                            }
                                            .pointerInput(ws.workspaceId) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingWorkspace = ws
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                        val bCoords = bubbleBoxCoords
                                                        val oCoords = overlayCoordinates
                                                        if (bCoords != null && bCoords.isAttached) {
                                                            dragOriginInOverlay = if (oCoords != null && oCoords.isAttached) {
                                                                oCoords.localPositionOf(bCoords, Offset.Zero)
                                                            } else {
                                                                bCoords.boundsInRoot().topLeft
                                                            }
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        val shouldDismiss = dropHot
                                                        val targetId = ws.workspaceId
                                                        draggingWorkspace = null
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                        if (shouldDismiss) onDismissWorkspace(targetId)
                                                    },
                                                    onDragCancel = {
                                                        draggingWorkspace = null
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetX += dragAmount.x
                                                        dragOffsetY += dragAmount.y

                                                        val closeCoords = closeZoneCoordinates
                                                        val bubbleCoords = bubbleBoxCoords
                                                        val isHit = if (closeCoords != null && closeCoords.isAttached && bubbleCoords != null && bubbleCoords.isAttached) {
                                                            val closeRect = closeCoords.boundsInRoot()
                                                            val bubbleInitialRect = bubbleCoords.boundsInRoot()
                                                            val currentBubbleRect = bubbleInitialRect.translate(Offset(dragOffsetX, dragOffsetY))
                                                            val expandedCloseRect = Rect(
                                                                left = closeRect.left - with(density) { 16.dp.toPx() },
                                                                top = closeRect.top - with(density) { 32.dp.toPx() },
                                                                right = closeRect.right + with(density) { 16.dp.toPx() },
                                                                bottom = closeRect.bottom + with(density) { 14.dp.toPx() }
                                                            )
                                                            expandedCloseRect.overlaps(currentBubbleRect) || (
                                                                currentBubbleRect.center.y <= closeRect.bottom &&
                                                                currentBubbleRect.center.x in expandedCloseRect.left..expandedCloseRect.right
                                                            )
                                                        } else {
                                                            val upThreshold = with(density) { 42.dp.toPx() }
                                                            val maxHorizontalShift = with(density) { 160.dp.toPx() }
                                                            dragOffsetY <= -upThreshold && kotlin.math.abs(dragOffsetX) <= maxHorizontalShift
                                                        }
                                                        dropHot = isHit
                                                    }
                                                )
                                            }
                                    ) {
                                        BubbleItemTile(
                                            workspace = ws,
                                            settings = settings,
                                            selected = isSelected,
                                            showInstanceBadge = sameArtistCount > 1,
                                            onClick = { onSelectWorkspace(ws.workspaceId) }
                                        )
                                    }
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

                                FilledTonalIconButton(
                                    onClick = onOpenDiscoverFeed,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(painter = painterResource(Res.drawable.add), contentDescription = "返回发现流打开新画师", modifier = Modifier.size(18.dp))
                                }

                                FilledTonalIconButton(
                                    onClick = { manager.setBarState(if (isPhone || hasSideRail || mergeInBottomBar) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.STASHED) },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(painter = painterResource(Res.drawable.arrow_down), contentDescription = "收起气泡栏（不关闭工作区）", modifier = Modifier.size(18.dp))
                                }
                            }
                            }
                        }
                    }
                }
            }
            }
        }

        // 拖拽中的浮动气泡幻影：置于最顶层，避免被工具条圆角 Surface 裁剪
        draggingWorkspace?.let { draggingWs ->
            val isSelected = manager.isWorkspaceFocused && draggingWs.workspaceId == manager.selectedWorkspaceId
            val sameArtistCount = manager.workspaces.count { it.artistId == draggingWs.artistId }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (dragOriginInOverlay.x + dragOffsetX).roundToInt(),
                            y = (dragOriginInOverlay.y + dragOffsetY).roundToInt()
                        )
                    }
                    .graphicsLayer {
                        scaleX = if (dropHot) 0.90f else 1.12f
                        scaleY = if (dropHot) 0.90f else 1.12f
                        alpha = if (dropHot) 0.72f else 0.96f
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
