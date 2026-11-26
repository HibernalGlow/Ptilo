package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.mirror.AgeFilter
import org.ptilo.core.domain.mirror.AiFilter
import org.ptilo.core.domain.mirror.BookmarkAuthorFacet
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.BookmarkTagFacet
import org.ptilo.core.domain.mirror.BookmarkYearFacet
import org.ptilo.core.domain.mirror.MirrorOrientation
import org.ptilo.core.domain.mirror.PageFilter
import org.ptilo.core.domain.mirror.ValidityFilter
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import kotlin.random.Random

/**
 * 本地镜像多维筛选与排序面板（Material 3 Expressive），完整覆盖 Shaft `BookmarkFilterSheet` 维度：
 * - 排序依据 + 方向（含倒序、发布时间/最近投稿、人气、浏览量、页数、宽高比、字数、标题/名称、随机洗牌）
 * - 作品类型 / 画幅取向 / 页数 / 分级 / AI / 作品有效性 / 系列 / 人气阈值 / 小说字数
 * - 实时 SQLite Facet：年份云、标签云（包含/排除 + AND/OR 切换）、作者云
 * - 底部主按钮实时显示命中条数
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloMirrorFilterSheet(
    profile: PtiloMirrorProfile,
    initialFilter: BookmarkFilter,
    loadCount: suspend (BookmarkFilter) -> Int,
    loadTagFacets: suspend (BookmarkFilter) -> List<BookmarkTagFacet>,
    loadAuthorFacets: suspend (BookmarkFilter) -> List<BookmarkAuthorFacet>,
    loadYearFacets: suspend (String) -> List<BookmarkYearFacet>,
    onApply: (BookmarkFilter) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(initialFilter) { mutableStateOf(initialFilter) }
    var hitCount by remember { mutableStateOf<Int?>(null) }
    var tagFacets by remember { mutableStateOf<List<BookmarkTagFacet>>(emptyList()) }
    var authorFacets by remember { mutableStateOf<List<BookmarkAuthorFacet>>(emptyList()) }
    var yearFacets by remember { mutableStateOf<List<BookmarkYearFacet>>(emptyList()) }
    var excludeTagMode by remember { mutableStateOf(false) }

    LaunchedEffect(draft.shelfKey) {
        yearFacets = runCatching { loadYearFacets(draft.shelfKey) }.getOrDefault(emptyList())
    }
    LaunchedEffect(draft) {
        hitCount = runCatching { loadCount(draft) }.getOrNull()
        tagFacets = runCatching { loadTagFacets(draft) }.getOrDefault(emptyList())
        if (profile.hasWorkFilters) {
            authorFacets = runCatching { loadAuthorFacets(draft) }.getOrDefault(emptyList())
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val isPhone = maxWidth < 600.dp
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth(if (isPhone) 0.96f else 0.82f)
                    .widthIn(max = 760.dp)
                    .fillMaxHeight(if (isPhone) 0.90f else 0.86f)
            ) {
                PtiloMirrorFilterSheetContent(
                    profile = profile,
                    draft = draft,
                    hitCount = hitCount,
                    tagFacets = tagFacets,
                    authorFacets = authorFacets,
                    yearFacets = yearFacets,
                    excludeTagMode = excludeTagMode,
                    onDraftChange = { draft = it },
                    onToggleExcludeTagMode = { excludeTagMode = it },
                    onReset = {
                        draft = BookmarkFilter(shelfKey = initialFilter.shelfKey, keyword = initialFilter.keyword)
                    },
                    onApply = { onApply(draft) },
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PtiloMirrorFilterSheetContent(
    profile: PtiloMirrorProfile,
    draft: BookmarkFilter,
    hitCount: Int?,
    tagFacets: List<BookmarkTagFacet>,
    authorFacets: List<BookmarkAuthorFacet>,
    yearFacets: List<BookmarkYearFacet>,
    excludeTagMode: Boolean,
    onDraftChange: (BookmarkFilter) -> Unit,
    onToggleExcludeTagMode: (Boolean) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "筛选与排序",
                    style = typography.titleLargeEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "纯本地 SQLite 实时计算，不消耗 Pixiv 请求配额",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalIconButton(
                onClick = onDismiss,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(18.dp))
            }
        }

        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

        // 滚动筛选区
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 排序依据与方向
            FilterSection(title = "排序方式") {
                val activeGroup = profile.sortKeys.firstOrNull { draft.sort in it.sorts } ?: profile.sortKeys.first()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profile.sortKeys.forEach { group ->
                        val selected = group == activeGroup
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val nextSort = if (group.sorts.first() == BookmarkSort.RANDOM) {
                                    BookmarkSort.RANDOM
                                } else {
                                    group.sorts.first()
                                }
                                val nextSeed = if (nextSort == BookmarkSort.RANDOM) Random.nextLong(1L, Long.MAX_VALUE) else draft.randomSeed
                                onDraftChange(draft.copy(sort = nextSort, randomSeed = nextSeed))
                            },
                            label = { Text(group.label) },
                            shape = CircleShape
                        )
                    }
                }
                if (activeGroup.sorts.size > 1) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        activeGroup.sorts.forEachIndexed { idx, sort ->
                            SegmentedButton(
                                selected = draft.sort == sort,
                                onClick = { onDraftChange(draft.copy(sort = sort)) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = activeGroup.sorts.size),
                                label = { Text(profile.sortDirectionLabel(sort), maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // 2. 插画专属筛选：作品类型 / 画幅取向 / 页数
            if (profile.isIllust) {
                FilterSection(title = "作品类型") {
                    val types = listOf("illust" to "插画", "manga" to "漫画", "ugoira" to "动图")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        types.forEach { (code, label) ->
                            val selected = code in draft.workTypes
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.workTypes - code else draft.workTypes + code
                                    onDraftChange(draft.copy(workTypes = next))
                                },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                FilterSection(title = "画幅与页数") {
                    val orientations = listOf(
                        MirrorOrientation.LANDSCAPE to "横图",
                        MirrorOrientation.PORTRAIT to "竖图",
                        MirrorOrientation.SQUARE to "方图"
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        orientations.forEach { (code, label) ->
                            val selected = code in draft.orientations
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.orientations - code else draft.orientations + code
                                    onDraftChange(draft.copy(orientations = next))
                                },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                        listOf(
                            PageFilter.SINGLE_PAGE to "单页",
                            PageFilter.MULTI_PAGE to "多页"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = draft.pages == mode,
                                onClick = {
                                    onDraftChange(draft.copy(pages = if (draft.pages == mode) PageFilter.ANY else mode))
                                },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            // 3. 作品通用维度：分级 / AI / 状态 / 系列 / 人气
            if (profile.hasWorkFilters) {
                FilterSection(title = "分级、AI 与状态") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AgeFilter.ALL_AGES to "全年龄",
                            AgeFilter.R18 to "R-18",
                            AgeFilter.R18G to "R-18G"
                        ).forEach { (age, label) ->
                            FilterChip(
                                selected = draft.age == age,
                                onClick = { onDraftChange(draft.copy(age = if (draft.age == age) AgeFilter.ANY else age)) },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                        listOf(
                            AiFilter.EXCLUDE_AI to "排除 AI",
                            AiFilter.ONLY_AI to "仅 AI"
                        ).forEach { (ai, label) ->
                            FilterChip(
                                selected = draft.ai == ai,
                                onClick = { onDraftChange(draft.copy(ai = if (draft.ai == ai) AiFilter.ANY else ai)) },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                        listOf(
                            ValidityFilter.VALID_ONLY to "仅有效",
                            ValidityFilter.INVALID_ONLY to "仅失效"
                        ).forEach { (v, label) ->
                            FilterChip(
                                selected = draft.validity == v,
                                onClick = { onDraftChange(draft.copy(validity = if (draft.validity == v) ValidityFilter.ANY else v)) },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                        FilterChip(
                            selected = draft.seriesOnly,
                            onClick = { onDraftChange(draft.copy(seriesOnly = !draft.seriesOnly)) },
                            label = { Text("仅系列作品") },
                            shape = CircleShape
                        )
                    }
                }

                FilterSection(title = "最低收藏热度") {
                    val thresholds = listOf(null to "不限", 100 to "100+", 500 to "500+", 1000 to "1千+", 5000 to "5千+", 10000 to "1万+")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        thresholds.forEach { (minVal, label) ->
                            FilterChip(
                                selected = draft.minBookmarks == minVal,
                                onClick = { onDraftChange(draft.copy(minBookmarks = minVal)) },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            // 4. 小说专属：字数区间
            if (profile.isNovel) {
                FilterSection(title = "小说字数") {
                    val ranges = listOf(
                        Triple(null, null, "不限"),
                        Triple(null, 5000, "短篇 (<5千)"),
                        Triple(5000, 30000, "中篇 (5千-3万)"),
                        Triple(30000, null, "长篇 (3万+)")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ranges.forEach { (minLen, maxLen, label) ->
                            val selected = draft.minTextLength == minLen && draft.maxTextLength == maxLen
                            FilterChip(
                                selected = selected,
                                onClick = { onDraftChange(draft.copy(minTextLength = minLen, maxTextLength = maxLen)) },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            // 5. 年份云（全部 3 种书架共用）
            if (yearFacets.isNotEmpty()) {
                FilterSection(title = profile.yearSectionTitle) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        yearFacets.forEach { facet ->
                            val (from, to) = mirrorYearEpochRange(facet.year)
                            val selected = draft.createdFromMs == from && draft.createdToMs == to
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onDraftChange(
                                        if (selected) draft.copy(createdFromMs = null, createdToMs = null)
                                        else draft.copy(createdFromMs = from, createdToMs = to)
                                    )
                                },
                                label = { Text("${facet.year} (${facet.hitCount})") },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            // 6. 标签云（含 AND/OR + 包含/排除切换）
            if (tagFacets.isNotEmpty() || draft.tagNames.isNotEmpty() || draft.excludedTagNames.isNotEmpty()) {
                FilterSection(
                    title = "标签筛选",
                    subtitle = profile.tagHint
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = draft.tagMatchAll,
                            onClick = { onDraftChange(draft.copy(tagMatchAll = !draft.tagMatchAll)) },
                            label = { Text(if (draft.tagMatchAll) "多标签 AND" else "多标签 OR") },
                            shape = CircleShape
                        )
                        FilterChip(
                            selected = excludeTagMode,
                            onClick = { onToggleExcludeTagMode(!excludeTagMode) },
                            label = { Text(if (excludeTagMode) "当前：排除模式" else "当前：包含模式") },
                            shape = CircleShape,
                            colors = if (excludeTagMode) {
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colorScheme.errorContainer,
                                    selectedLabelColor = colorScheme.onErrorContainer
                                )
                            } else FilterChipDefaults.filterChipColors()
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        tagFacets.take(40).forEach { facet ->
                            val included = facet.tagName in draft.tagNames
                            val excluded = facet.tagName in draft.excludedTagNames
                            val display = if (facet.translatedName.isNotBlank() && facet.translatedName != facet.displayName) {
                                "${facet.displayName} · ${facet.translatedName} (${facet.hitCount})"
                            } else {
                                "${facet.displayName} (${facet.hitCount})"
                            }
                            FilterChip(
                                selected = included || excluded,
                                onClick = {
                                    when {
                                        included -> onDraftChange(draft.copy(tagNames = draft.tagNames - facet.tagName))
                                        excluded -> onDraftChange(draft.copy(excludedTagNames = draft.excludedTagNames - facet.tagName))
                                        excludeTagMode -> onDraftChange(draft.copy(excludedTagNames = draft.excludedTagNames + facet.tagName))
                                        else -> onDraftChange(draft.copy(tagNames = draft.tagNames + facet.tagName))
                                    }
                                },
                                label = { Text(if (excluded) "排除 $display" else display, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shape = CircleShape,
                                colors = if (excluded) {
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colorScheme.errorContainer,
                                        selectedLabelColor = colorScheme.onErrorContainer
                                    )
                                } else FilterChipDefaults.filterChipColors()
                            )
                        }
                    }
                }
            }

            // 7. 作者云（仅作品书架）
            if (profile.hasWorkFilters && authorFacets.isNotEmpty()) {
                FilterSection(title = "常收藏作者") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        authorFacets.take(24).forEach { facet ->
                            val selected = facet.authorId in draft.authorIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.authorIds - facet.authorId else draft.authorIds + facet.authorId
                                    onDraftChange(draft.copy(authorIds = next))
                                },
                                label = { Text("${facet.authorName} (${facet.hitCount})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

        // 底部主操作栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                onClick = onReset,
                enabled = draft.hasAnyCondition || draft.sort != BookmarkSort.BOOKMARK_NEWEST
            ) {
                Text("重置")
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onApply,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
            ) {
                val label = if (hitCount != null) "查看 $hitCount ${profile.unitLabel}" else "应用筛选"
                Text(label)
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = typography.titleSmallEmphasized, color = colorScheme.onSurface)
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
        }
        content()
    }
}
