package org.nsh07.pomodoro.ui.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloBottomDockBar
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloPulseHubHost
import org.nsh07.pomodoro.ui.PtiloTab
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
import org.nsh07.pomodoro.ui.bubblesInBottomDock
import org.nsh07.pomodoro.ui.rhythm.FusedBarEntry
import org.nsh07.pomodoro.ui.rhythm.PtiloRhythmFusedBubbleBar
import org.nsh07.pomodoro.ui.rhythm.buildFusedBarEntries
import org.nsh07.pomodoro.ui.workspace.PtiloBottomBarWorkspaceChip
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.GlobalHubAnchor
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings

/**
 * 为当前主 Tab 自动注册基础上下文动作，供全局 Expressive 中枢按钮按页面自动切换内容。
 */
@Composable
internal fun RegisterMainTabHubActions(
    activeTab: PtiloTab,
    isSyncing: Boolean,
    activeDownloadCount: Int,
    onRefreshCurrent: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenQuickReview: () -> Unit,
    onTriggerSync: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val actions = remember(activeTab, isSyncing, activeDownloadCount) {
        buildList {
            when (activeTab) {
                PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.FOLLOWING, PtiloTab.LIBRARY -> {
                    add(PtiloGlobalHubAction("ctx_refresh", "刷新当前页", Res.drawable.refresh, isPrimary = true, onClick = onRefreshCurrent))
                    add(PtiloGlobalHubAction("ctx_search", "搜索作品", Res.drawable.query_stats, onClick = onOpenSearch))
                    add(PtiloGlobalHubAction("ctx_review", "快速回顾", Res.drawable.play, onClick = onOpenQuickReview))
                }
                PtiloTab.SEARCH -> {
                    add(PtiloGlobalHubAction("ctx_review", "快速回顾", Res.drawable.play, onClick = onOpenQuickReview))
                    add(PtiloGlobalHubAction("ctx_sync", if (isSyncing) "同步中…" else "云端同步", Res.drawable.backup, selected = isSyncing, onClick = onTriggerSync))
                }
                PtiloTab.DOWNLOADS -> {
                    add(PtiloGlobalHubAction("ctx_refresh_dl", "刷新下载", Res.drawable.refresh, isPrimary = true, onClick = onRefreshCurrent))
                    add(PtiloGlobalHubAction("ctx_search", "搜索作品", Res.drawable.query_stats, onClick = onOpenSearch))
                }
                else -> {
                    add(PtiloGlobalHubAction("ctx_search", "搜索作品", Res.drawable.query_stats, onClick = onOpenSearch))
                    add(PtiloGlobalHubAction("ctx_review", "快速回顾", Res.drawable.play, onClick = onOpenQuickReview))
                }
            }
            add(PtiloGlobalHubAction("ctx_downloads", "下载任务", Res.drawable.download, badgeCount = activeDownloadCount, onClick = onOpenDownloads))
            add(PtiloGlobalHubAction("ctx_settings", "设置", Res.drawable.settings, onClick = onOpenSettings))
        }
    }
    RegisterGlobalHubActions(ownerKey = "main_tab_context", actions = actions)
}

/**
 * 统一的移动端/底部导航 Chrome：
 * 融合气泡按钮点击后，在底栏上方横向展开 Rhythm 播放条（工作区 + 脉搏条目可上下滑动切换），
 * 再次点击气泡或条内收起按钮回到单个悬浮气泡；完整菜单仍由中枢浮层承载。
 */
