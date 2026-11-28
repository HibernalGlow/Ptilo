package org.nsh07.pomodoro.ui

import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.nsh07.pomodoro.ui.workspace.BubbleBarVisualState
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings

/**
 * 结构化返回行为解析器：
 * 遵循结构化导航（Structured Navigation）原则，从最深层（最前台）激活的 UI 声明自上而下匹配返回行为。
 * 解决气泡与多层模态并存时，返回按钮越级、跳栈或与系统手势脱节的问题。
 */
internal fun resolveStructuralBackAction(
    hasReader: Boolean,
    onCloseReader: () -> Unit,
    hasViewer: Boolean,
    onCloseViewer: () -> Unit,
    isWorkspaceFocused: Boolean,
    workspaceManager: WorkspaceManager,
    isBubbleBarExpanded: Boolean,
    onCollapseBubbleBar: () -> Unit,
    hasModalDetail: Boolean,
    onCloseModalDetail: () -> Unit,
    hasActiveModalDialog: Boolean,
    onCloseActiveModalDialog: () -> Unit,
    isInMeSub: Boolean,
    onPopMeSub: () -> Unit,
    isInQuickTopBarPage: Boolean,
    hasNestedSubPage: Boolean,
    onPopQuickTopBarPage: () -> Unit,
    confirmExitEnabled: Boolean,
    onRequestExitConfirm: () -> Unit
): (() -> Unit)? = when {
    hasReader -> onCloseReader
    hasViewer -> onCloseViewer
    hasActiveModalDialog -> onCloseActiveModalDialog
    isBubbleBarExpanded -> onCollapseBubbleBar
    isWorkspaceFocused -> ({ workspaceManager.navigateBackInWorkspace() })
    hasModalDetail -> onCloseModalDetail
    isInMeSub -> onPopMeSub
    isInQuickTopBarPage && !hasNestedSubPage -> onPopQuickTopBarPage
    confirmExitEnabled -> onRequestExitConfirm
    else -> null
}

internal fun isQuickTopBarTab(activeTab: PtiloTab, visibleTabs: List<PtiloTab>): Boolean =
    (activeTab == PtiloTab.SEARCH ||
        activeTab == PtiloTab.QUICK_REVIEW ||
        activeTab == PtiloTab.DOWNLOADS ||
        activeTab == PtiloTab.SETTINGS) &&
        activeTab !in visibleTabs

/**
 * 判断顶部栏是否应当展示返回按钮：
 * 处于任何非根级空闲状态（有全屏查看器、前台气泡、模态详情、模态弹窗、子页面）时均展示返回按钮，
 * 确保移动端触控与桌面端交互均有明确、一致的逐级回退路径。
 */
internal fun shouldShowTopBarBackButton(
    isInMeSub: Boolean,
    isInQuickTopBarPage: Boolean,
    isWorkspaceFocused: Boolean,
    hasModalDetail: Boolean,
    hasViewer: Boolean,
    hasActiveModalDialog: Boolean
): Boolean = isInMeSub || isInQuickTopBarPage || isWorkspaceFocused || hasModalDetail || hasViewer || hasActiveModalDialog

/**
 * 解析顶部栏在非根级状态下应呈现的标题：
 * - 前台工作区聚焦时展示工作区名称（如画师昵称、搜索、快捷审稿等）；
 * - 模态详情展示时呈现“作品详情”；
 * - 子页面展示时呈现子页面标题。
 */
internal fun resolveTopBarSubPageTitle(
    strings: PtiloStrings,
    activeTab: PtiloTab,
    meSubDest: MeSubDestination,
    isInMeSub: Boolean,
    isInQuickTopBarPage: Boolean,
    isWorkspaceFocused: Boolean,
    activeWorkspaceName: String?,
    hasModalDetail: Boolean
): String? = when {
    isWorkspaceFocused && !activeWorkspaceName.isNullOrBlank() -> activeWorkspaceName
    hasModalDetail -> "作品详情"
    isInMeSub -> meSubDest.title
    isInQuickTopBarPage -> activeTab.label(strings)
    else -> null
}

/**
 * 汇总模态弹窗状态，提供统一的激活检测与回退关闭：
 */
internal class PtiloModalOverlaysState(
    val authDialog: Boolean,
    val dismissAuthDialog: () -> Unit,
    val personalProfile: Boolean,
    val dismissPersonalProfile: () -> Unit,
    val followingUsers: Boolean,
    val dismissFollowingUsers: () -> Unit,
    val cardCustomize: Boolean,
    val dismissCardCustomize: () -> Unit,
    val dockCustomize: Boolean,
    val dismissDockCustomize: () -> Unit,
    val seriesTarget: Pair<Long, String>?,
    val dismissSeriesTarget: () -> Unit,
    val artistTarget: Pair<Long, String>?,
    val dismissArtistTarget: () -> Unit
) {
    val hasActiveDialog: Boolean
        get() = authDialog || personalProfile || followingUsers || cardCustomize || dockCustomize || seriesTarget != null || artistTarget != null

    fun dismissTopmost(): Boolean = when {
        artistTarget != null -> { dismissArtistTarget(); true }
        seriesTarget != null -> { dismissSeriesTarget(); true }
        cardCustomize -> { dismissCardCustomize(); true }
        dockCustomize -> { dismissDockCustomize(); true }
        personalProfile -> { dismissPersonalProfile(); true }
        followingUsers -> { dismissFollowingUsers(); true }
        authDialog -> { dismissAuthDialog(); true }
        else -> false
    }
}

/**
 * 顶部栏导航状态封装：
 * 提供结构化计算后的返回按钮展示、标题以及点击回调。
 */
internal data class PtiloTopBarNavigationState(
    val showBackButton: Boolean,
    val subPageTitle: String?,
    val onBack: () -> Unit,
    val hasHigherPriorityOverlay: Boolean = false
)

