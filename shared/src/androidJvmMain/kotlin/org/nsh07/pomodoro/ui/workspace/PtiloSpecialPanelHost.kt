package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.DetailInspectorHost
import org.nsh07.pomodoro.ui.PtiloQuickReviewRoute
import org.nsh07.pomodoro.ui.PtiloRecommendedArtistsContent
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.activeDockProfile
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
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onShowMessage: (String?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onOpenSeries: (Long, String) -> Unit = { _, _ -> },
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit = { _, _, _ -> },
    onSearchTag: (String) -> Unit = {},
    onRequireAuth: () -> Unit = {}
) {
    val panelWork = workspace.specialPanelWork
    LaunchedEffect(workspace.workspaceId, workspace.recommendedSeedUsers.size, panelWork?.id) {
        manager.reportWorkspaceUsage(
            workspaceId = workspace.workspaceId,
            estimatedBytes = estimateSpecialPanelBytes(
                itemCount = workspace.recommendedSeedUsers.size,
                hasDetailOpen = panelWork != null
            ),
            itemCount = workspace.recommendedSeedUsers.size,
            isLoading = false
        )
    }
    val presentation = workspace.presentationState
    val effectiveStyle = when {
        panelWork == null -> presentation.style
        isPhone || !presentation.sidebarPinned -> DetailPresentationStyle.FLOATING_CENTER
        else -> presentation.style
    }
    val isRightSide = presentation.sidebarSide == DetailSidebarSide.RIGHT
    val showDockedLeft = panelWork != null && effectiveStyle == DetailPresentationStyle.SIDE_PANEL &&
        presentation.sidebarPinned && !isRightSide
    val showDockedRight = panelWork != null && effectiveStyle == DetailPresentationStyle.SIDE_PANEL &&
        presentation.sidebarPinned && isRightSide

    @Composable
    fun renderPanelDetail(style: DetailPresentationStyle, isWideOverlay: Boolean) {
        val illust = panelWork ?: return
        DetailInspectorHost(
            illust = illust,
            settings = settings.copy(
                artworkDetail = settings.artworkDetail.copy(
                    detailPresentationStyle = presentation.style,
                    detailSidebarSide = presentation.sidebarSide,
                    detailSidebarPinned = presentation.sidebarPinned,
                ),
            ),
            pixivUseCases = pixivUseCases,
            presentationStyle = style,
            isPhone = isPhone,
            isWideOverlay = isWideOverlay,
            bottomPadding = if (style == DetailPresentationStyle.SIDE_PANEL) bottomPadding else bottomPadding + 72.dp,
            onChangeStyle = { nextStyle, nextSide ->
                manager.updatePresentation(workspace.workspaceId, nextStyle, nextSide)
            },
            onToggleSidebarPinned = { pinned ->
                manager.updatePresentation(
                    workspace.workspaceId, presentation.style, presentation.sidebarSide, pinned
                )
            },
            onChangeSidebarWidth = { width ->
                onUpdateSettings(
                    settings.copy(
                        artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = width)
                    )
                )
            },
            onUpdateSettings = onUpdateSettings,
            onClose = { manager.closeSpecialPanelWork(workspace.workspaceId) },
            onOpenArtist = { target ->
                if (target.authorId > 0L) {
                    manager.openArtist(
                        artistId = target.authorId,
                        artistName = target.authorName,
                        defaultPresentation = presentation
                    )
                }
            },
            onOpenSeries = onOpenSeries,
            onSelectRelated = { related -> manager.openSpecialPanelWork(workspace.workspaceId, related) },
            onOpenViewer = onOpenViewer,
            onTagClick = { tag ->
                manager.closeSpecialPanelWork(workspace.workspaceId)
                onSearchTag(tag)
            },
            onBookmarkUpdated = { toggled -> manager.openSpecialPanelWork(workspace.workspaceId, toggled) },
            onDownloadRequested = onQuickDownload,
            onMessage = onShowMessage,
            onRequireAuth = onRequireAuth,
            onCollapsePlaceholder = { manager.closeSpecialPanelWork(workspace.workspaceId) },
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
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showDockedLeft) {
                        Box(Modifier.fillMaxHeight()) {
                            renderPanelDetail(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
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
                                specialPanelSlots?.searchPanelContent?.invoke(
                                    panelWork?.id ?: selectedIllustId,
                                    { illust -> manager.openSpecialPanelWork(workspace.workspaceId, illust) },
                                    { manager.collapseToFeed() },
                                    { manager.dismissWorkspace(workspace.workspaceId) }
                                )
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
                    if (showDockedRight) {
                        Box(Modifier.fillMaxHeight()) {
                            renderPanelDetail(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false)
                        }
                    }
                }

                if (panelWork != null) {
                    AnimatedVisibility(
                        visible = effectiveStyle == DetailPresentationStyle.FLOATING_CENTER,
                        enter = fadeIn(motionScheme.fastEffectsSpec()) + scaleIn(motionScheme.defaultSpatialSpec(), initialScale = 0.94f),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + scaleOut(motionScheme.fastSpatialSpec(), targetScale = 0.94f),
                        modifier = Modifier.zIndex(2f)
                    ) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { manager.closeSpecialPanelWork(workspace.workspaceId) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.fillMaxSize()
                                    .then(if (isPhone) Modifier.statusBarsPadding() else Modifier)
                                    .padding(if (isPhone) 8.dp else 14.dp)
                            ) {
                                renderPanelDetail(DetailPresentationStyle.FLOATING_CENTER, isWideOverlay = !isPhone)
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = effectiveStyle == DetailPresentationStyle.DOME_SHEET,
                        enter = slideInVertically(motionScheme.defaultSpatialSpec()) { it },
                        exit = slideOutVertically(motionScheme.defaultSpatialSpec()) { it },
                        modifier = Modifier.zIndex(2f)
                    ) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.52f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { manager.closeSpecialPanelWork(workspace.workspaceId) },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight(0.92f)
                                    .then(if (isPhone) Modifier.statusBarsPadding() else Modifier)
                            ) {
                                renderPanelDetail(DetailPresentationStyle.DOME_SHEET, isWideOverlay = !isPhone)
                            }
                        }
                    }
                }
            }
        }
    }
}
