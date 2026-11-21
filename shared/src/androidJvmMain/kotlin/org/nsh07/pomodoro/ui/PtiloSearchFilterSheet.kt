package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import java.time.LocalDate

private val ISO_DATE_PATTERN = Regex("\\d{4}-\\d{2}-\\d{2}")

/**
 * Material 3 Expressive 响应式免滚动搜索筛选工作台（基于 Shaft 原生 [ShaftSearchFilterV3]）：
 * - **视觉极性清晰**：默认状态保持沉静，仅已生效的非默认条件亮起 `primary` / `tertiary` 语义高亮并汇总于顶部焦点带；
 * - **按语义匹配控件形态**（绝不堆砌清一色的 Tab 条）：
 *   排序 = 顶部主联动按钮组；users入り = Expressive 离散滑块；收藏区间 = 沉静可取消胶囊 + 内联范围；
 *   投稿时间 = 里程碑时间轴；长宽比 = 真实画框几何图形；AI / 年龄 / 类别 / 分辨率 = 沉静可取消胶囊；
 *   结果净化 = 原生 M3E Switch 开关；匹配目标 / 绘画工具 / 语种 = 紧凑下拉胶囊。
 * - **三档响应式零滚动**：桌面 / 平板非对称双栏同屏直出，手机底部抽屉顶部固定生效带 + 双页切换。
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
internal fun SearchFilterSheet(
    windowTier: PtiloWindowTier,
    query: String,
    filter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean = false,
    initialDimension: FilterDimension = FilterDimension.SORT,
    onDismiss: () -> Unit,
    onFilterChange: (ShaftSearchFilterV3) -> Unit,
    onSearch: (String) -> Unit,
) {
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val isDesktop = windowTier == PtiloWindowTier.DESKTOP
    val motion = motionScheme
    val activeBadgeShape = rememberRoleMorphShape(ExpressiveShapeRole.FEATURE_BADGE, groupKey = "search_filter_badge")

    val activeBadges = remember(filter, searchOptions, isPremium) {
        collectActiveFilterBadges(filter, searchOptions, isPremium, onFilterChange)
    }
    val activeCount = activeBadges.size
    var phonePage by remember(initialDimension) {
        mutableIntStateOf(if (initialDimension.isSecondaryGroup()) 1 else 0)
    }

    val coreActiveCount = remember(filter) {
        var c = 0
        if (ShaftSortType.sanitize(filter.sort) != ShaftSortType.POPULAR_DESC) c++
        if (filter.searchTarget != ShaftSearchTarget.PartialMatchForTags) c++
        if (filter.keywordUsersBucket != KeywordUsersBucket.None) c++
        if (filter.bookmarkRange != null) c++
        if (filter.durationBucket != null || filter.startDate != null || filter.endDate != null) c++
        c
    }
    val secondaryActiveCount = remember(filter) {
        var c = 0
        if (filter.contentType != IllustContentType.IllustAndMangaAndUgoira) c++
        if (filter.aiMode != ShaftAiMode.All) c++
        if (filter.r18Mode != ShaftR18Mode.All) c++
        if (filter.ratioPattern != null) c++
        if (filter.resolutionBucket != null) c++
        if (filter.bookmarkFilter) c++
        if (!filter.includePotentialViolationWorks) c++
        if (filter.tool != null) c++
        if (filter.lang != null) c++
        c
    }

    val workspaceBody: @Composable () -> Unit = {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (isPhone) 14.dp else 20.dp,
                        vertical = if (isPhone) 10.dp else 16.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isPhone) 10.dp else 12.dp)
            ) {
                // ── 顶部栏：标题 + 有机形变生效徽章 + 重置 / 关闭 ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "搜索筛选",
                            style = if (isPhone) typography.titleMediumEmphasized else typography.headlineSmallEmphasized,
                            color = colorScheme.onSurface
                        )
                        Surface(
                            shape = if (activeCount > 0) activeBadgeShape else CircleShape,
                            color = if (activeCount > 0) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = if (activeCount > 0) "$activeCount 项生效" else "未启用筛选",
                                style = typography.labelMedium,
                                fontWeight = if (activeCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (activeCount > 0) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activeCount > 0) {
                            FilledTonalButton(
                                onClick = { onFilterChange(ShaftSearchFilterV3()) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("重置全部", style = typography.labelMedium)
                            }
                        }
                        if (!isPhone) {
                            FilledTonalIconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.clear),
                                    contentDescription = "关闭",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // ── 顶部「当前生效」焦点带（仅在有生效条件时亮起） ──
                ActiveFilterHeroRibbon(badges = activeBadges, isCompact = isPhone)

                // ── 响应式主体 ──
                if (isPhone) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                    ) {
                        listOf(
                            0 to if (coreActiveCount > 0) "热度与时间 ($coreActiveCount)" else "热度与时间",
                            1 to if (secondaryActiveCount > 0) "画质与净化 ($secondaryActiveCount)" else "画质与净化"
                        ).forEachIndexed { idx, (pageIdx, title) ->
                            ToggleButton(
                                checked = phonePage == pageIdx,
                                onCheckedChange = { phonePage = pageIdx },
                                shapes = if (idx == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
                                else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurfaceVariant,
                                    checkedContainerColor = colorScheme.secondaryContainer,
                                    checkedContentColor = colorScheme.onSecondaryContainer
                                ),
                                buttonSize = ToggleButtonSize.Small,
                                modifier = Modifier.weight(1f).height(34.dp)
                            ) {
                                Text(title, style = typography.labelMedium, maxLines = 1)
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = phonePage,
                        transitionSpec = {
                            fadeIn(motion.fastEffectsSpec()).togetherWith(fadeOut(motion.fastEffectsSpec()))
                        },
                        label = "phone_filter_page"
                    ) { page ->
                        if (page == 0) {
                            RetrievalAndHeatColumn(
                                filter = filter,
                                searchOptions = searchOptions,
                                isPremium = isPremium,
                                compactLabels = true,
                                onFilterChange = onFilterChange
                            )
                        } else {
                            SpecsAndSafetyColumn(
                                filter = filter,
                                searchOptions = searchOptions,
                                onFilterChange = onFilterChange
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (isDesktop) 14.dp else 10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        RetrievalAndHeatColumn(
                            filter = filter,
                            searchOptions = searchOptions,
                            isPremium = isPremium,
                            compactLabels = !isDesktop,
                            onFilterChange = onFilterChange,
                            modifier = Modifier.weight(1.15f)
                        )
                        SpecsAndSafetyColumn(
                            filter = filter,
                            searchOptions = searchOptions,
                            onFilterChange = onFilterChange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // ── 底部操作栏：检索词预览 + 关闭 / 应用并搜索 ──
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isPhone) {
                        val effectivePreview = remember(query, filter.keywordUsersBucket) {
                            filter.effectiveWord(query)
                        }
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (effectivePreview.isNotBlank()) "最终检索词 · $effectivePreview" else "所有非默认项将自动高亮显示",
                                style = typography.labelMedium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = if (isPhone) Modifier.weight(1f).height(40.dp) else Modifier.height(38.dp)
                    ) {
                        Text("关闭")
                    }
                    Button(
                        onClick = {
                            onDismiss()
                            if (query.isNotBlank()) onSearch(query)
                        },
                        shape = CircleShape,
                        modifier = if (isPhone) Modifier.weight(1.4f).height(40.dp) else Modifier.height(38.dp)
                    ) {
                        Text("应用并搜索")
                    }
                }
            }
        }
    }

    if (isPhone) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = shapes.extraLargeIncreased,
            containerColor = colorScheme.surfaceContainerLow
        ) {
            workspaceBody()
            Spacer(Modifier.height(6.dp))
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 6.dp,
                modifier = Modifier.widthIn(
                    min = if (isDesktop) 860.dp else 640.dp,
                    max = if (isDesktop) 980.dp else 820.dp
                )
            ) {
                workspaceBody()
            }
        }
    }
}

/**
 * 左栏：排序（主联动条） + users入り（步进滑块） + 官方收藏区间（胶囊+内联范围） + 投稿时间（时间轴）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun RetrievalAndHeatColumn(
    filter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    compactLabels: Boolean,
    onFilterChange: (ShaftSearchFilterV3) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val currentSort = ShaftSortType.sanitize(filter.sort) ?: ShaftSortType.POPULAR_DESC
    val isSortCustom = currentSort != ShaftSortType.POPULAR_DESC

    val sortOptions = remember(compactLabels) {
        if (compactLabels) {
            listOf(
                ShaftSortType.POPULAR_DESC to "热度",
                ShaftSortType.DATE_DESC to "最新",
                ShaftSortType.DATE_ASC to "最早",
                ShaftSortType.POPULAR_MALE_DESC to "男向",
                ShaftSortType.POPULAR_FEMALE_DESC to "女向",
                ShaftSortType.POPULAR_PREVIEW to "预览",
            )
        } else {
            listOf(
                ShaftSortType.POPULAR_DESC to "按热度",
                ShaftSortType.DATE_DESC to "最新",
                ShaftSortType.DATE_ASC to "最早",
                ShaftSortType.POPULAR_MALE_DESC to "男性向",
                ShaftSortType.POPULAR_FEMALE_DESC to "女性向",
                ShaftSortType.POPULAR_PREVIEW to "预览",
            )
        }
    }

    val remotePresets = remember(searchOptions) {
        val remote = searchOptions?.illust?.bookmarkRanges?.mapNotNull { it.toSpec() }.orEmpty()
        (remote.ifEmpty { BookmarkRangeSpec.DEFAULT_PRESETS }).take(5)
    }
    val isCustomBookmarkRange = filter.bookmarkRange != null && filter.bookmarkRange !in remotePresets
    var showCustomBookmark by remember(isCustomBookmarkRange) { mutableStateOf(isCustomBookmarkRange) }
    var minText by remember(filter.bookmarkRange) { mutableStateOf(filter.bookmarkRange?.min?.toString().orEmpty()) }
    var maxText by remember(filter.bookmarkRange) { mutableStateOf(filter.bookmarkRange?.max?.toString().orEmpty()) }

    val hasCustomDate = filter.durationBucket == null && (filter.startDate != null || filter.endDate != null)
    var showCustomDate by remember(hasCustomDate) { mutableStateOf(hasCustomDate) }
    var startDateInput by remember(filter.startDate, filter.durationBucket) { mutableStateOf(filter.startDate.orEmpty()) }
    var endDateInput by remember(filter.endDate, filter.durationBucket) { mutableStateOf(filter.endDate.orEmpty()) }
    val todayIso = remember { LocalDate.now().toString() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // 段 1：排序方式（唯一的 Connected ToggleButton 组，默认「按热度」采用沉静 secondaryContainer）
        Surface(
            shape = TomatoShapeDefaults.topListItemShape,
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                FilterGroupHeader(
                    title = "排序方式",
                    activeValue = if (isSortCustom) searchSortLabel(currentSort, isPremium) else null
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                ) {
                    sortOptions.forEachIndexed { idx, (apiVal, text) ->
                        val isSelected = currentSort == apiVal
                        val isDefaultSelected = isSelected && apiVal == ShaftSortType.POPULAR_DESC
                        ToggleButton(
                            checked = isSelected,
                            onCheckedChange = {
                                if (!isSelected) haptic.performSegmentTick()
                                onFilterChange(filter.copy(sort = apiVal))
                            },
                            shapes = when (idx) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                sortOptions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurfaceVariant,
                                checkedContainerColor = if (isDefaultSelected) colorScheme.secondaryContainer else colorScheme.primary,
                                checkedContentColor = if (isDefaultSelected) colorScheme.onSecondaryContainer else colorScheme.onPrimary
                            ),
                            buttonSize = ToggleButtonSize.Small,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .semantics { role = Role.RadioButton }
                        ) {
                            Text(
                                text = text,
                                style = typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 段 2：热度双轨（users入り 离散滑块 + 官方收藏区间胶囊）
        Surface(
            shape = TomatoShapeDefaults.middleListItemShape,
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UsersIriExpressiveSlider(
                    selected = filter.keywordUsersBucket,
                    onSelect = { onFilterChange(filter.copy(keywordUsersBucket = it)) }
                )

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterGroupHeader(
                        title = "官方收藏区间",
                        activeValue = filter.bookmarkRange?.displayLabel()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        remotePresets.forEach { spec ->
                            val isSelected = filter.bookmarkRange == spec
                            val short = when {
                                spec.min != null && spec.max == null -> "${spec.min}+"
                                spec.min != null -> "${spec.min}~"
                                else -> spec.displayLabel()
                            }
                            QuietSelectablePill(
                                label = short,
                                selected = isSelected,
                                onClick = {
                                    showCustomBookmark = false
                                    onFilterChange(filter.copy(bookmarkRange = if (isSelected) null else spec))
                                }
                            )
                        }
                        QuietSelectablePill(
                            label = if (isCustomBookmarkRange) "自定义 · ${filter.bookmarkRange!!.displayLabel()}" else "自定义",
                            selected = showCustomBookmark || isCustomBookmarkRange,
                            onClick = { showCustomBookmark = !showCustomBookmark }
                        )
                    }

                    AnimatedVisibility(
                        visible = showCustomBookmark,
                        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                        exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InlineCapsuleInput(
                                value = minText,
                                placeholder = "最小收藏",
                                onValueChange = { minText = it.filter(Char::isDigit) },
                                modifier = Modifier.weight(1f)
                            )
                            Text("~", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                            InlineCapsuleInput(
                                value = maxText,
                                placeholder = "最大收藏",
                                onValueChange = { maxText = it.filter(Char::isDigit) },
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val minV = minText.toIntOrNull()?.takeIf { it > 0 }
                                    val maxV = maxText.toIntOrNull()?.takeIf { it > 0 }
                                    onFilterChange(
                                        filter.copy(
                                            bookmarkRange = if (minV == null && maxV == null) null else BookmarkRangeSpec(minV, maxV)
                                        )
                                    )
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("应用", style = typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // 段 3：投稿时间（Expressive 里程碑时间轴）
        Surface(
            shape = TomatoShapeDefaults.bottomListItemShape,
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                val timeActive = filterDimensionActive(filter, FilterDimension.DURATION)
                FilterGroupHeader(
                    title = "投稿时间",
                    activeValue = if (timeActive) filterDimensionSummary(filter, FilterDimension.DURATION) else null
                )
                DurationTimelineTrack(
                    selectedBucket = filter.durationBucket,
                    hasCustomDate = hasCustomDate,
                    showCustomDate = showCustomDate,
                    onSelectBucket = { next ->
                        showCustomDate = false
                        onFilterChange(filter.copy(durationBucket = next, startDate = null, endDate = null))
                    },
                    onToggleCustomDate = { showCustomDate = !showCustomDate }
                )
                AnimatedVisibility(
                    visible = showCustomDate,
                    enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InlineCapsuleInput(
                            value = startDateInput,
                            placeholder = "起 YYYY-MM-DD",
                            onValueChange = { startDateInput = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                            modifier = Modifier.weight(1f)
                        )
                        Text("~", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        InlineCapsuleInput(
                            value = endDateInput,
                            placeholder = "止 $todayIso",
                            onValueChange = { endDateInput = it.filter { c -> c.isDigit() || c == '-' }.take(10) },
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val s = startDateInput.trim().takeIf { ISO_DATE_PATTERN.matches(it) }
                                val e = endDateInput.trim().takeIf { ISO_DATE_PATTERN.matches(it) }
                                onFilterChange(filter.copy(durationBucket = null, startDate = s, endDate = e))
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("应用", style = typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 右栏：图形化长宽比 + 分辨率/作品类别（沉静可取消胶囊） + AI/年龄（tertiary 强调胶囊） + 结果净化（原生 M3E Switch） + 匹配/工具/语种下拉。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SpecsAndSafetyColumn(
    filter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    onFilterChange: (ShaftSearchFilterV3) -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentOptions = remember {
        listOf(
            IllustContentType.IllustAndUgoira to "插画+动图",
            IllustContentType.Illust to "仅插画",
            IllustContentType.Ugoira to "仅动图",
            IllustContentType.Manga to "仅漫画",
        )
    }
    val resolutionOptions = remember {
        listOf(
            ResolutionBucket.Above3000 to "≥ 3000px",
            ResolutionBucket.Between1000And2999 to "1k~3k",
            ResolutionBucket.Below1000 to "≤ 999px",
        )
    }
    val targetOptions = remember {
        ShaftSearchTarget.forIllust().map { it.apiValue to it.displayName }
    }
    val toolOptions = remember(searchOptions) {
        val list = searchOptions?.illust?.tool?.options.orEmpty().ifEmpty { FALLBACK_TOOLS }
        listOf<Pair<String?, String>>(null to "不限") + list.map { it to it }
    }
    val langOptions = remember(searchOptions) {
        val list = searchOptions?.illust?.lang?.options.orEmpty().ifEmpty { FALLBACK_LANGS }
        listOf<Pair<String?, String>>(null to "不限") + list.map { it.code to it.name }
    }
    val currentLangLabel = remember(filter.lang, langOptions) {
        filter.lang?.let { code -> langOptions.firstOrNull { it.first == code }?.second ?: code } ?: "不限"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // 段 1：图形化长宽比 + 分辨率
        Surface(
            shape = TomatoShapeDefaults.topListItemShape,
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterGroupHeader(
                    title = "画幅与清晰度",
                    activeValue = listOfNotNull(filter.ratioPattern?.displayName, filter.resolutionBucket?.displayName)
                        .joinToString(" · ")
                        .ifEmpty { null }
                )
                AspectRatioGeometrySelector(
                    selected = filter.ratioPattern,
                    onSelect = { onFilterChange(filter.copy(ratioPattern = it)) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    resolutionOptions.forEach { (bucket, label) ->
                        val isSelected = filter.resolutionBucket == bucket
                        QuietSelectablePill(
                            label = label,
                            selected = isSelected,
                            onClick = {
                                onFilterChange(filter.copy(resolutionBucket = if (isSelected) null else bucket))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 段 2：作品类别 + AI / 年龄分级（未选均沉静，选中才亮起）
        Surface(
            shape = TomatoShapeDefaults.middleListItemShape,
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterGroupHeader(
                    title = "作品类别",
                    activeValue = filter.contentType
                        .takeIf { it != IllustContentType.IllustAndMangaAndUgoira }
                        ?.displayName
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    contentOptions.forEach { (ct, label) ->
                        val isSelected = filter.contentType == ct
                        QuietSelectablePill(
                            label = label,
                            selected = isSelected,
                            onClick = {
                                onFilterChange(
                                    filter.copy(
                                        contentType = if (isSelected) IllustContentType.IllustAndMangaAndUgoira else ct
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

                FilterGroupHeader(
                    title = "内容分级与 AI",
                    activeValue = listOfNotNull(
                        filter.aiMode.takeIf { it != ShaftAiMode.All }?.displayName,
                        filter.r18Mode.takeIf { it != ShaftR18Mode.All }?.displayName,
                    ).joinToString(" · ").ifEmpty { null },
                    useTertiary = true
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    QuietSelectablePill(
                        label = "屏蔽 AI",
                        selected = filter.aiMode == ShaftAiMode.ExcludeAi,
                        useTertiary = true,
                        onClick = {
                            onFilterChange(
                                filter.copy(
                                    aiMode = if (filter.aiMode == ShaftAiMode.ExcludeAi) ShaftAiMode.All else ShaftAiMode.ExcludeAi
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuietSelectablePill(
                        label = "仅看 AI",
                        selected = filter.aiMode == ShaftAiMode.OnlyAi,
                        useTertiary = true,
                        onClick = {
                            onFilterChange(
                                filter.copy(
                                    aiMode = if (filter.aiMode == ShaftAiMode.OnlyAi) ShaftAiMode.All else ShaftAiMode.OnlyAi
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuietSelectablePill(
                        label = "全年龄",
                        selected = filter.r18Mode == ShaftR18Mode.SafeOnly,
                        useTertiary = true,
                        onClick = {
                            onFilterChange(
                                filter.copy(
                                    r18Mode = if (filter.r18Mode == ShaftR18Mode.SafeOnly) ShaftR18Mode.All else ShaftR18Mode.SafeOnly
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuietSelectablePill(
                        label = "仅 R-18",
                        selected = filter.r18Mode == ShaftR18Mode.R18Only,
                        useTertiary = true,
                        onClick = {
                            onFilterChange(
                                filter.copy(
                                    r18Mode = if (filter.r18Mode == ShaftR18Mode.R18Only) ShaftR18Mode.All else ShaftR18Mode.R18Only
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 段 3：结果净化（原生 M3E Switch） + 匹配目标 / 绘画工具 / 语种下拉
        Surface(
            shape = TomatoShapeDefaults.bottomListItemShape,
            color = colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExpressiveSwitchItem(
                    title = "过滤已收藏作品",
                    subtitle = "隐藏你已加入收藏夹的插画",
                    checked = filter.bookmarkFilter,
                    onCheckedChange = { onFilterChange(filter.copy(bookmarkFilter = it)) }
                )
                ExpressiveSwitchItem(
                    title = "屏蔽疑似违规作品",
                    subtitle = "由服务端剔除可能妨碍搜索的作品",
                    checked = !filter.includePotentialViolationWorks,
                    onCheckedChange = { onFilterChange(filter.copy(includePotentialViolationWorks = !it)) }
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpressiveDropdownPill(
                        label = "匹配",
                        valueText = when (filter.searchTarget) {
                            ShaftSearchTarget.PartialMatchForTags -> "默认"
                            ShaftSearchTarget.ExactMatchForTags -> "完全"
                            else -> "标题"
                        },
                        isActive = filter.searchTarget != ShaftSearchTarget.PartialMatchForTags,
                        options = targetOptions,
                        onSelect = { apiVal ->
                            val next = ShaftSearchTarget.forIllust().firstOrNull { it.apiValue == apiVal }
                                ?: ShaftSearchTarget.PartialMatchForTags
                            onFilterChange(filter.copy(searchTarget = next))
                        },
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveDropdownPill(
                        label = "工具",
                        valueText = filter.tool ?: "不限",
                        isActive = filter.tool != null,
                        options = toolOptions,
                        onSelect = { onFilterChange(filter.copy(tool = it)) },
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveDropdownPill(
                        label = "语种",
                        valueText = currentLangLabel,
                        isActive = filter.lang != null,
                        options = langOptions,
                        onSelect = { onFilterChange(filter.copy(lang = it)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