@Composable
internal fun PtiloBottomNavigationChrome(
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isPhone: Boolean,
    isSyncing: Boolean,
    activeDownloadCount: Int,
    workspaceManager: WorkspaceManager,
    pulseHubHost: PtiloPulseHubHost,
    globalHubController: PtiloGlobalHubController,
    onTabSelect: (PtiloTab) -> Unit,
    onRefreshCurrent: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenQuickReview: () -> Unit,
    onTriggerSync: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val nav = settings.navigation
    val dockProfile = settings.activeDockProfile
    val hubEnabled = nav.globalHubEnabled
    val miniBarEnabled = nav.pulseHubBottomMiniBarEnabled
    val showHubInOrBesideDock = hubEnabled && nav.globalHubAnchor != GlobalHubAnchor.TOP_BAR
    val isCompanionFab = nav.globalHubAnchor == GlobalHubAnchor.FLOATING_BESIDE_DOCK

    var fusedBarExpanded by rememberSaveable { mutableStateOf(false) }
    val fusedEntries = if (hubEnabled && miniBarEnabled) {
        buildFusedBarEntries(pulseHubHost, workspaceManager.workspaces)
    } else {
        emptyList()
    }
    LaunchedEffect(miniBarEnabled, fusedEntries.isEmpty()) {
        if (!miniBarEnabled || fusedEntries.isEmpty()) fusedBarExpanded = false
    }
    val showFusedBar = miniBarEnabled && fusedBarExpanded && fusedEntries.isNotEmpty() && !globalHubController.expanded

    RegisterMainTabHubActions(
        activeTab = activeTab,
        isSyncing = isSyncing,
        activeDownloadCount = activeDownloadCount,
        onRefreshCurrent = onRefreshCurrent,
        onOpenSearch = onOpenSearch,
        onOpenQuickReview = onOpenQuickReview,
        onTriggerSync = onTriggerSync,
        onOpenDownloads = onOpenDownloads,
        onOpenSettings = onOpenSettings
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AnimatedVisibility(
            visible = showFusedBar,
            enter = expandHorizontally(spring(dampingRatio = 0.8f, stiffness = 380f)) + fadeIn(),
            exit = shrinkHorizontally(spring(dampingRatio = 0.8f, stiffness = 380f)) + fadeOut()
        ) {
            PtiloRhythmFusedBubbleBar(
                entries = fusedEntries,
                registeredActions = globalHubController.activeContextActions,
                settings = settings,
                onOpenFullMenu = {
                    fusedBarExpanded = false
                    globalHubController.open()
                },
                onCollapse = { fusedBarExpanded = false },
                onActivateEntry = { entry ->
                    when (entry) {
                        is FusedBarEntry.WorkspaceBubble -> workspaceManager.selectWorkspace(entry.workspace.workspaceId)
                        is FusedBarEntry.Interrupt -> entry.card.onPrimaryAction()
                        is FusedBarEntry.PulseCard -> entry.card.onPrimaryAction()
                    }
                    fusedBarExpanded = false
                },
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        PtiloBottomDockBar(
            visibleTabs = visibleTabs,
            activeTab = activeTab,
            settings = settings,
            windowTier = windowTier,
            onTabSelect = onTabSelect,
            workspaceSlot = if (dockProfile.bubblesInBottomDock(isPhone) && workspaceManager.workspaces.isNotEmpty()) {
                { PtiloBottomBarWorkspaceChip(workspaceManager, settings) }
            } else null,
            globalHubSlot = if (showHubInOrBesideDock) {
                {
                    PtiloGlobalHubTriggerButton(
                        controller = globalHubController,
                        workspaceManager = workspaceManager,
                        settings = settings,
                        size = if (isCompanionFab) 56.dp else 46.dp,
                        elevatedCompanionFab = isCompanionFab,
                        badgeCountOverride = activeDownloadCount,
                        expandedOverride = globalHubController.expanded || fusedBarExpanded,
                        onClickOverride = {
                            when {
                                globalHubController.expanded -> globalHubController.dismiss()
                                miniBarEnabled && fusedEntries.isNotEmpty() -> fusedBarExpanded = !fusedBarExpanded
                                else -> globalHubController.open()
                            }
                        }
                    )
                }
            } else null,
            globalHubAnchor = nav.globalHubAnchor
        )
    }
}

/**
 * 全局上下文中枢浮层宿主：把工作区选择/关闭与布局切换收口到默认实现，
 * 让主屏幕只需提供控制器、设置与设置更新回调。
 */
@Composable
internal fun PtiloGlobalHubOverlayHost(
    controller: PtiloGlobalHubController,
    workspaceManager: WorkspaceManager,
    settings: PtiloSettings,
    collapsedTopBarActions: PtiloCollapsedTopBarActions?,
    topBarCollapsed: Boolean,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDiscoverFeed: () -> Unit
) {
    PtiloGlobalHubOverlay(
        controller = controller,
        workspaceManager = workspaceManager,
        settings = settings,
        collapsedTopBarActions = collapsedTopBarActions,
        topBarCollapsed = topBarCollapsed,
        onSelectWorkspace = { workspaceManager.selectWorkspace(it) },
        onDismissWorkspace = workspaceManager::dismissWorkspace,
        onOpenDiscoverFeed = onOpenDiscoverFeed,
        onChangeLayout = { layout ->
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(globalHubMenuLayout = layout)))
        }
    )
}
