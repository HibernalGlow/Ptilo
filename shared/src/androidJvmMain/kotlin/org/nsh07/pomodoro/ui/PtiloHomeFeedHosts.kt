package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelRanking
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelRecommendationPage
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.nsh07.pomodoro.ui.novelfeed.ptiloMediaLensPreference
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.PtiloSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PtiloHomeTabContent(
    activeTab: PtiloTab,
    modifier: Modifier,
    content: @Composable (PtiloTab) -> Unit
) {
    val tabStateHolder = rememberSaveableStateHolder()
    val motion = motionScheme
    val strings = LocalPtiloStrings.current
    Box(modifier) {
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec()) }
        ) { tab ->
            CompositionLocalProvider(LocalPtiloSharedVisibilityScope provides this@AnimatedContent) {
                tabStateHolder.SaveableStateProvider(key = tab.name) {
                    PtiloFeatureIsolator(
                        featureId = "tab:${tab.name}",
                        featureTitle = tab.label(strings),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        content(tab)
                    }
                }
            }
        }
    }
}

/** Keep the shelves and their requests above the tab transition, scoped to the active account. */
@Composable
internal fun rememberDiscoverShelfState(pixivUseCases: PixivUseCases, accountId: Long?): PtiloDiscoverShelfState {
    val shelfScope = rememberPtiloSafeScope(
        featureId = "tab:DISCOVER",
        featureTitle = "发现",
        pixivUseCases,
        accountId
    )
    return remember(pixivUseCases, shelfScope) { PtiloDiscoverShelfState(shelfScope, pixivUseCases) }
}

@Composable
internal fun DiscoverTabHost(
    tab: PtiloTab,
    shelfState: PtiloDiscoverShelfState,
    restrict: String,
    onSelectRestrict: (String) -> Unit,
    channel: DiscoverChannel,
    period: RankingPeriod,
    selectedDate: String? = null,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectChannel: (DiscoverChannel) -> Unit,
    onSelectPeriod: (RankingPeriod) -> Unit,
    onSelectDate: (String?) -> Unit = {},
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenPictureSearch: () -> Unit,
    onSearchPictureTag: (String) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    selectedArtworkKey: org.ptilo.core.contracts.MediaKey? = null,
    onSelectArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null,
    onQuickDownloadArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null
) {
    val navigation = LocalNovelNavigation.current
    val uriHandler = LocalUriHandler.current
    var showNovels by rememberSaveable { mutableStateOf(false) }
    var showRankingDatePicker by remember { mutableStateOf(false) }
    if (showRankingDatePicker) {
        PtiloRankingDatePickerDialog(
            currentDate = selectedDate,
            onDateSelected = { picked -> onSelectDate(picked) },
            onDismiss = { showRankingDatePicker = false }
        )
    }
    val activeWorkspace = remember(settings.ptiloExtensions.workspaces) {
        settings.ptiloExtensions.workspaces.activeWorkspace()
    }
    val isBooruOnlyWorkspace = !activeWorkspace.hasProvider(org.ptilo.core.domain.workspace.ProviderIds.PIXIV) &&
        activeWorkspace.enabledInstanceIds().isNotEmpty()

    when (tab) {
        PtiloTab.DISCOVER -> if (isBooruOnlyWorkspace) {
            org.nsh07.pomodoro.ui.source.SharedBooruDiscoverView(
                settings = settings,
                windowTier = windowTier,
                selectedKey = selectedArtworkKey,
                bottomPadding = bottomPadding,
                onSelectArtwork = { item -> onSelectArtwork?.invoke(item) ?: onSelectIllust(item.toIllustSummaryDto()) },
                onQuickDownloadArtwork = { item -> onQuickDownloadArtwork?.invoke(item) ?: onQuickDownload(item.toIllustSummaryDto()) }
            )
        } else {
            PtiloPredictiveNavDisplay(
                backStack = if (showNovels && navigation != null) listOf("SHELF", "NOVELS") else listOf("SHELF"),
                predictiveEnabled = settings.predictiveBackEnabled,
                onBack = { showNovels = false },
                modifier = Modifier.fillMaxSize()
            ) { dest ->
                if (dest == "NOVELS" && navigation != null) {
                    PtiloNovelRecommendationPage(
                        navigation = navigation,
                        settings = settings,
                        bottomPadding = bottomPadding,
                        onBack = { showNovels = false }
                    )
                } else {
                    PtiloDiscoverShelfPage(
                        shelfState, settings, windowTier, selectedId, isLoggedIn, bottomPadding,
                        onOpenSearch = onOpenPictureSearch, onOpenLogin = onOpenLogin,
                        onSelectTagSearch = onSearchPictureTag, onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload, onOpenNovels = { showNovels = true },
                        onArticleClick = { article -> if (article.articleUrl.isNotBlank()) uriHandler.openUri(article.articleUrl) }
                    )
                }
            }
        }
        PtiloTab.FOLLOWING -> if (isBooruOnlyWorkspace) {
            org.nsh07.pomodoro.ui.source.SharedBooruFollowingView(
                settings = settings,
                windowTier = windowTier,
                selectedKey = selectedArtworkKey,
                bottomPadding = bottomPadding,
                onSelectArtwork = { item -> onSelectArtwork?.invoke(item) ?: onSelectIllust(item.toIllustSummaryDto()) },
                onQuickDownloadArtwork = { item -> onQuickDownloadArtwork?.invoke(item) ?: onQuickDownload(item.toIllustSummaryDto()) }
            )
        } else {
            PtiloFollowingPage(
                restrict, items, hasMore, selectedId, settings, windowTier, isLoading, error, isLoggedIn, bottomPadding,
                onSelectRestrict, onRefresh, onLoadMore, onOpenLogin, onSelectIllust, onQuickDownload
            )
        }
        PtiloTab.RANKING -> {
            val (rankingLens, selectRankingLens) = ptiloMediaLensPreference(FeedMediaSurface.RANKING)
            val rankingOptions = listOf(PtiloMediaLens.PICTURES, PtiloMediaLens.NOVELS)
            if (navigation != null && rankingLens == PtiloMediaLens.NOVELS) {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    if (navigation.accountId == null) {
                        PtiloMediaLensSelector(rankingLens, selectRankingLens, options = rankingOptions, compact = windowTier == PtiloWindowTier.PHONE)
                        ExpressiveEmptyCard("登录后查看小说排行榜", "", "登录", navigation.login)
                    } else {
                        PtiloNovelRanking(
                            navigation = navigation,
                            bottomPadding = bottomPadding,
                            showR18 = settings.showR18TabInRecommend,
                            selectedDate = selectedDate,
                            onOpenDatePicker = { showRankingDatePicker = true },
                            onClearDate = { onSelectDate(null) },
                            contentSwitch = {
                                PtiloMediaLensSelector(rankingLens, selectRankingLens, options = rankingOptions, compact = windowTier == PtiloWindowTier.PHONE)
                            }
                        )
                    }
                }
            } else {
                PtiloRankingPage(
                    period = period,
                    selectedDate = selectedDate,
                    items = items,
                    hasMore = hasMore,
                    selectedId = selectedId,
                    settings = settings,
                    windowTier = windowTier,
                    isLoading = isLoading,
                    error = error,
                    isLoggedIn = isLoggedIn,
                    bottomPadding = bottomPadding,
                    onSelectPeriod = onSelectPeriod,
                    onOpenDatePicker = { showRankingDatePicker = true },
                    onClearDate = { onSelectDate(null) },
                    onRefresh = onRefresh,
                    onLoadMore = onLoadMore,
                    onOpenLogin = onOpenLogin,
                    onSelectIllust = onSelectIllust,
                    onQuickDownload = onQuickDownload,
                    headerTrailing = if (navigation != null) {
                        {
                            PtiloMediaLensSelector(
                                rankingLens, selectRankingLens,
                                options = rankingOptions,
                                compact = windowTier == PtiloWindowTier.PHONE
                            )
                        }
                    } else null,
                    accountId = navigation?.accountId
                )
            }
        }
        else -> Unit
    }
}

