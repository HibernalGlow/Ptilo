package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedAuthorRef
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PtiloMainDetailLayer(
    detailLayout: PtiloDetailLayout?,
    isPhone: Boolean,
    windowTier: PtiloWindowTier,
    motion: MotionScheme,
    settings: PtiloSettings,
    selectedIllust: IllustSummaryDto?,
    selectedArtwork: PtiloArtworkItem? = null,
    selectedNovel: NovelSummaryDto? = null,
    artworkStack: List<PtiloArtworkItem> = emptyList(),
    novelStack: List<NovelSummaryDto> = emptyList(),
    artistTarget: Pair<Long, String>?,
    seriesTarget: Pair<Long, String>?,
    showCardCustomize: Boolean,
    showDockCustomize: Boolean,
    showPersonalProfile: Boolean,
    showFollowingUsers: Boolean,
    showAuthDialog: Boolean,
    authStatus: AuthStatusDto?,
    accounts: List<AccountSummaryDto>,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    authUseCases: AuthUseCases,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onClearSelectedIllust: () -> Unit,
    onNavigateBackDetail: () -> Unit = onClearSelectedIllust,
    onShowMessage: (String?) -> Unit,
    onOpenArtist: (IllustSummaryDto) -> Unit,
    onOpenAuthor: ((SharedAuthorRef) -> Unit)? = null,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onSelectRelatedArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onBookmarkUpdated: (IllustSummaryDto) -> Unit,
    onDownloadRequested: (IllustSummaryDto) -> Unit,
    onDownloadArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onStartReadingNovel: (NovelSummaryDto) -> Unit = {},
    onPinNovelBubble: ((NovelSummaryDto) -> Unit)? = null,
    onOpenNovelAuthor: (Long, String) -> Unit = { _, _ -> },
    onSelectRelatedNovel: ((NovelSummaryDto) -> Unit)? = null,
    onNovelTagClick: (String) -> Unit = onSearchTag,
    onNovelBookmarkUpdated: (NovelSummaryDto) -> Unit = {},
    onRequireAuth: () -> Unit,
    onCollapsePlaceholder: () -> Unit,
    onClearArtistTarget: () -> Unit,
    onClearSeriesTarget: () -> Unit,
    onDismissCardCustomize: () -> Unit,
    onDismissDockCustomize: () -> Unit,
    onDismissPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onDismissFollowingUsers: () -> Unit,
    onSelectFollowingUser: (Long, String) -> Unit,
    onDismissAuthDialog: () -> Unit,
    onOpenAccountManage: () -> Unit,
    onRefreshAuth: () -> Unit,
    onReloadDiscover: () -> Unit,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER,
    isWorkspaceFocused: Boolean = false,
) {
    @Composable
    fun renderInspector(
        presentationStyle: DetailPresentationStyle,
        isWideOverlay: Boolean,
        inspectorPadding: Dp = 16.dp,
    ) {
        PtiloMainDetailInspector(
            illust = selectedIllust,
            artworkItem = selectedArtwork,
            novel = selectedNovel,
            artworkStack = artworkStack,
            novelStack = novelStack,
            settings = settings,
            pixivUseCases = pixivUseCases,
            presentationStyle = presentationStyle,
            isPhone = isPhone,
            isWideOverlay = isWideOverlay,
            bottomPadding = inspectorPadding,
            onChangeStyle = { style, side ->
                onUpdateSettings(settings.copy(
                    artworkDetail = settings.artworkDetail.copy(
                        detailPresentationStyle = style,
                        detailSidebarSide = side,
                    ),
                ))
            },
            onToggleSidebarPinned = { pinned ->
                onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = pinned)))
            },
            onChangeSidebarWidth = { width -> onUpdateSettings(settings.copy(
                artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = width),
            )) },
            onUpdateSettings = onUpdateSettings,
            onClose = onClearSelectedIllust,
            onOpenArtist = onOpenArtist,
            onOpenAuthor = onOpenAuthor,
            onOpenSeries = onOpenSeries,
            onSelectRelated = onSelectRelated,
            onSelectRelatedArtwork = onSelectRelatedArtwork,
            onOpenViewer = onOpenViewer,
            onTagClick = { tag ->
                if (!settings.navigation.specialPanelBubblesEnabled && (presentationStyle != DetailPresentationStyle.SIDE_PANEL || !settings.detailSidebarPinned)) {
                    onClearSelectedIllust()
                }
                onSearchTag(tag)
            },
            onBookmarkUpdated = onBookmarkUpdated,
            onDownloadRequested = onDownloadRequested,
            onDownloadArtwork = onDownloadArtwork,
            onStartReadingNovel = onStartReadingNovel,
            onPinNovelBubble = onPinNovelBubble,
            onOpenNovelAuthor = onOpenNovelAuthor,
            onSelectRelatedNovel = onSelectRelatedNovel,
            onNovelTagClick = { tag ->
                if (!settings.navigation.specialPanelBubblesEnabled && presentationStyle != DetailPresentationStyle.SIDE_PANEL) {
                    onClearSelectedIllust()
                }
                onNovelTagClick(tag)
            },
            onNovelBookmarkUpdated = onNovelBookmarkUpdated,
            onMessage = onShowMessage,
            onRequireAuth = onRequireAuth,
            onCollapsePlaceholder = onCollapsePlaceholder,
            spotlightContext = spotlightContext,
        )
    }

    PtiloMainOverlays(
        detailLayout = detailLayout,
        isPhone = isPhone,
        windowTier = windowTier,
        motion = motion,
        settings = settings,
        selectedIllust = selectedIllust,
        artistTarget = artistTarget,
        seriesTarget = seriesTarget,
        showCardCustomize = showCardCustomize,
        showDockCustomize = showDockCustomize,
        showPersonalProfile = showPersonalProfile,
        showFollowingUsers = showFollowingUsers,
        showAuthDialog = showAuthDialog,
        authStatus = authStatus,
        accounts = accounts,
        pixivUseCases = pixivUseCases,
        downloadUseCases = downloadUseCases,
        authUseCases = authUseCases,
        isWorkspaceFocused = isWorkspaceFocused,
        renderInspector = { style, wide, padding -> renderInspector(style, wide, padding) },
        onSelectIllust = onSelectIllust,
        onClearSelectedIllust = onClearSelectedIllust,
        onNavigateBackDetail = onNavigateBackDetail,
        onShowMessage = onShowMessage,
        onClearArtistTarget = onClearArtistTarget,
        onClearSeriesTarget = onClearSeriesTarget,
        onDismissCardCustomize = onDismissCardCustomize,
        onDismissDockCustomize = onDismissDockCustomize,
        onDismissPersonalProfile = onDismissPersonalProfile,
        onOpenFollowingUsers = onOpenFollowingUsers,
        onDismissFollowingUsers = onDismissFollowingUsers,
        onSelectFollowingUser = onSelectFollowingUser,
        onDismissAuthDialog = onDismissAuthDialog,
        onOpenAccountManage = onOpenAccountManage,
        onUpdateSettings = onUpdateSettings,
        onRefreshAuth = onRefreshAuth,
        onReloadDiscover = onReloadDiscover,
    )
}

