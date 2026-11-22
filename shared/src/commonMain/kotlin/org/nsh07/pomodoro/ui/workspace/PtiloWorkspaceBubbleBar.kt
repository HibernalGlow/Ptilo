package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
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
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import kotlin.math.roundToInt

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
    // 桌面/平板开启底栏融合时，收起态也不显示边缘悬浮球。
    val mergeInBottomBar = settings.activeDockProfile.workspaceBubblesInBottomDock
    val isBarExpanded = hasWorkspaces && manager.barState == BubbleBarVisualState.EXPANDED
    val isToolsOnlyExpanded = !hasWorkspaces && hasCollapsedTools && topBarToolsExpanded
    val showCollapsedPhoneBubble = isPhone && !hideCollapsedPhoneBubble
    val showBubbleHost = hasCollapsedTools || showCollapsedPhoneBubble || isBarExpanded || (!hasSideRail && !mergeInBottomBar)
    if (!showBubbleHost) return

    var draggingBubbleId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dropHot by remember { mutableStateOf(false) }

    // Keep above the workspace (18) but below the detail overlay (20) and viewer (24).
    BoxWithConstraints(modifier = modifier.fillMaxSize().zIndex(19f)) {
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

        // 拖拽关闭目标区域（底部居中红色胶囊）
        AnimatedVisibility(
            visible = draggingBubbleId != null,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .zIndex(30f)
        ) {
            val zoneContainer by animateColorAsState(if (dropHot) colorScheme.error else colorScheme.errorContainer)
            val zoneContent by animateColorAsState(if (dropHot) colorScheme.onError else colorScheme.onErrorContainer)
            Surface(
                shape = CircleShape,
                color = zoneContainer,
                contentColor = zoneContent,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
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
                                            WorkspaceKind.ARTIST -> "${ws.artworkTabs.size} 个作品"
                                        }
                                        Text(
                                            text = "$overflowSub${if (ws.dormant) " · 休眠" else ""}",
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
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceContainer,
                                tonalElevation = 6.dp,
                                shadowElevation = 8.dp,
                                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (returnDirectly) onSelectWorkspace(visible.first().workspaceId)
                                        else manager.setBarState(BubbleBarVisualState.EXPANDED)
                                    }
                                    .semantics {
                                        contentDescription = if (returnDirectly) {
                                            "点击返回 ${visible.first().displayTitle}"
                                        } else "展开画师工作区列表，当前共 ${manager.workspaces.size} 个"
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 6.dp, end = if (extra > 0) 10.dp else 6.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    visible.forEachIndexed { idx, ws ->
                                        Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                                            BubbleAvatarImage(
                                                workspace = ws,
                                                settings = settings,
                                                selected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId,
                                                sizeDp = 38.dp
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
                    }

                    BubbleBarVisualState.EXPANDED -> {
                        val visible = manager.visibleExpandedBubbles()
                        val overflowCount = manager.overflowWorkspaces().size
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = colorScheme.surfaceContainer,
                            tonalElevation = 8.dp,
                            shadowElevation = 12.dp,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant)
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
                                    val isBeingDragged = draggingBubbleId == ws.workspaceId
                                    val sameArtistCount = manager.workspaces.count { it.artistId == ws.artistId }
                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (isBeingDragged) {
                                                    Modifier
                                                        .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                                                        .zIndex(40f)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .pointerInput(ws.workspaceId) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingBubbleId = ws.workspaceId
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                    },
                                                    onDragEnd = {
                                                        val shouldDismiss = dropHot
                                                        draggingBubbleId = null
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                        if (shouldDismiss) onDismissWorkspace(ws.workspaceId)
                                                    },
                                                    onDragCancel = {
                                                        draggingBubbleId = null
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetX += dragAmount.x
                                                        dragOffsetY += dragAmount.y
                                                        dropHot = dragOffsetY > 42f || dragOffsetY < -110f
                                                    }
                                                )
                                            }
                                    ) {
                                        BubbleItemTile(
                                            workspace = ws,
                                            settings = settings,
                                            selected = isSelected,
                                            showInstanceBadge = sameArtistCount > 1,
                                            onClick = { onSelectWorkspace(ws.workspaceId) },
                                            onDismiss = { onDismissWorkspace(ws.workspaceId) }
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
    }
}
