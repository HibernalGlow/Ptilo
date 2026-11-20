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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

internal val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

internal enum class QuickDateRangeOption(val label: String) {
    ALL("全部时间"),
    TODAY("今天"),
    WEEK("近 7 天"),
    ONE_MONTH("近 1 个月"),
    THREE_MONTHS("最近 3 个月"),
    HALF_YEAR("半年内"),
    ONE_YEAR("近 1 年");

    fun resolveRange(today: LocalDate = LocalDate.now()): Pair<String?, String?> = when (this) {
        ALL -> null to null
        TODAY -> today.format(ISO_DATE_FMT) to today.format(ISO_DATE_FMT)
        WEEK -> today.minusDays(7).format(ISO_DATE_FMT) to today.format(ISO_DATE_FMT)
        ONE_MONTH -> today.minusMonths(1).format(ISO_DATE_FMT) to today.format(ISO_DATE_FMT)
        THREE_MONTHS -> today.minusMonths(3).format(ISO_DATE_FMT) to today.format(ISO_DATE_FMT)
        HALF_YEAR -> today.minusMonths(6).format(ISO_DATE_FMT) to today.format(ISO_DATE_FMT)
        ONE_YEAR -> today.minusYears(1).format(ISO_DATE_FMT) to today.format(ISO_DATE_FMT)
    }
}


internal fun applyUsersIriTag(query: String, threshold: Int?): String {
    val cleaned = query.replace(Regex("\\s*\\d+users入り"), "").trim()
    if (threshold == null || threshold <= 0) return cleaned
    val tag = "${threshold}users入り"
    return if (cleaned.isBlank()) tag else "$cleaned $tag"
}

internal fun extractUsersIriThreshold(query: String): Int? =
    Regex("(\\d+)users入り").find(query)?.groupValues?.getOrNull(1)?.toIntOrNull()


