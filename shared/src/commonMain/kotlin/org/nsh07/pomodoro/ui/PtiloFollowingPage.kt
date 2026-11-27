package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensSelector
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.novelfeed.ptiloMediaLensPreference
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.refresh

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFollowingPage(
    restrict: String,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectRestrict: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    val (lens, selectLens) = ptiloMediaLensPreference(FeedMediaSurface.FOLLOWING)
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    val navigation = LocalNovelNavigation.current
    val scope = rememberCoroutineScope()
    // 手动刷新动态时一并刷新推荐画师；平时只有切到本页才会自动刷新。
    val refreshRecommendedArtists: () -> Unit = {
        val nav = navigation
        val accountId = nav?.accountId
        if (nav != null && accountId != null) {
            scope.launch { PtiloRecommendedArtistsStore.refresh(accountId, nav.pixiv) }
        }
    }
    val novelSource = NovelFeedSource.Following(restrict)
    val novelFeedState = if (navigation != null && navigation.accountId != null) {
        navigation.feedStore.feedFor(novelSource)
    } else null
    LaunchedEffect(novelFeedState, novelSource, lens, isLoggedIn) {
        if (isLoggedIn && lens != PtiloMediaLens.PICTURES && novelFeedState != null) {
            novelFeedState.loadIfNeeded(novelSource)
        }
    }
    val novelSnapshot = novelFeedState?.snapshot ?: FeedSnapshot<NovelFeedEntry>()
    LaunchedEffect(items) {
        if (items.isNotEmpty()) {
            PtiloArtistStatusStore.seedFollowedUsers(items.map { it.authorId })
        }
    }

    val feedProgressRepo: FeedProgressRepository = koinInject()
    val accountRepo: AccountRepository = koinInject()
    val effectiveAccountId = navigation?.accountId ?: remember(accountRepo) { accountRepo.getActiveAccount()?.userId } ?: 0L
    val media = when (lens) {
        PtiloMediaLens.ALL -> "all"
        PtiloMediaLens.PICTURES -> "illust"
        PtiloMediaLens.NOVELS -> "novel"
    }
    val streamKey = remember(restrict, media) {
        FeedProgressStreamKey.following(restrict, media)
    }
    val progressController = rememberPtiloFeedProgressController(
        streamKey = streamKey,
        items = items,
        onRequestMore = onLoadMore.takeIf { hasMore },
        repository = feedProgressRepo,
        accountId = effectiveAccountId,
        settings = settings
    )

    val hasFeedItems = when (lens) {
        PtiloMediaLens.ALL -> items.isNotEmpty() || novelSnapshot.items.isNotEmpty()
        PtiloMediaLens.PICTURES -> items.isNotEmpty()
        PtiloMediaLens.NOVELS -> isLoggedIn && novelSnapshot.items.isNotEmpty()
    }
    PtiloScrollAwayHeader(
        // 没有可滚内容时恢复页头，避免空态或错误页无法通过滚动重新显示筛选。
        enabled = hasFeedItems,
        // 分页不改变当前动态流，不应把已经滚走的页头弹回来。
        resetKey = lens to restrict,
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        PtiloFollowingHeader(
            lens = lens,
            onSelectLens = selectLens,
            restrict = restrict,
            isPhone = isPhone,
            isLoggedIn = isLoggedIn,
            isLoading = isLoading || novelSnapshot.loading,
            hasMediaLens = navigation != null,
            accountId = navigation?.accountId,
            counts = mapOf(
                PtiloMediaLens.ALL to (items.size + novelSnapshot.items.size),
                PtiloMediaLens.PICTURES to items.size,
                PtiloMediaLens.NOVELS to novelSnapshot.items.size
            ),
            onOpenRecall = navigation?.let { it::openRecall },
            onOpenLogin = onOpenLogin,
            onRefresh = {
                if (lens != PtiloMediaLens.NOVELS) onRefresh()
                if (lens != PtiloMediaLens.PICTURES) novelFeedState?.refresh()
                refreshRecommendedArtists()
            }
        )

        navigation?.let { nav ->
            PtiloFollowingUserRail(
                navigation = nav,
                settings = settings,
                selectedId = selectedId,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload
            )
        }

        PtiloFeedLayoutFilterBar(FeedLayoutDestination.FOLLOWING, settings, showSwitch = lens != PtiloMediaLens.NOVELS) {
            val tabs = listOf("all" to "全部", "public" to "公开关注", "private" to "悄悄关注")
            PtiloConnectedTabGroup(
                items = tabs,
                selectedItem = tabs.firstOrNull { it.first == restrict } ?: tabs.first(),
                label = { it.second },
                onSelect = { onSelectRestrict(it.first) }
            )
        }

        if (error != null && items.isNotEmpty() && lens != PtiloMediaLens.NOVELS) {
            Text(error, color = colorScheme.error, style = typography.bodyMedium)
        }
        } // end header Column
        }, // end header slot
        content = {
            Box(Modifier.fillMaxSize()) {

        val showEmptyAuth = !isLoggedIn && (lens == PtiloMediaLens.NOVELS || (items.isEmpty() && !isLoading))
        val bothLoading = (isLoading || (lens != PtiloMediaLens.PICTURES && novelSnapshot.loading)) &&
            items.isEmpty() && novelSnapshot.items.isEmpty()
        val allEmpty = when (lens) {
            PtiloMediaLens.ALL -> items.isEmpty() && novelSnapshot.items.isEmpty() && !isLoading && !novelSnapshot.loading
            PtiloMediaLens.PICTURES -> items.isEmpty() && !isLoading
            PtiloMediaLens.NOVELS -> novelSnapshot.items.isEmpty() && !novelSnapshot.loading
        }

        when {
            showEmptyAuth -> ExpressiveEmptyCard(
                title = "登录后查看关注动态",
                subtitle = "登录 Pixiv 后即可在同一时间线查看关注画师的插画与小说更新。",
                actionLabel = "登录账号",
                onAction = onOpenLogin
            )
            bothLoading -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载关注动态" })
            }
            error != null && items.isEmpty() && lens == PtiloMediaLens.PICTURES -> ExpressiveEmptyCard(
                title = "动态加载失败",
                subtitle = error,
                actionLabel = "重试",
                onAction = onRefresh
            )
            allEmpty -> ExpressiveEmptyCard(
                title = "暂无关注动态",
                subtitle = "关注更多创作者后即可在此接收最新插画与小说动态",
                actionLabel = "刷新",
                onAction = {
                    if (lens != PtiloMediaLens.NOVELS) onRefresh()
                    if (lens != PtiloMediaLens.PICTURES) novelFeedState?.refresh()
                    refreshRecommendedArtists()
                }
            )
            else -> org.nsh07.pomodoro.ui.quickreview.FollowingImageMarks(navigation?.accountId, items) {
                PtiloUnifiedFeedLayout(
                    lens = if (navigation == null) PtiloMediaLens.PICTURES else lens,
                    illustItems = items,
                    novelSnapshot = novelSnapshot,
                    settings = settings,
                    layoutMode = settings.followingFeedLayout,
                    selectedIllustId = selectedId,
                    bottomPadding = bottomPadding,
                    minCardWidth = gridMinDp,
                    spacing = spacing,
                    illustHasMore = hasMore,
                    illustLoading = isLoading,
                    onLoadMoreIllusts = onLoadMore,
                    onSelectIllust = onSelectIllust,
                    onQuickDownload = onQuickDownload,
                    onOpenNovel = { novel -> navigation?.selectNovel?.invoke(novel) },
                    onOpenAuthor = navigation?.author,
                    onSearchTag = navigation?.search,
                    onRefreshNovels = { novelFeedState?.refresh() },
                    onRetryNovels = { novelFeedState?.retry() },
                    onLoadMoreNovels = { novelFeedState?.loadMore() },
                    progressController = progressController,
                    muteContext = org.ptilo.core.domain.MuteFilterContext.FOLLOWING
                )
            }
        }
            }
        }
    ) // end PtiloScrollAwayHeader
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloFollowingHeader(
    lens: PtiloMediaLens,
    onSelectLens: (PtiloMediaLens) -> Unit,
    restrict: String,
    isPhone: Boolean,
    isLoggedIn: Boolean,
    isLoading: Boolean,
    hasMediaLens: Boolean,
    accountId: Long?,
    counts: Map<PtiloMediaLens, Int>,
    onOpenRecall: ((org.ptilo.core.domain.recall.RecallSessionRequest) -> Unit)?,
    onOpenLogin: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val appFonts = org.nsh07.pomodoro.ui.theme.LocalAppFonts.current
    val titleStyle = typography.headlineMediumEmphasized.copy(fontFamily = appFonts.topBarTitle)
    val measuredTitleWidth = with(density) {
        textMeasurer.measure("关注动态", style = titleStyle, maxLines = 1).size.width.toDp()
    } + 36.dp

    @Composable
    fun HeaderActions() {
        PtiloExpressiveActionGroup {
            if (onOpenRecall != null) {
                val contentType = if (lens == PtiloMediaLens.NOVELS) {
                    org.ptilo.core.domain.recall.RecallContentTypes.NOVEL
                } else {
                    org.ptilo.core.domain.recall.RecallContentTypes.ARTWORK
                }
                PtiloRecallEntryAction(
                    request = ptiloRecallRequest(
                        sourceId = PtiloRecallSourceIds.FOLLOWING_WORKS,
                        accountId = accountId,
                        "restrict" to restrict,
                        "contentType" to contentType
                    ),
                    onOpen = onOpenRecall,
                    contentDescription = "回顾当前关注动态",
                    tooltipText = "回顾当前关注动态",
                    size = 40.dp,
                    morphGroupKey = "following_header",
                    morphIndex = 0
                )
            }
            if (!isLoggedIn) {
                FilledTonalButton(
                    onClick = onOpenLogin,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text(
                        text = "登录",
                        style = typography.labelLarge,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            PtiloExpressiveIconAction(
                icon = Res.drawable.refresh,
                contentDescription = "刷新",
                tooltipText = "刷新",
                enabled = !isLoading,
                onClick = onRefresh,
                size = 44.dp,
                containerColor = colorScheme.surfaceContainerHigh,
                contentColor = colorScheme.onSurfaceVariant,
                morphGroupKey = "following_header",
                morphIndex = 1
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val availableWidth = maxWidth
        val actionsWidth =
            (if (onOpenRecall != null) 46.dp else 0.dp) +
                (if (!isLoggedIn) 76.dp else 0.dp) +
                44.dp
        val singleRowThreshold = measuredTitleWidth + actionsWidth + 236.dp + 24.dp
        val wrapLensRow = hasMediaLens && (isPhone || availableWidth < singleRowThreshold)

        if (wrapLensRow) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PtiloTomatoSectionTitle(
                        title = "关注动态",
                        modifier = Modifier.weight(1f)
                    )
                    HeaderActions()
                }
                PtiloMediaLensSelector(
                    selected = lens,
                    onSelect = onSelectLens,
                    counts = counts,
                    compact = availableWidth < 300.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloTomatoSectionTitle(
                    title = "关注动态",
                    modifier = if (hasMediaLens) Modifier else Modifier.weight(1f)
                )
                if (hasMediaLens) {
                    Spacer(Modifier.weight(1f))
                    PtiloMediaLensSelector(
                        selected = lens,
                        onSelect = onSelectLens,
                        counts = counts,
                        compact = false
                    )
                }
                HeaderActions()
            }
        }
    }
}

