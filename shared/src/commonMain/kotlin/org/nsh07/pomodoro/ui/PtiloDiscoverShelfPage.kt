package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.style

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloDiscoverShelfPage(
    shelfState: PtiloDiscoverShelfState,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedId: Long?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onOpenSearch: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectTagSearch: (String) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenManga: () -> Unit = {},
    onOpenNovels: () -> Unit = {},
    onArticleClick: (SpotlightArticleDto) -> Unit = {}
) {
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

    var showPrimeTagsDialog by remember { mutableStateOf(false) }

    PtiloPlatformBackHandler(
        enabled = shelfState.activeSubChannel.value != null,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = { shelfState.closeSubChannel() }
    )

    LaunchedEffect(shelfState) {
        shelfState.start()
    }

    if (showPrimeTagsDialog) {
        PtiloPrimeTagsDialog(
            allTags = shelfState.primeTags.value,
            settings = settings,
            onDismiss = { showPrimeTagsDialog = false },
            onSelectTag = { tag ->
                showPrimeTagsDialog = false
                onSelectTagSearch(tag)
            }
        )
    }

    val activeSubChannel = shelfState.activeSubChannel.value

    if (activeSubChannel != null) {
        // ── Sub-channel view (when viewing all of a shelf or category) ──
        DiscoverSubChannelView(
            channel = activeSubChannel,
            shelfState = shelfState,
            settings = settings,
            gridMinDp = gridMinDp,
            bottomPadding = bottomPadding,
            horizontalPad = horizontalPad,
            selectedId = selectedId,
            onBack = { shelfState.closeSubChannel() },
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload,
            onArticleClick = onArticleClick
        )
    } else {
        // ── Main V3 Discovery Shelves Screen ──
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad)
        ) {
            // Header Row: Title "发现" + Search Button + Refresh
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "发现",
                    style = typography.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
                    color = colorScheme.onSurface
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isLoggedIn && !isCompact) {
                        FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) {
                            Text("登录解锁更多内容", style = typography.labelMedium)
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onOpenSearch,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(painterResource(Res.drawable.query_stats), contentDescription = "搜索")
                    }
                    FilledTonalIconButton(
                        onClick = { shelfState.loadShelves(forceRefresh = true) },
                        enabled = !shelfState.isLoading.value,
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                    }
                }
            }

            if (shelfState.isLoading.value && shelfState.shelves.value.latest.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            } else {
                val shelves = shelfState.shelves.value

                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // 1. 重点模块: 漫画 / 小说 置顶双大卡
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DiscoverHeroModuleCard(
                            title = "漫画",
                            subtitle = "推荐漫画 · 官方连载",
                            icon = Res.drawable.palette,
                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.5f),
                            iconBgColor = colorScheme.primary,
                            iconTint = colorScheme.onPrimary,
                            onClick = { shelfState.openSubChannel(ShaftDiscoverSubChannel.RECOMMENDED_MANGA) },
                            modifier = Modifier.weight(1f)
                        )
                        DiscoverHeroModuleCard(
                            title = "小说",
                            subtitle = "推荐小说 · 精选阅读",
                            icon = Res.drawable.mobile_text,
                            containerColor = colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            iconBgColor = colorScheme.secondary,
                            iconTint = colorScheme.onSecondary,
                            onClick = { onOpenNovels() },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 2. 特辑 pixivision 货架
                    if (shelves.spotlightArticles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShelfSectionHeader(
                                title = "特辑 pixivision",
                                onActionClick = { shelfState.openSubChannel(ShaftDiscoverSubChannel.PIVISION) }
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(shelves.spotlightArticles, key = { it.id }) { article ->
                                    PixivisionCard(
                                        article = article,
                                        settings = settings,
                                        onClick = { onArticleClick(article) }
                                    )
                                }
                            }
                        }
                    }

                    // 3. 热度标签 (Prime Tags) 货架
                    if (shelves.primeTags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShelfSectionHeader(
                                title = "热度标签",
                                onActionClick = { showPrimeTagsDialog = true }
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(shelves.primeTags, key = { it.tag.name }) { item ->
                                    PrimeTagCard(
                                        item = item,
                                        settings = settings,
                                        onClick = { onSelectTagSearch(item.tag.name) }
                                    )
                                }
                            }
                        }
                    }

                    // 4. 最新作品 货架
                    if (shelves.latest.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShelfSectionHeader(
                                title = "最新作品",
                                onActionClick = { shelfState.openSubChannel(ShaftDiscoverSubChannel.LATEST) }
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(shelves.latest, key = { it.id }) { illust ->
                                    DiscoverIllustHorizontalCard(
                                        illust = illust,
                                        settings = settings,
                                        onClick = { onSelectIllust(illust) },
                                        onQuickDownload = { onQuickDownload(illust) }
                                    )
                                }
                            }
                        }
                    }

                    // 5. 当前最热 (Current Hot) 货架
                    if (shelves.recentHot.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShelfSectionHeader(
                                title = "当前最热",
                                onActionClick = { shelfState.openSubChannel(ShaftDiscoverSubChannel.RECENT_HOT) }
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(shelves.recentHot, key = { it.id }) { illust ->
                                    DiscoverIllustHorizontalCard(
                                        illust = illust,
                                        settings = settings,
                                        badgeText = if (illust.totalBookmarks > 0) "🔥 ${illust.totalBookmarks}" else null,
                                        onClick = { onSelectIllust(illust) },
                                        onQuickDownload = { onQuickDownload(illust) }
                                    )
                                }
                            }
                        }
                    }

                    // 6. 本月收藏 (Site Recommend) 货架
                    if (shelves.siteRecommend.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ShelfSectionHeader(
                                title = "本月收藏 (站长推荐)",
                                onActionClick = { shelfState.openSubChannel(ShaftDiscoverSubChannel.SITE_RECOMMEND) }
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(shelves.siteRecommend, key = { it.id }) { illust ->
                                    DiscoverIllustHorizontalCard(
                                        illust = illust,
                                        settings = settings,
                                        badgeText = "★ 精选",
                                        onClick = { onSelectIllust(illust) },
                                        onQuickDownload = { onQuickDownload(illust) }
                                    )
                                }
                            }
                        }
                    }

                    // 7. 更多分类
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "更多分类",
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                            color = colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val categories = listOf(
                                ShaftDiscoverSubChannel.WALKTHROUGH to "漫步",
                                ShaftDiscoverSubChannel.ARTLISTS to "连载/画单",
                                ShaftDiscoverSubChannel.FOLLOWING_NOVELS to "关注小说",
                                ShaftDiscoverSubChannel.DISCOVERY_FEED to "算法发现",
                                ShaftDiscoverSubChannel.WEB_DISCOVERY to "网页发现",
                                ShaftDiscoverSubChannel.NICE_FRIENDS to "好P友作品",
                                ShaftDiscoverSubChannel.CORPUS_LIBRARY to "热门搜索",
                                ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK to "长篇小说榜",
                                ShaftDiscoverSubChannel.TRENDING_ARTISTS to "人气画师",
                                ShaftDiscoverSubChannel.DAILY_RECOMMENDATIONS to "每日推荐",
                                ShaftDiscoverSubChannel.WEB_HOME to "Web 首页",
                                ShaftDiscoverSubChannel.FANBOX to "Pixiv FANBOX"
                            )
                            categories.forEach { (channel, label) ->
                                AssistChip(
                                    onClick = { shelfState.openSubChannel(channel) },
                                    label = { Text(label, style = typography.labelMedium) },
                                    shape = CircleShape,
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        labelColor = colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }

                    // 8. Shaft 榜单
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "SHAFT 榜单",
                            style = typography.titleSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp),
                            color = colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val ranks = listOf(
                                ShaftDiscoverSubChannel.ARTIST_RANK to "画师榜",
                                ShaftDiscoverSubChannel.ARTIST_AVG_RANK to "均赞榜",
                                ShaftDiscoverSubChannel.VIEW_RANK to "浏览榜",
                                ShaftDiscoverSubChannel.BOOKMARK_RANK to "收藏榜",
                                ShaftDiscoverSubChannel.AI_RANK to "AI 榜",
                                ShaftDiscoverSubChannel.YEAR_RANK to "年代榜",
                                ShaftDiscoverSubChannel.TAG_RANK to "标签榜",
                                ShaftDiscoverSubChannel.WALLPAPER_RANK to "壁纸榜",
                                ShaftDiscoverSubChannel.SERIES_RANK to "系列榜",
                                ShaftDiscoverSubChannel.MONTH_RANK to "新作榜",
                                ShaftDiscoverSubChannel.SFW_RANK to "全年龄榜",
                                ShaftDiscoverSubChannel.UGOIRA_RANK to "动图榜"
                            )
                            ranks.forEach { (channel, label) ->
                                SuggestionChip(
                                    onClick = { shelfState.openSubChannel(channel) },
                                    label = { Text(label, style = typography.labelMedium, fontWeight = FontWeight.SemiBold) },
                                    shape = CircleShape,
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        labelColor = colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                        }
                    }

                    // 9. 动态广场 / 社交入口
                    Surface(
                        shape = shapes.large,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(bottom = bottomPadding + 20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("动态广场与交流", style = typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text("探索同好交流与即时讨论", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                            }
                            FilledTonalButton(
                                onClick = { shelfState.openSubChannel(ShaftDiscoverSubChannel.WALKTHROUGH) },
                                shape = CircleShape
                            ) {
                                Text("进入广场")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverSubChannelView(
    channel: ShaftDiscoverSubChannel,
    shelfState: PtiloDiscoverShelfState,
    settings: PtiloSettings,
    gridMinDp: Dp,
    bottomPadding: Dp,
    horizontalPad: Dp,
    selectedId: Long?,
    onBack: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onArticleClick: (SpotlightArticleDto) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Back Row
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalIconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.title,
                    style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface
                )
                if (channel.subtitle.isNotBlank()) {
                    Text(
                        text = channel.subtitle,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (shelfState.subChannelLoading.value && shelfState.subChannelItems.value.isEmpty() && shelfState.subChannelArticles.value.isEmpty() && shelfState.subChannelUsers.value.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
        } else if (channel.isArticle) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 220.dp),
                contentPadding = PaddingValues(bottom = bottomPadding + 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 10.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(shelfState.subChannelArticles.value, key = { it.id }) { article ->
                    PixivisionCard(
                        article = article,
                        settings = settings,
                        onClick = { onArticleClick(article) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else if (channel.isUser) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 160.dp),
                contentPadding = PaddingValues(bottom = bottomPadding + 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 10.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(shelfState.subChannelUsers.value, key = { it.id }) { user ->
                    Surface(
                        shape = shapes.large,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(colorScheme.surfaceContainerHighest)
                            ) {
                                if (user.avatarUrl.isNotBlank()) {
                                    PtiloAsyncImage(
                                        url = user.avatarUrl,
                                        contentDescription = user.name,
                                        contentScale = ContentScale.Crop,
                                        settings = settings,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.name, style = typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                                Text("@${user.account}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        } else {
            val gridState = key(channel) { rememberLazyStaggeredGridState() }
            LaunchedEffect(gridState, settings.autoLoadMoreRecommendations, shelfState.subChannelNextCursor.value, shelfState.subChannelLoading.value) {
                if (!settings.autoLoadMoreRecommendations || shelfState.subChannelNextCursor.value == null) return@LaunchedEffect
                snapshotFlow {
                    val info = gridState.layoutInfo
                    val total = info.totalItemsCount
                    val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                    total > 0 && lastVisible >= total - 6
                }.collect { nearBottom ->
                    if (nearBottom && !shelfState.subChannelLoading.value && shelfState.subChannelNextCursor.value != null) {
                        shelfState.loadMoreSubChannel()
                    }
                }
            }
            LazyVerticalStaggeredGrid(
                state = gridState,
                columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                contentPadding = PaddingValues(bottom = bottomPadding + 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(shelfState.subChannelItems.value, key = { it.id }) { illust ->
                    PtiloIllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
                if (shelfState.subChannelNextCursor.value != null) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            FilledTonalButton(
                                onClick = { shelfState.loadMoreSubChannel() },
                                enabled = !shelfState.subChannelLoading.value,
                                shape = CircleShape
                            ) {
                                Text(if (shelfState.subChannelLoading.value) "正在加载更多..." else "加载更多作品")
                            }
                        }
                    }
                }
            }
        }
    }
}