@Composable
private fun PtiloMainDetailInspector(
    illust: IllustSummaryDto?,
    artworkItem: PtiloArtworkItem?,
    novel: NovelSummaryDto?,
    artworkStack: List<PtiloArtworkItem> = emptyList(),
    novelStack: List<NovelSummaryDto> = emptyList(),
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    presentationStyle: DetailPresentationStyle,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    bottomPadding: Dp,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleSidebarPinned: (Boolean) -> Unit,
    onChangeSidebarWidth: (Int) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onClose: () -> Unit,
    onOpenArtist: (IllustSummaryDto) -> Unit,
    onOpenAuthor: ((SharedAuthorRef) -> Unit)?,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onSelectRelatedArtwork: ((PtiloArtworkItem) -> Unit)?,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmarkUpdated: (IllustSummaryDto) -> Unit,
    onDownloadRequested: (IllustSummaryDto) -> Unit,
    onDownloadArtwork: ((PtiloArtworkItem) -> Unit)?,
    onStartReadingNovel: (NovelSummaryDto) -> Unit,
    onPinNovelBubble: ((NovelSummaryDto) -> Unit)?,
    onOpenNovelAuthor: (Long, String) -> Unit,
    onSelectRelatedNovel: ((NovelSummaryDto) -> Unit)?,
    onNovelTagClick: (String) -> Unit,
    onNovelBookmarkUpdated: (NovelSummaryDto) -> Unit,
    onMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit,
    onCollapsePlaceholder: () -> Unit,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER,
) {
    val useKeepAliveNovelStack = novel != null && novelStack.isNotEmpty()
    val useKeepAliveArtworkStack = novel == null && artworkStack.isNotEmpty()
    if (!useKeepAliveNovelStack && !useKeepAliveArtworkStack) {
        DetailInspectorHost(
            illust = illust,
            artworkItem = artworkItem,
            novel = novel,
            settings = settings,
            pixivUseCases = pixivUseCases,
            presentationStyle = presentationStyle,
            isPhone = isPhone,
            isWideOverlay = isWideOverlay,
            bottomPadding = bottomPadding,
            onChangeStyle = onChangeStyle,
            onToggleSidebarPinned = onToggleSidebarPinned,
            onChangeSidebarWidth = onChangeSidebarWidth,
            onUpdateSettings = onUpdateSettings,
            onClose = onClose,
            onOpenArtist = onOpenArtist,
            onOpenAuthor = onOpenAuthor,
            onOpenSeries = onOpenSeries,
            onSelectRelated = onSelectRelated,
            onSelectRelatedArtwork = onSelectRelatedArtwork,
            onOpenViewer = onOpenViewer,
            onTagClick = onTagClick,
            onBookmarkUpdated = onBookmarkUpdated,
            onDownloadRequested = onDownloadRequested,
            onDownloadArtwork = onDownloadArtwork,
            onStartReadingNovel = onStartReadingNovel,
            onPinNovelBubble = onPinNovelBubble,
            onOpenNovelAuthor = onOpenNovelAuthor,
            onSelectRelatedNovel = onSelectRelatedNovel,
            onNovelTagClick = onNovelTagClick,
            onNovelBookmarkUpdated = onNovelBookmarkUpdated,
            onMessage = onMessage,
            onRequireAuth = onRequireAuth,
            onCollapsePlaceholder = onCollapsePlaceholder,
            spotlightContext = spotlightContext,
        )
        return
    }

    val slotModifier = if (presentationStyle == DetailPresentationStyle.SIDE_PANEL) Modifier else Modifier.fillMaxSize()
    Box(modifier = slotModifier) {
        if (useKeepAliveNovelStack) {
            novelStack.forEach { entryNovel ->
                key("main_novel_${entryNovel.id}") {
                    PtiloKeepAliveDetailSlot(visible = entryNovel.id == novel!!.id, modifier = slotModifier) {
                        DetailInspectorHost(
                            novel = entryNovel,
                            settings = settings,
                            pixivUseCases = pixivUseCases,
                            presentationStyle = presentationStyle,
                            isPhone = isPhone,
                            isWideOverlay = isWideOverlay,
                            bottomPadding = bottomPadding,
                            onChangeStyle = onChangeStyle,
                            onToggleSidebarPinned = onToggleSidebarPinned,
                            onChangeSidebarWidth = onChangeSidebarWidth,
                            onUpdateSettings = onUpdateSettings,
                            onClose = onClose,
                            onOpenArtist = onOpenArtist,
                            onOpenAuthor = onOpenAuthor,
                            onOpenSeries = onOpenSeries,
                            onSelectRelated = onSelectRelated,
                            onSelectRelatedArtwork = onSelectRelatedArtwork,
                            onOpenViewer = onOpenViewer,
                            onTagClick = onTagClick,
                            onBookmarkUpdated = onBookmarkUpdated,
                            onDownloadRequested = onDownloadRequested,
                            onDownloadArtwork = onDownloadArtwork,
                            onStartReadingNovel = onStartReadingNovel,
                            onPinNovelBubble = onPinNovelBubble,
                            onOpenNovelAuthor = onOpenNovelAuthor,
                            onSelectRelatedNovel = onSelectRelatedNovel,
                            onNovelTagClick = onNovelTagClick,
                            onNovelBookmarkUpdated = onNovelBookmarkUpdated,
                            onMessage = onMessage,
                            onRequireAuth = onRequireAuth,
                            onCollapsePlaceholder = onCollapsePlaceholder,
                            spotlightContext = spotlightContext,
                        )
                    }
                }
            }
        } else {
            val activeKey = artworkItem?.key
            artworkStack.forEach { entryItem ->
                key("main_illust_${entryItem.key}") {
                    PtiloKeepAliveDetailSlot(visible = entryItem.key == activeKey, modifier = slotModifier) {
                        DetailInspectorHost(
                            illust = entryItem.toIllustSummaryDto(),
                            artworkItem = entryItem,
                            settings = settings,
                            pixivUseCases = pixivUseCases,
                            presentationStyle = presentationStyle,
                            isPhone = isPhone,
                            isWideOverlay = isWideOverlay,
                            bottomPadding = bottomPadding,
                            onChangeStyle = onChangeStyle,
                            onToggleSidebarPinned = onToggleSidebarPinned,
                            onChangeSidebarWidth = onChangeSidebarWidth,
                            onUpdateSettings = onUpdateSettings,
                            onClose = onClose,
                            onOpenArtist = onOpenArtist,
                            onOpenAuthor = onOpenAuthor,
                            onOpenSeries = onOpenSeries,
                            onSelectRelated = onSelectRelated,
                            onSelectRelatedArtwork = onSelectRelatedArtwork,
                            onOpenViewer = onOpenViewer,
                            onTagClick = onTagClick,
                            onBookmarkUpdated = onBookmarkUpdated,
                            onDownloadRequested = onDownloadRequested,
                            onDownloadArtwork = onDownloadArtwork,
                            onStartReadingNovel = onStartReadingNovel,
                            onPinNovelBubble = onPinNovelBubble,
                            onOpenNovelAuthor = onOpenNovelAuthor,
                            onSelectRelatedNovel = onSelectRelatedNovel,
                            onNovelTagClick = onNovelTagClick,
                            onNovelBookmarkUpdated = onNovelBookmarkUpdated,
                            onMessage = onMessage,
                            onRequireAuth = onRequireAuth,
                            onCollapsePlaceholder = onCollapsePlaceholder,
                            spotlightContext = spotlightContext,
                        )
                    }
                }
            }
        }
    }
}

