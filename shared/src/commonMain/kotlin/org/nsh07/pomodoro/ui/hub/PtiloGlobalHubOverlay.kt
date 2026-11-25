package org.nsh07.pomodoro.ui.hub

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloTab
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.BubbleAvatarImage
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.GlobalHubAnchor
import org.ptilo.core.domain.GlobalHubMenuLayout
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 全局上下文中枢展开浮层：
 * 同时承载「当前页面上下文动作 + 顶栏收起兜底工具」与「后台工作区气泡列表」，
 * 支持双列分区（DUAL_COLUMN）、扇形放射（RADIAL_FAN）与分层胶囊（LAYERED_STRIP）三种自定义形态。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloGlobalHubOverlay(
    controller: PtiloGlobalHubController,
    workspaceManager: WorkspaceManager,
    settings: PtiloSettings,
    collapsedTopBarActions: PtiloCollapsedTopBarActions?,
    topBarCollapsed: Boolean,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onOpenDiscoverFeed: () -> Unit,
    onChangeLayout: (GlobalHubMenuLayout) -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    val nav = settings.navigation
    val layout = nav.globalHubMenuLayout
    val anchor = nav.globalHubAnchor

    val mergedActions = remember(controller.activeContextActions, collapsedTopBarActions, topBarCollapsed) {
        buildList {
            addAll(controller.activeContextActions)
            if (collapsedTopBarActions != null) {
                if (collapsedTopBarActions.showSearch && none { it.id == "topbar_search" }) {
                    add(PtiloGlobalHubAction("topbar_search", "搜索", Res.drawable.search, selected = collapsedTopBarActions.activeTab == PtiloTab.SEARCH, onClick = collapsedTopBarActions.onOpenSearch))
                }
                if (collapsedTopBarActions.showQuickReview && none { it.id == "topbar_quick_review" }) {
                    add(PtiloGlobalHubAction("topbar_quick_review", "快速回顾", Res.drawable.play, selected = collapsedTopBarActions.activeTab == PtiloTab.QUICK_REVIEW, onClick = collapsedTopBarActions.onOpenQuickReview))
                }
                if (collapsedTopBarActions.showSync && none { it.id == "topbar_sync" }) {
                    add(PtiloGlobalHubAction("topbar_sync", if (collapsedTopBarActions.isSyncing) "同步中…" else "云同步", Res.drawable.backup, selected = collapsedTopBarActions.isSyncing, onClick = collapsedTopBarActions.onTriggerSync))
                }
                if (collapsedTopBarActions.showDownloads && none { it.id == "topbar_downloads" }) {
                    add(PtiloGlobalHubAction("topbar_downloads", "下载", Res.drawable.download, badgeCount = collapsedTopBarActions.activeDownloadCount, onClick = collapsedTopBarActions.onOpenDownloads))
                }
                if (collapsedTopBarActions.showSettings && none { it.id == "topbar_settings" }) {
                    add(PtiloGlobalHubAction("topbar_settings", "设置", Res.drawable.settings, onClick = collapsedTopBarActions.onOpenSettings))
                }
                if (topBarCollapsed) {
                    add(PtiloGlobalHubAction("topbar_restore", "展开顶栏", Res.drawable.arrow_down, onClick = collapsedTopBarActions.onRestoreTopBar))
                }
            }
        }
    }

    val workspaces = workspaceManager.workspaces
    val overlayAlignment = when (anchor) {
        GlobalHubAnchor.TOP_BAR -> Alignment.TopCenter
        GlobalHubAnchor.FLOATING_BESIDE_DOCK, GlobalHubAnchor.BOTTOM_DOCK_END -> Alignment.BottomEnd
        GlobalHubAnchor.BOTTOM_DOCK_START -> Alignment.BottomStart
        GlobalHubAnchor.BOTTOM_DOCK_CENTER -> Alignment.BottomCenter
    }

    AnimatedVisibility(
        visible = controller.expanded,
        enter = fadeIn(motion.fastEffectsSpec()),
        exit = fadeOut(motion.fastEffectsSpec()),
        modifier = modifier.fillMaxSize().zIndex(25f)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { controller.dismiss() }
            )

            Box(
                modifier = Modifier
                    .align(overlayAlignment)
                    .navigationBarsPadding()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = if (anchor == GlobalHubAnchor.TOP_BAR) 64.dp else 16.dp,
                        bottom = if (anchor == GlobalHubAnchor.TOP_BAR) 16.dp else 88.dp
                    )
                    .testTag("ptilo_global_hub_overlay")
            ) {
                AnimatedContent(
                    targetState = layout,
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastEffectsSpec(), targetScale = 0.92f))
                    },
                    label = "global_hub_layout_switch"
                ) { activeLayout ->
                    when (activeLayout) {
                        GlobalHubMenuLayout.DUAL_COLUMN -> DualColumnHubSheet(
                            actions = mergedActions,
                            workspaces = workspaces,
                            workspaceManager = workspaceManager,
                            settings = settings,
                            activeLayout = activeLayout,
                            onChangeLayout = onChangeLayout,
                            onExecuteAction = { action -> controller.dismiss(); action.onClick() },
                            onSelectWorkspace = { id -> controller.dismiss(); onSelectWorkspace(id) },
                            onDismissWorkspace = onDismissWorkspace,
                            onOpenDiscoverFeed = { controller.dismiss(); onOpenDiscoverFeed() },
                            onDismiss = controller::dismiss
                        )

                        GlobalHubMenuLayout.RADIAL_FAN -> RadialFanHubMenu(
                            actions = mergedActions,
                            workspaces = workspaces,
                            workspaceManager = workspaceManager,
                            settings = settings,
                            activeLayout = activeLayout,
                            onChangeLayout = onChangeLayout,
                            onExecuteAction = { action -> controller.dismiss(); action.onClick() },
                            onSelectWorkspace = { id -> controller.dismiss(); onSelectWorkspace(id) },
                            onDismiss = controller::dismiss
                        )

                        GlobalHubMenuLayout.LAYERED_STRIP -> LayeredStripHubSheet(
                            actions = mergedActions,
                            workspaces = workspaces,
                            workspaceManager = workspaceManager,
                            settings = settings,
                            activeLayout = activeLayout,
                            onChangeLayout = onChangeLayout,
                            onExecuteAction = { action -> controller.dismiss(); action.onClick() },
                            onSelectWorkspace = { id -> controller.dismiss(); onSelectWorkspace(id) },
                            onDismissWorkspace = onDismissWorkspace,
                            onDismiss = controller::dismiss
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HubLayoutQuickSwitcher(
    activeLayout: GlobalHubMenuLayout,
    onChangeLayout: (GlobalHubMenuLayout) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlobalHubMenuLayout.entries.forEach { option ->
            val selected = option == activeLayout
            Surface(
                onClick = { onChangeLayout(option) },
                shape = CircleShape,
                color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
                contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
            ) {
                Text(
                    text = when (option) {
                        GlobalHubMenuLayout.DUAL_COLUMN -> "双列"
                        GlobalHubMenuLayout.RADIAL_FAN -> "扇形"
                        GlobalHubMenuLayout.LAYERED_STRIP -> "分层"
                    },
                    style = typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DualColumnHubSheet(
    actions: List<PtiloGlobalHubAction>,
    workspaces: List<ArtistWorkspace>,
    workspaceManager: WorkspaceManager,
    settings: PtiloSettings,
    activeLayout: GlobalHubMenuLayout,
    onChangeLayout: (GlobalHubMenuLayout) -> Unit,
    onExecuteAction: (PtiloGlobalHubAction) -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onOpenDiscoverFeed: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.widthIn(min = 310.dp, max = 440.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("快捷中枢", style = typography.titleSmall, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    HubLayoutQuickSwitcher(activeLayout, onChangeLayout)
                    FilledTonalIconButton(
                        onClick = onDismiss,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭中枢", modifier = Modifier.size(14.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 左列：当前页上下文与顶栏快捷菜单
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("上下文菜单", style = typography.labelSmall, color = colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    if (actions.isEmpty()) {
                        Text("当前页面暂无额外操作", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    } else {
                        actions.forEach { action ->
                            HubActionRowItem(action = action, onClick = { onExecuteAction(action) })
                        }
                    }
                }

                // 右列：工作区气泡
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("工作区气泡 (${workspaces.size})", style = typography.labelSmall, color = colorScheme.tertiary, fontWeight = FontWeight.SemiBold)
                        Surface(
                            onClick = onOpenDiscoverFeed,
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHigh
                        ) {
                            Icon(painterResource(Res.drawable.add), contentDescription = "新建工作区", modifier = Modifier.padding(4.dp).size(14.dp))
                        }
                    }
                    if (workspaces.isEmpty()) {
                        Text("暂无挂起的气泡", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    } else {
                        workspaces.forEach { ws ->
                            val isSelected = workspaceManager.isWorkspaceFocused && ws.workspaceId == workspaceManager.selectedWorkspaceId
                            Surface(
                                onClick = { onSelectWorkspace(ws.workspaceId) },
                                shape = shapes.medium,
                                color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BubbleAvatarImage(workspace = ws, settings = settings, selected = isSelected, sizeDp = 28.dp)
                                    Text(
                                        text = ws.displayTitle,
                                        style = typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        painter = painterResource(Res.drawable.clear),
                                        contentDescription = "关闭气泡",
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .clickable(role = Role.Button) { onDismissWorkspace(ws.workspaceId) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadialFanHubMenu(
    actions: List<PtiloGlobalHubAction>,
    workspaces: List<ArtistWorkspace>,
    workspaceManager: WorkspaceManager,
    settings: PtiloSettings,
    activeLayout: GlobalHubMenuLayout,
    onChangeLayout: (GlobalHubMenuLayout) -> Unit,
    onExecuteAction: (PtiloGlobalHubAction) -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val visibleActions = actions.take(6)
    val visibleWorkspaces = workspaces.take(5)
    val outerRadius = 116.dp
    val innerRadius = 64.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
            tonalElevation = 6.dp
        ) {
            Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                HubLayoutQuickSwitcher(activeLayout, onChangeLayout)
            }
        }

        Box(
            modifier = Modifier.size(width = 300.dp, height = 196.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            // 外环扇形：上下文快捷菜单
            visibleActions.forEachIndexed { idx, action ->
                val fraction = if (visibleActions.size == 1) 0.5f else idx.toFloat() / (visibleActions.size - 1).toFloat()
                val angleRad = PI * (0.12 + 0.76 * (1.0 - fraction))
                val dx = (cos(angleRad) * outerRadius.value).dp
                val dy = (-sin(angleRad) * outerRadius.value).dp
                Surface(
                    onClick = { onExecuteAction(action) },
                    shape = CircleShape,
                    color = if (action.isPrimary || action.selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (action.isPrimary || action.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.offset(x = dx, y = dy)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(painterResource(action.icon), contentDescription = action.label, modifier = Modifier.size(16.dp))
                        Text(action.label, style = typography.labelSmall, maxLines = 1)
                    }
                }
            }

            // 内环扇形：工作区气泡
            visibleWorkspaces.forEachIndexed { idx, ws ->
                val fraction = if (visibleWorkspaces.size == 1) 0.5f else idx.toFloat() / (visibleWorkspaces.size - 1).toFloat()
                val angleRad = PI * (0.20 + 0.60 * (1.0 - fraction))
                val dx = (cos(angleRad) * innerRadius.value).dp
                val dy = (-sin(angleRad) * innerRadius.value).dp
                val isSelected = workspaceManager.isWorkspaceFocused && ws.workspaceId == workspaceManager.selectedWorkspaceId
                Box(
                    modifier = Modifier
                        .offset(x = dx, y = dy)
                        .clip(CircleShape)
                        .clickable { onSelectWorkspace(ws.workspaceId) }
                ) {
                    BubbleAvatarImage(workspace = ws, settings = settings, selected = isSelected, sizeDp = 42.dp)
                }
            }

            FilledTonalIconButton(
                onClick = onDismiss,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ),
                modifier = Modifier.size(44.dp)
            ) {
                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭扇形菜单", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayeredStripHubSheet(
    actions: List<PtiloGlobalHubAction>,
    workspaces: List<ArtistWorkspace>,
    workspaceManager: WorkspaceManager,
    settings: PtiloSettings,
    activeLayout: GlobalHubMenuLayout,
    onChangeLayout: (GlobalHubMenuLayout) -> Unit,
    onExecuteAction: (PtiloGlobalHubAction) -> Unit,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.widthIn(min = 280.dp, max = 420.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HubLayoutQuickSwitcher(activeLayout, onChangeLayout)
                FilledTonalIconButton(
                    onClick = onDismiss,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭中枢", modifier = Modifier.size(14.dp))
                }
            }

            if (actions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    actions.forEach { action ->
                        Surface(
                            onClick = { onExecuteAction(action) },
                            shape = CircleShape,
                            color = if (action.isPrimary || action.selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                            contentColor = if (action.isPrimary || action.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(action.label, style = typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (workspaces.isNotEmpty()) {
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    workspaces.forEach { ws ->
                        val isSelected = workspaceManager.isWorkspaceFocused && ws.workspaceId == workspaceManager.selectedWorkspaceId
                        Surface(
                            onClick = { onSelectWorkspace(ws.workspaceId) },
                            shape = CircleShape,
                            color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BubbleAvatarImage(workspace = ws, settings = settings, selected = isSelected, sizeDp = 28.dp)
                                Text(ws.displayTitle, style = typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 96.dp))
                                Icon(
                                    painter = painterResource(Res.drawable.clear),
                                    contentDescription = "关闭气泡",
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) { onDismissWorkspace(ws.workspaceId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubActionRowItem(
    action: PtiloGlobalHubAction,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = shapes.medium,
        color = if (action.isPrimary || action.selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (action.isPrimary || action.selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painterResource(action.icon), contentDescription = null, modifier = Modifier.size(17.dp))
            Text(
                text = action.label,
                style = typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (action.badgeCount > 0) {
                Surface(shape = CircleShape, color = colorScheme.primary, contentColor = colorScheme.onPrimary) {
                    Text(
                        text = if (action.badgeCount > 99) "99+" else "${action.badgeCount}",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
