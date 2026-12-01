package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.saveable.rememberSaveable
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensMenuButton
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.novelfeed.ptiloMediaLensPreference
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.nsh07.pomodoro.ui.pages.PtiloBookmarkTagManagerSheet
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getAllIllustBookmarkTags
import org.ptilo.core.application.getAllNovelBookmarkTags
import org.ptilo.core.application.migrateBookmarkTag
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.archive_filled
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clocks
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore

enum class LibrarySubTab(val label: String) {
    BOOKMARKS("我的收藏"),
    LOCAL_SOURCES("站点收藏"),
    KEEP("留存"),
    WATCH_LATER("稍后再看"),
    HISTORY("浏览历史"),
    RECOMMENDATION_HISTORY("推荐历史")
}

fun librarySubTabIcon(tab: LibrarySubTab): DrawableResource = when (tab) {
    LibrarySubTab.BOOKMARKS -> Res.drawable.bookmark
    LibrarySubTab.LOCAL_SOURCES -> Res.drawable.favorite
    LibrarySubTab.KEEP -> Res.drawable.archive_filled
    LibrarySubTab.WATCH_LATER -> Res.drawable.clocks
    LibrarySubTab.HISTORY -> Res.drawable.restore
    LibrarySubTab.RECOMMENDATION_HISTORY -> Res.drawable.recommend
}

