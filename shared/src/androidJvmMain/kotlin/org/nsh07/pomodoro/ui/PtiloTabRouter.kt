package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.*
import org.ptilo.core.domain.*
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource

@Composable
fun PtiloTabRouter(
    tab: PtiloTab,
    shelfState: PtiloDiscoverShelfState,
    rankingPeriod: RankingPeriod,
    rankingDate: String?,
    followingRestrict: String,
    discoverItems: List<IllustSummaryDto>,
    discoverNextCursor: String?,
    discoverLoading: Boolean,
    discoverError: String?,
    showRecommendationHistory: Boolean,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedIllust: IllustSummaryDto?,
    authStatus: AuthStatusDto?,
    contentBottomPadding: Dp,
    // Search states
    searchMode: Int,
    searchQuery: String,
    searchSort: SearchSortType,
    searchTarget: SearchTargetType,
    searchAi: AiFilterMode,
    searchR18: R18FilterMode,
    searchSize: SearchSizeFilter,
    searchMinBookmarks: Int,
    searchStartDate: String?,
    searchEndDate: String?,
    searchDateRangeLabel: String?,
    searchItems: List<IllustSummaryDto>,
    userSearchItems: List<UserSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    searchNextCursor: String?,
    searchLoading: Boolean,
    checkingSearchPresets: Boolean,
    searchError: String?,
    // Library states
    librarySubTab: LibrarySubTab,
    libraryBookmarks: List<IllustSummaryDto>,
    libraryHistory: List<IllustSummaryDto>,
    libraryLoading: Boolean,
    libraryError: String?,
    // Tasks and Me
    tasks: List<DownloadTaskDto>,
    meSubDest: MeSubDestination,
    // Use cases & Repos
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    settingsUseCases: SettingsUseCases,
    settingsRepository: SettingsRepository,
    shaftCacheSource: ShaftRecommendationCacheSource,
    // Callbacks
    onSelectTab: (PtiloTab) -> Unit,
    onOpenSearch: () -> Unit,
    onSelectTagSearch: (String) -> Unit,
    onSelectPeriod: (RankingPeriod) -> Unit,
    onOpenDatePicker: () -> Unit,
    onClearDate: () -> Unit,
    onRefreshRanking: () -> Unit,
    onLoadMoreRanking: () -> Unit,
    onSelectRestrict: (String) -> Unit,
    onRefreshFollowing: () -> Unit,
    onLoadMoreFollowing: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenRecommendationHistory: () -> Unit,
    onCloseRecommendationHistory: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenManga: () -> Unit,
    onOpenNovels: () -> Unit,
    onArticleClick: (SpotlightArticleDto) -> Unit,
    // Search callbacks
    onModeChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onLoadMoreSearch: () -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onSearchTargetChange: (SearchTargetType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onSizeFilterChange: (SearchSizeFilter) -> Unit,
    onMinBookmarksChange: (Int) -> Unit,
    onDateRangeChange: (String?, String?, String?) -> Unit,
    onSavePreset: (String, Boolean) -> Unit,
    onApplyPreset: (SearchPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onTogglePresetAutoCheck: (String) -> Unit,
    onCheckPresetsNow: () -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit,
    // Library callbacks
    onSelectLibrarySubTab: (LibrarySubTab) -> Unit,
    onRefreshLibrary: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    // Me & Downloads callbacks
    onNavigateMeSub: (MeSubDestination) -> Unit,
    onOpenCardCustomize: () -> Unit,
    onOpenDockCustomize: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onShowMessage: (String) -> Unit,
    onRefreshTasks: () -> Unit,
    onCancelTask: (String) -> Unit,
    onOpenDownloadFolder: () -> Unit,
    renderSettingsPage: @Composable () -> Unit
) {
    val bottomPad = contentBottomPadding + 24.dp

    if (showRecommendationHistory) {
        key(authStatus?.activeAccount?.userId) {
            RecommendationHistoryPage(
                accountId = authStatus?.activeAccount?.userId,
                settings = settings,
                pixiv = pixivUseCases,
                shaftSource = shaftCacheSource,
                bottomPadding = bottomPad,
                detailOpen = selectedIllust != null,
                onBack = onCloseRecommendationHistory,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onUpdateSettings = onUpdateSettings
            )
        }
    } else {
        when (tab) {
            // ── Shaft 真正的发现页面（内容货架版） ──
            PtiloTab.RECOMMEND, PtiloTab.DISCOVER -> PtiloDiscoverShelfPage(
                shelfState = shelfState,
                settings = settings,
                windowTier = windowTier,
                selectedId = selectedIllust?.id,
                isLoggedIn = authStatus?.authenticated == true,
                bottomPadding = bottomPad,
                onOpenSearch = onOpenSearch,
                onOpenLogin = onOpenLogin,
                onSelectTagSearch = onSelectTagSearch,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onOpenManga = onOpenManga,
                onOpenNovels = onOpenNovels,
                onArticleClick = onArticleClick
            )

            // ── 独立排行榜页面（支持周期切换与时间旅行回溯） ──
            PtiloTab.RANKING -> PtiloRankingPage(
                period = rankingPeriod,
                selectedDate = rankingDate,
                items = discoverItems,
                hasMore = discoverNextCursor != null,
                selectedId = selectedIllust?.id,
                settings = settings,
                windowTier = windowTier,
                isLoading = discoverLoading,
                error = discoverError,
                isLoggedIn = authStatus?.authenticated == true,
                bottomPadding = bottomPad,
                onSelectPeriod = onSelectPeriod,
                onOpenDatePicker = onOpenDatePicker,
                onClearDate = onClearDate,
                onRefresh = onRefreshRanking,
                onLoadMore = onLoadMoreRanking,
                onOpenLogin = onOpenLogin,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload
            )

            // ── 关注动态页面 ──
            PtiloTab.FOLLOWING -> PtiloFollowingPage(
                restrict = followingRestrict,
                items = discoverItems,
                hasMore = discoverNextCursor != null,
                selectedId = selectedIllust?.id,
                settings = settings,
                windowTier = windowTier,
                isLoading = discoverLoading,
                error = discoverError,
                isLoggedIn = authStatus?.authenticated == true,
                bottomPadding = bottomPad,
                onSelectRestrict = onSelectRestrict,
                onRefresh = onRefreshFollowing,
                onLoadMore = onLoadMoreFollowing,
                onOpenLogin = onOpenLogin,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload
            )

            PtiloTab.SEARCH -> SearchPage(
                mode = searchMode,
                query = searchQuery,
                sort = searchSort,
                searchTarget = searchTarget,
                ai = searchAi,
                r18 = searchR18,
                sizeFilter = searchSize,
                minBookmarks = searchMinBookmarks,
                startDate = searchStartDate,
                endDate = searchEndDate,
                items = searchItems,
                userItems = userSearchItems,
                trendingTags = trendingTags,
                hasMore = searchMode == 0 && searchNextCursor != null,
                selectedId = selectedIllust?.id,
                settings = settings,
                windowTier = windowTier,
                isLoading = searchLoading,
                checkingPresets = checkingSearchPresets,
                error = searchError,
                bottomPadding = bottomPad,
                onModeChange = onModeChange,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                onTogglePinQuery = onTogglePinQuery,
                onClearSearchHistory = onClearSearchHistory,
                onLoadMore = onLoadMoreSearch,
                onSortChange = onSortChange,
                onSearchTargetChange = onSearchTargetChange,
                onAiChange = onAiChange,
                onR18Change = onR18Change,
                onSizeFilterChange = onSizeFilterChange,
                onMinBookmarksChange = onMinBookmarksChange,
                onDateRangeChange = onDateRangeChange,
                onSavePreset = onSavePreset,
                onApplyPreset = onApplyPreset,
                onDeletePreset = onDeletePreset,
                onTogglePresetAutoCheck = onTogglePresetAutoCheck,
                onCheckPresetsNow = onCheckPresetsNow,
                onOpenLogin = onOpenLogin,
                onSelectIllust = onSelectIllust,
                onOpenArtist = onOpenArtist,
                onQuickDownload = onQuickDownload
            )

            PtiloTab.LIBRARY -> PtiloLibraryPage(
                subTab = librarySubTab,
                bookmarkItems = libraryBookmarks,
                historyItems = libraryHistory,
                selectedId = selectedIllust?.id,
                settings = settings,
                windowTier = windowTier,
                isLoading = libraryLoading,
                error = libraryError,
                isLoggedIn = authStatus?.authenticated == true,
                bottomPadding = bottomPad,
                onSelectSubTab = onSelectLibrarySubTab,
                onRefresh = onRefreshLibrary,
                onClearHistory = onClearHistory,
                onOpenLogin = onOpenLogin,
                onOpenPersonalProfile = onOpenPersonalProfile,
                onOpenFollowingUsers = onOpenFollowingUsers,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload
            )

            PtiloTab.QUICK_REVIEW -> PtiloQuickReviewRoute(
                accountId = authStatus?.activeAccount?.userId,
                settings = settings,
                windowTier = windowTier,
                selectedIllustId = selectedIllust?.id,
                bottomPadding = bottomPad,
                pixiv = pixivUseCases,
                onOpenWork = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onShowMessage = onShowMessage,
                onUpdateSettings = onUpdateSettings
            )

            PtiloTab.DOWNLOADS -> DownloadsPage(
                tasks = tasks,
                settings = settings,
                bottomPadding = bottomPad,
                onRefresh = onRefreshTasks,
                onCancel = onCancelTask,
                onOpenFolder = onOpenDownloadFolder,
                windowTier = windowTier,
                selectedIllustId = selectedIllust?.id,
                onOpenIllust = onSelectIllust.let { select -> { task -> select(task.toIllustSummary()) } }
            )

            PtiloTab.STATS -> org.nsh07.pomodoro.ui.stats.PtiloStatisticsPage(
                accountId = authStatus?.activeAccount?.userId,
                windowTier = windowTier,
                bottomPadding = bottomPad,
                onSearchTag = onSelectTagSearch,
                onShowMessage = onShowMessage
            )

            PtiloTab.ME -> PtiloMeHostView(
                subDest = meSubDest,
                authStatus = authStatus,
                settings = settings,
                windowTier = windowTier,
                librarySubTab = librarySubTab,
                bookmarkItems = libraryBookmarks,
                historyItems = libraryHistory,
                tasks = tasks,
                selectedIllustId = selectedIllust?.id,
                libraryLoading = libraryLoading,
                libraryError = libraryError,
                bottomPadding = bottomPad,
                pixivUseCases = pixivUseCases,
                onOpenAuth = onOpenLogin,
                onOpenPersonalProfile = onOpenPersonalProfile,
                onOpenFollowingUsers = onOpenFollowingUsers,
                onNavigateSub = onNavigateMeSub,
                onOpenCardCustomize = onOpenCardCustomize,
                onOpenDockCustomize = onOpenDockCustomize,
                onSelectLibrarySubTab = onSelectLibrarySubTab,
                onRefreshLibrary = onRefreshLibrary,
                onClearHistory = onClearHistory,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onUpdateSettings = onUpdateSettings,
                onShowMessage = onShowMessage,
                onRefreshTasks = onRefreshTasks,
                onCancelTask = onCancelTask,
                onOpenDownloadFolder = onOpenDownloadFolder,
                renderSettingsPage = renderSettingsPage
            )

            PtiloTab.SETTINGS -> renderSettingsPage()
        }
    }
}
