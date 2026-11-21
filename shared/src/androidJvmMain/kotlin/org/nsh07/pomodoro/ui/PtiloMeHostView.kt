package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMeHostView(
    subDest: MeSubDestination,
    authStatus: AuthStatusDto?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    librarySubTab: LibrarySubTab,
    bookmarkItems: List<IllustSummaryDto>,
    historyItems: List<IllustSummaryDto>,
    tasks: List<DownloadTaskDto>,
    selectedIllustId: Long?,
    libraryLoading: Boolean,
    libraryError: String?,
    bottomPadding: Dp,
    pixivUseCases: org.ptilo.core.application.PixivUseCases,
    shaftCacheSource: org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource? = null,
    onOpenAuth: () -> Unit,
    onOpenPersonalProfile: () -> Unit,
    onOpenFollowingUsers: () -> Unit,
    onNavigateSub: (MeSubDestination) -> Unit,
    onOpenCardCustomize: () -> Unit,
    onOpenDockCustomize: () -> Unit,
    onSelectLibrarySubTab: (LibrarySubTab) -> Unit,
    onRefreshLibrary: () -> Unit,
    onClearHistory: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onShowMessage: (String) -> Unit,
    onRefreshTasks: () -> Unit,
    onCancelTask: (String) -> Unit,
    onOpenDownloadFolder: () -> Unit,
    renderSettingsPage: @Composable () -> Unit,
    onRetryTask: (String?) -> Unit = {},
    onOpenDownloadedWork: (DownloadTaskDto) -> Unit = {}
) {
    val motion = motionScheme
    val subStateHolder = rememberSaveableStateHolder()

    AnimatedContent(
        targetState = subDest,
        transitionSpec = {
            val isForward = when {
                initialState == MeSubDestination.ROOT -> true
                targetState == MeSubDestination.ROOT -> false
                else -> targetState.ordinal > initialState.ordinal
            }
            expressiveSharedAxisTransition(isForward = isForward, motion = motion)
        },
        label = "ptilo_me_sub_navigation",
        modifier = Modifier.fillMaxSize()
    ) { dest ->
        subStateHolder.SaveableStateProvider(key = dest.name) {
            when (dest) {
                MeSubDestination.ROOT -> PtiloMePage(
                    authStatus = authStatus,
                    settings = settings,
                    windowTier = windowTier,
                    bookmarkCount = bookmarkItems.size,
                    historyCount = historyItems.size,
                    taskCount = tasks.size,
                    bottomPadding = bottomPadding,
                    onOpenAuth = onOpenAuth,
                    onOpenPersonalProfile = onOpenPersonalProfile,
                    onOpenFollowingUsers = onOpenFollowingUsers,
                    onNavigateSub = onNavigateSub,
                    onOpenLibraryTab = { tab ->
                        onSelectLibrarySubTab(tab)
                        onNavigateSub(MeSubDestination.LIBRARY)
                    },
                    onOpenCardCustomize = onOpenCardCustomize,
                    onOpenDockCustomize = onOpenDockCustomize
                )
                MeSubDestination.LIBRARY -> PtiloLibraryPage(
                    subTab = librarySubTab,
                    bookmarkItems = bookmarkItems,
                    historyItems = historyItems,
                    selectedId = selectedIllustId,
                    settings = settings,
                    windowTier = windowTier,
                    isLoading = libraryLoading,
                    error = libraryError,
                    isLoggedIn = authStatus?.authenticated == true,
                    bottomPadding = bottomPadding,
                    accountId = authStatus?.activeAccount?.userId,
                    pixivUseCases = pixivUseCases,
                    shaftSource = shaftCacheSource,
                    onUpdateSettings = onUpdateSettings,
                    onSelectSubTab = onSelectLibrarySubTab,
                    onRefresh = onRefreshLibrary,
                    onClearHistory = onClearHistory,
                    onOpenLogin = onOpenAuth,
                    onOpenPersonalProfile = onOpenPersonalProfile,
                    onOpenFollowingUsers = onOpenFollowingUsers,
                    onSelectIllust = onSelectIllust,
                    onQuickDownload = onQuickDownload
                )
                MeSubDestination.QUICK_REVIEW -> PtiloQuickReviewRoute(
                    accountId = authStatus?.activeAccount?.userId,
                    settings = settings,
                    bottomPadding = bottomPadding,
                    pixiv = pixivUseCases,
                    onOpenWork = onSelectIllust,
                    onShowMessage = onShowMessage
                )
                MeSubDestination.DOWNLOADS -> DownloadsPage(
                    tasks = tasks,
                    settings = settings,
                    bottomPadding = bottomPadding,
                    onRefresh = onRefreshTasks,
                    onCancel = onCancelTask,
                    onOpenFolder = onOpenDownloadFolder,
                    windowTier = windowTier,
                    selectedIllustId = selectedIllustId,
                    onRetry = onRetryTask,
                    onOpenIllust = onOpenDownloadedWork,
                    onOpenNovel = onOpenDownloadedWork
                )
                MeSubDestination.STATS -> org.nsh07.pomodoro.ui.stats.PtiloStatisticsPage(
                    accountId = authStatus?.activeAccount?.userId,
                    windowTier = windowTier,
                    bottomPadding = bottomPadding,
                    onSearchTag = { onNavigateSub(MeSubDestination.ROOT) },
                    onShowMessage = onShowMessage
                )
                MeSubDestination.SETTINGS -> renderSettingsPage()
            }
        }
    }
}