internal fun resolvePtiloTopBarNavigationState(
    strings: PtiloStrings,
    activeTab: PtiloTab,
    visibleTabs: List<PtiloTab>,
    meSubDest: MeSubDestination,
    quickBackTab: PtiloTab,
    settings: PtiloSettings,
    settingsHasSubPage: Boolean,
    workspaceManager: WorkspaceManager,
    hasReader: Boolean,
    onCloseReader: () -> Unit,
    hasViewer: Boolean,
    onCloseViewer: () -> Unit,
    showIllustDetail: Boolean,
    selectedNovel: NovelSummaryDto?,
    onClearSelectedIllust: () -> Unit,
    onClearSelectedNovel: () -> Unit,
    modalOverlays: PtiloModalOverlaysState,
    topBarToolsExpanded: Boolean,
    onCollapseTopBarTools: () -> Unit,
    onRequestExitConfirm: () -> Unit,
    onPopMeSub: () -> Unit,
    onPopQuickTopBarPage: () -> Unit
): PtiloTopBarNavigationState {
    val isInMeSub = activeTab == PtiloTab.ME && meSubDest != MeSubDestination.ROOT
    val isInQuickTopBarPage = isQuickTopBarTab(activeTab, visibleTabs)
    val hasModalDetail = showIllustDetail || selectedNovel != null
    val isBubbleBarExpanded = workspaceManager.barState == BubbleBarVisualState.EXPANDED || topBarToolsExpanded
    val hasHigherPriorityOverlay = hasReader ||
        hasViewer ||
        workspaceManager.isWorkspaceFocused ||
        isBubbleBarExpanded ||
        hasModalDetail ||
        modalOverlays.hasActiveDialog

    val closeModalDetail: () -> Unit = {
        if (showIllustDetail) onClearSelectedIllust()
        if (selectedNovel != null) onClearSelectedNovel()
    }

    val action = resolveStructuralBackAction(
        hasReader = hasReader,
        onCloseReader = onCloseReader,
        hasViewer = hasViewer,
        onCloseViewer = onCloseViewer,
        isWorkspaceFocused = workspaceManager.isWorkspaceFocused,
        workspaceManager = workspaceManager,
        isBubbleBarExpanded = isBubbleBarExpanded,
        onCollapseBubbleBar = {
            workspaceManager.setBarState(BubbleBarVisualState.COLLAPSED)
            onCollapseTopBarTools()
        },
        hasModalDetail = hasModalDetail,
        onCloseModalDetail = closeModalDetail,
        hasActiveModalDialog = modalOverlays.hasActiveDialog,
        onCloseActiveModalDialog = { modalOverlays.dismissTopmost() },
        isInMeSub = isInMeSub,
        onPopMeSub = onPopMeSub,
        isInQuickTopBarPage = isInQuickTopBarPage,
        hasNestedSubPage = settingsHasSubPage,
        onPopQuickTopBarPage = onPopQuickTopBarPage,
        confirmExitEnabled = settings.confirmExitEnabled,
        onRequestExitConfirm = onRequestExitConfirm
    )

    val showBack = shouldShowTopBarBackButton(
        isInMeSub = isInMeSub,
        isInQuickTopBarPage = isInQuickTopBarPage,
        isWorkspaceFocused = workspaceManager.isWorkspaceFocused,
        hasModalDetail = hasModalDetail,
        hasViewer = hasViewer,
        hasActiveModalDialog = modalOverlays.hasActiveDialog
    )

    val title = resolveTopBarSubPageTitle(
        strings = strings,
        activeTab = activeTab,
        meSubDest = meSubDest,
        isInMeSub = isInMeSub,
        isInQuickTopBarPage = isInQuickTopBarPage,
        isWorkspaceFocused = workspaceManager.isWorkspaceFocused,
        activeWorkspaceName = workspaceManager.activeWorkspace?.displayTitle,
        hasModalDetail = hasModalDetail
    )

    return PtiloTopBarNavigationState(
        showBackButton = showBack,
        subPageTitle = title,
        onBack = { action?.invoke() },
        hasHigherPriorityOverlay = hasHigherPriorityOverlay
    )
}

/**
 * 将常规全屏页面转为独立气泡宿主（搜索/设置）：
 */
internal fun popOutTabToBubble(
    workspaceManager: WorkspaceManager,
    kind: org.nsh07.pomodoro.ui.workspace.SpecialPanelKind,
    currentTab: PtiloTab,
    visibleTabs: List<PtiloTab>,
    quickBackTab: PtiloTab,
    onRestoreTab: () -> Unit
) {
    workspaceManager.openSpecialPanel(kind, singleInstance = true)
    if (currentTab !in visibleTabs && quickBackTab != currentTab) {
        onRestoreTab()
    }
}

/**
 * 响应已下载任务点击，打开对应插画/小说详情并异步拉取完整元数据：
 */
internal fun openDownloadedWorkTask(
    task: org.ptilo.core.contracts.DownloadTaskDto,
    novelNavigation: NovelNavigation,
    pixivUseCases: org.ptilo.core.application.PixivUseCases,
    scope: kotlinx.coroutines.CoroutineScope,
    onSelectIllust: (IllustSummaryDto) -> Unit
) {
    if (task.workType.equals("novel", ignoreCase = true)) {
        novelNavigation.selectNovel(task.toNovelFeedEntry().novel)
        scope.launch { pixivUseCases.getNovelDetail(task.workId).data?.let { novelNavigation.selectNovel(it) } }
    } else {
        onSelectIllust(task.toIllustSummary())
        scope.launch { pixivUseCases.getIllustrationInfo(task.workId).data?.let { onSelectIllust(it) } }
    }
}
