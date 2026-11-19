package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSortType
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.query_stats

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchPage(
    mode: Int,
    query: String,
    sort: SearchSortType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    items: List<IllustSummaryDto>,
    userItems: List<UserSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    bottomPadding: Dp,
    onModeChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onLoadMore: () -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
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
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Expressive 胶囊式 SearchBar + 分段「插画/画师」切换（窄屏自动纵向排布不挤压）
        val searchBarContent: @Composable (Modifier) -> Unit = { barModifier ->
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = barModifier
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(painterResource(Res.drawable.query_stats), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    TextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(if (mode == 0) "搜索 Pixiv 标签、作品名或角色..." else "搜索画师昵称或账号...") },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = colorScheme.surfaceContainerHigh,
                            unfocusedIndicatorColor = colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "清空", modifier = Modifier.size(16.dp))
                        }
                    }
                    Button(
                        onClick = { onSearch(query) },
                        enabled = !isLoading && query.isNotBlank(),
                        shape = CircleShape
                    ) { Text("搜索") }
                }
            }
        }

        if (isCompact) {
            searchBarContent(Modifier.fillMaxWidth())
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("插画", "画师").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = mode == idx,
                        onClick = { onModeChange(idx) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                        label = { Text(label) }
                    )
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SingleChoiceSegmentedButtonRow {
                    listOf("插画", "画师").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = mode == idx,
                            onClick = { onModeChange(idx) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            label = { Text(label) }
                        )
                    }
                }
                searchBarContent(Modifier.weight(1f))
            }
        }

        if (mode == 0) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchSortType.entries.forEach { s ->
                    FilterChip(selected = s == sort, onClick = { onSortChange(s) }, label = { Text(s.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(6.dp))
                AiFilterMode.entries.forEach { a ->
                    FilterChip(selected = a == ai, onClick = { onAiChange(a) }, label = { Text(a.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(6.dp))
                R18FilterMode.entries.forEach { r ->
                    FilterChip(selected = r == r18, onClick = { onR18Change(r) }, label = { Text(r.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(6.dp))
                listOf("1000users入り", "5000users入り", "10000users入り").forEach { threshold ->
                    val active = query.contains(threshold)
                    FilterChip(
                        selected = active,
                        onClick = {
                            val base = query.replace(Regex("\\s*\\d+users入り"), "").trim()
                            val nextQ = if (active) base else if (base.isBlank()) threshold else "$base $threshold"
                            onQueryChange(nextQ)
                            if (nextQ.isNotBlank()) onSearch(nextQ)
                        },
                        label = { Text(threshold) },
                        shape = CircleShape
                    )
                }
            }
        }

        // 置顶搜索与历史记录快捷栏（移植自 Pixiv-Shaft Pinned Search & Search History）
        if (settings.pinnedSearches.isNotEmpty() || settings.searchHistory.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (query.isNotBlank()) {
                    val isPinned = query.trim() in settings.pinnedSearches
                    FilledTonalButton(
                        onClick = { onTogglePinQuery(query.trim()) },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(if (isPinned) "已置顶 ★" else "置顶当前词 ☆", style = typography.labelSmall)
                    }
                }
                settings.pinnedSearches.forEach { pinned ->
                    InputChip(
                        selected = true,
                        onClick = { onSearch(pinned) },
                        label = { Text("★ $pinned", style = typography.labelSmall) },
                        trailingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "取消置顶",
                                modifier = Modifier.size(14.dp).clickable { onTogglePinQuery(pinned) }
                            )
                        },
                        shape = CircleShape
                    )
                }
                settings.searchHistory.filterNot { it in settings.pinnedSearches }.take(10).forEach { hist ->
                    AssistChip(
                        onClick = { onSearch(hist) },
                        label = { Text(hist, style = typography.labelSmall) },
                        shape = CircleShape
                    )
                }
                if (settings.searchHistory.isNotEmpty()) {
                    TextButton(onClick = onClearSearchHistory) {
                        Text("清空历史", style = typography.labelSmall)
                    }
                }
            }
        }

        when {
            isLoading && (if (mode == 0) items.isEmpty() else userItems.isEmpty()) ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在搜索" })
                }
            error != null -> ExpressiveEmptyCard(
                title = "搜索失败",
                subtitle = error,
                actionLabel = "登录 Pixiv 账号",
                onAction = onOpenLogin
            )
            mode == 1 -> {
                if (userItems.isEmpty()) {
                    ExpressiveEmptyCard(
                        title = "搜索画师",
                        subtitle = "输入画师名称或账号，点击结果卡片可直接进入画师主页与作品集。",
                        actionLabel = null,
                        onAction = {}
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(userItems, key = { _, u -> u.id }) { index, user ->
                            SegmentedListItem(
                                onClick = { onOpenArtist(user) },
                                leadingContent = {
                                    Box(modifier = Modifier.size(44.dp).clip(CircleShape)) {
                                        PtiloAsyncImage(
                                            url = user.avatarUrl,
                                            settings = settings,
                                            contentDescription = user.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                },
                                content = { Text(user.name) },
                                supportingContent = { Text("@${user.account} • UID ${user.id}") },
                                trailingContent = { Text(if (user.isFollowed) "已关注" else "查看主页 >", color = colorScheme.primary, style = typography.labelMedium) },
                                colors = listItemColors,
                                shapes = segmentedListItemShapes(index, userItems.size)
                            )
                        }
                    }
                }
            }
            items.isEmpty() -> {
                if (trendingTags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                        Text("热门标签趋势 · Pixiv Trending", style = typography.titleMediumEmphasized, color = colorScheme.primary)
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Adaptive(minSize = 168.dp),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(trendingTags.take(24), key = { it.tag }) { tag ->
                                Surface(
                                    shape = TomatoShapeDefaults.cardShape,
                                    color = colorScheme.surfaceBright,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.1f)
                                        .clip(TomatoShapeDefaults.cardShape)
                                        .clickable { onSearch(tag.tag) }
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        PtiloAsyncImage(
                                            url = tag.previewUrl,
                                            settings = settings,
                                            contentDescription = tag.tag,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.BottomStart)
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Column {
                                                Text("#${tag.tag}", style = typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                tag.translatedName?.let { tr ->
                                                    Text(tr, style = typography.labelSmall, color = Color.White.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    ExpressiveEmptyCard(
                        title = "发现灵感",
                        subtitle = "输入关键词搜索 Pixiv 插画，或从发现页点击任意作品标签跳转。",
                        actionLabel = null,
                        onAction = {}
                    )
                }
            }
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalItemSpacing = spacing,
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { illust ->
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
                                Text(if (isLoading) "正在加载更多..." else "加载更多搜索结果")
                            }
                        }
                    }
                }
            }
        }
    }
}
