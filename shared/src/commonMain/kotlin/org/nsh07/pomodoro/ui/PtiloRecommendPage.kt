package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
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
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLensMenuButton
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.novelfeed.ptiloMediaLensPreference
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.r18_badge
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.refresh

/**
 * Shaft 原版「推荐」首页（Material 3 Expressive 规范）：
 * - 顶部 MD3E 分段切换 + 统一媒介透镜（全部混排 / 插画·漫画 / 小说）+ 横向滑动 HorizontalPager
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloRecommendPage(
    rankingPreviewItems: List<IllustSummaryDto>,
    recommendedItems: List<IllustSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenFullRanking: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onSelectTagSearch: (String) -> Unit,
    showR18Tab: Boolean = false,
    r18Mode: R18ChannelMode = R18ChannelMode.DAY_R18,
    r18Items: List<IllustSummaryDto> = emptyList(),
    r18HasMore: Boolean = false,
    r18Loading: Boolean = false,
    r18Error: String? = null,
    onToggleR18Tab: () -> Unit = {},
    onSelectR18Mode: (R18ChannelMode) -> Unit = {},
    onRefreshR18: () -> Unit = {},
    onLoadMoreR18: () -> Unit = {},
    hotTagsLoading: Boolean = false,
    hotTagsError: String? = null,
    onRefreshHotTags: () -> Unit = onRefresh
) {
    val scope = rememberCoroutineScope()
    val basePages = if (settings.shaftNative.recommendHotTagsFirst) listOf("热门标签", "推荐内容") else listOf("推荐内容", "热门标签")
    val pages = if (showR18Tab) basePages + "R-18" else basePages
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })
    val r18PageIndex = basePages.size
    var pendingR18Navigation by remember { mutableStateOf(false) }
    LaunchedEffect(showR18Tab) {
        if (showR18Tab && pendingR18Navigation) {
            pagerState.animateScrollToPage(r18PageIndex)
            pendingR18Navigation = false
        }
    }
    val isCompact = windowTier == PtiloWindowTier.PHONE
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

    val novelNavigation = LocalNovelNavigation.current
    val (lens, selectLens) = ptiloMediaLensPreference(FeedMediaSurface.RECOMMENDATIONS)
    val novelFeedState = if (novelNavigation != null && isLoggedIn) {
        novelNavigation.feedStore.feedFor(NovelFeedSource.Recommended)
    } else null
    androidx.compose.runtime.LaunchedEffect(novelFeedState, lens, isLoggedIn) {
        if (isLoggedIn && lens != PtiloMediaLens.PICTURES && novelFeedState != null) {
            novelFeedState.loadIfNeeded(NovelFeedSource.Recommended)
        }
    }
    val novelSnapshot = novelFeedState?.snapshot ?: FeedSnapshot<NovelFeedEntry>()

    val feedProgressRepo: FeedProgressRepository = koinInject()
    val recommendStreamKey = remember { FeedProgressStreamKey.recommend("all") }
    val recommendProgressController = rememberPtiloFeedProgressController(
        streamKey = recommendStreamKey,
        items = recommendedItems,
        onRequestMore = onLoadMore.takeIf { hasMore },
        repository = feedProgressRepo,
        accountId = novelNavigation?.accountId,
        settings = settings
    )

    val hasRecommendFeedItems = recommendedItems.isNotEmpty() || novelSnapshot.items.isNotEmpty() || rankingPreviewItems.isNotEmpty()

    PtiloScrollAwayHeader(
        // 桌面档同样让页头随内容滚走：固定页头会把瀑布流锁在自己的区域里滚动。
        enabled = hasRecommendFeedItems && !isLoading,
        resetKey = pagerState.currentPage to lens,
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
            PtiloRecommendHeader(
                pages = pages,
                basePages = basePages,
                currentPage = pagerState.currentPage,
                r18PageIndex = r18PageIndex,
                lens = lens,
                onSelectLens = selectLens,
                hasRecommendItems = recommendedItems.isNotEmpty() || (lens != PtiloMediaLens.PICTURES && novelSnapshot.items.isNotEmpty()),
                hasR18Items = r18Items.isNotEmpty(),
                r18Mode = r18Mode,
                showR18Tab = showR18Tab,
                isLoading = if (pages.getOrNull(pagerState.currentPage) == "热门标签") hotTagsLoading else isLoading || novelSnapshot.loading,
                r18Loading = r18Loading,
                isLoggedIn = isLoggedIn,
                isCompact = isCompact,
                settings = settings,
                hasMediaLens = novelNavigation != null,
                accountId = novelNavigation?.accountId,
                onSelectPage = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                onOpenRecall = novelNavigation?.let { it::openRecall },
                onToggleR18 = {
                    when {
                        !showR18Tab -> {
                            pendingR18Navigation = true
                            onToggleR18Tab()
                        }
                        pagerState.currentPage == r18PageIndex -> scope.launch { pagerState.animateScrollToPage(0) }
                        else -> {
                            if (r18Items.isEmpty() && !r18Loading) onRefreshR18()
                            scope.launch { pagerState.animateScrollToPage(r18PageIndex) }
                        }
                    }
                },
                onRefresh = {
                    when (pages.getOrNull(pagerState.currentPage)) {
                        "R-18" -> onRefreshR18()
                        "热门标签" -> onRefreshHotTags()
                        else -> {
                            if (lens != PtiloMediaLens.NOVELS) onRefresh()
                            if (lens != PtiloMediaLens.PICTURES) novelNavigation?.feedStore?.refreshRecommended()
                        }
                    }
                },
                onOpenLogin = onOpenLogin
            )
        },
        content = {
            Box(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (pages.getOrNull(page) == "R-18") {
                    PtiloR18Page(
                        mode = r18Mode,
                        items = r18Items,
                        hasMore = r18HasMore,
                        selectedId = selectedId,
                        settings = settings,
                        windowTier = windowTier,
                        isLoading = r18Loading,
                        error = r18Error,
                        isLoggedIn = isLoggedIn,
                        bottomPadding = bottomPadding,
                        onSelectMode = onSelectR18Mode,
                        onRefresh = onRefreshR18,
                        onLoadMore = onLoadMoreR18,
                        onOpenLogin = onOpenLogin,
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload,
                        accountId = novelNavigation?.accountId
                    )
                } else if (pages.getOrNull(page) == "推荐内容") {
                    val bothEmptyLoading = (isLoading || (lens != PtiloMediaLens.PICTURES && novelSnapshot.loading)) &&
                        recommendedItems.isEmpty() && novelSnapshot.items.isEmpty() && rankingPreviewItems.isEmpty()
                    when {
                        bothEmptyLoading -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                            ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载推荐内容" })
                        }
                        error != null && recommendedItems.isEmpty() && lens == PtiloMediaLens.PICTURES -> ExpressiveEmptyCard(
                            title = "插画推荐加载失败",
                            subtitle = error,
                            actionLabel = "重试",
                            onAction = onRefresh,
                            bottomPadding = bottomPadding
                        )
                        else -> PtiloUnifiedFeedLayout(
                            lens = if (novelNavigation == null) PtiloMediaLens.PICTURES else lens,
                            illustItems = recommendedItems,
                            novelSnapshot = novelSnapshot,
                            settings = settings,
                            layoutMode = settings.recommendationsFeedLayout,
                            selectedIllustId = selectedId,
                            bottomPadding = bottomPadding,
                            minCardWidth = gridMinDp,
                            spacing = spacing,
                            illustHasMore = hasMore && error == null,
                            illustLoading = isLoading,
                            onLoadMoreIllusts = onLoadMore,
                            onSelectIllust = onSelectIllust,
                            onQuickDownload = onQuickDownload,
                            onOpenNovel = { novel -> novelNavigation?.selectNovel?.invoke(novel) },
                            onOpenAuthor = novelNavigation?.author,
                            onSearchTag = novelNavigation?.search,
                            onRefreshNovels = { novelNavigation?.feedStore?.refreshRecommended() },
                            onRetryNovels = { novelFeedState?.retry() },
                            onLoadMoreNovels = { novelFeedState?.loadMore() },
                            header = if (lens == PtiloMediaLens.NOVELS || (rankingPreviewItems.isEmpty() && error == null)) null else {
                                {
                                    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                                        if (error != null) PtiloRecommendationIssue(message = error, onRetry = onRefresh)
                                        val filteredStrip = rememberFilteredIllusts(
                                            rankingPreviewItems,
                                            settings,
                                            org.ptilo.core.domain.MuteFilterContext.DISCOVER
                                        )
                                        if (filteredStrip.isNotEmpty()) {
                                            RecommendRankingStrip(filteredStrip, settings, onOpenFullRanking, onSelectIllust)
                                        }
                                    }
                                }
                            },
                            progressController = recommendProgressController,
                            muteContext = org.ptilo.core.domain.MuteFilterContext.DISCOVER
                        )
                    }
                } else {
                    // Page 1：左滑进入热门标签（Shaft HotTagsFeedFragment）
                    if (trendingTags.isEmpty()) {
                        when {
                            !isLoggedIn -> ExpressiveEmptyCard(
                                title = "登录后查看热门标签", subtitle = "Pixiv 热门标签需要登录账号。", actionLabel = "登录账号", onAction = onOpenLogin,
                                bottomPadding = bottomPadding
                            )
                            hotTagsLoading -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载热门标签" })
                            }
                            hotTagsError != null -> ExpressiveEmptyCard(
                                title = "热门标签加载失败", subtitle = hotTagsError,
                                actionLabel = "重试", onAction = onRefreshHotTags, bottomPadding = bottomPadding
                            )
                            else -> ExpressiveEmptyCard(
                                title = "暂无热门标签", subtitle = "Pixiv 没有返回热门标签。", actionLabel = "刷新", onAction = onRefreshHotTags,
                                bottomPadding = bottomPadding
                            )
                        }
                    } else {
                        PtiloSafeLazyVerticalStaggeredGrid(
                            minCellWidth = if (isCompact) 145.dp else 180.dp,
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalSpacing = spacing,
                            verticalItemSpacing = spacing,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(trendingTags, key = { it.tag }) { tag ->
                                Surface(
                                    shape = shapes.large,
                                    color = colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.1f)
                                        .clip(shapes.large)
                                        .clickable { onSelectTagSearch(tag.tag) }
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (tag.previewUrl.isNotBlank()) {
                                            PtiloAsyncImage(
                                                url = tag.previewUrl,
                                                contentDescription = tag.tag,
                                                contentScale = ContentScale.Crop,
                                                settings = settings,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                                    )
                                                )
                                        )
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "#${tag.tag}",
                                                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            tag.translatedName?.takeIf { it.isNotBlank() }?.let { tr ->
                                                Text(
                                                    text = tr,
                                                    style = typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } // end content Box
        } // end content slot
    ) // end PtiloScrollAwayHeader
}

private fun recommendTabIcon(label: String) = when (label) {
    "推荐内容" -> Res.drawable.recommend
    "热门标签" -> Res.drawable.label
    else -> Res.drawable.recommend
}

/**
 * 推荐首页顶部分段标签与操作栏：
 * 宽屏保持单行；窄屏/按钮较多时自动动态换行，确保「推荐内容 / 热门标签」文字完整可辨。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloRecommendHeader(
    pages: List<String>,
    basePages: List<String>,
    currentPage: Int,
    r18PageIndex: Int,
    lens: PtiloMediaLens,
    onSelectLens: (PtiloMediaLens) -> Unit,
    hasRecommendItems: Boolean,
    hasR18Items: Boolean,
    r18Mode: R18ChannelMode,
    showR18Tab: Boolean,
    isLoading: Boolean,
    r18Loading: Boolean,
    isLoggedIn: Boolean,
    isCompact: Boolean,
    settings: PtiloSettings,
    hasMediaLens: Boolean,
    accountId: Long?,
    onSelectPage: (Int) -> Unit,
    onOpenRecall: ((org.ptilo.core.domain.recall.RecallSessionRequest) -> Unit)?,
    onToggleR18: () -> Unit,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onRecommendPage = pages.getOrNull(currentPage) == "推荐内容"
    val onR18Page = currentPage == r18PageIndex
    val hasLayoutSwitch = LocalPtiloUpdateFeedLayout.current != null && onRecommendPage && lens != PtiloMediaLens.NOVELS
    val hasRecall = ((onRecommendPage && hasRecommendItems) || (onR18Page && hasR18Items)) && accountId != null && onOpenRecall != null
    val actionCount = 2 + (if (hasLayoutSwitch) 1 else 0) + (if (hasMediaLens) 1 else 0) + (if (hasRecall) 1 else 0)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tabLabelStyle = typography.labelLarge

    val renderTabs: @Composable (Modifier) -> Unit = { tabsMod ->
        PtiloAdaptiveSegmentedTabs(
            tabs = basePages.mapIndexed { idx, label ->
                PtiloSegmentedTab(
                    label = label,
                    icon = recommendTabIcon(label),
                    selected = currentPage == idx,
                    onClick = { onSelectPage(idx) }
                )
            },
            modifier = tabsMod,
            fillWidth = true
        )
    }
    val renderActions: @Composable () -> Unit = {
        PtiloExpressiveActionGroup {
            if (onRecommendPage && lens != PtiloMediaLens.NOVELS) {
                PtiloFeedLayoutSwitch(FeedLayoutDestination.RECOMMENDATIONS, settings)
            }
            if (hasMediaLens) {
                PtiloMediaLensMenuButton(
                    selected = lens,
                    onSelect = onSelectLens
                )
            }
            if (onRecommendPage && hasRecommendItems && accountId != null && onOpenRecall != null) {
                val contentType = if (lens == PtiloMediaLens.NOVELS) "novel" else "artwork"
                PtiloRecallEntryAction(
                    request = ptiloRecallRequest(
                        PtiloRecallSourceIds.DISCOVER_WORKS,
                        accountId,
                        "contentType" to contentType,
                        "channel" to "RECOMMENDED"
                    ),
                    onOpen = onOpenRecall,
                    contentDescription = if (lens == PtiloMediaLens.NOVELS) "回顾推荐小说" else "回顾推荐内容",
                    tooltipText = if (lens == PtiloMediaLens.NOVELS) "回顾推荐小说" else "回顾推荐内容",
                    size = 44.dp,
                    morphGroupKey = "recommend_header_actions",
                    morphIndex = 0
                )
            } else if (onR18Page && hasR18Items && accountId != null && onOpenRecall != null) {
                PtiloRecallEntryAction(
                    request = ptiloRecallRequest(
                        PtiloRecallSourceIds.RANKING_ILLUSTRATIONS,
                        accountId,
                        "contentType" to "artwork",
                        "period" to r18Mode.apiMode
                    ),
                    onOpen = onOpenRecall,
                    contentDescription = "回顾 R-18 榜单",
                    tooltipText = "回顾 R-18 榜单",
                    size = 44.dp,
                    morphGroupKey = "recommend_header_actions",
                    morphIndex = 0
                )
            }
            PtiloExpressiveIconAction(
                icon = Res.drawable.r18_badge,
                contentDescription = "R-18 专区",
                tooltipText = "R-18 专区",
                selected = onR18Page,
                size = 44.dp,
                selectedContainerColor = colorScheme.errorContainer,
                selectedContentColor = colorScheme.onErrorContainer,
                morphGroupKey = "recommend_header_actions",
                morphIndex = 1,
                onClick = onToggleR18
            )
            PtiloExpressiveIconAction(
                icon = Res.drawable.refresh,
                contentDescription = "刷新",
                tooltipText = "刷新${pages.getOrNull(currentPage).orEmpty()}",
                enabled = if (onR18Page) !r18Loading else !isLoading,
                size = 44.dp,
                morphGroupKey = "recommend_header_actions",
                morphIndex = 2,
                onClick = onRefresh
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp)) {
        val maxLabelPx = remember(basePages, tabLabelStyle, density) {
            basePages.maxOfOrNull { label ->
                textMeasurer.measure(label, tabLabelStyle, softWrap = false, maxLines = 1).size.width
            } ?: 0
        }
        val tabsMinWidth = with(density) {
            val chromePx = (18.dp + ButtonDefaults.IconSpacing + 28.dp).toPx()
            val gapPx = ButtonGroupDefaults.ConnectedSpaceBetween.toPx()
            ((maxLabelPx + chromePx) * basePages.size + gapPx * (basePages.size - 1).coerceAtLeast(0)).toDp()
        }
        val actionsWidth = 44.dp * actionCount + 6.dp * (actionCount - 1).coerceAtLeast(0)
        val loginReserve = if (!isLoggedIn && !isCompact) 180.dp else 0.dp
        val fitsSingleRow = maxWidth >= tabsMinWidth + actionsWidth + loginReserve + 16.dp

        if (fitsSingleRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                renderTabs(Modifier.weight(1f))
                renderActions()
                if (!isLoggedIn && !isCompact) {
                    FilledTonalButton(onClick = onOpenLogin, shape = shapes.large) {
                        Text("登录解锁个性化推荐")
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                renderTabs(Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    renderActions()
                    if (!isLoggedIn && !isCompact) {
                        Spacer(Modifier.weight(1f))
                        FilledTonalButton(onClick = onOpenLogin, shape = shapes.large) {
                            Text("登录解锁个性化推荐")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecommendRankingStrip(
    rankingPreviewItems: List<IllustSummaryDto>,
    settings: PtiloSettings,
    onOpenFullRanking: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit
) {
    Surface(
        shape = shapes.extraLargeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PtiloTomatoSectionTitle(
                    title = "今日排行榜",
                    style = typography.titleMediumEmphasized,
                    accentRole = ExpressiveShapeRole.FEATURE_BADGE,
                    accentGroupKey = "recommend_rank_strip_title",
                    accentIndex = 0,
                    useBrandFont = false,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenFullRanking, shape = shapes.medium) {
                    Text("查看更多 >", style = typography.labelLarge)
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(rankingPreviewItems.take(15), key = { _, it -> "rank_strip_${it.id}" }) { index, illust ->
                    RecommendRankPreviewCard(
                        rank = index + 1,
                        illust = illust,
                        settings = settings,
                        onClick = { onSelectIllust(illust) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RecommendRankPreviewCard(
    rank: Int,
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClick: () -> Unit
) {
    Surface(
        shape = shapes.largeIncreased,
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .width(138.dp)
            .height(176.dp)
            .clip(shapes.largeIncreased)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PtiloAsyncImage(
                url = illust.previewUrl,
                contentDescription = illust.title,
                contentScale = ContentScale.Crop,
                settings = settings,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
            )
            PtiloExpressiveRankBadge(
                rank = rank,
                groupKey = "recommend_rank_badge",
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = illust.title,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = illust.authorName,
                    style = typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
