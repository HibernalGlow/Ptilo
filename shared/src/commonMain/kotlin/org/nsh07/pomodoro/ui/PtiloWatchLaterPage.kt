package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.refresh

enum class WatchLaterSort {
    RECENT,
    BOOKMARKS,
    TITLE
}

/**
 * 纯本地「稍后再看」独立页面：
 * - 用户无须公开/私密收藏至 Pixiv，即可在本地 SQLite 中随心暂存心仪作品
 * - 支持关键字搜索、标签聚合过滤、按收藏/添加时间排序与一键批量下载
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PtiloWatchLaterPage(
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier,
    onOpenMute: ((IllustSummaryDto) -> Unit)? = null,
    onOpenReverseSearch: ((IllustSummaryDto) -> Unit)? = null
) {
    val allItems by PtiloWatchLaterStore.items.collectAsState()
    val accountRepository: AccountRepository = koinInject()
    val feedProgressRepository: FeedProgressRepository = koinInject()
    val accountId = accountRepository.getActiveAccount()?.userId ?: 0L

    var searchQuery by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var sortBy by remember { mutableStateOf(WatchLaterSort.RECENT) }
    var showClearConfirm by remember { mutableStateOf(false) }

    // 过滤与排序
    val filteredItems = remember(allItems, searchQuery, selectedTag, sortBy) {
        var list = allItems
        if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim().lowercase()
            list = list.filter {
                it.title.lowercase().contains(q) ||
                        it.authorName.lowercase().contains(q) ||
                        it.tags.any { tag -> tag.lowercase().contains(q) }
            }
        }
        if (selectedTag != null) {
            list = list.filter { it.tags.any { tag -> tag.equals(selectedTag, ignoreCase = true) } }
        }
        when (sortBy) {
            WatchLaterSort.RECENT -> list // 默认即按 added_at DESC
            WatchLaterSort.BOOKMARKS -> list.sortedByDescending { it.totalBookmarks }
            WatchLaterSort.TITLE -> list.sortedBy { it.title }
        }
    }

    val streamKey = remember(sortBy) { FeedProgressStreamKey.watchLater(sortBy.name.lowercase()) }
    val progressController = rememberPtiloFeedProgressController(
        streamKey = streamKey,
        items = filteredItems,
        repository = feedProgressRepository,
        accountId = accountId,
        settings = settings
    )

    // 聚合当前所有项目的可用热门标签
    val topTags = remember(allItems) {
        allItems.flatMap { it.tags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(15)
            .map { it.key }
    }

    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶栏操作区
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloTomatoSectionTitle(
                    title = "稍后再看",
                    style = typography.headlineMediumEmphasized,
                    accentRole = ExpressiveShapeRole.HERO_DECOR,
                    accentGroupKey = "watch_later_title",
                    accentIndex = 0,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${filteredItems.size}/${allItems.size}",
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allItems.isNotEmpty()) {
                    // 全部下载
                    FilledTonalButton(
                        onClick = {
                            filteredItems.forEach { onQuickDownload(it) }
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("全部下载", maxLines = 1, softWrap = false)
                    }

                    // 清空列表
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(painterResource(Res.drawable.delete), contentDescription = "清空稍后再看", tint = colorScheme.error)
                    }
                }

                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新",
                    onClick = { PtiloWatchLaterStore.reloadAll() },
                    size = 38.dp,
                    iconSize = 18.dp,
                    morphGroupKey = "watch_later_actions",
                    morphIndex = 0
                )
            }
        }

        // 搜索栏与排序
        if (allItems.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("在稍后再看中搜索作品/作者/标签...") },
                    singleLine = true,
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "清除")
                            }
                        }
                    } else null,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )

                if (windowTier != PtiloWindowTier.PHONE) PtiloWatchLaterSortButtons(sortBy) { sortBy = it }
                PtiloFeedLayoutSwitch(FeedLayoutDestination.WATCH_LATER, settings)
            }
            if (windowTier == PtiloWindowTier.PHONE) PtiloWatchLaterSortButtons(sortBy) { sortBy = it }
        }

        // 标签筛选横向流
        if (topTags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = selectedTag == null,
                    onClick = { selectedTag = null },
                    label = { Text("全部 (${allItems.size})") },
                    shape = CircleShape
                )
                topTags.forEach { tag ->
                    val isSelected = selectedTag.equals(tag, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedTag = if (isSelected) null else tag },
                        label = { Text("#$tag") },
                        shape = CircleShape
                    )
                }
            }
        }

        // 核心网格视图
        when {
            allItems.isEmpty() -> {
                ExpressiveEmptyCard(
                    title = "暂无稍后再看的作品",
                    subtitle = "在浏览插画时点击「稍后再看」即可保存至本地 SQLite，无需登录或公开收藏。",
                    actionLabel = null,
                    onAction = {}
                )
            }
            filteredItems.isEmpty() -> {
                ExpressiveEmptyCard(
                    title = "未找到匹配的作品",
                    subtitle = "尝试清除搜索词或重置标签筛选条件。",
                    actionLabel = "重置筛选",
                    onAction = {
                        searchQuery = ""
                        selectedTag = null
                    }
                )
            }
            else -> PtiloIllustFeedLayout(
                items = filteredItems,
                settings = settings,
                layoutMode = settings.watchLaterFeedLayout,
                selectedId = selectedId,
                bottomPadding = bottomPadding,
                minCardWidth = gridMinDp,
                spacing = spacing,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                progressController = progressController,
                itemContent = { illust, card ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(
                                onClick = { PtiloWatchLaterStore.remove(illust.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "移出稍后再看")
                            }
                        }
                        PtiloMutedCardContainer(illust = illust) { card() }
                    }
                }
            )
        }
    }

    // 清空确认弹窗
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空稍后再看？") },
            text = { Text("确定要清空全部 ${allItems.size} 部稍后再看作品吗？此操作仅清除本地记录。") },
            confirmButton = {
                Button(
                    onClick = {
                        PtiloWatchLaterStore.clearAll()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                ) {
                    Text("清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun PtiloWatchLaterSortButtons(selected: WatchLaterSort, onSelect: (WatchLaterSort) -> Unit) {
    val choices = listOf(WatchLaterSort.RECENT to "最新", WatchLaterSort.BOOKMARKS to "收藏", WatchLaterSort.TITLE to "名称")
    PtiloConnectedTabGroup(
        items = choices,
        selectedItem = choices.first { it.first == selected },
        label = { it.second },
        onSelect = { onSelect(it.first) }
    )
}
