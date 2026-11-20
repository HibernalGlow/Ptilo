package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val BOOKMARK_QUICK_THRESHOLDS = listOf(100, 500, 1000, 3000, 5000, 10000, 30000, 50000)

internal fun shiftDateRange(
    startDate: String?,
    endDate: String?,
    monthsDelta: Long,
    yearsDelta: Long,
    shiftWindow: Boolean
): Pair<String, String> {
    val today = LocalDate.now()
    val parsedEnd = endDate?.let { runCatching { LocalDate.parse(it, ISO_DATE_FMT) }.getOrNull() } ?: today
    val parsedStart = startDate?.let { runCatching { LocalDate.parse(it, ISO_DATE_FMT) }.getOrNull() } ?: parsedEnd

    val nextStart: LocalDate
    val nextEnd: LocalDate
    if (shiftWindow) {
        val rawEnd = parsedEnd.plusYears(yearsDelta).plusMonths(monthsDelta)
        val clampedEnd = if (rawEnd.isAfter(today)) today else rawEnd
        val spanDays = ChronoUnit.DAYS.between(parsedStart, parsedEnd).coerceAtLeast(0L)
        nextEnd = clampedEnd
        nextStart = clampedEnd.minusDays(spanDays)
    } else {
        val candidateStart = parsedStart.plusYears(yearsDelta).plusMonths(monthsDelta)
        nextEnd = if (parsedEnd.isAfter(today)) today else parsedEnd
        nextStart = if (candidateStart.isAfter(nextEnd)) nextEnd else candidateStart
    }
    return nextStart.format(ISO_DATE_FMT) to nextEnd.format(ISO_DATE_FMT)
}

