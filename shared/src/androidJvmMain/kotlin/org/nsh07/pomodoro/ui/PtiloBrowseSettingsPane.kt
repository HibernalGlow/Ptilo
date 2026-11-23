package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressResumeMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore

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

    var layout by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.layout ?: org.nsh07.pomodoro.ui.quickreview.QuickReviewLayout.GRID)
    }
    var source by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.source ?: org.nsh07.pomodoro.ui.quickreview.QuickReviewSource.FOLLOWING)
    }
    var size by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.batchSize?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var filterRead by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.filterRead ?: true)
    }
    var includePartial by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.includePartialImages ?: true)
    }
    var media by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.media ?: org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia.ILLUSTRATIONS)
    }
    var openDetailOnTap by androidx.compose.runtime.saveable.rememberSaveable(saved) {
        androidx.compose.runtime.mutableStateOf(saved?.openDetailOnImageTap ?: true)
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
            // 0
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
            // 1
            item(key = "qr-spacer-1") { Spacer(Modifier.height(12.dp)) }
            // 2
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
            // 3
            item(key = "qr-spacer-2") { Spacer(Modifier.height(12.dp)) }
            // 4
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
            // 5
            item(key = "qr-spacer-3") { Spacer(Modifier.height(12.dp)) }
            // 6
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
                        androidx.compose.material3.TextButton(onClick = controller.retry) { Text("重试") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BrowseSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val jumpSections = remember {
        listOf(
            SettingJumpSection("足迹、收藏与关注", 0, Res.drawable.favorite),
            SettingJumpSection("已收藏作品过滤", 8, Res.drawable.grid_view),
            SettingJumpSection("小说与评论过滤", 14, Res.drawable.gavel),
            SettingJumpSection("进度记忆", 18, Res.drawable.restore)
        )
    }
    val progressRepository = koinInject<FeedProgressRepository>()
    val accountRepository = koinInject<AccountRepository>()
    val scope = rememberCoroutineScope()
    var clearMessage by remember { androidx.compose.runtime.mutableStateOf("") }
    DetailPaneScaffold(
        title = "浏览与过滤",
        subtitle = "足迹历史、私密收藏与关注、已收藏过滤、小说字数与评论过滤",
        bottomPadding = bottomPadding,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex,
        onBack = onBack
    ) {
        // 0: 第 1 组：浏览足迹、收藏与关注偏好
        item {
            Text(
                text = "足迹、收藏与关注",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 1
        item {
            ExpressiveSwitchItem(
                checked = settings.saveViewHistory,
                icon = Res.drawable.restore,
                title = "记录足迹",
                description = "查看作品时保存到历史足迹",
                index = 0, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(history = settings.history.copy(saveViewHistory = it))) }
            )
        }
        // 2
        item {
            ExpressiveSwitchItem(
                checked = settings.showRelatedWhenStar,
                icon = Res.drawable.bolt,
                title = "收藏后自动插入相关推荐",
                description = "在推荐流中收藏作品后，自动将相关作品插入到当前卡片下方并同步更新推荐历史",
                index = 1, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(showRelatedWhenStar = it))) }
            )
        }
        // 3
        item {
            ExpressiveSwitchItem(
                checked = settings.privateStar,
                icon = Res.drawable.favorite,
                title = "默认私密收藏",
                description = "添加收藏时默认使用私密收藏模式",
                index = 2, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(privateStar = it))) }
            )
        }
        // 4
        item {
            ExpressiveSwitchItem(
                checked = settings.deleteStarIllust,
                icon = Res.drawable.clear,
                title = "允许取消收藏",
                description = "再次点击已收藏按钮时取消收藏",
                index = 3, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(deleteStarIllust = it))) }
            )
        }
        // 5
        item {
            ExpressiveSwitchItem(
                checked = settings.autoFollowAfterStar,
                icon = Res.drawable.check,
                title = "收藏后自动关注",
                description = "收藏画作后自动关注该作者",
                index = 4, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(autoFollowAfterStar = it))) }
            )
        }
        // 6
        item {
            ExpressiveSwitchItem(
                checked = settings.privateFollow,
                icon = Res.drawable.contrast,
                title = "默认私密关注",
                description = "关注画师时默认使用私密关注模式",
                index = 5, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(privateFollow = it))) }
            )
        }

        // 7
        item { Spacer(Modifier.height(14.dp)) }

        // 8: 第 2 组：已收藏过滤
        item {
            Text(
                text = "已收藏作品过滤",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 9
        item {
            ExpressiveSwitchItem(
                checked = settings.filterRankBookmarked,
                icon = Res.drawable.grid_view,
                title = "榜单过滤已收藏",
                description = "在日榜/周榜/月榜中自动过滤已收藏的作品",
                index = 0, count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(filterRankBookmarked = it))) }
            )
        }
        // 10
        item {
            ExpressiveSwitchItem(
                checked = settings.filterRecmdBookmarked,
                icon = Res.drawable.bolt,
                title = "推荐流过滤已收藏",
                description = "在首页发现推荐流中自动过滤已收藏的作品",
                index = 1, count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(filterRecmdBookmarked = it))) }
            )
        }
        // 11
        item {
            ExpressiveSwitchItem(
                checked = settings.searchFilterBookmarked,
                icon = Res.drawable.query_stats,
                title = "搜索过滤已收藏",
                description = "在搜索结果中自动过滤已收藏的作品",
                index = 2, count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(searchFilterBookmarked = it))) }
            )
        }
        // 12
        item {
            ExpressiveSwitchItem(
                checked = settings.autoLoadMoreRecommendations,
                icon = Res.drawable.refresh,
                title = "推荐页自动向下加载",
                description = "滚动接近推荐列表底部时自动加载下一页，并同步更新当前推荐历史批次",
                index = 3, count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(autoLoadMoreRecommendations = it))) }
            )
        }

        // 13
        item { Spacer(Modifier.height(14.dp)) }

        // 14: 第 3 组：评论过滤与小说长度过滤
        item {
            Text(
                text = "小说与评论过滤",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 15
        item {
            ExpressiveSwitchItem(
                checked = settings.filterComment,
                icon = Res.drawable.gavel,
                title = "过滤垃圾评论",
                description = "自动拦截纯表情、滥发与广告引流评论",
                index = 0, count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(filterComment = it))) }
            )
        }
        // 16
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("小说过滤规则（0 或留空表示不限）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = if (settings.novelFilterMinTextLength <= 0) "" else settings.novelFilterMinTextLength.toString(),
                                onValueChange = { onUpdateSettings(settings.copy(
                                    novelReader = settings.novelReader.copy(
                                        novelFilterMinTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0,
                                    ),
                                )) },
                                label = { Text("最小字数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (settings.novelFilterMaxTextLength <= 0) "" else settings.novelFilterMaxTextLength.toString(),
                                onValueChange = { onUpdateSettings(settings.copy(
                                    novelReader = settings.novelReader.copy(
                                        novelFilterMaxTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0,
                                    ),
                                )) },
                                label = { Text("最大字数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = if (settings.novelFilterMaxTagNameLength <= 0) "" else settings.novelFilterMaxTagNameLength.toString(),
                            onValueChange = { onUpdateSettings(settings.copy(
                                novelReader = settings.novelReader.copy(
                                    novelFilterMaxTagNameLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0,
                                ),
                            )) },
                            label = { Text("标签最大长度（过滤引流广告）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }

        // 17
        item { Spacer(Modifier.height(14.dp)) }

        // 18: 第 4 组：进度记忆
        item {
            Text(
                text = "进度记忆",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 19
        item {
            ExpressiveSwitchItem(
                checked = settings.rememberFeedProgress,
                icon = Res.drawable.restore,
                title = "记住瀑布流浏览进度",
                description = "浏览排行榜、推荐流、关注动态与搜索结果时自动记录浏览进度",
                index = 0, count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(rememberFeedProgress = it))) }
            )
        }
        // 20
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 3),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp).fillMaxWidth()) {
                        Text("恢复方式", style = typography.bodyMedium)
                        val choices = listOf(
                            FeedProgressResumeMode.BANNER to "胶囊提示",
                            FeedProgressResumeMode.AUTO to "自动滚动",
                            FeedProgressResumeMode.MANUAL to "仅手动"
                        )
                        PtiloConnectedTabGroup(
                            items = choices,
                            selectedItem = choices.first { it.first == settings.feedProgressResumeMode },
                            label = { it.second },
                            onSelect = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(feedProgressResumeMode = it.first))) }
                        )
                    }
                }
            )
        }
        // 21
        item {
            SegmentedListItem(
                onClick = {
                    scope.launch {
                        val uid = accountRepository.getActiveAccount()?.userId ?: 0L
                        progressRepository.clearAllCheckpoints(uid)
                        clearMessage = "已清除所有流派浏览进度"
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 3),
                content = {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("清除所有浏览进度", style = typography.bodyMedium, color = colorScheme.error)
                            Text(
                                if (clearMessage.isNotEmpty()) clearMessage else "清除当前账号所有流派的本地位置书签与最近浏览进度",
                                style = typography.bodySmall,
                                color = if (clearMessage.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            )
        }
    }
}
