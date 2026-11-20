package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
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
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "稍后再看",
                    style = typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${filteredItems.size}/${allItems.size}",
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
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
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("全部下载")
                    }

                    // 清空列表
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(painterResource(Res.drawable.delete), contentDescription = "清空稍后再看", tint = colorScheme.error)
                    }
                }

                FilledTonalIconButton(
                    onClick = { PtiloWatchLaterStore.reloadAll() },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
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

                // 排序选择
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = sortBy == WatchLaterSort.RECENT,
                        onClick = { sortBy = WatchLaterSort.RECENT },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                        label = { Text("最新") }
                    )
                    SegmentedButton(
                        selected = sortBy == WatchLaterSort.BOOKMARKS,
                        onClick = { sortBy = WatchLaterSort.BOOKMARKS },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        label = { Text("收藏") }
                    )
                    SegmentedButton(
                        selected = sortBy == WatchLaterSort.TITLE,
                        onClick = { sortBy = WatchLaterSort.TITLE },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        label = { Text("名称") }
                    )
                }
            }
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
            else -> {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalItemSpacing = spacing,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredItems, key = { "wl_${it.id}" }) { illust ->
                        Box {
                            PtiloMutedCardContainer(illust = illust) {
                                PtiloIllustMasonryCard(
                                    illust = illust,
                                    settings = settings,
                                    selected = illust.id == selectedId,
                                    onClick = { onSelectIllust(illust) },
                                    onDownload = { onQuickDownload(illust) }
                                )
                            }

                            // 卡片右上角快捷从稍后再看移除按钮
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { PtiloWatchLaterStore.remove(illust.id) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.clear),
                                        contentDescription = "移出稍后再看",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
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