@Composable
private fun FilterSectionHeader(title: String) {
    Text(
        text = title,
        style = typography.labelLarge,
        color = colorScheme.primary
    )
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
internal fun SearchFilterSheet(
    isCompact: Boolean,
    query: String,
    sort: SearchSortType,
    searchTarget: SearchTargetType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    sizeFilter: SearchSizeFilter,
    minBookmarks: Int,
    activeUsersIri: Int?,
    startDate: String?,
    endDate: String?,
    shiftDateWindow: Boolean,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onSearchTargetChange: (SearchTargetType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onSizeFilterChange: (SearchSizeFilter) -> Unit,
    onMinBookmarksChange: (Int) -> Unit,
    onDateRangeChange: (startDate: String?, endDate: String?, label: String?) -> Unit,
    onShiftDateWindowChange: (Boolean) -> Unit,
    onSearch: (String) -> Unit
) {
        var customBookmarkInput by remember(activeUsersIri, minBookmarks) {
            mutableStateOf((activeUsersIri ?: minBookmarks.takeIf { it > 0 } ?: 1000).toString())
        }
        var customBookmarkAsTag by remember { mutableStateOf(true) }

        val filterSheetBody: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 标题栏
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("搜索条件与筛选", style = typography.titleLargeEmphasized)
                    TextButton(
                        onClick = {
                            onSortChange(SearchSortType.DATE_DESC)
                            onSearchTargetChange(SearchTargetType.PARTIAL_MATCH_FOR_TAGS)
                            onAiChange(AiFilterMode.DO_NOT_FILTER)
                            onR18Change(R18FilterMode.ALL)
                            onSizeFilterChange(SearchSizeFilter.ALL)
                            onMinBookmarksChange(0)
                            onDateRangeChange(null, null, null)
                            val cleaned = applyUsersIriTag(query, null)
                            if (cleaned != query) onQueryChange(cleaned)
                        }
                    ) {
                        Text("重置全部")
                    }
                }

                // 1. 排序方式
                FilterSectionHeader("排序方式")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchSortType.entries.forEach { s ->
                        FilterChip(
                            selected = s == sort,
                            onClick = { onSortChange(s) },
                            label = { Text(s.displayName) },
                            shape = CircleShape
                        )
                    }
                }

                // 2. 匹配目标（Shaft 经典搜索目标）
                FilterSectionHeader("匹配目标")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchTargetType.entries.forEach { t ->
                        FilterChip(
                            selected = t == searchTarget,
                            onClick = { onSearchTargetChange(t) },
                            label = { Text(t.displayName) },
                            shape = CircleShape
                        )
                    }
                }

                // 3. 收藏热度（热门作品快速查找 + 自定义收藏数内联输入）
                FilterSectionHeader("收藏热度（快速查找热门作品）")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeUsersIri == null && minBookmarks == 0,
                        onClick = {
                            val cleared = applyUsersIriTag(query, null)
                            onQueryChange(cleared)
                            if (minBookmarks != 0) onMinBookmarksChange(0)
                        },
                        label = { Text("不限") },
                        shape = CircleShape
                    )
                    BOOKMARK_QUICK_THRESHOLDS.forEach { count ->
                        val selected = activeUsersIri == count
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val nextQ = applyUsersIriTag(query, if (selected) null else count)
                                onQueryChange(nextQ)
                            },
                            label = { Text("${count}users入り") },
                            shape = CircleShape
                        )
                    }
                }

                // 自定义收藏门槛内联卡片
                Surface(
                    shape = shapes.large,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customBookmarkInput,
                                onValueChange = { raw -> customBookmarkInput = raw.filter { it.isDigit() } },
                                label = { Text("自定义收藏数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val value = customBookmarkInput.toIntOrNull() ?: 0
                                    if (customBookmarkAsTag) {
                                        onQueryChange(applyUsersIriTag(query, value.takeIf { it > 0 }))
                                    } else {
                                        onMinBookmarksChange(value)
                                    }
                                },
                                shape = CircleShape
                            ) {
                                Text("应用")
                            }
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(true to "注入 users入り 标签", false to "本地按收藏数过滤").forEachIndexed { idx, (asTag, label) ->
                                SegmentedButton(
                                    selected = customBookmarkAsTag == asTag,
                                    onClick = { customBookmarkAsTag = asTag },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                    label = { Text(label, maxLines = 1, style = typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                // 4. 时间范围与月/年步进微调
                FilterSectionHeader("时间范围")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickDateRangeOption.entries.forEach { opt ->
                        val (optStart, optEnd) = opt.resolveRange()
                        val selected = if (opt == QuickDateRangeOption.ALL) {
                            startDate == null && endDate == null
                        } else {
                            startDate == optStart && endDate == optEnd
                        }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onDateRangeChange(optStart, optEnd, if (opt == QuickDateRangeOption.ALL) null else opt.label)
                            },
                            label = { Text(opt.label) },
                            shape = CircleShape
                        )
                    }
                }

                Surface(
                    shape = shapes.large,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (startDate != null || endDate != null) {
                                    "${startDate ?: "..."} ~ ${endDate ?: "今天"}"
                                } else {
                                    "当前未限定日期区间"
                                },
                                style = typography.labelLarge,
                                color = if (startDate != null || endDate != null) colorScheme.primary else colorScheme.onSurfaceVariant
                            )
                            FilterChip(
                                selected = shiftDateWindow,
                                onClick = { onShiftDateWindowChange(!shiftDateWindow) },
                                label = { Text(if (shiftDateWindow) "平移窗口" else "调整跨度", style = typography.labelSmall) },
                                shape = CircleShape
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                Triple("-1年", 0L, -1L),
                                Triple("-3月", -3L, 0L),
                                Triple("-1月", -1L, 0L),
                                Triple("+1月", 1L, 0L),
                                Triple("+3月", 3L, 0L),
                                Triple("+1年", 0L, 1L)
                            ).forEach { (label, mDelta, yDelta) ->
                                AssistChip(
                                    onClick = {
                                        val (ns, ne) = shiftDateRange(startDate, endDate, mDelta, yDelta, shiftDateWindow)
                                        onDateRangeChange(ns, ne, "自定义区间")
                                    },
                                    label = { Text(label) },
                                    shape = CircleShape
                                )
                            }
                            if (startDate != null || endDate != null) {
                                TextButton(onClick = { onDateRangeChange(null, null, null) }) {
                                    Text("清空时间")
                                }
                            }
                        }
                    }
                }

                // 5. AI / R-18 / 尺寸筛选
                FilterSectionHeader("AI 与分级筛选")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiFilterMode.entries.forEach { a ->
                        FilterChip(selected = a == ai, onClick = { onAiChange(a) }, label = { Text(a.displayName) }, shape = CircleShape)
                    }
                    R18FilterMode.entries.forEach { r ->
                        FilterChip(selected = r == r18, onClick = { onR18Change(r) }, label = { Text(r.displayName) }, shape = CircleShape)
                    }
                }

                FilterSectionHeader("画面尺寸与比例")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchSizeFilter.entries.forEach { sz ->
                        FilterChip(selected = sz == sizeFilter, onClick = { onSizeFilterChange(sz) }, label = { Text(sz.displayName) }, shape = CircleShape)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onDismiss() },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("关闭")
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            if (query.isNotBlank()) onSearch(query)
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text("应用并搜索")
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (isCompact) {
            ModalBottomSheet(
                onDismissRequest = { onDismiss() },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                shape = shapes.extraLargeIncreased,
                containerColor = colorScheme.surfaceContainerLow
            ) {
                filterSheetBody()
            }
        } else {
            Dialog(
                onDismissRequest = { onDismiss() },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = shapes.extraLargeIncreased,
                    color = colorScheme.surfaceContainerLow,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .widthIn(min = 520.dp, max = 700.dp)
                        .fillMaxHeight(0.86f)
                ) {
                    filterSheetBody()
                }
            }
        }
}
