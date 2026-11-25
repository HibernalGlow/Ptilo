package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import org.nsh07.pomodoro.ui.widgets.DEFAULT_DISCOVER_WIDGET_PLACEMENTS
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.widgets.buildDiscoverWidgetDescriptors
import org.nsh07.pomodoro.ui.widgets.resolveWidgetBoard
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.PtiloWidgetBoardIds
import org.ptilo.core.domain.WidgetBoardLayout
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
    val updateSettings = LocalPtiloUpdateSettings.current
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
            canCustomizeOrder = updateSettings != null || updateTabOrder != null,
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
            onArticleClick = onArticleClick,
            onUpdateSettings = { updated -> updateSettings?.invoke(updated) }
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
    onArticleClick: (SpotlightArticleDto) -> Unit = {},
    onUpdateSettings: (PtiloSettings) -> Unit = {}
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
    val savedBoard = settings.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.DISCOVER]
    var placements by remember(savedBoard) {
        mutableStateOf(resolveWidgetBoard(savedBoard, DEFAULT_DISCOVER_WIDGET_PLACEMENTS))
    }
    val isOrderModified = placements != DEFAULT_DISCOVER_WIDGET_PLACEMENTS

    val showSocialToggle = settings.discoverFeedLayout == FeedLayoutMode.SOCIAL && !isReordering
    val showLatestFeed = showSocialToggle && !showChannels && shelves.latest.isNotEmpty()

    PtiloScrollAwayHeader(
        enabled = windowTier != PtiloWindowTier.DESKTOP && hasAnyShelfData && !isLoading,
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
                        onResetDefault = {
                            placements = DEFAULT_DISCOVER_WIDGET_PLACEMENTS
                            onResetModuleOrder()
                            val nextBoards = settings.ptiloExtensions.widgetBoards +
                                (PtiloWidgetBoardIds.DISCOVER to WidgetBoardLayout(DEFAULT_DISCOVER_WIDGET_PLACEMENTS))
                            onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards)))
                        },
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
                    isLoading && !hasAnyShelfData -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                        ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载发现内容" })
                    }
                    error != null && !hasAnyShelfData -> ExpressiveEmptyCard(
                        title = "发现内容加载失败",
                        subtitle = error,
                        actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                        onAction = if (!isLoggedIn) onOpenLogin else onRefresh,
                        bottomPadding = bottomPadding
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
                    else -> {
                        val widgetDescriptors = remember(
                            shelves,
                            settings,
                            windowTier
                        ) {
                            buildDiscoverWidgetDescriptors(
                                shelves = shelves,
                                settings = settings,
                                windowTier = windowTier,
                                onOpenManga = onOpenManga,
                                onOpenNovels = onOpenNovels,
                                onOpenSubChannel = onOpenSubChannel,
                                onOpenPrimeTagsDialog = onOpenPrimeTagsDialog,
                                onSelectTagSearch = onSelectTagSearch,
                                onSelectIllust = onSelectIllust,
                                onQuickDownload = onQuickDownload,
                                onArticleClick = onArticleClick
                            )
                        }
                        val widgetCols = if (windowTier == PtiloWindowTier.PHONE) 2 else 4
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(top = 2.dp, bottom = bottomPadding + 24.dp)
                        ) {
                            PtiloWidgetGrid(
                                placements = placements,
                                descriptors = widgetDescriptors,
                                columns = widgetCols,
                                isEditing = isReordering,
                                onEditingChange = { next ->
                                    if (next != isReordering) onToggleReordering()
                                },
                                onPlacementsChange = { next, persist ->
                                    placements = next
                                    if (persist) {
                                        val nextBoards = settings.ptiloExtensions.widgetBoards +
                                            (PtiloWidgetBoardIds.DISCOVER to WidgetBoardLayout(next))
                                        onUpdateSettings(
                                            settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards))
                                        )
                                    }
                                },
                                onResetDefault = {
                                    placements = DEFAULT_DISCOVER_WIDGET_PLACEMENTS
                                    onResetModuleOrder()
                                    val nextBoards = settings.ptiloExtensions.widgetBoards +
                                        (PtiloWidgetBoardIds.DISCOVER to WidgetBoardLayout(DEFAULT_DISCOVER_WIDGET_PLACEMENTS))
                                    onUpdateSettings(
                                        settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards))
                                    )
                                },
                                cellHeight = if (windowTier == PtiloWindowTier.PHONE) 128.dp else 142.dp,
                                spacing = if (windowTier == PtiloWindowTier.PHONE) 10.dp else 12.dp,
                                showHeaderBar = false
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
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PtiloTomatoSectionTitle(
            title = "发现",
            style = typography.headlineMediumEmphasized,
            accentRole = ExpressiveShapeRole.HERO_DECOR,
            accentGroupKey = "discover_page_title",
            accentIndex = 0,
            modifier = Modifier.weight(1f)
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