internal fun resolveDetailSpotlightContext(
    activeTab: PtiloTab,
    discoverChannel: DiscoverChannel,
    isQuickReviewTab: Boolean,
    isMeLibrary: Boolean,
    isDownloadsTab: Boolean
): DetailSpotlightContext = when {
    isQuickReviewTab -> DetailSpotlightContext.QUICK_REVIEW
    activeTab == PtiloTab.FOLLOWING || (activeTab == PtiloTab.DISCOVER && discoverChannel == DiscoverChannel.FOLLOWING) -> DetailSpotlightContext.FOLLOWING
    activeTab == PtiloTab.SEARCH -> DetailSpotlightContext.SEARCH
    activeTab == PtiloTab.LIBRARY || isMeLibrary || isDownloadsTab -> DetailSpotlightContext.LIBRARY
    else -> DetailSpotlightContext.DISCOVER
}

@Composable
internal fun PtiloSidePanelInspector(
    selectedIllust: IllustSummaryDto?,
    selectedArtwork: PtiloArtworkItem? = null,
    selectedNovel: NovelSummaryDto?,
    artworkStack: List<PtiloArtworkItem> = emptyList(),
    novelStack: List<NovelSummaryDto> = emptyList(),
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    isPhone: Boolean,
    inspectorPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onClose: () -> Unit,
    onOpenArtist: (IllustSummaryDto) -> Unit,
    onOpenAuthor: ((SharedAuthorRef) -> Unit)? = null,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onSelectRelatedArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmarkUpdated: (IllustSummaryDto) -> Unit,
    onDownloadRequested: (IllustSummaryDto) -> Unit,
    onDownloadArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onStartReadingNovel: (NovelSummaryDto) -> Unit,
    onPinNovelBubble: ((NovelSummaryDto) -> Unit)? = null,
    onOpenNovelAuthor: (Long, String) -> Unit,
    onSelectRelatedNovel: ((NovelSummaryDto) -> Unit)? = null,
    onNovelTagClick: (String) -> Unit,
    onNovelBookmarkUpdated: (NovelSummaryDto) -> Unit,
    onMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit,
    onCollapsePlaceholder: () -> Unit,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER
) {
    PtiloMainDetailInspector(
        illust = selectedIllust, artworkItem = selectedArtwork, novel = selectedNovel,
        artworkStack = artworkStack, novelStack = novelStack,
        settings = settings, pixivUseCases = pixivUseCases,
        presentationStyle = DetailPresentationStyle.SIDE_PANEL, isPhone = isPhone, isWideOverlay = false, bottomPadding = inspectorPadding,
        onChangeStyle = { style, side ->
            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailPresentationStyle = style, detailSidebarSide = side)))
        },
        onToggleSidebarPinned = { pinned ->
            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = pinned)))
        },
        onChangeSidebarWidth = { width ->
            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = width)))
        },
        onUpdateSettings = onUpdateSettings,
        onClose = onClose,
        onOpenArtist = onOpenArtist,
        onOpenAuthor = onOpenAuthor,
        onOpenSeries = onOpenSeries,
        onSelectRelated = onSelectRelated,
        onSelectRelatedArtwork = onSelectRelatedArtwork,
        onOpenViewer = onOpenViewer,
        onTagClick = onTagClick,
        onBookmarkUpdated = onBookmarkUpdated,
        onDownloadRequested = onDownloadRequested,
        onDownloadArtwork = onDownloadArtwork,
        onStartReadingNovel = onStartReadingNovel,
        onPinNovelBubble = onPinNovelBubble,
        onOpenNovelAuthor = onOpenNovelAuthor,
        onSelectRelatedNovel = onSelectRelatedNovel,
        onNovelTagClick = onNovelTagClick,
        onNovelBookmarkUpdated = onNovelBookmarkUpdated,
        onMessage = onMessage,
        onRequireAuth = onRequireAuth,
        onCollapsePlaceholder = onCollapsePlaceholder,
        spotlightContext = spotlightContext
    )
}
