package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import org.nsh07.pomodoro.ui.PtiloIllustFeedLayout
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.activeDockProfile
import org.nsh07.pomodoro.ui.DetailInspectorHost
import org.nsh07.pomodoro.ui.PtiloKeepAliveDetailSlot
import org.nsh07.pomodoro.ui.resolveKeepAliveArtworkTabs
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.LocalOpenArtistScopedSearch
import org.nsh07.pomodoro.ui.PtiloDesktopImageCache
import org.nsh07.pomodoro.ui.PtiloTabGroups
import org.nsh07.pomodoro.ui.SearchArtistFilter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelFeed
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelFeedList
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.novelfeed.rememberNovelFeedState
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.resolveTabOrder
import org.nsh07.pomodoro.ui.showArtworkTabPicker
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedMultiSourceSearchAdapter
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.contracts.UserMangaSeriesItemDto
import org.ptilo.core.contracts.UserNovelSeriesItemDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.toMergeCandidate

/**
 * 画师工作区宿主容器：
 * - 在平板/桌面端作为限定在主内容区内的 Expressive 圆角卡片容器呈现，不遮挡左侧主导航栏；
 * - 画师身份、频道标签和关注操作共用内容区的一行，不另外占用标题栏；
 * - 所有高频操作（返回、多选、批量下载、同画师多开、关闭）集中在底部悬浮 Expressive 操作胶囊中。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloArtistWorkspaceHost(
    workspace: ArtistWorkspace,
    manager: WorkspaceManager,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    isPhone: Boolean,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onSearchTag: (String) -> Unit,
    onShowMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val novelNavigation = LocalNovelNavigation.current
    val novelFeed = novelNavigation?.let { rememberNovelFeedState(pixivUseCases, it.accountId) }

    var profile by remember(workspace.workspaceId) { mutableStateOf<UserDetailDto?>(null) }
    var works by remember(workspace.workspaceId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var externalArtworksById by remember(workspace.workspaceId) { mutableStateOf<Map<Long, PtiloArtworkItem>>(emptyMap()) }
    var manga by remember(workspace.workspaceId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var mangaLoaded by remember(workspace.workspaceId) { mutableStateOf(false) }
    var mangaSeries by remember(workspace.workspaceId) { mutableStateOf<List<UserMangaSeriesItemDto>>(emptyList()) }
    var mangaSeriesLoaded by remember(workspace.workspaceId) { mutableStateOf(false) }
    var novelSeries by remember(workspace.workspaceId) { mutableStateOf<List<UserNovelSeriesItemDto>>(emptyList()) }
    var novelSeriesLoaded by remember(workspace.workspaceId) { mutableStateOf(false) }
    var bookmarks by remember(workspace.workspaceId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var bookmarksLoaded by remember(workspace.workspaceId) { mutableStateOf(false) }
    var bookmarkNovels by remember(workspace.workspaceId) { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var bookmarkNovelsLoaded by remember(workspace.workspaceId) { mutableStateOf(false) }
    var bookmarkSegment by remember(workspace.workspaceId) { mutableStateOf(0) } // 0=插画/漫画收藏, 1=小说收藏
    var selectedTagFilter by remember(workspace.workspaceId) { mutableStateOf<String?>(null) }
    var loading by remember(workspace.workspaceId) { mutableStateOf(true) }
    var followBusy by remember(workspace.workspaceId) { mutableStateOf(false) }
    var multiSelectMode by remember(workspace.workspaceId) { mutableStateOf(false) }
    var showRangeSelectPanel by remember(workspace.workspaceId) { mutableStateOf(false) }
    var selectedWorkIds by remember(workspace.workspaceId) { mutableStateOf<Set<Long>>(emptySet()) }
    var batchConfirmState by remember(workspace.workspaceId) { mutableStateOf<BatchDownloadConfirmState?>(null) }
    var novelMergeCandidates by remember(workspace.workspaceId) { mutableStateOf<List<org.ptilo.core.domain.NovelMergeCandidate>?>(null) }

    val externalArtist = remember(workspace.authorRef) { workspace.authorRef?.takeIf { !it.isPixiv } }
    val externalSite = remember(externalArtist, settings.ptiloExtensions.booru) {
        externalArtist?.let { settings.ptiloExtensions.booru.findSite(it.sourceId) }
    }
    val orderedArtistTabs = remember(workspace.workspaceId, settings.tabOrders, novelNavigation != null, profile?.totalIllustSeries, profile?.totalNovelSeries, externalArtist) {
        if (externalArtist != null) {
            listOf(ArtistTabIds.ILLUST)
        } else {
            resolveTabOrder(settings, PtiloTabGroups.ARTIST_TAB)
                .map(ArtistTabIds::fromKey)
                .distinct()
                .filter { tab ->
                    when (tab) {
                        ArtistTabIds.NOVEL -> novelNavigation != null
                        ArtistTabIds.MANGA_SERIES -> (profile?.totalIllustSeries ?: 0) > 0
                        ArtistTabIds.NOVEL_SERIES -> novelNavigation != null && (profile?.totalNovelSeries ?: 0) > 0
                        else -> true
                    }
                }
        }
    }
    val currentTab = workspace.activeArtistTab.takeIf { it in orderedArtistTabs } ?: (orderedArtistTabs.firstOrNull() ?: ArtistTabIds.ALL)

    LaunchedEffect(currentTab) { selectedTagFilter = null }

    if (profile != null && workspace.artistId > 0L && externalArtist == null) {
        org.nsh07.pomodoro.ui.quickreview.ObserveReadVisit(
            org.ptilo.core.domain.recall.RecallItemKey.artist(workspace.artistId),
            accountId = novelNavigation?.accountId
        )
    }

    val isExternalArtistFollowed = remember(externalArtist, settings.ptiloExtensions.subscriptions) {
        isExternalAuthorFollowed(externalArtist, settings)
    }
    LaunchedEffect(workspace.workspaceId, externalArtist, isExternalArtistFollowed) {
        if (externalArtist != null && profile != null) profile = profile?.copy(isFollowed = isExternalArtistFollowed)
    }
    LaunchedEffect(workspace.workspaceId, workspace.artistId, externalArtist) {
        loading = true
        if (externalArtist != null) {
            val sourceLabel = externalSite?.displayName ?: externalArtist.sourceId
            val syntheticProfile = UserDetailDto(
                id = workspace.artistId, name = externalArtist.name,
                account = "$sourceLabel · ${externalArtist.effectiveQueryTag()}",
                avatarUrl = workspace.avatarUrl, isFollowed = isExternalArtistFollowed
            )
            profile = syntheticProfile
            manager.updateArtistMeta(workspace.workspaceId, syntheticProfile.name, syntheticProfile.avatarUrl)
            val loadedItems = fetchExternalAuthorArtworks(externalArtist, externalSite, settings)
            val mappedSummaries = loadedItems.map { it.toIllustSummaryDto() }
            externalArtworksById = mappedSummaries.zip(loadedItems).associate { (dto, item) -> dto.id to item }
            works = mappedSummaries
            PtiloDesktopImageCache.prefetch(mappedSummaries.map { it.previewUrl }, settings, maxCount = 16)
            loading = false
            return@LaunchedEffect
        }
        val loadedProfile = pixivUseCases.getUserProfile(workspace.artistId).data
        profile = loadedProfile
        if (loadedProfile != null) {
            manager.updateArtistMeta(workspace.workspaceId, loadedProfile.name, loadedProfile.avatarUrl)
        }
        val loadedWorks = pixivUseCases.getUserIllustrations(workspace.artistId, limit = 40).data?.items.orEmpty()
        works = loadedWorks
        PtiloDesktopImageCache.prefetch(loadedWorks.map { it.previewUrl }, settings, maxCount = 16)
        loading = false
    }

    LaunchedEffect(workspace.workspaceId, currentTab, profile?.totalManga, profile?.totalNovels, bookmarkSegment, externalArtist) {
        if (externalArtist != null) return@LaunchedEffect
        when (currentTab) {
            ArtistTabIds.ALL -> {
                if (!mangaLoaded && (profile == null || profile!!.totalManga > 0)) {
                    val loadedManga = pixivUseCases.getUserManga(workspace.artistId, limit = 40).data?.items.orEmpty()
                    manga = loadedManga
                    mangaLoaded = true
                    PtiloDesktopImageCache.prefetch(loadedManga.map { it.previewUrl }, settings, maxCount = 8)
                }
                if (novelFeed != null && (profile == null || profile!!.totalNovels > 0)) {
                    novelFeed.loadIfNeeded(NovelFeedSource.Author(workspace.artistId))
                }
            }
            ArtistTabIds.MANGA -> if (!mangaLoaded) {
                loading = true
                val loadedManga = pixivUseCases.getUserManga(workspace.artistId, limit = 40).data?.items.orEmpty()
                manga = loadedManga
                mangaLoaded = true
                PtiloDesktopImageCache.prefetch(loadedManga.map { it.previewUrl }, settings, maxCount = 16)
                loading = false
            }
            ArtistTabIds.MANGA_SERIES -> if (!mangaSeriesLoaded) {
                loading = true
                mangaSeries = pixivUseCases.getUserMangaSeries(workspace.artistId, limit = 40).data?.items.orEmpty()
                mangaSeriesLoaded = true
                loading = false
            }
            ArtistTabIds.NOVEL_SERIES -> if (!novelSeriesLoaded) {
                loading = true
                novelSeries = pixivUseCases.getUserNovelSeries(workspace.artistId, limit = 40).data?.items.orEmpty()
                novelSeriesLoaded = true
                loading = false
            }
            ArtistTabIds.BOOKMARKS -> {
                if (bookmarkSegment == 0 && !bookmarksLoaded) {
                    loading = true
                    val loadedBookmarks = pixivUseCases.getUserBookmarks(workspace.artistId, limit = 40).data?.items.orEmpty()
                    bookmarks = loadedBookmarks
                    bookmarksLoaded = true
                    PtiloDesktopImageCache.prefetch(loadedBookmarks.map { it.previewUrl }, settings, maxCount = 16)
                    loading = false
                } else if (bookmarkSegment == 1 && !bookmarkNovelsLoaded) {
                    loading = true
                    bookmarkNovels = pixivUseCases.getUserBookmarkNovels(workspace.artistId, limit = 40).data?.items.orEmpty()
                    bookmarkNovelsLoaded = true
                    loading = false
                }
            }
        }
    }

    LaunchedEffect(workspace.workspaceId, works.size, manga.size, bookmarks.size, workspace.artworkTabs.size, loading) {
        manager.reportWorkspaceUsage(
            workspaceId = workspace.workspaceId,
            estimatedBytes = estimateArtistWorkspaceBytes(
                worksCount = works.size + manga.size,
                bookmarksCount = bookmarks.size,
                artworkTabsCount = workspace.artworkTabs.size
            ),
            itemCount = works.size + manga.size + bookmarks.size + workspace.artworkTabs.size,
            isLoading = loading
        )
    }

    val activeNovel = workspace.activeNovel
    val activeArtwork = if (activeNovel == null) workspace.activeArtwork else null
    val activeIllust = if (activeNovel == null) workspace.activeWork else null
    val hasLocalDetail = activeNovel != null || activeArtwork != null || activeIllust != null
    val closeLocalDetail: () -> Unit = {
        if (activeNovel != null) manager.closeNovelInWorkspace(workspace.workspaceId)
        else activeArtwork?.let { manager.closeArtworkTab(workspace.workspaceId, it.key) }
            ?: activeIllust?.let { manager.closeArtworkTab(workspace.workspaceId, it.id) }
    }
    val effectiveStyle = if (isPhone && hasLocalDetail) {
        DetailPresentationStyle.FLOATING_CENTER
    } else {
        workspace.presentationState.style
    }
    val sidebarSide = workspace.presentationState.sidebarSide
    val showDockedLeft = hasLocalDetail &&
        effectiveStyle == DetailPresentationStyle.SIDE_PANEL &&
        sidebarSide == DetailSidebarSide.LEFT &&
        workspace.presentationState.sidebarPinned
    val showDockedRight = hasLocalDetail &&
        effectiveStyle == DetailPresentationStyle.SIDE_PANEL &&
        sidebarSide == DetailSidebarSide.RIGHT &&
        workspace.presentationState.sidebarPinned

    @Composable
    fun renderWorkspaceDetail(style: DetailPresentationStyle, isWideOverlay: Boolean) {
        if (!hasLocalDetail) return
        val detailContainerModifier = if (style == DetailPresentationStyle.SIDE_PANEL) {
            Modifier.fillMaxHeight()
        } else {
            Modifier.fillMaxSize()
        }
        val liveArtworkTabs = remember(workspace.artworkItemTabs, workspace.artworkTabs) {
            resolveKeepAliveArtworkTabs(workspace)
        }
        val activeTabKey = activeArtwork?.key
        val detailSettings = settings.copy(
            cards = settings.cards.copy(cardShowAuthorAvatar = false),
            artworkDetail = workspace.detailSettings(settings.artworkDetail),
        )
        val effectiveBottomPadding = if (style == DetailPresentationStyle.SIDE_PANEL) bottomPadding else bottomPadding + 72.dp

        @Composable
        fun renderSingleInspector(tabIllust: IllustSummaryDto?, tabItem: PtiloArtworkItem?, tabNovel: NovelSummaryDto?) {
            DetailInspectorHost(
                illust = tabIllust,
                artworkItem = tabItem,
                artworkTabs = if (tabIllust != null && showArtworkTabPicker(workspace.artworkTabs.size, settings.hideSingleArtworkTab)) {
                    {
                        ArtworkTabPicker(
                            tabs = workspace.artworkTabs,
                            activeId = tabIllust.id,
                            settings = settings,
                            onSelect = { dto ->
                                val item = workspace.artworkItemTabs.firstOrNull { it.toIllustSummaryDto().id == dto.id }
                                    ?: externalArtworksById[dto.id]
                                if (item != null) manager.openArtworkInWorkspace(workspace.workspaceId, item)
                                else manager.openArtworkInWorkspace(workspace.workspaceId, dto)
                            },
                            onClose = { manager.closeArtworkTab(workspace.workspaceId, it) }
                        )
                    }
                } else null,
                novel = tabNovel,
                settings = detailSettings,
                pixivUseCases = pixivUseCases,
                presentationStyle = style,
                isPhone = isPhone,
                isWideOverlay = isWideOverlay,
                bottomPadding = effectiveBottomPadding,
                onChangeStyle = { nextStyle, nextSide -> manager.updatePresentation(workspace.workspaceId, nextStyle, nextSide) },
                onToggleSidebarPinned = { pinned ->
                    manager.updatePresentation(workspace.workspaceId, workspace.presentationState.style, workspace.presentationState.sidebarSide, pinned = pinned)
                },
                onChangeSidebarWidth = { width -> manager.updateSidebarWidth(workspace.workspaceId, width) },
                onUpdateSettings = { updated ->
                    onUpdateSettings(updated.withSharedDetailLayout(settings).copy(
                        cards = updated.cards.copy(cardShowAuthorAvatar = settings.cards.cardShowAuthorAvatar)
                    ))
                },
                onClose = closeLocalDetail,
                onOpenArtist = { target ->
                    if (target.authorId > 0L) manager.openArtist(artistId = target.authorId, artistName = target.authorName, defaultPresentation = workspace.presentationState)
                },
                onOpenAuthor = { authorRef -> manager.openArtist(authorRef = authorRef, defaultPresentation = workspace.presentationState) },
                onOpenSeries = onOpenSeries,
                onSelectRelated = { related -> manager.openArtworkInWorkspace(workspace.workspaceId, related) },
                onSelectRelatedArtwork = { relatedItem -> manager.openArtworkInWorkspace(workspace.workspaceId, relatedItem) },
                onOpenViewer = onOpenViewer,
                onTagClick = onSearchTag,
                onBookmarkUpdated = { toggled ->
                    works = works.map { if (it.id == toggled.id) toggled else it }
                    bookmarks = bookmarks.map { if (it.id == toggled.id) toggled else it }
                    manager.openArtworkInWorkspace(workspace.workspaceId, toggled)
                },
                onDownloadRequested = { illust ->
                    scope.launch {
                        onShowMessage("开始下载 #${illust.id}...")
                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                    }
                },
                onStartReadingNovel = { novel -> manager.openNovel(novel.id, novel.title, novel.coverUrl, novelNavigation?.accountId) },
                onPinNovelBubble = { novel ->
                    manager.openNovel(novel.id, novel.title, novel.coverUrl, novelNavigation?.accountId, focus = false)
                    onShowMessage("已将《${novel.title.ifBlank { "小说 #${novel.id}" }}》挂入气泡栏")
                },
                onOpenNovelAuthor = { uid, name ->
                    if (uid > 0L && uid != workspace.artistId) manager.openArtist(artistId = uid, artistName = name, defaultPresentation = workspace.presentationState)
                    else if (uid == workspace.artistId) closeLocalDetail()
                },
                onSelectRelatedNovel = { related -> manager.openNovelInWorkspace(workspace.workspaceId, related) },
                onNovelTagClick = { tag -> novelNavigation?.search?.invoke(tag) },
                onNovelBookmarkUpdated = { toggled ->
                    manager.openNovelInWorkspace(workspace.workspaceId, toggled)
                    novelNavigation?.updateBookmark(toggled)
                },
                onMessage = onShowMessage,
                onRequireAuth = onRequireAuth,
                onCollapsePlaceholder = closeLocalDetail,
                spotlightContext = DetailSpotlightContext.ARTIST_WORKSPACE
            )
        }

        Box(modifier = detailContainerModifier) {
            liveArtworkTabs.forEach { tabItem ->
                key(tabItem.key) {
                    val tabSummary = workspace.artworkTabs.firstOrNull { it.id == tabItem.toIllustSummaryDto().id } ?: tabItem.toIllustSummaryDto()
                    PtiloKeepAliveDetailSlot(visible = activeNovel == null && tabItem.key == activeTabKey, modifier = detailContainerModifier) {
                        renderSingleInspector(tabIllust = tabSummary, tabItem = tabItem, tabNovel = null)
                    }
                }
            }
            if (activeNovel != null) {
                key("novel_${activeNovel.id}") {
                    PtiloKeepAliveDetailSlot(visible = true, modifier = detailContainerModifier) {
                        renderSingleInspector(tabIllust = null, tabItem = null, tabNovel = activeNovel)
                    }
                }
            }
        }
    }

    // 桌面/平板端限定在内容区内的圆角悬浮容器（保留左侧栏与四周留白，点击外缘可收起回发现流）
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(18f)
            .then(
                if (!isPhone) {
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
        val sheetShape = if (isPhone) RoundedCornerShape(0.dp) else shapes.extraLarge
        Surface(
            shape = sheetShape,
            color = colorScheme.surface,
            tonalElevation = if (isPhone) 0.dp else 4.dp,
            shadowElevation = if (isPhone) 0.dp else 12.dp,
            border = if (isPhone) null else BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize().then(if (isPhone) Modifier.statusBarsPadding() else Modifier)) {
                    // 主工作区内容（同界面共享侧栏多标签详情与画师网格）
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = showDockedLeft,
                            enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { -it },
                            exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { -it }
                        ) {
                            Box(modifier = Modifier.fillMaxHeight()) {
                                renderWorkspaceDetail(DetailPresentationStyle.SIDE_PANEL, false)
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val allVisualWorks = remember(works, manga) { (works + manga).distinctBy { it.id } }
                            val activeVisualList = when (currentTab) {
                                ArtistTabIds.ALL -> allVisualWorks
                                ArtistTabIds.MANGA -> manga
                                ArtistTabIds.BOOKMARKS -> if (bookmarkSegment == 0) bookmarks else emptyList()
                                else -> works
                            }
                            val openArtistScopedSearch = LocalOpenArtistScopedSearch.current
                            ArtistWorkspaceToolbar(
                                artistName = profile?.name ?: workspace.artistName,
                                artistId = workspace.artistId,
                                avatarUrl = profile?.avatarUrl ?: workspace.avatarUrl,
                                settings = settings,
                                tabs = orderedArtistTabs,
                                selectedTab = currentTab,
                                workCount = works.size,
                                bookmarkCount = bookmarks.size,
                                followed = profile?.isFollowed == true,
                                followEnabled = profile != null && !followBusy,
                                onSearchInArtist = openArtistScopedSearch?.let { openSearch ->
                                    {
                                        openSearch(
                                            SearchArtistFilter(
                                                userId = workspace.artistId,
                                                name = profile?.name ?: workspace.artistName,
                                                avatarUrl = profile?.avatarUrl ?: workspace.avatarUrl
                                            )
                                        )
                                    }
                                },
                                recallRequest = novelNavigation?.let { nav ->
                                    when (currentTab) {
                                        ArtistTabIds.ALL, ArtistTabIds.ILLUST, ArtistTabIds.MANGA -> ptiloRecallRequest(
                                            PtiloRecallSourceIds.ARTIST_WORKS, nav.accountId,
                                            "artistId" to workspace.artistId.toString(), "contentType" to "artwork", "tab" to "works"
                                        )
                                        ArtistTabIds.BOOKMARKS -> ptiloRecallRequest(
                                            PtiloRecallSourceIds.ARTIST_WORKS, nav.accountId,
                                            "artistId" to workspace.artistId.toString(), "contentType" to "artwork", "tab" to "bookmarks"
                                        )
                                        ArtistTabIds.NOVEL -> ptiloRecallRequest(
                                            PtiloRecallSourceIds.ARTIST_WORKS, nav.accountId,
                                            "artistId" to workspace.artistId.toString(), "contentType" to "novel"
                                        )
                                        else -> null
                                    }
                                },
                                onOpenRecall = novelNavigation?.let { nav -> nav::openRecall },
                                onSelectTab = { manager.setActiveArtistSubTab(workspace.workspaceId, it) },
                                onChangeFollow = { follow ->
                                    if (externalArtist != null) {
                                        onUpdateSettings(toggleExternalAuthorFollow(externalArtist, follow, settings))
                                        profile = profile?.copy(isFollowed = follow)
                                        onShowMessage(
                                            if (follow) "已本地关注 ${externalArtist.name}（已同步至动态页）"
                                            else "已取消关注 ${externalArtist.name}"
                                        )
                                    } else if (!followBusy) {
                                        followBusy = true
                                        scope.launch {
                                            try {
                                                val res = if (follow) pixivUseCases.followUser(workspace.artistId)
                                                else pixivUseCases.unfollowUser(workspace.artistId)
                                                if (res.ok) {
                                                    profile = profile?.copy(isFollowed = follow)
                                                    onShowMessage(if (follow) "已关注 ${workspace.artistName}" else "已取消关注")
                                                } else {
                                                    onShowMessage(res.error?.message ?: "操作失败")
                                                }
                                            } finally {
                                                followBusy = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                profile = profile,
                                mangaCount = manga.size
                            )

                            AnimatedVisibility(visible = multiSelectMode && showRangeSelectPanel && activeVisualList.isNotEmpty()) {
                                PtiloWorkspaceRangeSelectPanel(
                                    allItems = activeVisualList,
                                    selectedIds = selectedWorkIds,
                                    onApplySelection = { selectedWorkIds = it },
                                    onClosePanel = { showRangeSelectPanel = false }
                                )
                            }

                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) { tabIndex ->
                                val minCardWidth = if (isPhone) settings.cardMinWidthDp.coerceIn(135, 165).dp else settings.cardMinWidthDp.coerceIn(140, 320).dp
                                val gridSpacing = settings.cardGridSpacingDp.coerceIn(4, 24).dp
                                when (tabIndex) {
                                    ArtistTabIds.ALL -> {
                                        val novelSnapshot = novelFeed?.snapshot ?: FeedSnapshot()
                                        if (loading && allVisualWorks.isEmpty() && novelSnapshot.items.isEmpty()) {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载作者全部作品" })
                                            }
                                        } else if (allVisualWorks.isEmpty() && novelSnapshot.items.isEmpty()) {
                                            ExpressiveEmptyCard(
                                                title = "暂无公开作品",
                                                subtitle = "该作者尚未发布公开插画、漫画或小说。",
                                                actionLabel = null,
                                                onAction = {}
                                            )
                                        } else {
                                            PtiloUnifiedFeedLayout(
                                                lens = PtiloMediaLens.ALL,
                                                illustItems = allVisualWorks,
                                                novelSnapshot = novelSnapshot,
                                                settings = settings.copy(cards = settings.cards.copy(cardShowAuthorAvatar = false)),
                                                layoutMode = settings.artistFeedLayout,
                                                selectedIllustId = workspace.activeWorkId,
                                                bottomPadding = bottomPadding + 88.dp,
                                                minCardWidth = minCardWidth,
                                                spacing = gridSpacing,
                                                onSelectIllust = { illust -> manager.openArtworkInWorkspace(workspace.workspaceId, illust) },
                                                onQuickDownload = { illust ->
                                                    scope.launch {
                                                        onShowMessage("开始下载 #${illust.id}...")
                                                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                                                    }
                                                },
                                                onOpenNovel = { novel -> manager.openNovelInWorkspace(workspace.workspaceId, novel) },
                                                onSearchTag = { tag -> novelNavigation?.search?.invoke(tag) },
                                                onLoadMoreNovels = { novelFeed?.loadMore() },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    ArtistTabIds.NOVEL -> if (novelNavigation != null) {
                                        PtiloNovelFeed(
                                            source = NovelFeedSource.Author(workspace.artistId),
                                            pixiv = pixivUseCases,
                                            accountId = novelNavigation.accountId,
                                            bottomPadding = bottomPadding + 84.dp,
                                            onOpenNovel = { novel -> manager.openNovelInWorkspace(workspace.workspaceId, novel) },
                                            feedState = novelFeed,
                                            onSearchTag = { novelNavigation.search(it) }
                                        )
                                    }
                                    ArtistTabIds.MANGA_SERIES -> ArtistMangaSeriesTabContent(
                                        items = mangaSeries,
                                        loading = loading,
                                        settings = settings,
                                        bottomPadding = bottomPadding + 84.dp,
                                        onOpenSeries = onOpenSeries
                                    )
                                    ArtistTabIds.NOVEL_SERIES -> ArtistNovelSeriesTabContent(
                                        items = novelSeries,
                                        loading = loading,
                                        bottomPadding = bottomPadding + 84.dp,
                                        onOpenNovelSeries = { sid, stitle -> manager.openNovelSeries(sid, stitle) }
                                    )
                                    ArtistTabIds.INFO -> ArtistInfoTabContent(
                                        artistId = workspace.artistId,
                                        fallbackName = workspace.artistName,
                                        fallbackAvatar = workspace.avatarUrl,
                                        profile = profile,
                                        settings = settings,
                                        pixivUseCases = pixivUseCases,
                                        bottomPadding = bottomPadding + 84.dp,
                                        onShowMessage = onShowMessage
                                    )
                                    else -> {
                                        val isBookmarksTab = tabIndex == ArtistTabIds.BOOKMARKS
                                        val rawItems = when (tabIndex) {
                                            ArtistTabIds.MANGA -> manga
                                            ArtistTabIds.BOOKMARKS -> bookmarks
                                            else -> works
                                        }
                                        val topTags = remember(rawItems, isBookmarksTab) {
                                            if (isBookmarksTab) emptyList()
                                            else rawItems.flatMap { it.tags }.filter { it.isNotBlank() }
                                                .groupingBy { it }.eachCount()
                                                .entries.sortedByDescending { it.value }.take(14)
                                                .map { it.key to it.value }
                                        }
                                        val displayItems = remember(rawItems, selectedTagFilter) {
                                            val tag = selectedTagFilter ?: return@remember rawItems
                                            rawItems.filter { it.tags.contains(tag) }
                                        }
                                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (isBookmarksTab) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    FilterChip(
                                                        selected = bookmarkSegment == 0,
                                                        onClick = { bookmarkSegment = 0 },
                                                        label = { Text("插画 / 漫画收藏") },
                                                        shape = CircleShape
                                                    )
                                                    FilterChip(
                                                        selected = bookmarkSegment == 1,
                                                        onClick = { bookmarkSegment = 1 },
                                                        label = { Text("小说收藏") },
                                                        shape = CircleShape
                                                    )
                                                }
                                            } else if (topTags.isNotEmpty()) {
                                                ArtistTagFilterStrip(
                                                    tags = topTags,
                                                    selectedTag = selectedTagFilter,
                                                    onSelectTag = { selectedTagFilter = it }
                                                )
                                            }
                                            if (isBookmarksTab && bookmarkSegment == 1) {
                                                val entries = remember(bookmarkNovels) { bookmarkNovels.map { NovelFeedEntry(it) } }
                                                PtiloNovelFeedList(
                                                    snapshot = FeedSnapshot(items = entries, loading = loading && !bookmarkNovelsLoaded),
                                                    bottomPadding = bottomPadding + 84.dp,
                                                    onRefresh = {
                                                        scope.launch {
                                                            loading = true
                                                            bookmarkNovels = pixivUseCases.getUserBookmarkNovels(workspace.artistId, limit = 40).data?.items.orEmpty()
                                                            bookmarkNovelsLoaded = true
                                                            loading = false
                                                        }
                                                    },
                                                    onRetry = {},
                                                    onLoadMore = {},
                                                    onOpenNovel = { novel -> manager.openNovelInWorkspace(workspace.workspaceId, novel) },
                                                    onSearchTag = { tag -> novelNavigation?.search?.invoke(tag) }
                                                )
                                            } else when {
                                                loading && displayItems.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载画师作品" })
                                                }
                                                displayItems.isEmpty() -> ExpressiveEmptyCard(
                                                    title = "暂无公开作品",
                                                    subtitle = when (tabIndex) {
                                                        ArtistTabIds.MANGA -> "该画师尚未发布公开漫画。"
                                                        ArtistTabIds.BOOKMARKS -> "该画师未公开收藏列表。"
                                                        else -> "该画师尚未发布公开插画。"
                                                    },
                                                    actionLabel = null,
                                                    onAction = {}
                                                )
                                                else -> {
                                                    val effectiveCardSettings = if (!isBookmarksTab) {
                                                        settings.copy(cards = settings.cards.copy(cardShowAuthorAvatar = false))
                                                    } else settings
                                                    PtiloIllustFeedLayout(
                                                        items = displayItems,
                                                        settings = effectiveCardSettings,
                                                        layoutMode = settings.artistFeedLayout,
                                                        selectedId = workspace.activeWorkId,
                                                        bottomPadding = bottomPadding + 88.dp,
                                                        minCardWidth = minCardWidth,
                                                        spacing = gridSpacing,
                                                        multiSelectMode = multiSelectMode,
                                                        selectedIds = selectedWorkIds,
                                                        itemKey = { _, illust -> "${workspace.workspaceId}_${tabIndex}_${illust.id}" },
                                                        onSelectIllust = { illust ->
                                                            if (multiSelectMode) {
                                                                selectedWorkIds = if (illust.id in selectedWorkIds) selectedWorkIds - illust.id else selectedWorkIds + illust.id
                                                            } else {
                                                                val extItem = externalArtworksById[illust.id]
                                                                if (extItem != null) manager.openArtworkInWorkspace(workspace.workspaceId, extItem)
                                                                else manager.openArtworkInWorkspace(workspace.workspaceId, illust)
                                                            }
                                                        },
                                                        onLongClickIllust = { illust ->
                                                            if (!multiSelectMode) {
                                                                multiSelectMode = true
                                                                showRangeSelectPanel = true
                                                                selectedWorkIds = selectedWorkIds + illust.id
                                                            }
                                                        },
                                                        onQuickDownload = { illust ->
                                                            scope.launch {
                                                                onShowMessage("开始下载 #${illust.id}...")
                                                                val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                                                onShowMessage(if (res.ok) "已下载 #${illust.id}" else res.error?.message)
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showDockedRight,
                            enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it },
                            exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { it }
                        ) {
                            Box(modifier = Modifier.fillMaxHeight()) {
                                renderWorkspaceDetail(DetailPresentationStyle.SIDE_PANEL, false)
                            }
                        }
                    }
                }

                ArtistWorkspaceDock(
                    hasActiveWork = hasLocalDetail,
                    multiSelectMode = multiSelectMode,
                    selectedCount = selectedWorkIds.size,
                    onBack = { manager.navigateBackInWorkspace() },
                    onToggleRangeSelect = { showRangeSelectPanel = !showRangeSelectPanel },
                    onEnterSelection = {
                        multiSelectMode = true
                        showRangeSelectPanel = true
                    },
                    onExitSelection = {
                        multiSelectMode = false
                        showRangeSelectPanel = false
                        selectedWorkIds = emptySet()
                    },
                    onDownload = {
                        if (currentTab == ArtistTabIds.NOVEL || (currentTab == ArtistTabIds.BOOKMARKS && bookmarkSegment == 1)) {
                            val novels = if (currentTab == ArtistTabIds.NOVEL) {
                                novelFeed?.snapshot?.items.orEmpty().map { it.novel }
                            } else bookmarkNovels
                            if (novels.isEmpty()) onShowMessage("当前列表暂无可下载或合并的小说")
                            else novelMergeCandidates = novels.map { it.toMergeCandidate() }
                            return@ArtistWorkspaceDock
                        }
                        val source = when (currentTab) {
                            ArtistTabIds.MANGA -> "画师漫画"
                            ArtistTabIds.BOOKMARKS -> "画师收藏"
                            ArtistTabIds.ALL -> "画师全部插画与漫画"
                            else -> "画师插画"
                        }
                        val targetItems = when (currentTab) {
                            ArtistTabIds.MANGA -> manga
                            ArtistTabIds.BOOKMARKS -> bookmarks
                            ArtistTabIds.ALL -> (works + manga).distinctBy { it.id }
                            else -> works
                        }
                        val ids = if (multiSelectMode) {
                            selectedWorkIds.toList()
                        } else {
                            targetItems.map { it.id }
                        }
                        if (ids.isEmpty()) {
                            onShowMessage("当前列表暂无可下载作品")
                        } else {
                            batchConfirmState = BatchDownloadConfirmState(
                                artistName = profile?.name ?: workspace.artistName,
                                illustIds = ids,
                                scopeDescription = if (multiSelectMode) {
                                    "多选列表已勾选的 ${ids.size} 个作品"
                                } else {
                                    "${source}当前已加载的 ${ids.size} 个作品"
                                }
                            )
                        }
                    },
                    onOpenAnother = {
                        val ref = workspace.resolvedAuthorRef
                        if (ref != null) {
                            manager.openArtist(
                                authorRef = ref.copy(
                                    name = profile?.name?.ifBlank { ref.name } ?: ref.name,
                                    avatarUrl = profile?.avatarUrl?.ifBlank { ref.avatarUrl } ?: ref.avatarUrl
                                ),
                                defaultPresentation = workspace.presentationState,
                                forceNew = true
                            )
                        } else {
                            manager.openArtist(
                                artistId = workspace.artistId,
                                artistName = profile?.name ?: workspace.artistName,
                                avatarUrl = profile?.avatarUrl ?: workspace.avatarUrl,
                                defaultPresentation = workspace.presentationState,
                                forceNew = true
                            )
                        }
                        onShowMessage("已为 ${workspace.displayTitle} 新建独立工作区")
                    },
                    onDismiss = { manager.dismissWorkspace(workspace.workspaceId) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                        .zIndex(14f)
                ) {
                    // 手机端由底栏右上方的独立气泡承担入口。
                    val mergeBubblesInBottomBar = settings.activeDockProfile.workspaceBubblesInBottomDock
                    if (!isPhone && mergeBubblesInBottomBar && manager.workspaces.isNotEmpty()) {
                        PtiloBottomBarWorkspaceChip(manager = manager, settings = settings)
                    }
                }

                // 悬浮侧栏（取消固定时）
                AnimatedVisibility(
                    visible = hasLocalDetail && effectiveStyle == DetailPresentationStyle.SIDE_PANEL && !workspace.presentationState.sidebarPinned,
                    modifier = Modifier.zIndex(20f),
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) {
                        if (sidebarSide == DetailSidebarSide.RIGHT) it else -it
                    },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) {
                        if (sidebarSide == DetailSidebarSide.RIGHT) it else -it
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.24f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                closeLocalDetail()
                            },
                        contentAlignment = if (sidebarSide == DetailSidebarSide.RIGHT) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(modifier = Modifier.fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                            renderWorkspaceDetail(DetailPresentationStyle.SIDE_PANEL, false)
                        }
                    }
                }

                // 悬浮居中详情
                AnimatedVisibility(
                    visible = hasLocalDetail && effectiveStyle == DetailPresentationStyle.FLOATING_CENTER,
                    modifier = Modifier.zIndex(20f),
                    enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
                    exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable {
                                closeLocalDetail()
                            }
                            .then(if (isPhone) Modifier.statusBarsPadding() else Modifier)
                            .padding(if (isPhone) 8.dp else 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                            renderWorkspaceDetail(DetailPresentationStyle.FLOATING_CENTER, !isPhone)
                        }
                    }
                }

                // 圆顶展开详情
                AnimatedVisibility(
                    visible = hasLocalDetail && effectiveStyle == DetailPresentationStyle.DOME_SHEET,
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.50f))
                            .clickable {
                                closeLocalDetail()
                            },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                            color = colorScheme.surfaceContainerLow,
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(if (isPhone) 0.95f else 0.92f)
                                .then(if (isPhone) Modifier.statusBarsPadding() else Modifier)
                                .clickable(enabled = false) {}
                        ) {
                            renderWorkspaceDetail(DetailPresentationStyle.DOME_SHEET, !isPhone)
                        }
                    }
                }
            }
        }
    }
    batchConfirmState?.takeIf { LocalWorkspaceActive.current }?.let { confirm ->
        PtiloBatchDownloadConfirmDialog(
            state = confirm,
            onConfirm = {
                val ids = confirm.illustIds
                batchConfirmState = null
                scope.launch {
                    onShowMessage("开始批量下载 ${ids.size} 个作品...")
                    val res = downloadUseCases.downloadIllustrations(ids)
                    onShowMessage(if (res.ok) "已完成 ${res.data?.items?.size ?: 0} / ${ids.size} 个作品下载" else res.error?.message)
                }
                if (multiSelectMode) {
                    multiSelectMode = false
                    showRangeSelectPanel = false
                    selectedWorkIds = emptySet()
                }
            },
            onDismiss = { batchConfirmState = null }
        )
    }
    if (LocalWorkspaceActive.current) {
        org.nsh07.pomodoro.ui.PtiloNovelMergeStudioHost(
            candidates = novelMergeCandidates,
            downloadUseCases = downloadUseCases,
            onDismiss = { novelMergeCandidates = null },
            onShowMessage = onShowMessage
        )
    }
}
