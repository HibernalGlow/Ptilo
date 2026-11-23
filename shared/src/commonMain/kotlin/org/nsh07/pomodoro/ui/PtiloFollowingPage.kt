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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PtiloTomatoSectionTitle(
                title = "关注动态",
                style = typography.headlineMediumEmphasized,
                accentRole = ExpressiveShapeRole.HERO_DECOR,
                accentGroupKey = "following_page_title",
                accentIndex = 1
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (navigation != null) {
                    PtiloMediaLensSelector(
                        selected = lens,
                        onSelect = selectLens,
                        modifier = Modifier.weight(1f, fill = false),
                        compact = isPhone,
                        counts = mapOf(
                            PtiloMediaLens.ALL to (items.size + novelSnapshot.items.size),
                            PtiloMediaLens.PICTURES to items.size,
                            PtiloMediaLens.NOVELS to novelSnapshot.items.size
                        )
                    )
                }
                if (navigation?.accountId != null) {
                    PtiloRecallEntryAction(
                        request = ptiloRecallRequest(
                            PtiloRecallSourceIds.FOLLOWING_WORKS,
                            navigation.accountId,
                            "contentType" to if (lens == PtiloMediaLens.NOVELS) "novel" else "artwork",
                            "restrict" to restrict
                        ),
                        onOpen = navigation::openRecall,
                        contentDescription = "回顾当前关注动态",
                        tooltipText = "回顾当前关注动态",
                        size = 40.dp,
                        morphGroupKey = "following_actions",
                        morphIndex = 0
                    )
                }
                if (!isLoggedIn && !isPhone) {
                    FilledTonalButton(onClick = onOpenLogin, shape = shapes.large) {
                        Text("登录查看关注", style = typography.labelMedium)
                    }
                }
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    tooltipText = "刷新关注动态",
                    enabled = !(isLoading || novelSnapshot.loading),
                    size = 44.dp,
                    morphGroupKey = "following_refresh",
                    onClick = {
                        if (lens != PtiloMediaLens.NOVELS) onRefresh()
                        if (lens != PtiloMediaLens.PICTURES) novelFeedState?.refresh()
                        refreshRecommendedArtists()
                    }
                )
            }
        }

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
            bothLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                    progressController = progressController
                )
            }
        }
            }
        }
    ) // end PtiloScrollAwayHeader
}
