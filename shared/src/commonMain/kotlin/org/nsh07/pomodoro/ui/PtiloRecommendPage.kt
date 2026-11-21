package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.PtiloContentSwitch
import org.nsh07.pomodoro.ui.novelfeed.PtiloContentType
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelRecommendationPage
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.refresh

/**
 * Shaft 原版「推荐」首页（Material 3 Expressive 规范）：
 * - 顶部 MD3E 分段切换 + 横向滑动 HorizontalPager：
 *   - Page 0「推荐插画」：顶部为横向今日排行榜预览条（点击查看更多进完整排行），下方紧接推荐插画瀑布流
 *   - Page 1「热门标签」：左滑进入热门标签瀑布流/网格，点击标签直接触发搜索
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
    onLoadMoreR18: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val basePages = if (settings.shaftNative.recommendHotTagsFirst) listOf("热门标签", "推荐插画") else listOf("推荐插画", "热门标签")
    val pages = if (showR18Tab) basePages + "R-18" else basePages
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })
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
    var contentType by rememberSaveable { mutableStateOf(PtiloContentType.PICTURES) }
    if (novelNavigation != null && contentType == PtiloContentType.NOVELS) {
        PtiloNovelRecommendationPage(
            navigation = novelNavigation,
            settings = settings,
            bottomPadding = bottomPadding,
            contentSwitch = { PtiloContentSwitch(contentType) { contentType = it } }
        )
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            // 顶部 MD3E 分段切换：推荐插画 ↔ 热门标签（可选 R-18 Tab，支持左右滑动同步）
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    pages.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = pagerState.currentPage == idx,
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = pages.size),
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (novelNavigation != null) {
                        PtiloContentSwitch(contentType) { contentType = it }
                    }
                    if (!isLoggedIn && !isCompact) {
                        FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) {
                            Text("登录解锁个性化推荐")
                        }
                    }
                    FilterChip(
                        selected = showR18Tab,
                        onClick = {
                            if (!showR18Tab && r18Items.isEmpty()) onRefreshR18()
                            onToggleR18Tab()
                        },
                        label = { Text(if (showR18Tab) "R-18" else "+R", fontSize = 12.sp) },
                        shape = CircleShape
                    )
                    FilledTonalIconButton(
                        onClick = if (pages.getOrNull(pagerState.currentPage) == "R-18") onRefreshR18 else onRefresh,
                        enabled = if (pages.getOrNull(pagerState.currentPage) == "R-18") !r18Loading else !isLoading,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth()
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
                        onQuickDownload = onQuickDownload
                    )
                } else if (pages.getOrNull(page) == "推荐插画") {
                    when {
                        isLoading && recommendedItems.isEmpty() && rankingPreviewItems.isEmpty() -> Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载推荐内容" })
                        }
                        error != null && recommendedItems.isEmpty() -> ExpressiveEmptyCard(
                            title = "推荐内容加载失败",
                            subtitle = error,
                            actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                            onAction = if (!isLoggedIn) onOpenLogin else onRefresh
                        )
                        else -> LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            verticalItemSpacing = spacing,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // Shaft 原版首页顶部：横向排行榜预览条
                            if (rankingPreviewItems.isNotEmpty()) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    Surface(
                                        shape = shapes.extraLarge,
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
                                                Text(
                                                    text = "今日排行榜",
                                                    style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = colorScheme.onSurface
                                                )
                                                TextButton(onClick = onOpenFullRanking, shape = CircleShape) {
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
                            }

                            // 下方：推荐插画瀑布流
                            items(recommendedItems, key = { "recmd_${it.id}" }) { illust ->
                                PtiloIllustMasonryCard(
                                    illust = illust,
                                    settings = settings,
                                    selected = illust.id == selectedId,
                                    onClick = { onSelectIllust(illust) },
                                    onDownload = { onQuickDownload(illust) }
                                )
                            }

                            if (hasMore) {
                                item(span = StaggeredGridItemSpan.FullLine) {
                                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                        FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                            Text(if (isLoading) "正在加载更多..." else "加载更多推荐")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Page 1：左滑进入热门标签（Shaft HotTagsFeedFragment）
                    if (trendingTags.isEmpty()) {
                        ExpressiveEmptyCard(
                            title = "暂无热门标签",
                            subtitle = "点击右上角刷新按钮重新获取 Pixiv 热门标签",
                            actionLabel = "刷新",
                            onAction = onRefresh
                        )
                    } else {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Adaptive(minSize = if (isCompact) 145.dp else 180.dp),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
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
        }
}

@Composable
private fun RecommendRankPreviewCard(
    rank: Int,
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClick: () -> Unit
) {
    val badgeBg = when (rank) {
        1 -> colorScheme.primary
        2 -> colorScheme.secondary
        3 -> colorScheme.tertiary
        else -> colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
    }
    val badgeFg = when (rank) {
        1 -> colorScheme.onPrimary
        2 -> colorScheme.onSecondary
        3 -> colorScheme.onTertiary
        else -> colorScheme.onSurface
    }
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .width(136.dp)
            .height(172.dp)
            .clip(shapes.large)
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
            Surface(
                shape = CircleShape,
                color = badgeBg,
                contentColor = badgeFg,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            ) {
                Text(
                    text = "#$rank",
                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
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