@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
internal fun SearchPage(
    mode: Int,
    query: String,
    sort: SearchSortType,
    searchTarget: SearchTargetType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    sizeFilter: SearchSizeFilter,
    minBookmarks: Int,
    startDate: String?,
    endDate: String?,
    dateRangeLabel: String?,
    items: List<IllustSummaryDto>,
    userItems: List<UserSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    checkingPresets: Boolean,
    error: String?,
    bottomPadding: Dp,
    onModeChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onLoadMore: () -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onSearchTargetChange: (SearchTargetType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onSizeFilterChange: (SearchSizeFilter) -> Unit,
    onMinBookmarksChange: (Int) -> Unit,
    onDateRangeChange: (startDate: String?, endDate: String?, label: String?) -> Unit,
    onSavePreset: (name: String, autoCheck: Boolean) -> Unit,
    onApplyPreset: (SearchPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onTogglePresetAutoCheck: (String) -> Unit,
    onCheckPresetsNow: () -> Unit,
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

    var showFilterSheet by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var shiftDateWindow by remember { mutableStateOf(false) }

    val activeUsersIri = remember(query) { extractUsersIriThreshold(query) }
    val presetsWithUpdates = remember(settings.searchPresets) {
        settings.searchPresets.count { it.unreadNewCount > 0 || it.countDelta > 0 }
    }
    val activeFilterCount = remember(sort, searchTarget, ai, r18, sizeFilter, minBookmarks, activeUsersIri, startDate, endDate) {
        var c = 0
        if (sort != SearchSortType.DATE_DESC) c++
        if (searchTarget != SearchTargetType.PARTIAL_MATCH_FOR_TAGS) c++
        if (ai != AiFilterMode.DO_NOT_FILTER) c++
        if (r18 != R18FilterMode.ALL) c++
        if (sizeFilter != SearchSizeFilter.ALL) c++
        if (minBookmarks > 0 || activeUsersIri != null) c++
        if (startDate != null || endDate != null) c++
        c
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
    ) {
        // 紧凑型 Expressive 胶囊搜索框（BasicTextField，单行不撑高，移动端高度锁定 44dp）
        val searchBarContent: @Composable (Modifier) -> Unit = { barModifier ->
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = barModifier.height(if (isCompact) 44.dp else 46.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.query_stats),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = if (mode == 0) "搜索标签、作品名或角色..." else "搜索画师昵称或账号...",
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = typography.bodyMedium.copy(color = colorScheme.onSurface),
                            cursorBrush = SolidColor(colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { if (query.isNotBlank()) onSearch(query) }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清空",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    if (mode == 0 && query.isNotBlank() && !isCompact) {
                        FilledTonalButton(
                            onClick = { showSavePresetDialog = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("存为预设", style = typography.labelMedium)
                        }
                    }
                    Button(
                        onClick = { onSearch(query) },
                        enabled = !isLoading && query.isNotBlank(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("搜索", style = typography.labelLarge)
                    }
                }
            }
        }

        val orderedSearchModes = remember(settings.tabOrders) {
            resolveTabOrder(settings, PtiloTabGroups.SEARCH_MODE).map { key ->
                if (key == "USER") 1 to "画师" else 0 to "插画"
            }
        }

        if (isCompact) {
            searchBarContent(Modifier.fillMaxWidth())
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    orderedSearchModes.forEachIndexed { idx, (targetMode, label) ->
                        SegmentedButton(
                            selected = mode == targetMode,
                            onClick = { onModeChange(targetMode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = orderedSearchModes.size),
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                if (mode == 0) {
                    FilledTonalButton(
                        onClick = { showFilterSheet = true },
                        shape = CircleShape,
                        colors = if (activeFilterCount > 0) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (activeFilterCount > 0) "筛选 ($activeFilterCount)" else "筛选",
                            style = typography.labelLarge,
                            maxLines = 1
                        )
                    }
                    if (query.isNotBlank()) {
                        FilledTonalButton(
                            onClick = { showSavePresetDialog = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text("存预设", style = typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SingleChoiceSegmentedButtonRow {
                    orderedSearchModes.forEachIndexed { idx, (targetMode, label) ->
                        SegmentedButton(
                            selected = mode == targetMode,
                            onClick = { onModeChange(targetMode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = orderedSearchModes.size),
                            label = { Text(label) }
                        )
                    }
                }
                searchBarContent(Modifier.weight(1f))
                if (mode == 0) {
                    FilledTonalButton(
                        onClick = { showFilterSheet = true },
                        shape = CircleShape,
                        colors = if (activeFilterCount > 0) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier.height(42.dp)
                    ) {
                        Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (activeFilterCount > 0) "全部筛选 ($activeFilterCount)" else "全部筛选")
                    }
                }
            }
        }

        // 精简条件摘要流（FlowRow 自动换行，绝不截断到屏幕右侧；点任意胶囊即打开完整 Expressive 筛选面板）
        if (mode == 0) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = sort != SearchSortType.DATE_DESC,
                    onClick = { showFilterSheet = true },
                    label = { Text("排序: ${sort.displayName}", style = typography.labelSmall) },
                    shape = CircleShape
                )
                val hotLabel = when {
                    activeUsersIri != null && minBookmarks > 0 -> "${activeUsersIri}users · ≥$minBookmarks"
                    activeUsersIri != null -> "${activeUsersIri}users入り"
                    minBookmarks > 0 -> "收藏 ≥$minBookmarks"
                    else -> "收藏热度: 不限"
                }
                FilterChip(
                    selected = activeUsersIri != null || minBookmarks > 0,
                    onClick = { showFilterSheet = true },
                    label = { Text(hotLabel, style = typography.labelSmall) },
                    shape = CircleShape
                )
                val dateLabel = when {
                    startDate != null || endDate != null -> {
                        if (!dateRangeLabel.isNullOrBlank() && dateRangeLabel != "自定义区间") {
                            "时间: $dateRangeLabel"
                        } else {
                            "${startDate ?: "..."} ~ ${endDate ?: "今"}"
                        }
                    }
                    else -> "时间: 全部"
                }
                FilterChip(
                    selected = startDate != null || endDate != null,
                    onClick = { showFilterSheet = true },
                    label = { Text(dateLabel, style = typography.labelSmall) },
                    shape = CircleShape
                )
                if (searchTarget != SearchTargetType.PARTIAL_MATCH_FOR_TAGS) {
                    InputChip(
                        selected = true,
                        onClick = { showFilterSheet = true },
                        label = { Text(searchTarget.displayName, style = typography.labelSmall) },
                        trailingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "重置匹配方式",
                                modifier = Modifier.size(14.dp).clickable { onSearchTargetChange(SearchTargetType.PARTIAL_MATCH_FOR_TAGS) }
                            )
                        },
                        shape = CircleShape
                    )
                }
                if (ai != AiFilterMode.DO_NOT_FILTER) {
                    InputChip(
                        selected = true,
                        onClick = { showFilterSheet = true },
                        label = { Text(ai.displayName, style = typography.labelSmall) },
                        trailingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清除 AI 筛选",
                                modifier = Modifier.size(14.dp).clickable { onAiChange(AiFilterMode.DO_NOT_FILTER) }
                            )
                        },
                        shape = CircleShape
                    )
                }
                if (r18 != R18FilterMode.ALL) {
                    InputChip(
                        selected = true,
                        onClick = { showFilterSheet = true },
                        label = { Text(r18.displayName, style = typography.labelSmall) },
                        trailingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清除年龄筛选",
                                modifier = Modifier.size(14.dp).clickable { onR18Change(R18FilterMode.ALL) }
                            )
                        },
                        shape = CircleShape
                    )
                }
                if (sizeFilter != SearchSizeFilter.ALL) {
                    InputChip(
                        selected = true,
                        onClick = { showFilterSheet = true },
                        label = { Text(sizeFilter.displayName, style = typography.labelSmall) },
                        trailingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清除尺寸筛选",
                                modifier = Modifier.size(14.dp).clickable { onSizeFilterChange(SearchSizeFilter.ALL) }
                            )
                        },
                        shape = CircleShape
                    )
                }
            }

            // 保存的搜索预设 + 自动更新数量徽章栏
            if (settings.searchPresets.isNotEmpty()) {
                Surface(
                    shape = shapes.large,
                    color = colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("搜索预设 (${settings.searchPresets.size})", style = typography.labelLarge, color = colorScheme.primary)
                                if (presetsWithUpdates > 0) {
                                    Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                                        Text(
                                            text = "$presetsWithUpdates 项更新",
                                            style = typography.labelSmall,
                                            color = colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            FilledTonalButton(
                                onClick = onCheckPresetsNow,
                                enabled = !checkingPresets,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (checkingPresets) "检查中..." else "检查更新", style = typography.labelSmall)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            settings.searchPresets.forEach { preset ->
                                val hasUpdate = preset.unreadNewCount > 0 || preset.countDelta > 0
                                Surface(
                                    shape = shapes.medium,
                                    color = if (hasUpdate) colorScheme.tertiaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainerHigh,
                                    modifier = Modifier
                                        .clip(shapes.medium)
                                        .clickable { onApplyPreset(preset) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = preset.name,
                                                    style = typography.labelLarge,
                                                    color = colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (preset.unreadNewCount > 0) {
                                                    Surface(shape = CircleShape, color = colorScheme.primary) {
                                                        Text(
                                                            text = "+${preset.unreadNewCount} 新作品",
                                                            style = typography.labelSmall,
                                                            color = colorScheme.onPrimary,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                } else if (preset.countDelta > 0) {
                                                    Surface(shape = CircleShape, color = colorScheme.secondary) {
                                                        Text(
                                                            text = "数量 +${preset.countDelta}",
                                                            style = typography.labelSmall,
                                                            color = colorScheme.onSecondary,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            val subtitle = buildList {
                                                add("上次 ${preset.lastKnownCount} 项")
                                                if (preset.minBookmarks > 0) add("≥${preset.minBookmarks}收藏")
                                                if (!preset.startDate.isNullOrBlank()) add("${preset.startDate}~${preset.endDate ?: "今"}")
                                                add(if (preset.autoCheckEnabled) "自动监测" else "已暂停")
                                            }.joinToString(" · ")
                                            Text(
                                                text = subtitle,
                                                style = typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }

                                        Text(
                                            text = if (preset.autoCheckEnabled) "自动" else "手动",
                                            style = typography.labelSmall,
                                            color = if (preset.autoCheckEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onTogglePresetAutoCheck(preset.id) }
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                        Icon(
                                            painterResource(Res.drawable.clear),
                                            contentDescription = "删除预设",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable { onDeletePreset(preset.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 置顶搜索与历史记录快捷栏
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
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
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
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                        Text("热门标签趋势 · Pixiv Trending", style = typography.titleMediumEmphasized, color = colorScheme.primary)
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Adaptive(minSize = if (isCompact) 145.dp else 168.dp),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            verticalItemSpacing = spacing,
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

    // 完整 Expressive 搜索筛选面板（手机端底部抽屉 ModalBottomSheet / 桌面平板端圆角 Dialog）
    if (showFilterSheet) {
        SearchFilterSheet(
            isCompact = isCompact,
            query = query,
            sort = sort,
            searchTarget = searchTarget,
            ai = ai,
            r18 = r18,
            sizeFilter = sizeFilter,
            minBookmarks = minBookmarks,
            activeUsersIri = activeUsersIri,
            startDate = startDate,
            endDate = endDate,
            shiftDateWindow = shiftDateWindow,
            onDismiss = { showFilterSheet = false },
            onQueryChange = onQueryChange,
            onSortChange = onSortChange,
            onSearchTargetChange = onSearchTargetChange,
            onAiChange = onAiChange,
            onR18Change = onR18Change,
            onSizeFilterChange = onSizeFilterChange,
            onMinBookmarksChange = onMinBookmarksChange,
            onDateRangeChange = onDateRangeChange,
            onShiftDateWindowChange = { shiftDateWindow = it },
            onSearch = onSearch,
        )
    }

    // 保存搜索预设弹窗
    if (showSavePresetDialog) {
        val suggestedName = remember(query, minBookmarks, dateRangeLabel, startDate) {
            buildList {
                add(query.trim())
                if (minBookmarks > 0) add("≥${minBookmarks}收藏")
                if (!dateRangeLabel.isNullOrBlank()) add(dateRangeLabel)
                else if (!startDate.isNullOrBlank()) add("$startDate~")
            }.joinToString(" · ").take(42)
        }
        var presetName by remember(suggestedName) { mutableStateOf(suggestedName) }
        var autoCheck by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            shape = shapes.extraLargeIncreased,
            title = { Text("保存搜索预设", style = typography.titleLargeEmphasized) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        label = { Text("预设名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("自动检查结果数量更新", style = typography.bodyMedium)
                            Text("进入搜索页时自动静默检查是否有新作品入库", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = autoCheck, onCheckedChange = { autoCheck = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = presetName.trim().ifBlank { query.trim() }
                        showSavePresetDialog = false
                        onSavePreset(finalName, autoCheck)
                    },
                    enabled = query.isNotBlank(),
                    shape = CircleShape
                ) { Text("保存预设") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("取消") }
            }
        )
    }
}

