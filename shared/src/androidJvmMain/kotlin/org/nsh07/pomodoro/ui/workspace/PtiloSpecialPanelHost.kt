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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.DetailInspectorHost
import org.nsh07.pomodoro.ui.PtiloDetailOverlays
import org.nsh07.pomodoro.ui.PtiloDockedDetailRow
import org.nsh07.pomodoro.ui.PtiloQuickReviewRoute
import org.nsh07.pomodoro.ui.PtiloRecommendedArtistsContent
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.resolveDetailLayout
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings

/**
 * 第三种气泡（特殊界面气泡）宿主容器：
 * 与画师工作区气泡、小说阅读气泡采用同一层级的悬浮圆角容器逻辑，
 * 支持随时收起回主信息流并保留内部状态与进度。
 *
 * 推荐画师 / 快速回顾拥有和独立画师页一样的本地详情侧栏，不占用主界面侧栏。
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
    selectedIllustId: Long?,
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
    val usesSearchSettings = workspace.specialPanelKind == SpecialPanelKind.SEARCH
    val artworkDetail = workspace.detailSettings(settings.artworkDetail)
    val layout = artworkDetail.resolveDetailLayout(isPhone).takeIf { hasDetail }
    val motion = motionScheme
    val localPresentation = WorkspacePresentationState(
        artworkDetail.detailPresentationStyle, artworkDetail.detailSidebarSide, artworkDetail.detailSidebarPinned
    )
    val closeDetail = { manager.closeSpecialPanelWork(workspace.workspaceId) }

    fun changePresentation(style: DetailPresentationStyle, side: DetailSidebarSide, pinned: Boolean) {
        if (usesSearchSettings) {
            onUpdateSettings(settings.copy(artworkDetail = artworkDetail.copy(
                detailPresentationStyle = style,
                detailSidebarSide = side,
                detailSidebarPinned = pinned,
            )))
        } else {
            manager.updatePresentation(workspace.workspaceId, style, side, pinned)
        }
    }

    @Composable
    fun renderPanelDetail(style: DetailPresentationStyle, isWideOverlay: Boolean, padding: Dp) {
        if (!hasDetail) return
        DetailInspectorHost(
            illust = panelWork,
            novel = panelNovel,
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
            onChangeSidebarWidth = { width ->
                onUpdateSettings(
                    settings.copy(
                        artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = width)
                    )
                )
            },
            onUpdateSettings = { updated ->
                onUpdateSettings(updated.copy(artworkDetail = updated.artworkDetail.copy(
                    detailPresentationStyle = settings.detailPresentationStyle,
                    detailSidebarSide = settings.detailSidebarSide,
                    detailSidebarPinned = settings.detailSidebarPinned,
                )))
            },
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
            onOpenSeries = onOpenSeries,
            onSelectRelated = { related -> manager.openSpecialPanelWork(workspace.workspaceId, related) },
            onOpenViewer = onOpenViewer,
            onTagClick = { tag -> closeDetail(); onSearchTag(tag) },
            onNovelTagClick = { tag -> closeDetail(); novelNavigation?.search?.invoke(tag) },
            onOpenNovelAuthor = { id, name ->
                if (id > 0L) manager.openArtist(id, name, defaultPresentation = localPresentation)
            },
            onStartReadingNovel = { novel ->
                manager.openNovel(novel.id, novel.title, novel.coverUrl, accountId = accountId)
            },
            onNovelBookmarkUpdated = { novel ->
                manager.openSpecialPanelNovel(workspace.workspaceId, novel)
                novelNavigation?.updateBookmark(novel)
            },
            onBookmarkUpdated = { toggled -> manager.openSpecialPanelWork(workspace.workspaceId, toggled) },
            onDownloadRequested = onQuickDownload,
            onMessage = onShowMessage,
            onRequireAuth = onRequireAuth,
            onCollapsePlaceholder = closeDetail,
            spotlightContext = when (workspace.specialPanelKind) {
                SpecialPanelKind.RECOMMENDED_ARTISTS -> DetailSpotlightContext.RECOMMENDED_ARTISTS
                SpecialPanelKind.SEARCH -> DetailSpotlightContext.SEARCH
                else -> DetailSpotlightContext.QUICK_REVIEW
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(18f)
            .then(
                if (!isPhone) {
                    Modifier
                        .background(Color.Black.copy(alpha = 0.22f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            manager.collapseToFeed()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = if (isPhone) RoundedCornerShape(0.dp) else shapes.extraLarge,
            color = colorScheme.surface,
            tonalElevation = if (isPhone) 0.dp else 4.dp,
            shadowElevation = if (isPhone) 0.dp else 12.dp,
            border = if (isPhone) null else BorderStroke(1.dp, colorScheme.outlineVariant),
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
                            .then(if (isPhone) Modifier.statusBarsPadding() else Modifier)
                    ) {
                        when (workspace.specialPanelKind) {
                            SpecialPanelKind.RECOMMENDED_ARTISTS -> {
                                PtiloRecommendedArtistsContent(
                                    pixiv = pixivUseCases,
                                    settings = settings,
                                    seedUsers = workspace.recommendedSeedUsers,
                                    seedCursor = workspace.recommendedSeedCursor,
                                    selectedId = panelWork?.id ?: selectedIllustId,
                                    onSelectIllust = { illust ->
                                        manager.openSpecialPanelWork(workspace.workspaceId, illust)
                                    },
                                    onQuickDownload = onQuickDownload,
                                    onOpenArtist = { id, name ->
                                        manager.openArtist(id, name)
                                    },
                                    onMinimize = { manager.collapseToFeed() },
                                    onDismiss = { manager.dismissWorkspace(workspace.workspaceId) }
                                )
                            }

                            SpecialPanelKind.QUICK_REVIEW -> {
                                val showTopBarBubble = manager.workspaces.isNotEmpty() &&
                                    (isPhone || settings.activeDockProfile.workspaceBubblesInBottomDock)
                                PtiloQuickReviewRoute(
                                    accountId = accountId,
                                    settings = settings,
                                    windowTier = windowTier,
                                    selectedIllustId = panelWork?.id ?: selectedIllustId,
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
                                    topBarTrailingSlot = if (showTopBarBubble) {
                                        { PtiloBottomBarWorkspaceChip(manager = manager, settings = settings) }
                                    } else {
                                        null
                                    }
                                )
                            }

                            SpecialPanelKind.SEARCH -> {
                                val localNavigation = novelNavigation?.withSelection { novel ->
                                    manager.openSpecialPanelNovel(workspace.workspaceId, novel)
                                }
                                CompositionLocalProvider(LocalNovelNavigation provides localNavigation) {
                                    specialPanelSlots?.searchPanelContent?.invoke(
                                        workspace,
                                        panelWork?.id,
                                        { illust -> manager.openSpecialPanelWork(workspace.workspaceId, illust) },
                                        { manager.collapseToFeed() },
                                        { manager.dismissWorkspace(workspace.workspaceId) }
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
                PtiloDetailOverlays(layout, isPhone, motion, closeDetail) { style, wideOverlay, _ ->
                    renderPanelDetail(style, wideOverlay, bottomPadding + 72.dp)
                }
            }
        }
    }
}
