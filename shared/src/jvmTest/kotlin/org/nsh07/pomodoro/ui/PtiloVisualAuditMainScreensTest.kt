package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.hub.LocalGlobalHubController
import org.nsh07.pomodoro.ui.hub.PtiloGlobalHubController
import org.nsh07.pomodoro.ui.hub.PtiloGlobalHubOverlay
import org.nsh07.pomodoro.ui.mirror.PtiloBookmarkMirrorView
import org.nsh07.pomodoro.ui.motionshowcase.MotionShowcaseScreen
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelRecommendationPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewBatchSnapshot
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.quickreview.QuickReviewSource
import org.nsh07.pomodoro.ui.quickreview.stack.StackReviewSettingsPane
import org.nsh07.pomodoro.ui.stats.PtiloStatisticsPage
import org.nsh07.pomodoro.ui.workspace.BubbleBarVisualState
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceBubbleBarOverlay
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.GlobalHubMenuLayout
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.ShaftSearchFilterV3
import kotlin.test.Test

class PtiloVisualAuditMainScreensTest {

    @Test
    fun captureShellAndHubScreenshots() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            runVisualAuditCapture(viewport, platform, "01_shell_discover_light") {
                VisualAuditShellHost(env, viewport, activeTab = PtiloTab.DISCOVER) { tier, bottomPad ->
                    PtiloDiscoverShelfContent(
                        shelves = VisualAuditFixtures.discoverShelves,
                        isLoading = false,
                        error = null,
                        moduleOrder = DiscoverShelfModule.entries,
                        isReordering = false,
                        showChannels = true,
                        settings = env.settings,
                        windowTier = tier,
                        selectedId = 101L,
                        isLoggedIn = true,
                        bottomPadding = bottomPad
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "01b_shell_discover_dark") {
                VisualAuditShellHost(env, viewport, activeTab = PtiloTab.DISCOVER, darkTheme = true) { tier, bottomPad ->
                    PtiloDiscoverShelfContent(
                        shelves = VisualAuditFixtures.discoverShelves,
                        isLoading = false,
                        error = null,
                        moduleOrder = DiscoverShelfModule.entries,
                        isReordering = false,
                        showChannels = true,
                        settings = env.settings,
                        windowTier = tier,
                        selectedId = null,
                        isLoggedIn = true,
                        bottomPadding = bottomPad
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "01c_shell_floating_islands") {
                VisualAuditShellHost(
                    env,
                    viewport,
                    activeTab = PtiloTab.RECOMMEND,
                    floatingIslands = true
                ) { tier, bottomPad ->
                    PtiloRecommendPage(
                        rankingPreviewItems = VisualAuditFixtures.illusts.take(4),
                        recommendedItems = VisualAuditFixtures.illusts,
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = tier,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = bottomPad,
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onOpenFullRanking = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onSelectTagSearch = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "02_workspace_bubbles_and_hub") {
                VisualAuditHost(env, viewport) {
                    val manager = remember {
                        WorkspaceManager(
                            initialWorkspaces = listOf(
                                VisualAuditFixtures.sampleArtistWorkspace,
                                VisualAuditFixtures.sampleArtistWorkspace.copy(workspaceId = "ws-2", artistId = 12L, artistName = "sheep")
                            ),
                            initialSelectedId = VisualAuditFixtures.sampleArtistWorkspace.workspaceId
                        ).apply { setBarState(BubbleBarVisualState.EXPANDED) }
                    }
                    val controller = remember {
                        PtiloGlobalHubController().apply { if (!expanded) toggle() }
                    }
                    val tier = PtiloWindowTier.fromWidth(viewport.width)
                    Box(Modifier.fillMaxSize()) {
                        PtiloRecommendPage(
                            rankingPreviewItems = VisualAuditFixtures.illusts.take(3),
                            recommendedItems = VisualAuditFixtures.illusts,
                            trendingTags = VisualAuditFixtures.trendingTags,
                            hasMore = false,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = tier,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp,
                            onRefresh = {},
                            onLoadMore = {},
                            onOpenLogin = {},
                            onOpenFullRanking = {},
                            onSelectIllust = {},
                            onQuickDownload = {},
                            onSelectTagSearch = {}
                        )
                        PtiloWorkspaceBubbleBarOverlay(
                            manager = manager,
                            settings = env.settings,
                            windowTier = tier,
                            hasSideRail = tier != PtiloWindowTier.PHONE,
                            onSelectWorkspace = {},
                            onDismissWorkspace = {},
                            onOpenDiscoverFeed = {}
                        )
                        PtiloGlobalHubOverlay(
                            controller = controller,
                            workspaceManager = manager,
                            settings = env.settings,
                            collapsedTopBarActions = null,
                            topBarCollapsed = false,
                            onSelectWorkspace = {},
                            onDismissWorkspace = {},
                            onOpenDiscoverFeed = {},
                            onChangeLayout = { _: GlobalHubMenuLayout -> }
                        )
                    }
                }
            }
        }
    }

    @Test
    fun captureFeedAndSearchScreens() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            val tier = PtiloWindowTier.fromWidth(viewport.width)

            runVisualAuditCapture(viewport, platform, "04_discover_channel") {
                VisualAuditShellHost(env, viewport, PtiloTab.DISCOVER) { t, pad ->
                    DiscoverPage(
                        channel = DiscoverChannel.RANKING,
                        period = RankingPeriod.DAY,
                        items = VisualAuditFixtures.illusts,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = pad,
                        onSelectChannel = {},
                        onSelectPeriod = {},
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        headerTrailing = {
                            PtiloMediaLensSelector(selected = PtiloMediaLens.ALL, onSelect = {})
                        },
                        accountId = 1L
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "05_recommend_works") {
                VisualAuditShellHost(env, viewport, PtiloTab.RECOMMEND) { t, pad ->
                    PtiloRecommendPage(
                        rankingPreviewItems = VisualAuditFixtures.illusts.take(4),
                        recommendedItems = VisualAuditFixtures.illusts,
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = pad,
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onOpenFullRanking = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onSelectTagSearch = {},
                        showR18Tab = true
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "06_ranking_with_date") {
                VisualAuditShellHost(env, viewport, PtiloTab.RANKING) { t, pad ->
                    PtiloRankingPage(
                        period = RankingPeriod.DAY,
                        selectedDate = "2026-11-25",
                        items = VisualAuditFixtures.illusts,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = pad,
                        onSelectPeriod = {},
                        onOpenDatePicker = {},
                        onClearDate = {},
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        accountId = 1L
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "07_following") {
                VisualAuditShellHost(env, viewport, PtiloTab.FOLLOWING) { t, pad ->
                    PtiloFollowingPage(
                        restrict = "all",
                        items = VisualAuditFixtures.illusts,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = pad,
                        onSelectRestrict = {},
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "08_search_results") {
                VisualAuditShellHost(env, viewport, PtiloTab.SEARCH) { t, pad ->
                    SearchPage(
                        mode = 0,
                        query = "オリジナル 海辺",
                        sort = SearchSortType.DATE_DESC,
                        searchTarget = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
                        ai = AiFilterMode.DO_NOT_FILTER,
                        r18 = R18FilterMode.ALL,
                        sizeFilter = SearchSizeFilter.ALL,
                        items = VisualAuditFixtures.illusts,
                        userItems = VisualAuditFixtures.artists,
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        checkingPresets = false,
                        error = null,
                        bottomPadding = pad,
                        onModeChange = {},
                        onQueryChange = {},
                        onSearch = {},
                        onTogglePinQuery = {},
                        onClearSearchHistory = {},
                        onLoadMore = {},
                        onSortChange = {},
                        onSavePreset = { _, _ -> },
                        onApplyPreset = {},
                        onDeletePreset = {},
                        onTogglePresetAutoCheck = {},
                        onCheckPresetsNow = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onOpenArtist = {},
                        onQuickDownload = {},
                        filterV3 = ShaftSearchFilterV3(),
                        pixivUseCases = env.pixivUseCases
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "09_search_dashboard") {
                VisualAuditShellHost(env, viewport, PtiloTab.SEARCH) { t, pad ->
                    SearchPage(
                        mode = 0,
                        query = "",
                        sort = SearchSortType.DATE_DESC,
                        items = emptyList(),
                        userItems = emptyList(),
                        trendingTags = VisualAuditFixtures.trendingTags,
                        hasMore = false,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        checkingPresets = false,
                        error = null,
                        bottomPadding = pad,
                        onModeChange = {},
                        onQueryChange = {},
                        onSearch = {},
                        onTogglePinQuery = {},
                        onClearSearchHistory = {},
                        onLoadMore = {},
                        onSortChange = {},
                        onSavePreset = { _, _ -> },
                        onApplyPreset = {},
                        onDeletePreset = {},
                        onTogglePresetAutoCheck = {},
                        onCheckPresetsNow = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onOpenArtist = {},
                        onQuickDownload = {},
                        pixivUseCases = env.pixivUseCases
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "10_local_ranking_selector") {
                VisualAuditHost(env, viewport) {
                    PtiloLocalRankingPresetSelector(
                        presets = VisualAuditFixtures.searchPresets,
                        lastPresetId = "preset-1",
                        activeSearchPresetId = "preset-1",
                        summaries = emptyMap(),
                        windowTier = tier,
                        isPremium = true,
                        canOverwriteWithCurrent = true,
                        bottomPadding = 24.dp,
                        onSelectPreset = {},
                        onEditPreset = {},
                        onOverwritePreset = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "11_novel_recommendation") {
                VisualAuditHost(env, viewport) {
                    PtiloNovelRecommendationPage(
                        navigation = env.novelNavigation,
                        settings = env.settings,
                        bottomPadding = 24.dp,
                        onBack = {}
                    )
                }
            }
        }
    }

    @Test
    fun captureLibraryPersonalAndToolScreens() = withVisualAuditEnvironment { env ->
        VisualAuditViewports.DESKTOP_AND_MOBILE.forEach { (platform, viewport) ->
            val tier = PtiloWindowTier.fromWidth(viewport.width)

            runVisualAuditCapture(viewport, platform, "12_library_bookmarks") {
                VisualAuditShellHost(env, viewport, PtiloTab.LIBRARY) { t, pad ->
                    PtiloLibraryPage(
                        subTab = LibrarySubTab.BOOKMARKS,
                        bookmarkItems = VisualAuditFixtures.illusts,
                        historyItems = VisualAuditFixtures.illusts,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = t,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = pad,
                        accountId = 1L,
                        pixivUseCases = env.pixivUseCases,
                        onSelectSubTab = {},
                        onRefresh = {},
                        onClearHistory = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }

            if (platform == "mobile") {
                runVisualAuditCapture(viewport, platform, "12b_library_bookmarks_device_dark") {
                    VisualAuditShellHost(
                        env = env,
                        viewport = viewport,
                        activeTab = PtiloTab.LIBRARY,
                        darkTheme = true,
                        showBackButton = true,
                        subPageTitle = "收藏与历史"
                    ) { t, pad ->
                        PtiloLibraryPage(
                            subTab = LibrarySubTab.BOOKMARKS,
                            bookmarkItems = VisualAuditFixtures.illusts,
                            historyItems = VisualAuditFixtures.illusts,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = t,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = pad,
                            accountId = 1L,
                            pixivUseCases = env.pixivUseCases,
                            onSelectSubTab = {},
                            onRefresh = {},
                            onClearHistory = {},
                            onOpenLogin = {},
                            onSelectIllust = {},
                            onQuickDownload = {}
                        )
                    }
                }
            }

            runVisualAuditCapture(viewport, platform, "13_library_mirror") {
                VisualAuditHost(env, viewport) {
                    Box(Modifier.fillMaxSize().padding(16.dp)) {
                        PtiloBookmarkMirrorView(
                            accountId = 1L,
                            lens = PtiloMediaLens.ALL,
                            settings = env.settings,
                            selectedIllustId = null,
                            bottomPadding = 24.dp,
                            minCardWidth = 175.dp,
                            spacing = 10.dp,
                            onSelectIllust = {},
                            onQuickDownload = {},
                            onSwitchToOnline = {}
                        )
                    }
                }
            }

            runVisualAuditCapture(viewport, platform, "14_keep") {
                VisualAuditHost(env, viewport) {
                    PtiloKeepPageContent(
                        items = VisualAuditFixtures.illusts,
                        sortOrder = KeepSortOrder.RECENT,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = tier,
                        bottomPadding = 24.dp,
                        onChangeSort = {},
                        onRefresh = {},
                        onRemoveKeep = {},
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "15_watch_later") {
                VisualAuditHost(env, viewport) {
                    PtiloWatchLaterPage(
                        selectedId = null,
                        settings = env.settings,
                        windowTier = tier,
                        bottomPadding = 24.dp,
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "16_r18") {
                VisualAuditHost(env, viewport) {
                    PtiloR18Page(
                        mode = R18ChannelMode.DAY_R18,
                        items = VisualAuditFixtures.illusts,
                        hasMore = true,
                        selectedId = null,
                        settings = env.settings,
                        windowTier = tier,
                        isLoading = false,
                        error = null,
                        isLoggedIn = true,
                        bottomPadding = 24.dp,
                        onSelectMode = {},
                        onRefresh = {},
                        onLoadMore = {},
                        onOpenLogin = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        accountId = 1L
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "17_recommendation_history", settleRealIoMs = 350L) {
                VisualAuditHost(env, viewport) {
                    RecommendationHistoryPage(
                        accountId = 1L,
                        settings = env.settings,
                        pixiv = env.pixivUseCases,
                        bottomPadding = 24.dp,
                        detailOpen = false,
                        embedded = false,
                        windowTier = tier,
                        onBack = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onUpdateSettings = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "18_downloads") {
                VisualAuditShellHost(env, viewport, PtiloTab.DOWNLOADS) { t, pad ->
                    DownloadsPage(
                        tasks = VisualAuditFixtures.tasks,
                        settings = env.settings,
                        bottomPadding = pad,
                        onRefresh = {},
                        onCancel = {},
                        onOpenFolder = {},
                        windowTier = t
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "19_quick_review_start") {
                VisualAuditHost(env, viewport) {
                    QuickReviewPage(
                        state = QuickReviewPageState(),
                        settings = env.settings,
                        windowTier = tier,
                        selectedIllustId = null,
                        bottomPadding = 24.dp,
                        hasAccount = true,
                        accountId = 1L,
                        onAction = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenNovel = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "20_quick_review_grid") {
                VisualAuditHost(env, viewport) {
                    QuickReviewPage(
                        state = QuickReviewPageState(
                            batch = QuickReviewBatchSnapshot(
                                id = "batch-1",
                                accountId = 1L,
                                createdAt = 1_700_000_000_000L,
                                workIds = VisualAuditFixtures.illusts.map { it.id },
                                works = VisualAuditFixtures.illusts,
                                source = QuickReviewSource.FOLLOWING
                            ),
                            reviewedCount = 2,
                            canUndo = true,
                            sourceLabel = "关注动态"
                        ),
                        settings = env.settings,
                        windowTier = tier,
                        selectedIllustId = null,
                        bottomPadding = 24.dp,
                        hasAccount = true,
                        accountId = 1L,
                        onAction = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenNovel = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "21_quick_review_stack_lab") {
                VisualAuditHost(env, viewport) {
                    StackReviewSettingsPane(
                        settings = env.settings,
                        onUpdateSettings = {},
                        bottomPadding = 24.dp,
                        onBack = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "22_statistics") {
                VisualAuditShellHost(env, viewport, PtiloTab.STATS) { t, pad ->
                    PtiloStatisticsPage(
                        accountId = 1L,
                        windowTier = t,
                        bottomPadding = pad,
                        onSearchTag = {},
                        onShowMessage = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "23_me") {
                VisualAuditShellHost(env, viewport, PtiloTab.ME) { t, pad ->
                    PtiloMePage(
                        authStatus = VisualAuditFixtures.authStatus,
                        settings = env.settings,
                        windowTier = t,
                        bookmarkItems = VisualAuditFixtures.illusts,
                        historyItems = VisualAuditFixtures.illusts,
                        tasks = VisualAuditFixtures.tasks,
                        bottomPadding = pad,
                        onOpenAuth = {},
                        onOpenPersonalProfile = {},
                        onOpenFollowingUsers = {},
                        onNavigateSub = {},
                        onOpenCardCustomize = {},
                        onOpenDockCustomize = {}
                    )
                }
            }

            runVisualAuditCapture(viewport, platform, "24_motion_showcase") {
                VisualAuditHost(env, viewport) {
                    MotionShowcaseScreen(onBack = {})
                }
            }
        }
    }
}
