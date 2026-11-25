package org.nsh07.pomodoro.ui.hub

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloBottomDockBar
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloTab
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
import org.nsh07.pomodoro.ui.bubblesInBottomDock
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
 * 为当前主 Tab 自动注册基础上下文动作，供全局快捷菜单按钮按页面自动切换内容。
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
 * 纯粹的底部导航 Chrome（与通知系统、脉搏轮播彻底解耦）：
 * 仅负责渲染底栏本身、工作区气泡入口以及可选的全局上下文按钮。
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
    val showHubInOrBesideDock = nav.globalHubEnabled && nav.globalHubAnchor != GlobalHubAnchor.TOP_BAR
    val isCompanionFab = nav.globalHubAnchor == GlobalHubAnchor.FLOATING_BESIDE_DOCK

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
                    badgeCountOverride = activeDownloadCount
                )
            }
        } else null,
        globalHubAnchor = nav.globalHubAnchor
    )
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
    if (!settings.navigation.globalHubEnabled && !controller.expanded) return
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
