package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.workspace.ProviderIds
import org.ptilo.core.domain.workspace.WorkspaceDefinition
import org.ptilo.core.domain.workspace.WorkspacePresets

private val PIXIV_ONLY_TABS: Set<PtiloTab> = setOf(
    PtiloTab.RECOMMEND,
    PtiloTab.RANKING,
    PtiloTab.QUICK_REVIEW
)

/**
 * 按当前激活的工作空间（WorkspaceDefinition）过滤并排序主导航 Tab：
 * - 始终以用户在「导航与气泡」里配置的 [dockProfile.visibleTabs()] 为准，不再用内置空间的硬编码列表覆盖用户的开关与排序；
 * - 仅在纯 Booru 空间（未启用 Pixiv）时过滤掉 Pixiv 专属入口（推荐/排行/快速回顾）；
 * - 仅在过滤后为空时兜底返回 `[DISCOVER, SEARCH]`，避免底栏空白。
 */
internal fun resolveWorkspaceVisibleTabs(
    dockProfile: DockProfile,
    workspace: WorkspaceDefinition
): List<PtiloTab> {
    val base = dockProfile.visibleTabs()
    val hasPixiv = workspace.hasProvider(ProviderIds.PIXIV) || workspace.enabledInstanceIds().isEmpty()
    val scopedBase = if (hasPixiv) base else base.filterNot { it in PIXIV_ONLY_TABS }

    if (!workspace.builtIn && workspace.navigation.visibleTabNames.isNotEmpty()) {
        val allowed = workspace.navigation.visibleTabNames
            .mapNotNull { name -> PtiloTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
            .distinct()
        if (allowed.isNotEmpty()) {
            val intersected = scopedBase.filter { it in allowed }
            return intersected.ifEmpty { allowed }
        }
    }

    if (hasPixiv) {
        return scopedBase
    }
    return scopedBase.ifEmpty { listOf(PtiloTab.DISCOVER, PtiloTab.SEARCH) }
}

internal fun resolveWorkspaceHomeTab(
    workspace: WorkspaceDefinition,
    visibleTabs: List<PtiloTab>,
    fallback: PtiloTab
): PtiloTab {
    if (workspace.id == WorkspacePresets.ID_BOORUFLOW &&
        workspace.navigation.homeTabName.equals("SEARCH", ignoreCase = true) &&
        PtiloTab.DISCOVER in visibleTabs
    ) {
        return PtiloTab.DISCOVER
    }
    val declared = PtiloTab.entries.firstOrNull {
        it.name.equals(workspace.navigation.homeTabName, ignoreCase = true)
    }
    if (declared != null && (declared in visibleTabs || workspace.hasProvider(ProviderIds.PIXIV))) {
        return declared
    }
    return visibleTabs.firstOrNull() ?: fallback
}

/**
 * 监听全局工作空间切换并无损保存/恢复各空间独立 Tab 状态：
 * - 切出空间前记录当前 `activeTab`；
 * - 切入新空间时优先恢复该空间上次停留的 Tab，首次进入则切至该空间的 `homeTabName`；
 * - 同时确保当前 Tab 合法（例如切入纯 Booru 空间时自动离开 Pixiv 专属页面）。
 */
@Composable
internal fun PtiloWorkspaceSwitchEffect(
    activeWorkspace: WorkspaceDefinition,
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    onSwitchTab: (PtiloTab, WorkspaceDefinition) -> Unit
) {
    val stateStore = LocalPtiloWorkspaceStateStore.current
    val latestTab by rememberUpdatedState(activeTab)
    val latestVisibleTabs by rememberUpdatedState(visibleTabs)
    val latestOnSwitch by rememberUpdatedState(onSwitchTab)

    var lastWorkspace by remember { mutableStateOf<WorkspaceDefinition?>(null) }

    LaunchedEffect(activeWorkspace.id, activeTab) {
        stateStore.updateSession(activeWorkspace) { it.copy(activeTabName = activeTab.name) }
    }

    LaunchedEffect(activeWorkspace.id) {
        val prev = lastWorkspace
        if (prev != null && prev.id != activeWorkspace.id) {
            stateStore.updateSession(prev) { it.copy(activeTabName = latestTab.name) }
            val savedTabName = stateStore.snapshotFor(activeWorkspace).activeTabName
            val restoredTab = savedTabName?.let { name ->
                PtiloTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }?.takeIf { candidate ->
                candidate in latestVisibleTabs || activeWorkspace.hasProvider(ProviderIds.PIXIV)
            }
            val targetTab = restoredTab ?: resolveWorkspaceHomeTab(
                workspace = activeWorkspace,
                visibleTabs = latestVisibleTabs,
                fallback = latestVisibleTabs.firstOrNull() ?: PtiloTab.DISCOVER
            )
            latestOnSwitch(targetTab, activeWorkspace)
        }
        lastWorkspace = activeWorkspace
    }
}
