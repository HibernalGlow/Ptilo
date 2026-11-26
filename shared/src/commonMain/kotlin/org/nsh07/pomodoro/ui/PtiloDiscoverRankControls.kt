package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.ShaftArtistRankItem
import org.ptilo.infrastructure.network.shaft.ShaftSeriesRankItem
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.search

internal data class RankPickerOption(
    val key: String,
    val label: String,
    val sublabel: String = "",
    val count: Int = 0
)

internal fun formatRankCount(count: Long): String = when {
    count >= 100_000L -> "${count / 1000}k"
    count >= 1_000L -> "${(count / 100.0).roundToInt() / 10.0}k"
    else -> count.toString()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DiscoverRankFilterBar(
    channel: ShaftDiscoverSubChannel,
    shelfState: PtiloDiscoverShelfState
) {
    var showPicker by remember(channel) { mutableStateOf(false) }

    val typeTabs = when (channel) {
        ShaftDiscoverSubChannel.VIEW_RANK,
        ShaftDiscoverSubChannel.BOOKMARK_RANK,
        ShaftDiscoverSubChannel.YEAR_RANK,
        ShaftDiscoverSubChannel.TAG_RANK,
        ShaftDiscoverSubChannel.MONTH_RANK,
        ShaftDiscoverSubChannel.SFW_RANK,
        ShaftDiscoverSubChannel.RECENT_HOT,
        ShaftDiscoverSubChannel.SITE_RECOMMEND -> listOf(
            "illust" to "插画",
            "manga" to "漫画",
            "novel" to "小说"
        )
        ShaftDiscoverSubChannel.AI_RANK -> listOf(
            "illust" to "插画",
            "manga" to "漫画"
        )
        ShaftDiscoverSubChannel.SERIES_RANK -> listOf(
            "manga" to "漫画",
            "novel" to "小说"
        )
        else -> emptyList()
    }

    val screenTabs = if (channel == ShaftDiscoverSubChannel.WALLPAPER_RANK) {
        listOf("phone" to "手机竖屏", "desktop" to "桌面横屏")
    } else emptyList()

    val lengthTabs = if (channel == ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK) {
        listOf("long" to "长篇 (≥5万字)", "medium" to "中篇 (2–5万字)", "short" to "短篇 (<2万字)")
    } else emptyList()

    val windowTabs: List<Pair<String?, String>> = when (channel) {
        ShaftDiscoverSubChannel.RECENT_HOT -> listOf(
            null to "实时",
            "day" to "日榜",
            "week" to "周榜",
            "month" to "月榜"
        )
        ShaftDiscoverSubChannel.SITE_RECOMMEND -> listOf(
            "day" to "日榜",
            "week" to "周榜",
            "month" to "月榜"
        )
        ShaftDiscoverSubChannel.TRENDING_ARTISTS -> listOf(
            "day" to "今日",
            "week" to "本周",
            "month" to "本月"
        )
        else -> emptyList()
    }

    val hasPicker = channel == ShaftDiscoverSubChannel.YEAR_RANK ||
        channel == ShaftDiscoverSubChannel.MONTH_RANK ||
        channel == ShaftDiscoverSubChannel.TAG_RANK

    val hasSearch = channel == ShaftDiscoverSubChannel.BOOKMARK_RANK

    if (typeTabs.isEmpty() && screenTabs.isEmpty() && lengthTabs.isEmpty() && windowTabs.isEmpty() && !hasPicker && !hasSearch && shelfState.subChannelNotice.value == null) {
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (typeTabs.isNotEmpty() || screenTabs.isNotEmpty() || lengthTabs.isNotEmpty() || windowTabs.isNotEmpty() || hasPicker) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (typeTabs.isNotEmpty()) {
                    val selectedType = typeTabs.firstOrNull { it.first == shelfState.subChannelWorkType.value } ?: typeTabs.first()
                    PtiloConnectedTabGroup(
                        items = typeTabs,
                        selectedItem = selectedType,
                        label = { it.second },
                        onSelect = { shelfState.selectSubChannelWorkType(it.first) },
                        scrollable = false
                    )
                }
                if (screenTabs.isNotEmpty()) {
                    val selectedScreen = screenTabs.firstOrNull { it.first == shelfState.subChannelWallpaperScreen.value } ?: screenTabs.first()
                    PtiloConnectedTabGroup(
                        items = screenTabs,
                        selectedItem = selectedScreen,
                        label = { it.second },
                        onSelect = { shelfState.selectWallpaperScreen(it.first) },
                        scrollable = false
                    )
                }
                if (lengthTabs.isNotEmpty()) {
                    val selectedLength = lengthTabs.firstOrNull { it.first == shelfState.subChannelNovelLength.value } ?: lengthTabs.first()
                    PtiloConnectedTabGroup(
                        items = lengthTabs,
                        selectedItem = selectedLength,
                        label = { it.second },
                        onSelect = { shelfState.selectNovelLength(it.first) },
                        scrollable = true
                    )
                }
                if (windowTabs.isNotEmpty()) {
                    val selectedWindow = windowTabs.firstOrNull { it.first == shelfState.subChannelTimeWindow.value } ?: windowTabs.first()
                    PtiloConnectedTabGroup(
                        items = windowTabs,
                        selectedItem = selectedWindow,
                        label = { it.second },
                        onSelect = { shelfState.selectTimeWindow(it.first) },
                        scrollable = false
                    )
                }
                if (hasPicker) {
                    val selectorText = when (channel) {
                        ShaftDiscoverSubChannel.YEAR_RANK -> {
                            val selected = shelfState.subChannelSelectedYear.value
                            val bucket = shelfState.subChannelYears.value.firstOrNull { it.year == selected }
                            when {
                                bucket != null -> "${bucket.year} 年 · ${formatRankCount(bucket.count.toLong())}"
                                selected != null -> "$selected 年"
                                else -> "选择年份"
                            }
                        }
                        ShaftDiscoverSubChannel.MONTH_RANK -> {
                            val selected = shelfState.subChannelSelectedMonth.value
                            val bucket = shelfState.subChannelMonths.value.firstOrNull { it.month == selected }
                            when {
                                bucket != null -> "${bucket.month} · ${formatRankCount(bucket.count.toLong())}"
                                selected != null -> selected
                                else -> "选择月份"
                            }
                        }
                        ShaftDiscoverSubChannel.TAG_RANK -> {
                            val selected = shelfState.subChannelSelectedTag.value
                            val bucket = shelfState.subChannelTags.value.firstOrNull { it.tag == selected }
                            when {
                                bucket != null -> "${bucket.displayName} · ${formatRankCount(bucket.count.toLong())}"
                                selected != null -> selected
                                else -> "选择标签"
                            }
                        }
                        else -> ""
                    }
                    FilledTonalButton(
                        onClick = { showPicker = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Text(
                            text = selectorText,
                            style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(Res.drawable.arrow_down),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (hasSearch) {
            var draftQuery by remember(channel, shelfState.subChannelBookmarkQuery.value) {
                mutableStateOf(shelfState.subChannelBookmarkQuery.value)
            }
            OutlinedTextField(
                value = draftQuery,
                onValueChange = { draftQuery = it },
                placeholder = { Text("在全站收藏榜中搜标题或画师…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = CircleShape,
                leadingIcon = {
                    Icon(painterResource(Res.drawable.search), contentDescription = null, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (draftQuery.isNotBlank()) {
                            IconButton(onClick = {
                                draftQuery = ""
                                shelfState.searchBookmarkRank("")
                            }) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "清空", modifier = Modifier.size(18.dp))
                            }
                        }
                        TextButton(onClick = { shelfState.searchBookmarkRank(draftQuery) }) {
                            Text("筛选")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { shelfState.searchBookmarkRank(draftQuery) }),
                modifier = Modifier.fillMaxWidth()
            )
        }

        shelfState.subChannelNotice.value?.let { notice ->
            Surface(
                shape = shapes.medium,
                color = colorScheme.secondaryContainer.copy(alpha = 0.7f),
                contentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = notice,
                    style = typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (showPicker) {
        val (title, options, selectedKey) = when (channel) {
            ShaftDiscoverSubChannel.YEAR_RANK -> Triple(
                "选择创作年份",
                shelfState.subChannelYears.value.map {
                    RankPickerOption(key = it.year, label = "${it.year} 年", count = it.count)
                },
                shelfState.subChannelSelectedYear.value
            )
            ShaftDiscoverSubChannel.MONTH_RANK -> Triple(
                "选择创作月份",
                shelfState.subChannelMonths.value.map {
                    RankPickerOption(key = it.month, label = it.month, count = it.count)
                },
                shelfState.subChannelSelectedMonth.value
            )
            ShaftDiscoverSubChannel.TAG_RANK -> Triple(
                "选择热门标签",
                shelfState.subChannelTags.value.map {
                    RankPickerOption(
                        key = it.tag,
                        label = it.displayName,
                        sublabel = if (!it.translated.isNullOrBlank() && it.translated != it.tag) it.tag else "",
                        count = it.count
                    )
                },
                shelfState.subChannelSelectedTag.value
            )
            else -> Triple("", emptyList(), null)
        }

        DiscoverRankPickerDialog(
            title = title,
            options = options,
            selectedKey = selectedKey,
            searchable = channel == ShaftDiscoverSubChannel.TAG_RANK,
            searchQuery = shelfState.subChannelTagQuery.value,
            isSearching = shelfState.subChannelTagsLoading.value,
            onSearchQueryChange = { shelfState.searchTags(it) },
            onSelect = { key ->
                showPicker = false
                when (channel) {
                    ShaftDiscoverSubChannel.YEAR_RANK -> shelfState.selectYear(key)
                    ShaftDiscoverSubChannel.MONTH_RANK -> shelfState.selectMonth(key)
                    ShaftDiscoverSubChannel.TAG_RANK -> shelfState.selectTag(key)
                    else -> Unit
                }
            },
            onDismiss = { showPicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverRankPickerDialog(
    title: String,
    options: List<RankPickerOption>,
    selectedKey: String?,
    searchable: Boolean,
    searchQuery: String,
    isSearching: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 520.dp)
                .fillMaxHeight(0.76f)
                .then(entrance)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                if (searchable) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("搜索标签（支持原文或中文翻译）…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = CircleShape,
                        leadingIcon = {
                            Icon(painterResource(Res.drawable.search), contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "清空", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isSearching) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (options.isEmpty() && !isSearching) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("暂无匹配选项", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(options, key = { _, item -> item.key }) { index, option ->
                            val selected = option.key == selectedKey
                            SegmentedListItem(
                                onClick = { onSelect(option.key) },
                                content = {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                supportingContent = option.sublabel.takeIf { it.isNotBlank() }?.let { sub ->
                                    { Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                },
                                trailingContent = {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = formatRankCount(option.count.toLong()),
                                            style = typography.labelMedium,
                                            color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                },
                                colors = listItemColors,
                                shapes = segmentedListItemShapes(index, options.size)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DiscoverArtistRankList(
    items: List<ShaftArtistRankItem>,
    settings: PtiloSettings,
    bottomPadding: Dp,
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit
) {
    val gridState = rememberPtiloSafeStaggeredGridState()
    FeedLoadMoreEffect(gridState, hasMore && !isLoading, onLoadMore) {
        gridState.layoutInfo?.let { info ->
            isNearFeedEnd(info.totalItemsCount, info.visibleItemsInfo.maxOfOrNull { it.index })
        } ?: false
    }

    PtiloSafeLazyVerticalStaggeredGrid(
        minCellWidth = 310.dp,
        state = gridState,
        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        horizontalSpacing = 12.dp,
        verticalItemSpacing = 12.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(items, key = { _, item -> item.user.id }) { index, item ->
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shapes.large)
                            .clickable(role = Role.Button) { onOpenArtist(item.user.id, item.user.name) }
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (index < 3) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = "#${index + 1}",
                                style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (index < 3) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        PtiloAuthorAvatar(
                            avatarUrl = item.user.avatarUrl,
                            authorName = item.user.name,
                            settings = settings,
                            size = 44.dp
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.user.name,
                                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (item.user.account.isNotBlank()) append("@${item.user.account} · ")
                                    if (item.followCount > 0) append("${formatRankCount(item.followCount.toLong())} 人关注 · ")
                                    if (item.workCount > 0) append("${item.workCount} 作 · ")
                                    if (item.totalBookmarks > 0) append("${formatRankCount(item.totalBookmarks)} 收藏")
                                }.trimEnd(' ', '·'),
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (item.previews.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item.previews.take(3).forEach { work ->
                                Surface(
                                    onClick = { onSelectIllust(work) },
                                    shape = shapes.medium,
                                    color = colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .semantics {
                                            role = Role.Button
                                            contentDescription = work.title.ifBlank { "代表作 #${work.id}" }
                                        }
                                ) {
                                    if (work.previewUrl.isNotBlank()) {
                                        PtiloAsyncImage(
                                            url = work.previewUrl,
                                            settings = settings,
                                            contentDescription = work.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                            repeat((3 - item.previews.take(3).size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (hasMore || isLoading) {
            item(key = "artist_rank_more", span = StaggeredGridItemSpan.FullLine) {
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth(0.4f))
                    } else {
                        FilledTonalButton(onClick = onLoadMore, shape = CircleShape) {
                            Text("加载更多画师")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DiscoverSeriesRankList(
    items: List<ShaftSeriesRankItem>,
    settings: PtiloSettings,
    bottomPadding: Dp,
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit,
    onOpenSeries: (ShaftSeriesRankItem) -> Unit,
    onOpenAuthor: (Long, String) -> Unit
) {
    val gridState = rememberPtiloSafeStaggeredGridState()
    FeedLoadMoreEffect(gridState, hasMore && !isLoading, onLoadMore) {
        gridState.layoutInfo?.let { info ->
            isNearFeedEnd(info.totalItemsCount, info.visibleItemsInfo.maxOfOrNull { it.index })
        } ?: false
    }

    PtiloSafeLazyVerticalStaggeredGrid(
        minCellWidth = 300.dp,
        state = gridState,
        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        horizontalSpacing = 12.dp,
        verticalItemSpacing = 12.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(items, key = { _, item -> "${item.type}:${item.seriesId}" }) { _, item ->
            Surface(
                onClick = { onOpenSeries(item) },
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth().semantics {
                    role = Role.Button
                    contentDescription = "系列：${item.title}"
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(78.dp)
                            .height(104.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colorScheme.surfaceContainerHighest)
                    ) {
                        if (item.coverUrl.isNotBlank()) {
                            PtiloAsyncImage(
                                url = item.coverUrl,
                                settings = settings,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (item.rank <= 3) colorScheme.primary else colorScheme.surface.copy(alpha = 0.88f),
                            modifier = Modifier.padding(6.dp).align(Alignment.TopStart)
                        ) {
                            Text(
                                text = "#${item.rank}",
                                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (item.rank <= 3) colorScheme.onPrimary else colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.title.ifBlank { "系列 #${item.seriesId}" },
                            style = typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                Text(
                                    text = if (item.type == "novel") "${item.workCount} 章" else "${item.workCount} 话",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = "累计收藏 ${formatRankCount(item.totalBookmarks.toLong())}",
                                style = typography.labelMedium,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.userName.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .then(
                                        if (item.userId > 0) Modifier.clickable { onOpenAuthor(item.userId, item.userName) }
                                        else Modifier
                                    )
                                    .padding(vertical = 2.dp, horizontal = 2.dp)
                            ) {
                                PtiloAuthorAvatar(
                                    avatarUrl = item.userAvatarUrl,
                                    authorName = item.userName,
                                    settings = settings,
                                    size = 20.dp
                                )
                                Text(
                                    text = item.userName,
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (hasMore || isLoading) {
            item(key = "series_rank_more", span = StaggeredGridItemSpan.FullLine) {
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth(0.4f))
                    } else {
                        FilledTonalButton(onClick = onLoadMore, shape = CircleShape) {
                            Text("加载更多系列")
                        }
                    }
                }
            }
        }
    }
}
