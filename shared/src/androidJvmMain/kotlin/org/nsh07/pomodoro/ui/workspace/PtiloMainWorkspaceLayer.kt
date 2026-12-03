package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloMobileTopBarScrollState
import org.nsh07.pomodoro.ui.PtiloPredictiveBackContainer
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.quickreview.QuickReviewWorkspaceSession
import org.nsh07.pomodoro.ui.reader.PtiloNovelReader
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

/**
 * 气泡保活容器：
 * - [visible] == true 时正常测量、绘制并响应交互；
 * - [visible] == false 时保留在 Compose 组合树中（协程加载、remember 状态、列表缓存与滚动状态均不断开），
 *   但跳过测量/布局/绘制，避免后台气泡产生渲染开销或拦截点击与焦点。
 */
@Composable
internal fun PtiloKeepAliveWorkspaceSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .zIndex(if (visible) 22f else -1f)
            .layout { measurable, constraints ->
                if (!visible) {
                    layout(0, 0) {}
                } else {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            }
    ) {
        content()
    }
}

@Composable
internal fun PtiloMainWorkspaceLayer(
    manager: WorkspaceManager,
    accountId: Long?,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    isPhone: Boolean,
    windowTier: PtiloWindowTier,
    hasSideRail: Boolean,
    hideBubbleBar: Boolean,
    suppressPhoneFloatingBubble: Boolean = false,
    collapsedTopBarActions: PtiloCollapsedTopBarActions? = null,
    mobileTopBarScrollState: PtiloMobileTopBarScrollState? = null,
    topBarToolsExpanded: Boolean = false,
    onTopBarToolsExpandedChange: (Boolean) -> Unit = {},
    backHandlerEnabled: Boolean = true,
    specialPanelSlots: SpecialPanelContentSlots? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onShowMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit
) {
    LaunchedEffect(manager.lastWakeupMessage) {
        manager.lastWakeupMessage?.let { msg ->
            onShowMessage(msg)
            manager.consumeWakeupMessage()
        }
    }

    val activeWs = manager.activeWorkspace
    // 所有未休眠（!dormant）的气泡都保持挂载，允许在后台继续加载并在切换时完整保留状态与缓存；
    // 当占用过高触发回收后，dormant 置为 true，对应气泡退出组合以释放内存与缓存。
    val liveWorkspaces = manager.workspaces.filterNot { it.dormant }
    liveWorkspaces.forEach { ws ->
        key(ws.workspaceId) {
            val isForeground = manager.isWorkspaceFocused && manager.selectedWorkspaceId == ws.workspaceId
            var settingsSubPageActive by remember(ws.workspaceId) { mutableStateOf(false) }
            CompositionLocalProvider(
                LocalWorkspaceActive provides isForeground,
                LocalWorkspaceWindowMode provides manager.windowMode,
                LocalToggleWorkspaceFloating provides { manager.toggleFloatingMode() }
            ) {
                PtiloKeepAliveWorkspaceSlot(
                    visible = isForeground,
                    modifier = Modifier.fillMaxSize()
                ) {
                    val specialPanelHandlesDetailBack = ws.kind == WorkspaceKind.SPECIAL_PANEL && ws.hasOpenLocalDetail
                    PtiloPredictiveBackContainer(
                        enabled = backHandlerEnabled &&
                            isForeground &&
                            !(ws.specialPanelKind == SpecialPanelKind.SETTINGS && settingsSubPageActive) &&
                            !specialPanelHandlesDetailBack,
                        predictiveEnabled = settings.predictiveBackEnabled,
                        // 详情是气泡内部的一层：先关详情回到气泡页，再按一次才收起回 Feed。
                        onBack = { manager.navigateBackInWorkspace() },
                        showDestinationScrim = manager.windowMode != WorkspaceWindowMode.FLOATING && (ws.kind != WorkspaceKind.NOVEL || isPhone),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        PtiloWorkspaceFloatingStage(
                            manager = manager,
                            settings = settings,
                            isPhone = isPhone
                        ) {
                            if (ws.kind == WorkspaceKind.SPECIAL_PANEL) {
                                PtiloSpecialPanelHost(
                                    workspace = ws,
                                    manager = manager,
                                    accountId = accountId,
                                    settings = settings,
                                    pixivUseCases = pixivUseCases,
                                    isPhone = isPhone,
                                    windowTier = windowTier,
                                    reviewSession = if (ws.specialPanelKind == SpecialPanelKind.QUICK_REVIEW) {
                                        manager.reviewSessions[ws.workspaceId]
                                            ?.takeIf { it.belongsTo(accountId, ws.recallSessionRequest) }
                                            ?: QuickReviewWorkspaceSession(accountId, ws.recallSessionRequest, persistContext = true).also {
                                                manager.reviewSessions[ws.workspaceId] = it
                                            }
                                    } else null,
                                    bottomPadding = 16.dp,
                                    specialPanelSlots = specialPanelSlots,
                                    onSettingsSubPageActiveChange = { settingsSubPageActive = it },
                                    onQuickDownload = onQuickDownload,
                                    onShowMessage = { if (isForeground) onShowMessage(it) },
                                    onUpdateSettings = onUpdateSettings,
                                    onOpenSeries = onOpenSeries,
                                    onOpenViewer = onOpenViewer,
                                    onSearchTag = onSearchTag,
                                    onRequireAuth = onRequireAuth
                                )
                            } else if (ws.kind == WorkspaceKind.NOVEL) {
                                val inFloatingStage = manager.windowMode == WorkspaceWindowMode.FLOATING
                                val useOuterFrame = !isPhone && !inFloatingStage
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (useOuterFrame) {
                                                Modifier
                                                    .background(Color.Black.copy(alpha = 0.22f))
                                                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                                        manager.navigateBackInWorkspace()
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = if (useOuterFrame) shapes.extraLarge else RoundedCornerShape(0.dp),
                                        color = colorScheme.surface,
                                        tonalElevation = if (useOuterFrame) 4.dp else 0.dp,
                                        shadowElevation = if (useOuterFrame) 12.dp else 0.dp,
                                        border = if (useOuterFrame) BorderStroke(1.dp, colorScheme.outlineVariant) else null,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                                    ) {
                                        PtiloNovelReader(
                                            pixivUseCases = pixivUseCases,
                                            novelId = ws.novelId,
                                            accountId = ws.novelAccountId,
                                            settings = settings,
                                            onClose = { manager.navigateBackInWorkspace() },
                                            onPinToBubble = {
                                                manager.pinWorkspaceAsBubble(ws.workspaceId)
                                                onShowMessage("已将《${ws.displayTitle}》收起到气泡栏")
                                            },
                                            onDismiss = { manager.dismissWorkspace(ws.workspaceId) },
                                            onShowMessage = { if (isForeground) onShowMessage(it) },
                                            initialMarkerPage = ws.novelMarkerPage,
                                            onProgressChanged = { pct ->
                                                manager.updateNovelProgress(ws.novelId, ws.novelAccountId, pct)
                                            },
                                            onLoadedMeta = { loadedTitle ->
                                                manager.updateNovelMeta(ws.novelId, ws.novelAccountId, loadedTitle)
                                            },
                                            onUsageChanged = { estimatedBytes, isLoading ->
                                                manager.reportWorkspaceUsage(
                                                    workspaceId = ws.workspaceId,
                                                    estimatedBytes = estimatedBytes,
                                                    isLoading = isLoading
                                                )
                                            }
                                        )
                                    }
                                }
                            } else if (ws.kind == WorkspaceKind.NOVEL_SERIES) {
                                PtiloNovelSeriesWorkspaceHost(
                                    workspace = ws,
                                    manager = manager,
                                    settings = settings,
                                    pixivUseCases = pixivUseCases,
                                    isPhone = isPhone,
                                    bottomPadding = 16.dp,
                                    onUpdateSettings = onUpdateSettings,
                                    onSearchTag = onSearchTag,
                                    onShowMessage = { if (isForeground) onShowMessage(it) },
                                    onRequireAuth = onRequireAuth
                                )
                            } else {
                                PtiloArtistWorkspaceHost(
                                    workspace = ws,
                                    manager = manager,
                                    settings = settings,
                                    pixivUseCases = pixivUseCases,
                                    downloadUseCases = downloadUseCases,
                                    isPhone = isPhone,
                                    bottomPadding = 16.dp,
                                    onUpdateSettings = onUpdateSettings,
                                    onOpenSeries = onOpenSeries,
                                    onOpenViewer = onOpenViewer,
                                    onSearchTag = onSearchTag,
                                    onShowMessage = { if (isForeground) onShowMessage(it) },
                                    onRequireAuth = onRequireAuth
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val isFloatingStage = manager.isWorkspaceFocused && manager.windowMode == WorkspaceWindowMode.FLOATING
    val panelHostsBubble = manager.isWorkspaceFocused &&
        activeWs?.kind == WorkspaceKind.SPECIAL_PANEL &&
        activeWs.specialPanelKind in setOf(
            SpecialPanelKind.QUICK_REVIEW,
            SpecialPanelKind.SEARCH,
            SpecialPanelKind.LOCAL_RANKING
        )
    val topBarCollapsed = mobileTopBarScrollState?.isCollapsed ?: (collapsedTopBarActions != null)
    LaunchedEffect(topBarCollapsed) {
        if (!topBarCollapsed && topBarToolsExpanded) onTopBarToolsExpandedChange(false)
    }
    val hasCollapsedTools = isPhone && topBarCollapsed && collapsedTopBarActions != null && collapsedTopBarActions.hasAnyTool
    if (!hideBubbleBar && !isFloatingStage && (manager.workspaces.isNotEmpty() || hasCollapsedTools)) {
        PtiloWorkspaceBubbleBarOverlay(
            manager = manager,
            settings = settings,
            windowTier = windowTier,
            hasSideRail = hasSideRail,
            hideCollapsedPhoneBubble = panelHostsBubble || suppressPhoneFloatingBubble,
            collapsedTopBarActions = collapsedTopBarActions,
            topBarCollapsed = topBarCollapsed,
            topBarToolsExpanded = topBarToolsExpanded,
            onTopBarToolsExpandedChange = onTopBarToolsExpandedChange,
            onSelectWorkspace = { wsId ->
                manager.selectWorkspace(wsId, collapseBar = isPhone || hasSideRail)
            },
            onDismissWorkspace = { wsId ->
                manager.dismissWorkspace(wsId)
            },
            onOpenDiscoverFeed = {
                manager.collapseToFeed()
            }
        )
    }
}
