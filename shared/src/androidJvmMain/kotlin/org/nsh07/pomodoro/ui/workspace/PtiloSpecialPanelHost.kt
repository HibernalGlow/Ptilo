package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.DetailInspectorHost
import org.nsh07.pomodoro.ui.PtiloDetailOverlays
import org.nsh07.pomodoro.ui.PtiloPlatformBackHandler
import org.nsh07.pomodoro.ui.PtiloPredictiveBackContainer
import org.nsh07.pomodoro.ui.PtiloKeepAliveDetailSlot
import org.nsh07.pomodoro.ui.resolveKeepAliveSpecialDetails
import org.nsh07.pomodoro.ui.specialPanelDetailKey
import org.nsh07.pomodoro.ui.PtiloDockedDetailRow
import org.nsh07.pomodoro.ui.PtiloQuickReviewRoute
import org.nsh07.pomodoro.ui.PtiloRecommendedArtistsContent
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.quickreview.QuickReviewWorkspaceSession
import org.nsh07.pomodoro.ui.resolveDetailLayout
import org.nsh07.pomodoro.ui.shouldShowQuickReviewBottomBarBubble
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings

/**
 * 第三种气泡（特殊界面气泡）宿主容器：
 * 与画师工作区气泡、小说阅读气泡采用同一层级的悬浮圆角容器逻辑，
 * 支持随时收起回主信息流、切换悬浮台并保留内部状态与进度。
 *
 * 推荐画师 / 快速回顾 / 搜索 / 本地热度榜均拥有本地详情侧栏，不占用主界面侧栏。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSpecialPanelHost(
    workspace: ArtistWorkspace,
    manager: WorkspaceManager,
    accountId: Long?,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    isPhone: Boolean,
    windowTier: PtiloWindowTier,
    reviewSession: QuickReviewWorkspaceSession?,
    bottomPadding: Dp,
    specialPanelSlots: SpecialPanelContentSlots? = null,
    onSettingsSubPageActiveChange: (Boolean) -> Unit = {},
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onShowMessage: (String?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onOpenSeries: (Long, String) -> Unit = { _, _ -> },
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit = { _, _, _ -> },
    onSearchTag: (String) -> Unit = {},
    onRequireAuth: () -> Unit = {}
) {
    val panelWork = workspace.specialPanelWork
    val panelNovel = workspace.specialPanelNovel
    val hasDetail = workspace.hasOpenLocalDetail
    val novelNavigation = LocalNovelNavigation.current
    val localNavigation = novelNavigation?.withSelection { novel ->
        manager.openSpecialPanelNovel(workspace.workspaceId, novel)
    }
    if (workspace.specialPanelKind != SpecialPanelKind.SEARCH) {
        LaunchedEffect(workspace.workspaceId, workspace.recommendedSeedUsers.size, hasDetail) {
            manager.reportWorkspaceUsage(
                workspaceId = workspace.workspaceId,
                estimatedBytes = estimateSpecialPanelBytes(
                    itemCount = workspace.recommendedSeedUsers.size,
                    hasDetailOpen = hasDetail
                ),
                itemCount = workspace.recommendedSeedUsers.size,
                isLoading = false
            )
        }
    }
    val artworkDetail = workspace.detailSettings(settings.artworkDetail)
    val layout = artworkDetail.resolveDetailLayout(isPhone).takeIf { hasDetail }
    val motion = motionScheme
    val localPresentation = WorkspacePresentationState(
        artworkDetail.detailPresentationStyle, artworkDetail.detailSidebarSide, artworkDetail.detailSidebarPinned
    )
    val closeDetail = { manager.closeSpecialPanelWork(workspace.workspaceId) }

    fun changePresentation(style: DetailPresentationStyle, side: DetailSidebarSide, pinned: Boolean) {
        manager.updatePresentation(workspace.workspaceId, style, side, pinned)
    }

    @Composable
    fun renderPanelDetail(style: DetailPresentationStyle, isWideOverlay: Boolean, padding: Dp) {
        if (!hasDetail) return
        val liveDetails = remember(workspace.specialPanelDetailHistory, workspace.specialPanelDetail) {
            resolveKeepAliveSpecialDetails(workspace)
        }
        val activeKey = workspace.specialPanelDetail?.let(::specialPanelDetailKey)
        val slotModifier = if (style == DetailPresentationStyle.SIDE_PANEL) Modifier else Modifier.fillMaxSize()
        val spotlightContext = when (workspace.specialPanelKind) {
            SpecialPanelKind.RECOMMENDED_ARTISTS -> DetailSpotlightContext.RECOMMENDED_ARTISTS
            SpecialPanelKind.SEARCH, SpecialPanelKind.LOCAL_RANKING -> DetailSpotlightContext.SEARCH
            else -> DetailSpotlightContext.QUICK_REVIEW
        }
        Box(modifier = slotModifier) {
            liveDetails.forEach { detail ->
                val detailKey = specialPanelDetailKey(detail)
                key(detailKey) {
                    val entryIllust = (detail as? SpecialPanelDetail.Illust)?.work
                    val entryArtwork = (detail as? SpecialPanelDetail.Illust)?.item
                    val entryNovel = (detail as? SpecialPanelDetail.Novel)?.work
                    PtiloKeepAliveDetailSlot(visible = detailKey == activeKey, modifier = slotModifier) {
                        DetailInspectorHost(
                            illust = entryIllust,
                            artworkItem = entryArtwork,
                            novel = entryNovel,
                            settings = settings.copy(artworkDetail = artworkDetail),
                            pixivUseCases = pixivUseCases,
                            presentationStyle = style,
                            isPhone = isPhone,
                            isWideOverlay = isWideOverlay,
                            bottomPadding = padding,
                            onChangeStyle = { nextStyle, nextSide ->
                                changePresentation(nextStyle, nextSide, artworkDetail.detailSidebarPinned)
                            },
                            onToggleSidebarPinned = { pinned ->
                                changePresentation(artworkDetail.detailPresentationStyle, artworkDetail.detailSidebarSide, pinned)
                            },
                            onChangeSidebarWidth = { width -> manager.updateSidebarWidth(workspace.workspaceId, width) },
                            onUpdateSettings = { onUpdateSettings(it.withSharedDetailLayout(settings)) },
                            onClose = closeDetail,
                            onOpenArtist = { target ->
                                if (target.authorId > 0L) {
                                    manager.openArtist(
                                        artistId = target.authorId,
                                        artistName = target.authorName,
                                        defaultPresentation = localPresentation
                                    )
                                }
                            },
                            onOpenAuthor = { authorRef ->
                                manager.openArtist(
                                    authorRef = authorRef,
                                    defaultPresentation = localPresentation
                                )
                            },
                            onOpenSeries = onOpenSeries,
                            onSelectRelated = { related -> manager.openSpecialPanelWork(workspace.workspaceId, related, pushHistory = true) },
                            onSelectRelatedArtwork = { relatedItem -> manager.openSpecialPanelArtwork(workspace.workspaceId, relatedItem, pushHistory = true) },
                            onOpenViewer = onOpenViewer,
                            onTagClick = { tag -> onSearchTag(tag) },
                            onNovelTagClick = { tag -> novelNavigation?.search?.invoke(tag) },
                            onOpenNovelAuthor = { id, name ->
                                if (id > 0L) manager.openArtist(id, name, defaultPresentation = localPresentation)
                            },
                            onStartReadingNovel = { novel ->
                                manager.openNovel(novel.id, novel.title, novel.coverUrl, accountId = accountId)
                            },
                            onPinNovelBubble = { novel ->
                                manager.openNovel(novel.id, novel.title, novel.coverUrl, accountId = accountId, focus = false)
                                onShowMessage("已将《${novel.title.ifBlank { "小说 #${novel.id}" }}》挂入气泡栏")
                            },
                            onSelectRelatedNovel = { related ->
                                manager.openSpecialPanelNovel(workspace.workspaceId, related, pushHistory = true)
                            },
                            onNovelBookmarkUpdated = { novel ->
                                manager.openSpecialPanelNovel(workspace.workspaceId, novel, preserveHistory = true)
                                novelNavigation?.updateBookmark(novel)
                            },
                            onBookmarkUpdated = { toggled -> manager.openSpecialPanelWork(workspace.workspaceId, toggled, preserveHistory = true) },
                            onDownloadRequested = onQuickDownload,
                            onMessage = onShowMessage,
                            onRequireAuth = onRequireAuth,
                            onCollapsePlaceholder = closeDetail,
                            spotlightContext = spotlightContext
                        )
                    }
                }
            }
        }
    }

    val inFloatingStage = LocalWorkspaceWindowMode.current == WorkspaceWindowMode.FLOATING
    val useOuterFrame = !isPhone && !inFloatingStage
    val profile = settings.activeDockProfile
    val hasWorkspaces = manager.workspaces.isNotEmpty()
    val sharedBottomBubbleSlot: (@Composable () -> Unit)? = if (
        hasWorkspaces && (isPhone || profile.workspaceBubblesInBottomDock)
    ) {
        { PtiloBottomBarWorkspaceChip(manager = manager, settings = settings) }
    } else null
    // 手机端气泡已放在面板标题栏时，回顾底栏不再重复渲染同一个气泡入口。
    val quickReviewBottomBubbleSlot = sharedBottomBubbleSlot?.takeIf {
        shouldShowQuickReviewBottomBarBubble(hasWorkspaces, isPhone, profile)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(18f)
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
            Box(modifier = Modifier.fillMaxSize()) {
                PtiloDockedDetailRow(
                    layout = layout,
                    motion = motion,
                    detail = { renderPanelDetail(DetailPresentationStyle.SIDE_PANEL, false, bottomPadding) },
                ) { contentModifier ->
                    Column(
                        modifier = contentModifier
                            .then(if (isPhone && !inFloatingStage) Modifier.statusBarsPadding() else Modifier)
                    ) {
                        when (workspace.specialPanelKind) {
                            SpecialPanelKind.RECOMMENDED_ARTISTS -> {
                                PtiloRecommendedArtistsContent(
                                    pixiv = pixivUseCases,
                                    settings = settings,
                                    seedUsers = workspace.recommendedSeedUsers,
                                    seedCursor = workspace.recommendedSeedCursor,
                                    selectedId = panelWork?.id,
                                    onSelectIllust = { illust ->
                                        manager.openSpecialPanelWork(workspace.workspaceId, illust)
                                    },
                                    onQuickDownload = onQuickDownload,
                                    onOpenArtist = { id, name ->
                                        manager.openArtist(id, name)
                                    },
                                    onOpenRecall = { request ->
                                        if (novelNavigation != null) novelNavigation.openRecall(request)
                                        else manager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW, recallSessionRequest = request)
                                    },
                                    onMinimize = { manager.collapseToFeed() },
                                    onDismiss = { manager.dismissWorkspace(workspace.workspaceId) }
                                )
                            }

                            SpecialPanelKind.QUICK_REVIEW -> {
                                CompositionLocalProvider(LocalNovelNavigation provides localNavigation) {
                                    PtiloQuickReviewRoute(
                                        accountId = accountId,
                                        workspaceSession = reviewSession,
                                        settings = settings,
                                        windowTier = windowTier,
                                        selectedIllustId = panelWork?.id,
                                        bottomPadding = 0.dp,
                                        pixiv = pixivUseCases,
                                        onOpenWork = { work ->
                                            // 详情在本气泡内以本地侧栏打开，关闭后回到当前批次。
                                            manager.openSpecialPanelWork(workspace.workspaceId, work)
                                        },
                                        onQuickDownload = onQuickDownload,
                                        onShowMessage = { onShowMessage(it) },
                                        onUpdateSettings = onUpdateSettings,
                                        onMinimize = { manager.collapseToFeed() },
                                        onClose = { manager.dismissWorkspace(workspace.workspaceId) },
                                        topBarTrailingSlot = if (!inFloatingStage) sharedBottomBubbleSlot else null,
                                        bottomBarTrailingSlot = quickReviewBottomBubbleSlot
                                    )
                                }
                            }

                            SpecialPanelKind.SEARCH -> {
                                CompositionLocalProvider(LocalNovelNavigation provides localNavigation) {
                                    specialPanelSlots?.searchPanelContent?.invoke(
                                        workspace,
                                        panelWork?.id,
                                        { illust -> manager.openSpecialPanelWork(workspace.workspaceId, illust) },
                                        { manager.collapseToFeed() },
                                        { manager.dismissWorkspace(workspace.workspaceId) },
                                        sharedBottomBubbleSlot
                                    )
                                }
                            }

                            SpecialPanelKind.LOCAL_RANKING -> {
                                CompositionLocalProvider(LocalNovelNavigation provides localNavigation) {
                                    specialPanelSlots?.localRankingPanelContent?.invoke(
                                        workspace,
                                        panelWork?.id,
                                        { illust -> manager.openSpecialPanelWork(workspace.workspaceId, illust) },
                                        { manager.collapseToFeed() },
                                        { manager.dismissWorkspace(workspace.workspaceId) },
                                        sharedBottomBubbleSlot
                                    )
                                }
                            }

                            SpecialPanelKind.SETTINGS -> {
                                specialPanelSlots?.settingsPanelContent?.invoke(
                                    { manager.collapseToFeed() },
                                    { manager.dismissWorkspace(workspace.workspaceId) },
                                    onSettingsSubPageActiveChange
                                )
                            }

                            null -> {
                                manager.dismissWorkspace(workspace.workspaceId)
                            }
                        }
                    }
                }
                val isPanelForeground = LocalWorkspaceActive.current
                val isModalPanelDetail = hasDetail && layout?.isDocked == false
                val isDockedPanelDetail = hasDetail && layout?.isDocked == true
                PtiloPlatformBackHandler(
                    enabled = isPanelForeground && isDockedPanelDetail,
                    predictiveEnabled = settings.predictiveBackEnabled,
                    onBack = { manager.navigateBackInWorkspace() }
                )
                PtiloPredictiveBackContainer(
                    enabled = isPanelForeground && isModalPanelDetail,
                    predictiveEnabled = settings.predictiveBackEnabled,
                    onBack = { manager.navigateBackInWorkspace() },
                    showDestinationScrim = false,
                    modifier = Modifier.fillMaxSize()
                ) {
                    PtiloDetailOverlays(layout, isPhone, motion, closeDetail) { style, wideOverlay, _ ->
                        renderPanelDetail(style, wideOverlay, bottomPadding + 72.dp)
                    }
                }
            }
        }
    }
}
