package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelCard
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelRecommendationPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPage
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.stats.PtiloStatisticsPage
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspaceToolbar
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.statistics.StatisticsRange
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PtiloAllScreensPhoneLayoutAuditTest {

    @Test
    fun discoverShelfAndChannel_fitCleanlyWithoutTitleOrMediaLensCrowding() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloDiscoverShelfContent(
                            shelves = PhoneAuditFixtures.discoverShelves,
                            isLoading = false,
                            error = null,
                            moduleOrder = DiscoverShelfModule.entries,
                            isReordering = false,
                            showChannels = true,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            selectedId = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp
                        )
                    }
                }
                waitForIdle()

                val title = requireDisplayedBounds("发现")
                val manga = requireDisplayedBounds("推荐漫画")
                val novel = requireDisplayedBounds("推荐小说")
                val refresh = requireDisplayedDescBounds("刷新")
                assertWithinViewport(title, viewport, "Discover shelf title")
                assertWithinViewport(refresh, viewport, "Discover shelf refresh")
                assertWithinViewport(manga, viewport, "Discover shelf hero 推荐漫画")
                assertWithinViewport(novel, viewport, "Discover shelf hero 推荐小说")
                assertSingleLine(manga, viewport, maxHeightDp = 42.dp, label = "Discover hero 推荐漫画")
                assertSingleLine(novel, viewport, maxHeightDp = 42.dp, label = "Discover hero 推荐小说")
                assertNoOverlap(title, refresh, "发现", "刷新")
                assertNoOverlap(manga, novel, "推荐漫画", "推荐小说")
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        DiscoverPage(
                            channel = DiscoverChannel.RANKING,
                            period = RankingPeriod.DAY,
                            items = PhoneAuditFixtures.illusts,
                            hasMore = false,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp,
                            onSelectChannel = {},
                            onSelectPeriod = {},
                            onRefresh = {},
                            onLoadMore = {},
                            onOpenLogin = {},
                            onSelectIllust = {},
                            onQuickDownload = {},
                            headerTrailing = {
                                PtiloMediaLensSelector(
                                    selected = PtiloMediaLens.ALL,
                                    onSelect = {}
                                )
                            },
                            accountId = 1L
                        )
                    }
                }
                waitForIdle()

                val channelTab = requireDisplayedBounds("排行榜")
                val allLens = requireDisplayedTextOrDescBounds("全部")
                val picLens = displayedNodesWithText("插画", substring = true).firstOrNull()?.boundsInRoot
                    ?: requireDisplayedDescBounds("插画", substring = true)
                val novelLens = requireDisplayedTextOrDescBounds("小说")
                val refresh = requireDisplayedDescBounds("刷新")
                val items = listOf(
                    "排行榜" to channelTab,
                    "全部" to allLens,
                    "插画" to picLens,
                    "小说" to novelLens,
                    "刷新" to refresh
                )
                items.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "DiscoverPage/$name")
                }
                assertNotSquished(channelTab, viewport, minWidthDp = 56.dp, minHeightDp = 32.dp, label = "Discover 排行榜 tab")
                assertNoPairwiseOverlap(items)
            }
        }
    }

    @Test
    fun rankingPage_wrapsHeaderCleanlyEvenWithSelectedDate() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloRankingPage(
                            period = RankingPeriod.DAY,
                            selectedDate = "2026-11-25",
                            items = PhoneAuditFixtures.illusts,
                            hasMore = false,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp,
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
                waitForIdle()

                val title = requireDisplayedBounds("排行榜")
                val resetBtn = requireDisplayedBounds("重置为今日")
                val dateBtn = requireDisplayedBounds("2026-11-25")
                val refresh = requireDisplayedDescBounds("刷新")
                val dayTab = requireDisplayedBounds("今日")
                val weekTab = requireDisplayedBounds("本周")

                val header = listOf(
                    "排行榜" to title,
                    "重置为今日" to resetBtn,
                    "2026-11-25" to dateBtn,
                    "刷新" to refresh
                )
                header.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "Ranking/$name")
                }
                assertSingleLine(resetBtn, viewport, maxHeightDp = 42.dp, label = "Ranking 重置为今日")
                assertNoPairwiseOverlap(header)
                assertWithinViewport(dayTab, viewport, "今日")
                assertWithinViewport(weekTab, viewport, "本周")
                assertNoOverlap(dayTab, weekTab, "今日", "本周")
            }
        }
    }

    @Test
    fun libraryAndMeAndDownloads_fitTitlesBadgesAndButtonsOnPhone() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloLibraryPage(
                            subTab = LibrarySubTab.BOOKMARKS,
                            bookmarkItems = PhoneAuditFixtures.illusts,
                            historyItems = PhoneAuditFixtures.illusts,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp,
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
                waitForIdle()

                val activeTab = requireDisplayedBounds("我的收藏", substring = true)
                val refresh = requireDisplayedDescBounds("刷新")
                assertWithinViewport(activeTab, viewport, "Library active tab")
                assertWithinViewport(refresh, viewport, "Library refresh")
                assertNotSquished(activeTab, viewport, minWidthDp = 64.dp, minHeightDp = 32.dp, label = "Library 我的收藏 tab")
                assertNoOverlap(activeTab, refresh, "Library 我的收藏", "Library 刷新")
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloMePage(
                            authStatus = PhoneAuditFixtures.authStatus,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            bookmarkItems = PhoneAuditFixtures.illusts,
                            historyItems = PhoneAuditFixtures.illusts,
                            tasks = PhoneAuditFixtures.tasks,
                            bottomPadding = 88.dp,
                            onOpenAuth = {},
                            onOpenPersonalProfile = {},
                            onOpenFollowingUsers = {},
                            onNavigateSub = {},
                            onOpenCardCustomize = {},
                            onOpenDockCustomize = {}
                        )
                    }
                }
                waitForIdle()

                val badge = requireDisplayedBounds("已登录", useUnmergedTree = true)
                val profileBtn = requireDisplayedDescBounds("主页")
                val switchBtn = requireDisplayedBounds("切换账号")
                val controls = listOf("已登录" to badge, "主页" to profileBtn, "切换账号" to switchBtn)
                controls.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "MePage/$name")
                }
                assertSingleLine(badge, viewport, maxHeightDp = 28.dp, label = "MePage 已登录")
                assertNotSquished(profileBtn, viewport, minWidthDp = 36.dp, minHeightDp = 32.dp, label = "MePage 主页")
                assertSingleLine(switchBtn, viewport, maxHeightDp = 44.dp, label = "MePage 切换账号")
                assertNoPairwiseOverlap(controls)
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        DownloadsPage(
                            tasks = PhoneAuditFixtures.tasks,
                            settings = env.settings,
                            bottomPadding = 88.dp,
                            onRefresh = {},
                            onCancel = {},
                            onOpenFolder = {},
                            windowTier = PtiloWindowTier.PHONE
                        )
                    }
                }
                waitForIdle()

                val title = requireDisplayedBounds("下载中心")
                val countBadge = requireDisplayedBounds("3/3", useUnmergedTree = true)
                val retryAll = requireDisplayedDescBounds("全部重试")
                val refresh = requireDisplayedDescBounds("刷新")
                val openDir = requireDisplayedDescBounds("打开下载目录")
                val header = listOf(
                    "下载中心" to title,
                    "3/3" to countBadge,
                    "全部重试" to retryAll,
                    "刷新" to refresh,
                    "打开下载目录" to openDir
                )
                header.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "Downloads/$name")
                }
                assertSingleLine(countBadge, viewport, maxHeightDp = 26.dp, label = "Downloads 3/3")
                assertNoPairwiseOverlap(header)
            }
        }
    }

    @Test
    fun statisticsPage_fitPhoneViewports() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                // Vico CartesianChartHost spring animation + fadingEdges renders dozens of frames at 1200x2670
                // under headless Skiko software rasterization; step clock deterministically instead of spin-drawing every frame.
                mainClock.autoAdvance = false
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloStatisticsPage(
                            accountId = 1L,
                            windowTier = PtiloWindowTier.PHONE,
                            bottomPadding = 88.dp,
                            onSearchTag = {},
                            onShowMessage = {}
                        )
                    }
                }
                mainClock.advanceTimeByFrame()
                mainClock.advanceTimeBy(600L)
                mainClock.advanceTimeByFrame()

                val title = requireDisplayedBounds("数据中心")
                val exportCsv = requireDisplayedBounds("导出 CSV")
                val exportJson = requireDisplayedBounds("导出 JSON")
                val clean = requireDisplayedBounds("清理")
                val rangeNodes = StatisticsRange.entries.map { it.displayName to requireDisplayedBounds(it.displayName) }
                val allItems = listOf(
                    "title" to title,
                    "导出 CSV" to exportCsv,
                    "导出 JSON" to exportJson,
                    "清理" to clean
                ) + rangeNodes
                allItems.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "Statistics/$name")
                    assertSingleLine(rect, viewport, maxHeightDp = 44.dp, label = "Statistics/$name")
                }
                assertNoPairwiseOverlap(
                    listOf("title" to title, "导出 CSV" to exportCsv, "导出 JSON" to exportJson, "清理" to clean)
                )
                assertNoPairwiseOverlap(rangeNodes)
            }
        }
    }

    @Test
    fun cardsSettingsPane_fitPhoneViewports() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        CardsSettingsDetailPane(
                            settings = env.settings,
                            bottomPadding = 24.dp,
                            onBack = {},
                            onUpdateSettings = {}
                        )
                    }
                }
                waitForIdle()

                val title = requireDisplayedBounds("画框与卡片")
                val segments = CardAspectMode.entries.map { it.displayName to requireDisplayedBounds(it.displayName) }
                assertWithinViewport(title, viewport, "CardsSettings title")
                segments.forEach { (label, rect) ->
                    assertWithinViewport(rect, viewport, "CardsSettings/$label")
                    assertSingleLine(rect, viewport, maxHeightDp = 52.dp, label = "CardsSettings/$label")
                    assertNotSquished(rect, viewport, minWidthDp = 64.dp, minHeightDp = 34.dp, label = "CardsSettings/$label")
                }
                assertNoPairwiseOverlap(segments, tolerancePx = 4f)
            }
        }
    }

    @Test
    fun keepWatchLaterR18_fitPhoneViewports() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloKeepPageContent(
                            items = PhoneAuditFixtures.illusts,
                            sortOrder = KeepSortOrder.RECENT,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            bottomPadding = 88.dp,
                            onChangeSort = {},
                            onRefresh = {},
                            onRemoveKeep = {},
                            onSelectIllust = {},
                            onQuickDownload = {}
                        )
                    }
                }
                waitForIdle()

                val title = requireDisplayedBounds("本地留存")
                val badge = requireDisplayedBounds("3", useUnmergedTree = true)
                val recent = requireDisplayedBounds("最新留存")
                assertWithinViewport(title, viewport, "Keep title")
                assertWithinViewport(badge, viewport, "Keep count")
                assertWithinViewport(recent, viewport, "Keep sort")
                assertSingleLine(badge, viewport, maxHeightDp = 28.dp, label = "Keep 3 count badge")
                assertNoPairwiseOverlap(listOf("本地留存" to title, "3" to badge))
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloWatchLaterPage(
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            bottomPadding = 88.dp,
                            onSelectIllust = {},
                            onQuickDownload = {}
                        )
                    }
                }
                waitForIdle()

                val title = requireDisplayedBounds("稍后再看")
                val refresh = requireDisplayedDescBounds("刷新")
                assertWithinViewport(title, viewport, "WatchLater title")
                assertWithinViewport(refresh, viewport, "WatchLater refresh")
                assertNoOverlap(title, refresh, "稍后再看", "刷新")
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloR18Page(
                            mode = R18ChannelMode.DAY_R18,
                            items = PhoneAuditFixtures.illusts,
                            hasMore = false,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp,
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
                waitForIdle()

                val title = requireDisplayedBounds("R-18 专区")
                val badge = requireDisplayedBounds("18+", useUnmergedTree = true)
                val refresh = requireDisplayedDescBounds("刷新")
                val dayTab = requireDisplayedBounds("今日 R-18")
                assertWithinViewport(title, viewport, "R18 title")
                assertWithinViewport(badge, viewport, "R18 18+")
                assertWithinViewport(refresh, viewport, "R18 refresh")
                assertWithinViewport(dayTab, viewport, "R18 今日 R-18")
                assertSingleLine(badge, viewport, maxHeightDp = 28.dp, label = "R18 18+")
                assertNoPairwiseOverlap(listOf("R-18 专区" to title, "18+" to badge, "刷新" to refresh))
            }
        }
    }

    @Test
    fun searchNovelQuickReviewWorkspaceAndInspector_fitPhoneViewports() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        SearchPage(
                            mode = 0,
                            query = "オリジナル",
                            sort = SearchSortType.DATE_DESC,
                            searchTarget = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
                            ai = AiFilterMode.DO_NOT_FILTER,
                            r18 = R18FilterMode.ALL,
                            sizeFilter = SearchSizeFilter.ALL,
                            items = PhoneAuditFixtures.illusts,
                            userItems = PhoneAuditFixtures.artists,
                            trendingTags = PhoneAuditFixtures.trendingTags,
                            hasMore = false,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            checkingPresets = false,
                            error = null,
                            bottomPadding = 88.dp,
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
                waitForIdle()

                val tabSearch = requireDisplayedBounds("搜索")
                val tabLocal = requireDisplayedBounds("本地")
                val tabIllust = requireDisplayedTextOrDescBounds("插画")
                val tabUser = requireDisplayedTextOrDescBounds("画师")
                val filterBtn = requireDisplayedBounds("筛选", substring = true)
                val topRow = listOf("搜索" to tabSearch, "本地" to tabLocal)
                val subRow = listOf("插画" to tabIllust, "画师" to tabUser, "筛选" to filterBtn)
                (topRow + subRow).forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "Search/$name")
                }
                assertNoPairwiseOverlap(topRow)
                assertNoPairwiseOverlap(subRow)
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            PtiloNovelCard(
                                entry = NovelFeedEntry(PhoneAuditFixtures.novels.first()),
                                onOpen = {},
                                onOpenAuthor = { _, _ -> },
                                onSearchTag = {}
                            )
                            PtiloNovelRecommendationPage(
                                navigation = env.novelNavigation,
                                settings = env.settings,
                                bottomPadding = 24.dp,
                                onBack = {}
                            )
                        }
                    }
                }
                waitForIdle()

                val novelTitle = requireDisplayedBounds("雨夜灯塔下的告别信")
                assertWithinViewport(novelTitle, viewport, "PtiloNovelCard title")
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        QuickReviewPage(
                            state = QuickReviewPageState(),
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            selectedIllustId = null,
                            bottomPadding = 88.dp,
                            hasAccount = true,
                            accountId = 1L,
                            onAction = {},
                            onSelectIllust = {},
                            onQuickDownload = {},
                            onOpenNovel = {}
                        )
                    }
                }
                waitForIdle()

                val reviewTitle = requireDisplayedBounds("快速回顾", substring = true)
                assertWithinViewport(reviewTitle, viewport, "QuickReview title")
            }

            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ArtistWorkspaceToolbar(
                                artistName = "很长的画师昵称 · Night Harbor Studio",
                                artistId = 11L,
                                avatarUrl = "",
                                settings = env.settings,
                                tabs = listOf(
                                    org.nsh07.pomodoro.ui.workspace.ArtistTabIds.ILLUST,
                                    org.nsh07.pomodoro.ui.workspace.ArtistTabIds.BOOKMARKS,
                                    org.nsh07.pomodoro.ui.workspace.ArtistTabIds.NOVEL
                                ),
                                selectedTab = org.nsh07.pomodoro.ui.workspace.ArtistTabIds.ILLUST,
                                workCount = 30,
                                bookmarkCount = 4,
                                followed = true,
                                followEnabled = true,
                                onSelectTab = {},
                                onChangeFollow = {}
                            )
                            IllustInspectorHeader(
                                presentationStyle = DetailPresentationStyle.SIDE_PANEL,
                                sidebarSide = DetailSidebarSide.RIGHT,
                                sidebarPinned = false,
                                isPhone = true,
                                onChangeStyle = { _, _ -> },
                                onToggleSidebarPinned = {},
                                onClose = {}
                            )
                            CompactInspectorHeading(
                                illust = PhoneAuditFixtures.illusts.first(),
                                bookmarked = false,
                                onOpenArtist = {},
                                onDownload = {},
                                onBookmark = {},
                                settings = env.settings
                            )
                        }
                    }
                }
                waitForIdle()

                val artistBadge = requireDisplayedDescBounds("很长的画师昵称", substring = true)
                val tabIllust = requireDisplayedBounds("插画")
                val tabFav = requireDisplayedBounds("收藏")
                val tabNovel = requireDisplayedBounds("小说")
                val layoutBtn = requireDisplayedDescBounds("切换为", substring = true)
                val workTitle = requireDisplayedBounds("夏きあちゃん")
                val artistToolbarItems = listOf(
                    "artistBadge" to artistBadge,
                    "插画" to tabIllust,
                    "收藏" to tabFav,
                    "小说" to tabNovel,
                    "layoutBtn" to layoutBtn
                )
                artistToolbarItems.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "ArtistWorkspaceToolbar/$name")
                }
                assertNoPairwiseOverlap(artistToolbarItems)
                assertWithinViewport(workTitle, viewport, "CompactInspectorHeading title")
            }
        }
    }
}