/**
 * 「推荐」首页宿主：维护热门标签页与可选的 R-18 榜单页的本地状态，
 * 推荐插画流本身仍由主面板的发现流状态提供，切 Tab 不重复请求。
 */
@Composable
internal fun RecommendTabHost(
    rankingPreviewItems: List<IllustSummaryDto>,
    recommendedItems: List<IllustSummaryDto>,
    hotTags: PtiloHotTagsBinding,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    pixivUseCases: PixivUseCases,
    onRefreshRecommended: () -> Unit,
    onLoadMoreRecommended: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenFullRanking: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onSelectTagSearch: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var r18Visible by remember(settings.showR18TabInRecommend) { mutableStateOf(settings.showR18TabInRecommend) }
    var r18Mode by remember { mutableStateOf(R18ChannelMode.DAY_R18) }
    var r18Items by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var r18Loading by remember { mutableStateOf(false) }
    var r18Error by remember { mutableStateOf<String?>(null) }

    suspend fun loadR18(mode: R18ChannelMode = r18Mode) {
        r18Loading = true
        r18Error = null
        val res = pixivUseCases.getRankingFeed(mode = mode.apiMode, limit = 30)
        r18Items = if (res.ok) res.data?.items.orEmpty() else emptyList()
        r18Error = if (res.ok) null else res.error?.message
        r18Loading = false
    }

    LaunchedEffect(r18Visible, r18Mode) {
        if (r18Visible) {
            r18Items = emptyList()
            loadR18()
        }
    }

    PtiloRecommendPage(
        rankingPreviewItems = rankingPreviewItems,
        recommendedItems = recommendedItems,
        trendingTags = hotTags.state.items,
        hasMore = hasMore,
        selectedId = selectedId,
        settings = settings,
        windowTier = windowTier,
        isLoading = isLoading,
        error = error,
        isLoggedIn = isLoggedIn,
        bottomPadding = bottomPadding,
        onRefresh = onRefreshRecommended,
        onLoadMore = onLoadMoreRecommended,
        onOpenLogin = onOpenLogin,
        onOpenFullRanking = onOpenFullRanking,
        onSelectIllust = onSelectIllust,
        onQuickDownload = onQuickDownload,
        onSelectTagSearch = onSelectTagSearch,
        showR18Tab = r18Visible,
        r18Mode = r18Mode,
        r18Items = r18Items,
        r18HasMore = false,
        r18Loading = r18Loading,
        r18Error = r18Error,
        onToggleR18Tab = { r18Visible = !r18Visible },
        onSelectR18Mode = { mode -> r18Mode = mode },
        onRefreshR18 = { scope.launch { loadR18() } },
        onLoadMoreR18 = {},
        hotTagsLoading = hotTags.state.loading,
        hotTagsError = hotTags.state.error,
        onRefreshHotTags = hotTags.refresh
    )
}