/**
 * 独立的「收藏库」Tab（Material 3 Expressive 规范）：
 * 统一承载我的收藏、稍后再看、浏览历史与推荐历史，通过顶部媒介透镜原位混排或过滤插画与小说，
 * 不再整页切换形态而丢失导航上下文。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloLibraryPage(
    subTab: LibrarySubTab,
    bookmarkItems: List<IllustSummaryDto>,
    historyItems: List<IllustSummaryDto>,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    accountId: Long? = null,
    pixivUseCases: PixivUseCases? = null,
    shaftSource: ShaftRecommendationCacheSource? = null,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onSelectSubTab: (LibrarySubTab) -> Unit,
    onRefresh: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenPersonalProfile: () -> Unit = {},
    onOpenFollowingUsers: () -> Unit = {},
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    selectedArtworkKey: org.ptilo.core.contracts.MediaKey? = null,
    onSelectArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null,
    onQuickDownloadArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null
) {
    val motion = motionScheme
    val accountRepository: AccountRepository = koinInject()
    val feedProgressRepository: FeedProgressRepository = koinInject()
    val effectiveAccountId = accountId ?: (accountRepository.getActiveAccount()?.userId ?: 0L)
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val keepIds by PtiloKeepStore.keptIds.collectAsState()
    val localSourceBookmarks by org.nsh07.pomodoro.ui.source.PtiloLocalSourceBookmarkStore.bookmarks.collectAsState()
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }

    val novelNavigation = LocalNovelNavigation.current
    val (lens, selectLens) = ptiloMediaLensPreference(FeedMediaSurface.LIBRARY)
    var novelMarkersOnly by rememberSaveable { mutableStateOf(false) }
    var showBookmarkTagManager by rememberSaveable { mutableStateOf(false) }
    var useBookmarkMirror by rememberSaveable(settings.shaftNative.bookmarkMirrorEnabled) {
        mutableStateOf(settings.shaftNative.bookmarkMirrorEnabled)
    }
    val mirrorActive = subTab == LibrarySubTab.BOOKMARKS && isLoggedIn && effectiveAccountId > 0L &&
        !novelMarkersOnly && settings.shaftNative.bookmarkMirrorEnabled && useBookmarkMirror

    val novelSource: NovelFeedSource? = when (subTab) {
        LibrarySubTab.BOOKMARKS -> if (novelMarkersOnly) NovelFeedSource.Markers else NovelFeedSource.Bookmarks
        LibrarySubTab.HISTORY -> NovelFeedSource.History
        else -> null
    }
    val novelFeedState = if (novelNavigation != null && novelSource != null) {
        novelNavigation.feedStore.feedFor(novelSource)
    } else null
    LaunchedEffect(novelFeedState, novelSource, lens, isLoggedIn) {
        if (novelFeedState != null && novelSource != null && lens != PtiloMediaLens.PICTURES) {
            if (novelSource != NovelFeedSource.Bookmarks || isLoggedIn) {
                novelFeedState.loadIfNeeded(novelSource)
            }
        }
    }
    val novelSnapshot = novelFeedState?.snapshot ?: FeedSnapshot<NovelFeedEntry>()
    val orderedLibraryTabs = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.LIBRARY_SUB)
            .mapNotNull { key -> LibrarySubTab.entries.find { it.name == key } }
    }
    val countOf: (LibrarySubTab) -> Int = { tab ->
        when (tab) {
            LibrarySubTab.BOOKMARKS -> bookmarkItems.size
            LibrarySubTab.LOCAL_SOURCES -> localSourceBookmarks.size
            LibrarySubTab.KEEP -> keepIds.size
            LibrarySubTab.WATCH_LATER -> watchLaterItems.size
            LibrarySubTab.HISTORY -> historyItems.size
            LibrarySubTab.RECOMMENDATION_HISTORY -> 0
        }
    }

    val hasLibraryFeedItems = mirrorActive || bookmarkItems.isNotEmpty() || localSourceBookmarks.isNotEmpty() || historyItems.isNotEmpty() || watchLaterItems.isNotEmpty() || novelSnapshot.items.isNotEmpty()
    val actionSize = if (isPhone) 36.dp else 44.dp
    val showSwitchToMirrorChip = subTab == LibrarySubTab.BOOKMARKS && isLoggedIn && effectiveAccountId > 0L &&
        settings.shaftNative.bookmarkMirrorEnabled && !useBookmarkMirror
    val showNovelExtras = novelNavigation != null && subTab == LibrarySubTab.BOOKMARKS && lens != PtiloMediaLens.PICTURES
    val hasInlineExtras = showSwitchToMirrorChip || showNovelExtras

    PtiloScrollAwayHeader(
        // 桌面档同样让页头随内容滚走：固定页头会把瀑布流锁在自己的区域里滚动。
        enabled = hasLibraryFeedItems && !isLoading,
        // 加载与分页不改变当前内容流，不应把已经滚走的页头弹回来。
        resetKey = subTab to lens,
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isPhone) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isPhone) 6.dp else 10.dp)
        ) {

        // Expressive Connected Button Group 分段顶栏 + 计数徽章 + 空间自适应图标化 + 独立刷新/操作（支持自定义顺序）
        val renderTabs: @Composable (Modifier) -> Unit = { tabsMod ->
            if (isPhone) {
                PtiloQuickSwitchTabStrip(
                    items = orderedLibraryTabs,
                    selectedItem = subTab,
                    onSelect = onSelectSubTab,
                    label = { it.label },
                    icon = { librarySubTabIcon(it) },
                    count = countOf,
                    modifier = tabsMod
                )
            } else {
                PtiloConnectedTabGroup(
                    items = orderedLibraryTabs,
                    selectedItem = subTab,
                    label = { tab ->
                        val count = countOf(tab)
                        if (count > 0) "${tab.label} ($count)" else tab.label
                    },
                    onSelect = onSelectSubTab,
                    scrollable = true,
                    adaptiveLabels = true,
                    leadingIcon = { tab -> librarySubTabIcon(tab) },
                    modifier = tabsMod
                )
            }
        }
        val renderInlineExtras: @Composable (Boolean) -> Unit = { compact ->
            if (showSwitchToMirrorChip) {
                FilterChip(
                    selected = false,
                    onClick = { useBookmarkMirror = true },
                    label = {
                        Text(
                            text = if (compact) "本地镜像" else "切换到本地镜像",
                            style = typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    shape = CircleShape,
                    modifier = if (compact) Modifier.height(32.dp) else Modifier
                )
            }
            if (showNovelExtras && novelNavigation != null) {
                FilterChip(
                    selected = novelMarkersOnly,
                    onClick = { novelMarkersOnly = !novelMarkersOnly },
                    label = { Text("云端书签", style = typography.labelMedium, maxLines = 1, softWrap = false) },
                    leadingIcon = if (novelMarkersOnly) {
                        {
                            Icon(
                                painter = painterResource(Res.drawable.check),
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        }
                    } else null,
                    shape = CircleShape,
                    modifier = if (compact) Modifier.height(32.dp) else Modifier
                )
                FilledTonalButton(
                    onClick = { novelNavigation.open(null, null) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 12.dp, vertical = 4.dp),
                    modifier = if (compact) Modifier.height(32.dp) else Modifier
                ) {
                    Text(
                        text = if (compact) "导入 TXT" else "导入本地 TXT",
                        style = typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        val renderActions: @Composable () -> Unit = {
            PtiloExpressiveActionGroup {
                val reviewingMarkers = subTab == LibrarySubTab.BOOKMARKS && novelMarkersOnly && lens != PtiloMediaLens.PICTURES
                val recallSource = when (subTab) {
                    LibrarySubTab.BOOKMARKS -> if (reviewingMarkers) PtiloRecallSourceIds.NOVEL_MARKERS else PtiloRecallSourceIds.BOOKMARKS_WORKS
                    LibrarySubTab.HISTORY -> PtiloRecallSourceIds.HISTORY_WORKS
                    LibrarySubTab.WATCH_LATER -> PtiloRecallSourceIds.WATCH_LATER_WORKS.takeIf { watchLaterItems.isNotEmpty() }
                    else -> null
                }
                val recallLabel = if (reviewingMarkers) "回顾阅读书签" else "回顾当前${subTab.label}"
                val recallNeedsAccount = subTab == LibrarySubTab.BOOKMARKS
                if (recallSource != null && novelNavigation != null && (!recallNeedsAccount || novelNavigation.accountId != null)) {
                    PtiloRecallEntryAction(
                        request = ptiloRecallRequest(
                            recallSource,
                            novelNavigation.accountId,
                            "contentType" to if (reviewingMarkers || (subTab != LibrarySubTab.WATCH_LATER && lens == PtiloMediaLens.NOVELS)) {
                                "novel"
                            } else "artwork"
                        ),
                        onOpen = novelNavigation::openRecall,
                        contentDescription = recallLabel,
                        size = actionSize,
                        morphGroupKey = "library_recall",
                        morphIndex = 0
                    )
                }
                val layoutDestination = when (subTab) {
                    LibrarySubTab.BOOKMARKS -> FeedLayoutDestination.BOOKMARKS
                    LibrarySubTab.HISTORY -> FeedLayoutDestination.HISTORY
                    else -> null
                }
                if (layoutDestination != null && lens != PtiloMediaLens.NOVELS) {
                    PtiloFeedLayoutSwitch(layoutDestination, settings, size = actionSize)
                }
                if (novelNavigation != null && subTab != LibrarySubTab.WATCH_LATER && subTab != LibrarySubTab.KEEP && subTab != LibrarySubTab.LOCAL_SOURCES) {
                    PtiloMediaLensMenuButton(
                        selected = lens,
                        onSelect = selectLens,
                        size = actionSize
                    )
                }
                if (subTab == LibrarySubTab.HISTORY && (historyItems.isNotEmpty() || novelSnapshot.items.isNotEmpty())) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.delete,
                        contentDescription = "清空历史",
                        tooltipText = "清空历史",
                        size = actionSize,
                        containerColor = colorScheme.errorContainer,
                        contentColor = colorScheme.onErrorContainer,
                        morphGroupKey = "library_actions",
                        morphIndex = 0,
                        onClick = onClearHistory
                    )
                }
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    tooltipText = "刷新收藏库",
                    enabled = !(isLoading || novelSnapshot.loading),
                    size = actionSize,
                    morphGroupKey = "library_actions",
                    morphIndex = 1,
                    onClick = {
                        if (lens != PtiloMediaLens.NOVELS) onRefresh()
                        if (lens != PtiloMediaLens.PICTURES) novelFeedState?.refresh()
                    }
                )
                if (isLoggedIn && subTab == LibrarySubTab.BOOKMARKS) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.label,
                        contentDescription = "管理标签",
                        tooltipText = "管理标签",
                        selected = showBookmarkTagManager,
                        size = actionSize,
                        morphGroupKey = "library_actions",
                        morphIndex = 2,
                        onClick = { showBookmarkTagManager = true }
                    )
                }
                if (isLoggedIn && !isPhone) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.favorite,
                        contentDescription = "关注画师",
                        tooltipText = "关注画师",
                        size = actionSize,
                        morphGroupKey = "library_actions",
                        morphIndex = 3,
                        onClick = onOpenFollowingUsers
                    )
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.pfp,
                        contentDescription = "个人主页",
                        tooltipText = "个人主页",
                        size = actionSize,
                        morphGroupKey = "library_actions",
                        morphIndex = 4,
                        onClick = onOpenPersonalProfile
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val wrapPhoneHeader = isPhone || maxWidth < 540.dp
            if (wrapPhoneHeader) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    renderTabs(Modifier.fillMaxWidth())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasInlineExtras) {
                            Row(
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                renderInlineExtras(true)
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        renderActions()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    renderTabs(Modifier.weight(1f))
                    if (hasInlineExtras) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            renderInlineExtras(false)
                        }
                    }
                    renderActions()
                }
            }
        }

        } // end header Column
        }, // end header slot
        content = {
        AnimatedContent(
            targetState = subTab,
            transitionSpec = {
                val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it / 10 * direction })
                    .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { -it / 10 * direction })
            },
            modifier = Modifier.fillMaxSize()
        ) { currentTab ->
            val currentItems = if (currentTab == LibrarySubTab.BOOKMARKS) bookmarkItems else historyItems
            when {
                currentTab == LibrarySubTab.LOCAL_SOURCES -> {
                    org.nsh07.pomodoro.ui.source.PtiloLocalSourceBookmarksSection(
                        settings = settings,
                        selectedId = selectedId,
                        selectedArtworkKey = selectedArtworkKey,
                        bottomPadding = bottomPadding,
                        minCardWidth = gridMinDp,
                        spacing = spacing,
                        onSelectIllust = onSelectIllust,
                        onSelectArtwork = onSelectArtwork,
                        onQuickDownload = onQuickDownload,
                        onQuickDownloadArtwork = onQuickDownloadArtwork
                    )
                }
                currentTab == LibrarySubTab.KEEP -> {
                    PtiloKeepPage(
                        selectedId = selectedId,
                        settings = settings,
                        windowTier = windowTier,
                        bottomPadding = bottomPadding,
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload
                    )
                }
                currentTab == LibrarySubTab.WATCH_LATER -> {
                    PtiloWatchLaterPage(
                        selectedId = selectedId,
                        settings = settings,
                        windowTier = windowTier,
                        bottomPadding = bottomPadding,
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload
                    )
                }
                currentTab == LibrarySubTab.RECOMMENDATION_HISTORY -> {
                    val recType = when (lens) {
                        PtiloMediaLens.NOVELS -> org.ptilo.core.application.RecommendationHistoryUseCase.NOVEL
                        PtiloMediaLens.PICTURES -> org.ptilo.core.application.RecommendationHistoryUseCase.ILLUST
                        PtiloMediaLens.ALL -> null
                    }
                    if (pixivUseCases != null && shaftSource != null) {
                        key(accountId, recType) {
                            RecommendationHistoryPage(
                                accountId = accountId,
                                settings = settings,
                                pixiv = pixivUseCases,
                                shaftSource = shaftSource,
                                bottomPadding = bottomPadding,
                                detailOpen = selectedId != null,
                                embedded = true,
                                windowTier = windowTier,
                                onBack = { onSelectSubTab(LibrarySubTab.BOOKMARKS) },
                                onOpenLogin = onOpenLogin,
                                onSelectIllust = onSelectIllust,
                                onQuickDownload = onQuickDownload,
                                onUpdateSettings = onUpdateSettings,
                                recommendationType = recType,
                                includeArtistHistory = lens != PtiloMediaLens.NOVELS
                            )
                        }
                    } else {
                        ExpressiveEmptyCard(
                            title = "推荐历史暂不可用",
                            subtitle = "请先登录账号并刷新收藏库后重试。",
                            actionLabel = if (!isLoggedIn) "立即登录" else null,
                            onAction = onOpenLogin
                        )
                    }
                }
                currentTab == LibrarySubTab.BOOKMARKS && !isLoggedIn && !novelMarkersOnly -> {
                    ExpressiveEmptyCard(
                        title = "登录后查看你的 Pixiv 收藏",
                        subtitle = "与桌面端、CLI 共用同一登录态，收藏夹内容将自动同步。",
                        actionLabel = "立即登录",
                        onAction = onOpenLogin
                    )
                }
                mirrorActive -> {
                    org.nsh07.pomodoro.ui.mirror.PtiloBookmarkMirrorView(
                        accountId = effectiveAccountId,
                        lens = if (novelNavigation == null) PtiloMediaLens.PICTURES else lens,
                        settings = settings,
                        selectedIllustId = selectedId,
                        bottomPadding = bottomPadding,
                        minCardWidth = gridMinDp,
                        spacing = spacing,
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload,
                        onSwitchToOnline = { useBookmarkMirror = false }
                    )
                }
                (isLoading || (lens != PtiloMediaLens.PICTURES && novelSnapshot.loading)) &&
                    currentItems.isEmpty() && novelSnapshot.items.isEmpty() -> {
                    PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                        ContainedLoadingIndicator(
                            modifier = Modifier.semantics { contentDescription = "正在加载收藏库" }
                        )
                    }
                }
                error != null && currentItems.isEmpty() && currentTab == LibrarySubTab.BOOKMARKS && lens == PtiloMediaLens.PICTURES -> {
                    ExpressiveEmptyCard(
                        title = "加载收藏夹失败",
                        subtitle = error,
                        actionLabel = "重试",
                        onAction = onRefresh
                    )
                }
                (lens == PtiloMediaLens.PICTURES && currentItems.isEmpty()) ||
                    (lens == PtiloMediaLens.NOVELS && novelSnapshot.items.isEmpty()) ||
                    (lens == PtiloMediaLens.ALL && currentItems.isEmpty() && novelSnapshot.items.isEmpty()) -> {
                    ExpressiveEmptyCard(
                        title = if (currentTab == LibrarySubTab.BOOKMARKS) "还没有收藏作品" else "暂无浏览历史",
                        subtitle = if (currentTab == LibrarySubTab.BOOKMARKS) {
                            "在「发现」或「搜索」中点开任意作品，点击收藏按钮即可保存在这里。"
                        } else {
                            "查看过的插画与小说会自动记录在本地 SQLite 历史中，方便随时回看。"
                        },
                        actionLabel = null,
                        onAction = {}
                    )
                }
                else -> {
                    val effectiveLens = if (novelNavigation == null) PtiloMediaLens.PICTURES else lens
                    val streamKey = remember(currentTab, effectiveLens, novelMarkersOnly) {
                        FeedProgressStreamKey.library(
                            tab = currentTab.name.lowercase(),
                            filter = if (currentTab == LibrarySubTab.BOOKMARKS && novelMarkersOnly) "markers" else effectiveLens.name.lowercase()
                        )
                    }
                    val progressController = rememberPtiloFeedProgressController(
                        streamKey = streamKey,
                        items = currentItems,
                        repository = feedProgressRepository,
                        accountId = effectiveAccountId,
                        settings = settings
                    )
                    PtiloUnifiedFeedLayout(
                        lens = effectiveLens,
                        illustItems = currentItems,
                        novelSnapshot = novelSnapshot,
                        settings = settings,
                        layoutMode = if (currentTab == LibrarySubTab.HISTORY) settings.historyFeedLayout else settings.libraryFeedLayout,
                        selectedIllustId = selectedId,
                        bottomPadding = bottomPadding,
                        minCardWidth = gridMinDp,
                        spacing = spacing,
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload,
                        onOpenNovel = { novel -> novelNavigation?.selectNovel?.invoke(novel) },
                        onOpenAuthor = novelNavigation?.author,
                        onSearchTag = novelNavigation?.search,
                        onOpenMarker = { entry -> novelNavigation?.open(entry.novel.id, entry.markerPage) },
                        onRefreshNovels = { novelFeedState?.refresh() },
                        onRetryNovels = { novelFeedState?.retry() },
                        onLoadMoreNovels = { novelFeedState?.loadMore() },
                        progressController = progressController,
                        muteContext = org.ptilo.core.domain.MuteFilterContext.LIBRARY
                    )
                }
            }
        }
        } // end content slot
    ) // end PtiloScrollAwayHeader

    val tagManagerUseCases = pixivUseCases
    if (showBookmarkTagManager && tagManagerUseCases != null && isLoggedIn) {
        PtiloBookmarkTagManagerSheet(
            isPhone = isPhone,
            loadTags = { type, privacy ->
                val useCases = tagManagerUseCases
                val response = if (type == "novel") {
                    useCases.getAllNovelBookmarkTags(privacy)
                } else {
                    useCases.getAllIllustBookmarkTags(privacy)
                }
                response.data?.items?.map { BookmarkTagItem(it.name, it.count) }.orEmpty()
            },
            migrate = { tag, newTag, type, privacy, onProgress ->
                val response = tagManagerUseCases.migrateBookmarkTag(
                    tag = tag,
                    newTag = newTag,
                    restrict = privacy.takeIf { it != "all" },
                    workType = type,
                    requestDelayMs = 200L,
                    onProgress = onProgress
                )
                response.data ?: throw IllegalStateException(response.error?.message ?: "标签迁移失败")
            },
            onDismiss = { showBookmarkTagManager = false }
        )
    }
}

@Composable
fun ExpressiveEmptyCard(
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp
) {
    val provider = LocalExpressiveShapeProvider.current
    val emptyShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.EMPTY_STATE,
        groupKey = "empty_card_${title.hashCode()}",
        index = 0
    )
    PtiloCenteredStatusBox(modifier = modifier, bottomPadding = bottomPadding) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 30.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (provider.settings.shapeApplyEmptyStates) {
                    Surface(
                        shape = emptyShape,
                        color = colorScheme.tertiaryContainer,
                        contentColor = colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(Res.drawable.refresh),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
                Text(title, style = typography.titleLargeEmphasized, color = colorScheme.onSurface)
                Text(subtitle, style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                if (actionLabel != null) {
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onAction, shape = CircleShape) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun PtiloLibraryTopBarDesktopPreview() {
    TomatoTheme(darkTheme = false) {
        Surface {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloConnectedTabGroup(
                    items = LibrarySubTab.entries,
                    selectedItem = LibrarySubTab.BOOKMARKS,
                    label = { tab ->
                        when (tab) {
                            LibrarySubTab.BOOKMARKS -> "我的收藏 (30)"
                            LibrarySubTab.LOCAL_SOURCES -> "站点收藏 (12)"
                            LibrarySubTab.HISTORY -> "浏览历史 (60)"
                            LibrarySubTab.KEEP -> "留存"
                            LibrarySubTab.WATCH_LATER -> "稍后再看"
                            LibrarySubTab.RECOMMENDATION_HISTORY -> "推荐历史"
                        }
                    },
                    onSelect = {},
                    scrollable = true,
                    adaptiveLabels = true,
                    leadingIcon = { tab -> librarySubTabIcon(tab) },
                    modifier = Modifier.weight(1f)
                )

                PtiloExpressiveActionGroup {
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.BOOKMARKS, PtiloSettings())
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.refresh,
                        contentDescription = "刷新",
                        tooltipText = "刷新收藏库",
                        onClick = {}
                    )
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.label,
                        contentDescription = "管理标签",
                        tooltipText = "管理标签",
                        onClick = {}
                    )
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.favorite,
                        contentDescription = "关注画师",
                        tooltipText = "关注画师",
                        onClick = {}
                    )
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.pfp,
                        contentDescription = "个人主页",
                        tooltipText = "个人主页",
                        onClick = {}
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun PtiloLibraryTopBarPhonePreview() {
    TomatoTheme(darkTheme = true) {
        Surface {
            Row(
                modifier = Modifier.width(360.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloMobileTabStrip(
                    selectedIndex = 0,
                    itemCount = LibrarySubTab.entries.size,
                    modifier = Modifier.weight(1f)
                ) {
                    items(LibrarySubTab.entries.size) { index ->
                        val tab = LibrarySubTab.entries[index]
                        PtiloMobileTabChip(
                            label = tab.label,
                            selected = index == 0,
                            onClick = {},
                            index = index,
                            count = LibrarySubTab.entries.size,
                            icon = librarySubTabIcon(tab)
                        )
                    }
                }

                PtiloExpressiveActionGroup {
                    PtiloRecallEntryAction(
                        ptiloRecallRequest(PtiloRecallSourceIds.NOVEL_MARKERS, 1L, "contentType" to "novel"),
                        onOpen = {},
                        contentDescription = "回顾阅读书签"
                    )
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.BOOKMARKS, PtiloSettings())
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.refresh,
                        contentDescription = "刷新",
                        tooltipText = "刷新收藏库",
                        onClick = {}
                    )
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.label,
                        contentDescription = "管理标签",
                        tooltipText = "管理标签",
                        onClick = {}
                    )
                }
            }
        }
    }
}
