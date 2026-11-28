package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressResumeMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.search

private enum class BrowseSettingsPage(val label: String) {
    HISTORY_STAR("足迹与收藏"),
    FILTER_STAR("已收藏过滤"),
    NOVEL_COMMENT("小说与评论"),
    PROGRESS("进度记忆")
}

private data class BrowseToggleSpec(
    val title: String,
    val subtitle: String,
    val icon: DrawableResource,
    val shape: TopicShape,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

@Composable
internal fun QuickReviewSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val controller = org.nsh07.pomodoro.ui.quickreview.rememberQuickReviewSettingsController()
    val saved = controller.saved
    val jumpSections = remember {
        listOf(
            SettingJumpSection("浏览与交互", 0, Res.drawable.grid_view),
            SettingJumpSection("作品来源与已读过滤", 2, Res.drawable.bolt),
            SettingJumpSection("批次数量", 4, Res.drawable.refresh),
            SettingJumpSection("修复已读记录", 6, Res.drawable.restore)
        )
    }

    var layout by rememberSaveable(saved) {
        mutableStateOf(saved?.layout ?: org.nsh07.pomodoro.ui.quickreview.QuickReviewLayout.GRID)
    }
    var source by rememberSaveable(saved) {
        mutableStateOf(saved?.source ?: org.nsh07.pomodoro.ui.quickreview.QuickReviewSource.FOLLOWING)
    }
    var size by rememberSaveable(saved) {
        mutableStateOf(saved?.batchSize?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var filterRead by rememberSaveable(saved) {
        mutableStateOf(saved?.filterRead ?: true)
    }
    var includePartial by rememberSaveable(saved) {
        mutableStateOf(saved?.includePartialImages ?: true)
    }
    var media by rememberSaveable(saved) {
        mutableStateOf(saved?.media ?: org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia.ILLUSTRATIONS)
    }
    var openDetailOnTap by rememberSaveable(saved) {
        mutableStateOf(saved?.openDetailOnImageTap ?: true)
    }
    val parsed = org.nsh07.pomodoro.ui.quickreview.parseReviewSize(size)
    val next = parsed?.let {
        org.nsh07.pomodoro.ui.quickreview.QuickReviewPreferences(
            layout, source, it, filterRead, includePartial, media, openDetailOnTap
        )
    }

    DetailPaneScaffold(
        title = "快速回顾",
        subtitle = "浏览布局、作品来源、已读过滤、批次数量与已读记录重置",
        bottomPadding = bottomPadding,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex,
        onBack = onBack
    ) {
        if (saved != null) {
            item(key = "qr-layout-behavior") {
                org.nsh07.pomodoro.ui.quickreview.QuickReviewLayoutAndBehaviorSection(
                    feedLayout = FeedLayoutDestination.QUICK_REVIEW.mode(settings),
                    onFeedLayoutChange = { mode -> onUpdateSettings(FeedLayoutDestination.QUICK_REVIEW.update(settings, mode)) },
                    openDetailOnTap = openDetailOnTap,
                    onOpenDetailOnTapChange = { openDetailOnTap = it },
                    autoAdvance = settings.ptiloExtensions.completeBatchAdvances,
                    onAutoAdvanceChange = { enabled ->
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(completeBatchAdvances = enabled)
                            )
                        )
                    },
                    busy = controller.busy
                )
            }
            item(key = "qr-spacer-1") { Spacer(Modifier.height(12.dp)) }
            item(key = "qr-source-filter") {
                org.nsh07.pomodoro.ui.quickreview.QuickReviewSourceAndFilterSection(
                    hasAccount = controller.hasAccount,
                    media = media,
                    onMediaChange = { media = it },
                    source = source,
                    onSourceChange = { source = it },
                    filterRead = filterRead,
                    onFilterReadChange = { filterRead = it },
                    includePartial = includePartial,
                    onIncludePartialChange = { includePartial = it },
                    busy = controller.busy
                )
            }
            item(key = "qr-spacer-2") { Spacer(Modifier.height(12.dp)) }
            item(key = "qr-batch-size") {
                org.nsh07.pomodoro.ui.quickreview.QuickReviewBatchSizeSection(
                    size = size,
                    parsed = parsed,
                    onSizeChange = { size = it },
                    canSave = !controller.busy && next != null && next != saved,
                    saveLabel = "保存回顾偏好",
                    onSave = { next?.let(controller.save) },
                    busy = controller.busy
                )
            }
            item(key = "qr-spacer-3") { Spacer(Modifier.height(12.dp)) }
            item(key = "qr-reset") {
                org.nsh07.pomodoro.ui.quickreview.QuickReviewResetSection(
                    hasBatch = controller.hasBatch,
                    hasAccount = controller.hasAccount,
                    busy = controller.busy,
                    onReset = controller.reset
                )
            }
        }
        if (controller.error != null) {
            item(key = "qr-error") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(controller.error, color = colorScheme.error, style = typography.bodyMedium)
                    if (saved == null) {
                        TextButton(onClick = controller.retry) { Text("重试") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BrowseSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    val progressRepository = koinInject<FeedProgressRepository>()
    val accountRepository = koinInject<AccountRepository>()
    var clearMessage by remember { mutableStateOf("") }
    val pagerState = rememberPagerState(pageCount = { BrowseSettingsPage.entries.size })

    LaunchedEffect(initialJumpItemIndex) {
        val targetPage = when {
            initialJumpItemIndex == null -> return@LaunchedEffect
            initialJumpItemIndex >= 18 -> 3
            initialJumpItemIndex >= 14 -> 2
            initialJumpItemIndex >= 8 -> 1
            else -> 0
        }
        pagerState.animateScrollToPage(targetPage)
    }

    val activeFilterCount = listOf(
        settings.filterRankBookmarked,
        settings.filterRecmdBookmarked,
        settings.searchFilterBookmarked,
        settings.filterComment
    ).count { it }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text("浏览与过滤", fontFamily = LocalAppFonts.current.topBarTitle)
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            PtiloDisableSelection {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                                }
                            }
                        }
                    },
                    colors = detailPaneTopBarColors
                )
            },
            containerColor = detailPaneTopBarColors.containerColor,
            modifier = Modifier.widthIn(max = PANE_MAX_WIDTH).fillMaxSize()
        ) { innerPadding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .padding(horizontal = 16.dp)
            ) {
                BrowseStatusSummaryStage(
                    settings = settings,
                    activeFilterCount = activeFilterCount
                )

                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = BrowseSettingsPage.entries,
                        selectedItem = BrowseSettingsPage.entries[pagerState.currentPage],
                        label = { it.label },
                        onSelect = { target ->
                            scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                        },
                        fillWidth = true,
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { pageIndex ->
                    when (BrowseSettingsPage.entries[pageIndex]) {
                        BrowseSettingsPage.HISTORY_STAR -> BrowseToggleGridPage(
                            specs = listOf(
                                BrowseToggleSpec("记录足迹", "查看作品保存历史", Res.drawable.restore, TopicShape.ARCH, settings.saveViewHistory) {
                                    onUpdateSettings(settings.copy(history = settings.history.copy(saveViewHistory = it)))
                                },
                                BrowseToggleSpec("收藏插入相关推荐", "推荐流自动插入关联", Res.drawable.bolt, TopicShape.SUNNY, settings.showRelatedWhenStar) {
                                    onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(showRelatedWhenStar = it)))
                                },
                                BrowseToggleSpec("默认私密收藏", "新收藏默认私密", Res.drawable.favorite, TopicShape.FLOWER, settings.privateStar) {
                                    onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(privateStar = it)))
                                },
                                BrowseToggleSpec("允许取消收藏", "再点一次取消收藏", Res.drawable.clear, TopicShape.COOKIE_7_SIDED, settings.deleteStarIllust) {
                                    onUpdateSettings(settings.copy(browsing = settings.browsing.copy(deleteStarIllust = it)))
                                },
                                BrowseToggleSpec("收藏后自动关注", "收藏时顺便关注画师", Res.drawable.check, TopicShape.CLOVER_4_LEAF, settings.autoFollowAfterStar) {
                                    onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(autoFollowAfterStar = it)))
                                },
                                BrowseToggleSpec("默认私密关注", "新关注默认私密", Res.drawable.contrast, TopicShape.COOKIE_9_SIDED, settings.privateFollow) {
                                    onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(privateFollow = it)))
                                }
                            ),
                            bottomPadding = bottomPadding
                        )

                        BrowseSettingsPage.FILTER_STAR -> BrowseToggleGridPage(
                            specs = listOf(
                                BrowseToggleSpec("榜单过滤已收藏", "日榜/周榜/月榜跳过", Res.drawable.grid_view, TopicShape.COOKIE_9_SIDED, settings.filterRankBookmarked) {
                                    onUpdateSettings(settings.copy(browsing = settings.browsing.copy(filterRankBookmarked = it)))
                                },
                                BrowseToggleSpec("推荐流过滤已收藏", "发现页跳过已收藏", Res.drawable.bolt, TopicShape.SOFT_BURST, settings.filterRecmdBookmarked) {
                                    onUpdateSettings(settings.copy(browsing = settings.browsing.copy(filterRecmdBookmarked = it)))
                                },
                                BrowseToggleSpec("搜索过滤已收藏", "检索结果跳过已收藏", Res.drawable.search, TopicShape.CLOVER_4_LEAF, settings.searchFilterBookmarked) {
                                    onUpdateSettings(settings.copy(browsing = settings.browsing.copy(searchFilterBookmarked = it)))
                                },
                                BrowseToggleSpec("推荐页自动加载", "触底自动拉取下一页", Res.drawable.refresh, TopicShape.SUNNY, settings.autoLoadMoreRecommendations) {
                                    onUpdateSettings(settings.copy(browsing = settings.browsing.copy(autoLoadMoreRecommendations = it)))
                                }
                            ),
                            bottomPadding = bottomPadding
                        )

                        BrowseSettingsPage.NOVEL_COMMENT -> NovelAndCommentFilterPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )

                        BrowseSettingsPage.PROGRESS -> FeedProgressMemoryPage(
                            settings = settings,
                            clearMessage = clearMessage,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings,
                            onClearProgress = {
                                scope.launch {
                                    val uid = accountRepository.getActiveAccount()?.userId ?: 0L
                                    progressRepository.clearAllCheckpoints(uid)
                                    clearMessage = "已清除所有流派浏览进度"
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseStatusSummaryStage(
    settings: PtiloSettings,
    activeFilterCount: Int
) {
    val resumeLabel = when (settings.feedProgressResumeMode) {
        FeedProgressResumeMode.BANNER -> "胶囊提示"
        FeedProgressResumeMode.AUTO -> "自动滚动"
        FeedProgressResumeMode.MANUAL -> "仅手动"
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                Text(
                    text = if (activeFilterCount > 0) "过滤已开 $activeFilterCount 项" else "未开启过滤",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                Text(
                    text = if (settings.saveViewHistory) "足迹开" else "足迹关",
                    style = typography.labelSmall,
                    color = colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                Text(
                    text = if (settings.rememberFeedProgress) "进度 · $resumeLabel" else "进度记忆关",
                    style = typography.labelSmall,
                    color = colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun BrowseToggleGridPage(
    specs: List<BrowseToggleSpec>,
    bottomPadding: Dp
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        specs.chunked(2).forEachIndexed { rowIdx, pair ->
            item(key = "browse-toggle-row-$rowIdx") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { spec ->
                        ExpressiveBentoToggleCard(
                            checked = spec.checked,
                            icon = spec.icon,
                            title = spec.title,
                            subtitle = spec.subtitle,
                            badgeShape = spec.shape,
                            onCheckedChange = spec.onCheckedChange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NovelAndCommentFilterPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "comment-spam-switch") {
            ExpressiveSwitchItem(
                checked = settings.filterComment,
                icon = Res.drawable.gavel,
                title = "过滤垃圾评论",
                description = "自动拦截纯表情、滥发与广告引流评论",
                index = 0,
                count = 1,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(filterComment = it))) }
            )
        }
        item(key = "novel-filter-rules") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("小说字数与标签广告过滤（0 或留空为不限）", style = typography.labelLarge, color = colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = if (settings.novelFilterMinTextLength <= 0) "" else settings.novelFilterMinTextLength.toString(),
                            onValueChange = {
                                onUpdateSettings(
                                    settings.copy(
                                        novelReader = settings.novelReader.copy(
                                            novelFilterMinTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                                        )
                                    )
                                )
                            },
                            label = { Text("最小字数") },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = if (settings.novelFilterMaxTextLength <= 0) "" else settings.novelFilterMaxTextLength.toString(),
                            onValueChange = {
                                onUpdateSettings(
                                    settings.copy(
                                        novelReader = settings.novelReader.copy(
                                            novelFilterMaxTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                                        )
                                    )
                                )
                            },
                            label = { Text("最大字数") },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = if (settings.novelFilterMaxTagNameLength <= 0) "" else settings.novelFilterMaxTagNameLength.toString(),
                        onValueChange = {
                            onUpdateSettings(
                                settings.copy(
                                    novelReader = settings.novelReader.copy(
                                        novelFilterMaxTagNameLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0
                                    )
                                )
                            )
                        },
                        label = { Text("标签最大长度（过滤引流广告）") },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedProgressMemoryPage(
    settings: PtiloSettings,
    clearMessage: String,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onClearProgress: () -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "progress-remember-switch") {
            ExpressiveSwitchItem(
                checked = settings.rememberFeedProgress,
                icon = Res.drawable.restore,
                title = "记住瀑布流浏览进度",
                description = "浏览排行榜、推荐流、关注动态与搜索结果时自动记录位置断点",
                index = 0,
                count = 1,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(rememberFeedProgress = it))) }
            )
        }
        item(key = "progress-resume-mode") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("进度恢复方式", style = typography.labelLarge, color = colorScheme.primary)
                    val choices = listOf(
                        FeedProgressResumeMode.BANNER to "胶囊提示",
                        FeedProgressResumeMode.AUTO to "自动滚动",
                        FeedProgressResumeMode.MANUAL to "仅手动"
                    )
                    PtiloConnectedTabGroup(
                        items = choices,
                        selectedItem = choices.first { it.first == settings.feedProgressResumeMode },
                        label = { it.second },
                        onSelect = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(feedProgressResumeMode = it.first))) },
                        fillWidth = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        item(key = "progress-clear-action") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("清除所有浏览进度", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (clearMessage.isNotEmpty()) clearMessage else "清除当前账号所有流派的本地位置书签与最近浏览进度",
                            style = typography.bodySmall,
                            color = if (clearMessage.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onClearProgress,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        )
                    ) {
                        Text("清除")
                    }
                }
            }
        }
    }
}
