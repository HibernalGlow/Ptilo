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
 * - 发现页（DISCOVER）与动态页（FOLLOWING）现已支持多图源，BooruFlow 空间同样保留类 Pixiv 的发现/动态/搜索主体验；
 * - 对旧配置里 BooruFlow 仍只保存了 SEARCH/LIBRARY/DOWNLOADS/SETTINGS 的情况自动平滑补齐 DISCOVER 与 FOLLOWING。
 */
internal fun resolveWorkspaceVisibleTabs(
    dockProfile: DockProfile,
    workspace: WorkspaceDefinition
): List<PtiloTab> {
    val configured = workspace.navigation.visibleTabNames
        .mapNotNull { name -> PtiloTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
        .distinct()
    if (configured.isNotEmpty()) {
        if (workspace.id == WorkspacePresets.ID_BOORUFLOW && PtiloTab.DISCOVER !in configured) {
            return (listOf(PtiloTab.DISCOVER, PtiloTab.FOLLOWING) + configured).distinct()
        }
        return configured
    }

    val base = dockProfile.visibleTabs()
    if (workspace.hasProvider(ProviderIds.PIXIV) || workspace.enabledInstanceIds().isEmpty()) {
        return base
    }
    val filtered = base.filterNot { it in PIXIV_ONLY_TABS }
    val withDiscover = if (PtiloTab.DISCOVER in filtered) filtered else listOf(PtiloTab.DISCOVER) + filtered
    return if (PtiloTab.SEARCH in withDiscover) withDiscover else withDiscover + PtiloTab.SEARCH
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
