package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    var showChannels by rememberSaveable(settings.discoverFeedLayout) { mutableStateOf(false) }
    var isReordering by rememberSaveable { mutableStateOf(false) }

    val updateTabOrder = LocalPtiloUpdateTabOrder.current
    val orderedModules = remember(settings.tabOrders) { resolveDiscoverModuleOrder(settings) }

    PtiloPlatformBackHandler(
        enabled = shelfState.activeSubChannel.value == null && isReordering,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = { isReordering = false }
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
    PtiloPredictiveNavDisplay(
        backStack = listOfNotNull("SHELF_ROOT", activeSubChannel?.name),
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = { shelfState.closeSubChannel() },
        modifier = Modifier.fillMaxSize()
    ) { destKey ->
        val subChannel = ShaftDiscoverSubChannel.entries.find { it.name == destKey }
        if (subChannel != null) {
            DiscoverSubChannelView(
                channel = subChannel,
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
            PtiloDiscoverShelfContent(
            shelves = shelfState.shelves.value,
            isLoading = shelfState.isLoading.value,
            error = shelfState.error.value,
            moduleOrder = orderedModules,
            isReordering = isReordering,
            showChannels = showChannels,
            settings = settings,
            windowTier = windowTier,
            selectedId = selectedId,
            isLoggedIn = isLoggedIn,
            bottomPadding = bottomPadding,
            canCustomizeOrder = updateTabOrder != null,
            onToggleReordering = { isReordering = !isReordering },
            onUpdateModuleOrder = { nextOrder ->
                updateTabOrder?.invoke(
                    PtiloTabGroups.DISCOVER_SHELF_MODULE,
                    nextOrder.map { it.name }
                )
            },
            onResetModuleOrder = {
                updateTabOrder?.invoke(PtiloTabGroups.DISCOVER_SHELF_MODULE, emptyList())
            },
            onToggleShowChannels = { showChannels = it },
            onRefresh = { shelfState.loadShelves(forceRefresh = true) },
            onOpenSearch = onOpenSearch,
            onOpenLogin = onOpenLogin,
            onOpenSubChannel = { shelfState.openSubChannel(it) },
            onOpenPrimeTagsDialog = { showPrimeTagsDialog = true },
            onSelectTagSearch = onSelectTagSearch,
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload,
            onOpenManga = {
                onOpenManga()
                shelfState.openSubChannel(ShaftDiscoverSubChannel.RECOMMENDED_MANGA)
            },
            onOpenNovels = onOpenNovels,
            onArticleClick = onArticleClick
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloDiscoverShelfContent(
    shelves: ShaftDiscoverShelvesDto,
    isLoading: Boolean,
    error: String?,
    moduleOrder: List<DiscoverShelfModule>,
    isReordering: Boolean,
    showChannels: Boolean,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedId: Long?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    canCustomizeOrder: Boolean = true,
    onToggleReordering: () -> Unit = {},
    onUpdateModuleOrder: (List<DiscoverShelfModule>) -> Unit = {},
    onResetModuleOrder: () -> Unit = {},
    onToggleShowChannels: (Boolean) -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenLogin: () -> Unit = {},
    onOpenSubChannel: (ShaftDiscoverSubChannel) -> Unit = {},
    onOpenPrimeTagsDialog: () -> Unit = {},
    onSelectTagSearch: (String) -> Unit = {},
    onSelectIllust: (IllustSummaryDto) -> Unit = {},
    onQuickDownload: (IllustSummaryDto) -> Unit = {},
    onOpenManga: () -> Unit = {},
    onOpenNovels: () -> Unit = {},
    onArticleClick: (SpotlightArticleDto) -> Unit = {}
) {
    val motion = motionScheme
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
    val hasAnyShelfData = shelves.latest.isNotEmpty() ||
        shelves.recentHot.isNotEmpty() ||
        shelves.siteRecommend.isNotEmpty() ||
        shelves.spotlightArticles.isNotEmpty() ||
        shelves.primeTags.isNotEmpty()
    val isOrderModified = moduleOrder != DiscoverShelfModule.defaultOrder

    val showSocialToggle = settings.discoverFeedLayout == FeedLayoutMode.SOCIAL && !isReordering
    val showLatestFeed = showSocialToggle && !showChannels && shelves.latest.isNotEmpty()

    PtiloScrollAwayHeader(
        enabled = windowTier != PtiloWindowTier.DESKTOP,
        resetKey = Triple(isReordering, showChannels, isLoading),
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DiscoverHeaderBar(
                    isCompact = isCompact,
                    isLoggedIn = isLoggedIn,
                    isLoading = isLoading,
                    isReordering = isReordering,
                    canCustomizeOrder = canCustomizeOrder,
                    settings = settings,
                    onOpenLogin = onOpenLogin,
                    onToggleReordering = onToggleReordering,
                    onOpenSearch = onOpenSearch,
                    onRefresh = onRefresh
                )

                if (showSocialToggle) {
                    PtiloAdaptiveSegmentedTabs(
                        tabs = listOf(
                            PtiloSegmentedTab(
                                label = "最新作品",
                                icon = Res.drawable.new_label,
                                selected = !showChannels,
                                onClick = { onToggleShowChannels(false) }
                            ),
                            PtiloSegmentedTab(
                                label = "发现频道",
                                icon = Res.drawable.monitoring,
                                selected = showChannels,
                                onClick = { onToggleShowChannels(true) }
                            )
                        ),
                        modifier = Modifier.widthIn(max = 320.dp)
                    )
                }

                AnimatedVisibility(
                    visible = isReordering,
                    enter = fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
                    exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
                ) {
                    DiscoverModuleReorderBar(
                        isModified = isOrderModified,
                        onResetDefault = onResetModuleOrder,
                        onDone = onToggleReordering
                    )
                }

                if (!error.isNullOrBlank() && hasAnyShelfData) {
                    Surface(
                        shape = shapes.largeIncreased,
                        color = colorScheme.errorContainer,
                        contentColor = colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = error,
                                style = typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = onRefresh, shape = CircleShape) { Text("重试") }
                        }
                    }
                }
            }
        },
        content = {
            Box(Modifier.fillMaxSize()) {
                when {
                    isLoading && !hasAnyShelfData -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载发现内容" })
                    }
                    error != null && !hasAnyShelfData -> ExpressiveEmptyCard(
                        title = "发现内容加载失败",
                        subtitle = error,
                        actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                        onAction = if (!isLoggedIn) onOpenLogin else onRefresh
                    )
                    showLatestFeed -> PtiloIllustFeedLayout(
                        items = shelves.latest,
                        settings = settings,
                        layoutMode = settings.discoverFeedLayout,
                        selectedId = selectedId,
                        bottomPadding = bottomPadding,
                        minCardWidth = gridMinDp,
                        spacing = 8.dp,
                        hasMore = true,
                        loadMoreLabel = "查看更多最新作品",
                        onLoadMore = { onOpenSubChannel(ShaftDiscoverSubChannel.LATEST) },
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload
                    )
                    isReordering -> DiscoverReorderList(
                        moduleOrder = moduleOrder,
                        bottomPadding = bottomPadding,
                        onUpdateModuleOrder = onUpdateModuleOrder,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 2.dp, bottom = bottomPadding + 24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        items(moduleOrder, key = { it.name }) { module ->
                            DiscoverShelfModuleItem(
                                module = module,
                                shelves = shelves,
                                settings = settings,
                                onOpenManga = onOpenManga,
                                onOpenNovels = onOpenNovels,
                                onOpenSubChannel = onOpenSubChannel,
                                onOpenPrimeTagsDialog = onOpenPrimeTagsDialog,
                                onSelectTagSearch = onSelectTagSearch,
                                onSelectIllust = onSelectIllust,
                                onQuickDownload = onQuickDownload,
                                onArticleClick = onArticleClick,
                                modifier = Modifier.animateItem(placementSpec = motion.defaultSpatialSpec())
                            )
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverHeaderBar(
    isCompact: Boolean,
    isLoggedIn: Boolean,
    isLoading: Boolean,
    isReordering: Boolean,
    canCustomizeOrder: Boolean,
    settings: PtiloSettings,
    onOpenLogin: () -> Unit,
    onToggleReordering: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        PtiloTomatoSectionTitle(
            title = "发现",
            style = typography.headlineMediumEmphasized,
            accentRole = ExpressiveShapeRole.HERO_DECOR,
            accentGroupKey = "discover_page_title",
            accentIndex = 0
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isLoggedIn && !isCompact) {
                FilledTonalButton(
                    onClick = onOpenLogin,
                    shape = shapes.large,
                    modifier = Modifier.heightIn(min = 44.dp).semantics { role = Role.Button }
                ) {
                    Text("登录解锁更多", style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                }
            }
            PtiloExpressiveActionGroup {
                if (!isReordering) {
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.DISCOVER, settings, showLabel = !isCompact)
                }
                if (canCustomizeOrder) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.edit,
                        contentDescription = if (isReordering) "完成模块排序" else "自定义模块顺序",
                        tooltipText = if (isReordering) "退出模块排序" else "自定义模块顺序",
                        onClick = onToggleReordering,
                        selected = isReordering,
                        size = 44.dp,
                        selectedContainerColor = colorScheme.primary,
                        selectedContentColor = colorScheme.onPrimary,
                        morphGroupKey = "discover_header_actions",
                        morphIndex = 0
                    )
                }
                PtiloExpressiveIconAction(
                    icon = Res.drawable.search,
                    contentDescription = "搜索",
                    tooltipText = "搜索作品或标签",
                    onClick = onOpenSearch,
                    size = 44.dp,
                    morphGroupKey = "discover_header_actions",
                    morphIndex = 1
                )
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    tooltipText = "刷新发现内容",
                    onClick = onRefresh,
                    enabled = !isLoading,
                    size = 44.dp,
                    morphGroupKey = "discover_header_actions",
                    morphIndex = 2
                )
            }
        }
    }
}

@Composable
private fun DiscoverShelfModuleItem(
    module: DiscoverShelfModule,
    shelves: ShaftDiscoverShelvesDto,
    settings: PtiloSettings,
    onOpenManga: () -> Unit,
    onOpenNovels: () -> Unit,
    onOpenSubChannel: (ShaftDiscoverSubChannel) -> Unit,
    onOpenPrimeTagsDialog: () -> Unit,
    onSelectTagSearch: (String) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onArticleClick: (SpotlightArticleDto) -> Unit,
    modifier: Modifier = Modifier
) {
    when (module) {
        DiscoverShelfModule.HERO_ENTRY -> Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DiscoverHeroModuleCard(
                title = "漫画",
                subtitle = "推荐漫画 · 官方连载",
                icon = Res.drawable.palette,
                containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                contentColor = colorScheme.onPrimaryContainer,
                iconBgColor = colorScheme.primary,
                iconTint = colorScheme.onPrimary,
                onClick = onOpenManga,
                heroIndex = 0,
                modifier = Modifier.weight(1f)
            )
            DiscoverHeroModuleCard(
                title = "小说",
                subtitle = "推荐小说 · 精选阅读",
                icon = Res.drawable.mobile_text,
                containerColor = colorScheme.secondaryContainer.copy(alpha = 0.78f),
                contentColor = colorScheme.onSecondaryContainer,
                iconBgColor = colorScheme.secondary,
                iconTint = colorScheme.onSecondary,
                onClick = onOpenNovels,
                heroIndex = 1,
                modifier = Modifier.weight(1f)
            )
        }

        DiscoverShelfModule.PIXIVISION -> if (shelves.spotlightArticles.isNotEmpty()) {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShelfSectionHeader(
                    title = "特辑 pixivision",
                    accentIndex = 0,
                    onActionClick = { onOpenSubChannel(ShaftDiscoverSubChannel.PIVISION) }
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

        DiscoverShelfModule.PRIME_TAGS -> if (shelves.primeTags.isNotEmpty()) {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShelfSectionHeader(
                    title = "热度标签",
                    accentIndex = 1,
                    onActionClick = onOpenPrimeTagsDialog
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(shelves.primeTags.size, key = { shelves.primeTags[it].tag.name }) { idx ->
                        val item = shelves.primeTags[idx]
                        PrimeTagCard(
                            item = item,
                            settings = settings,
                            cardIndex = idx,
                            onClick = { onSelectTagSearch(item.tag.name) }
                        )
                    }
                }
            }
        }

        DiscoverShelfModule.LATEST -> if (shelves.latest.isNotEmpty()) {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShelfSectionHeader(
                    title = "最新作品",
                    onActionClick = { onOpenSubChannel(ShaftDiscoverSubChannel.LATEST) }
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

        DiscoverShelfModule.RECENT_HOT -> if (shelves.recentHot.isNotEmpty()) {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShelfSectionHeader(
                    title = "当前最热",
                    onActionClick = { onOpenSubChannel(ShaftDiscoverSubChannel.RECENT_HOT) }
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(shelves.recentHot, key = { it.id }) { illust ->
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

        DiscoverShelfModule.SITE_RECOMMEND -> if (shelves.siteRecommend.isNotEmpty()) {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShelfSectionHeader(
                    title = "本月收藏",
                    subtitle = "站长推荐 · 月度高质量精选",
                    onActionClick = { onOpenSubChannel(ShaftDiscoverSubChannel.SITE_RECOMMEND) }
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(shelves.siteRecommend, key = { it.id }) { illust ->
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

        DiscoverShelfModule.CATEGORIES -> DiscoverChipGroupCard(
            title = "更多分类",
            subtitle = "直达漫步、连载画单、算法发现与专题频道",
            entries = discoverCategoryEntries,
            chipContainerColor = colorScheme.surfaceContainerHigh,
            chipContentColor = colorScheme.onSurface,
            onSelectChannel = onOpenSubChannel,
            modifier = modifier
        )

        DiscoverShelfModule.SHAFT_RANKS -> DiscoverChipGroupCard(
            title = "Shaft 榜单",
            subtitle = "多维度热门作品与画师排行",
            entries = discoverRankEntries,
            chipContainerColor = colorScheme.secondaryContainer.copy(alpha = 0.78f),
            chipContentColor = colorScheme.onSecondaryContainer,
            onSelectChannel = onOpenSubChannel,
            modifier = modifier
        )

        DiscoverShelfModule.PLAZA -> DiscoverPlazaBannerCard(
            onOpenPlaza = { onOpenSubChannel(ShaftDiscoverSubChannel.WALKTHROUGH) },
            modifier = modifier
        )
    }
}
