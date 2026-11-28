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

private val PIXIV_ONLY_TABS: Set<PtiloTab> = setOf(
    PtiloTab.RECOMMEND,
    PtiloTab.DISCOVER,
    PtiloTab.RANKING,
    PtiloTab.FOLLOWING,
    PtiloTab.QUICK_REVIEW
)

/**
 * 按当前激活的工作空间（WorkspaceDefinition）过滤并排序主导航 Tab：
 * - 空间声明了 `visibleTabNames` 时严格按声明顺序渲染（如 BooruFlow -> 搜索/收藏库/下载/设置）；
 * - 否则沿用用户全局 `dockProfile`，若空间未绑定 Pixiv 则自动剔除 Pixiv 专属 Tab 并确保包含搜索入口。
 */
internal fun resolveWorkspaceVisibleTabs(
    dockProfile: DockProfile,
    workspace: WorkspaceDefinition
): List<PtiloTab> {
    val configured = workspace.navigation.visibleTabNames
        .mapNotNull { name -> PtiloTab.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }
        .distinct()
    if (configured.isNotEmpty()) return configured

    val base = dockProfile.visibleTabs()
    if (workspace.hasProvider(ProviderIds.PIXIV) || workspace.enabledInstanceIds().isEmpty()) {
        return base
    }
    val filtered = base.filterNot { it in PIXIV_ONLY_TABS }
    return if (PtiloTab.SEARCH in filtered) {
        filtered
    } else {
        listOf(PtiloTab.SEARCH) + filtered
    }
}

internal fun resolveWorkspaceHomeTab(
    workspace: WorkspaceDefinition,
    visibleTabs: List<PtiloTab>,
    fallback: PtiloTab
): PtiloTab {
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

    // 实时同步当前空间的激活 Tab，便于下次切回时无损恢复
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
                fallback = latestVisibleTabs.firstOrNull() ?: PtiloTab.SEARCH
            )
            latestOnSwitch(targetTab, activeWorkspace)
        }
        lastWorkspace = activeWorkspace
    }
}
