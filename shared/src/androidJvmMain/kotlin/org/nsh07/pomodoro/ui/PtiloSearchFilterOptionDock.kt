package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.switchColors
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import kotlin.math.roundToInt

internal fun FilterDimension.isSecondaryGroup(): Boolean = when (this) {
    FilterDimension.CONTENT_TYPE,
    FilterDimension.AI_MODE,
    FilterDimension.R18_MODE,
    FilterDimension.RATIO,
    FilterDimension.RESOLUTION,
    FilterDimension.TOOL,
    FilterDimension.LANG,
    FilterDimension.BOOKMARKED,
    FilterDimension.POTENTIAL_VIOLATIONS -> true
    else -> false
}

internal val FALLBACK_TOOLS = listOf("CLIP STUDIO PAINT", "Photoshop", "SAI", "Procreate", "ibisPaint")
internal val FALLBACK_LANGS = listOf(
    ShaftLangOption("ja", "日本語"),
    ShaftLangOption("zh", "简体中文"),
    ShaftLangOption("zh_tw", "繁體中文"),
    ShaftLangOption("en", "English"),
    ShaftLangOption("ko", "한국어"),
)

internal data class ActiveFilterBadge(
    val label: String,
    val tertiary: Boolean = false,
    val onClear: () -> Unit,
)

internal fun collectActiveFilterBadges(
    filter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    onFilterChange: (ShaftSearchFilterV3) -> Unit,
): List<ActiveFilterBadge> = buildList {
    if (ShaftSortType.sanitize(filter.sort) != ShaftSortType.POPULAR_DESC) {
        add(ActiveFilterBadge("排序 · ${searchSortLabel(filter.sort, isPremium)}") {
            onFilterChange(filter.copy(sort = ShaftSortType.POPULAR_DESC))
        })
    }
    if (filter.searchTarget != ShaftSearchTarget.PartialMatchForTags) {
        add(ActiveFilterBadge(filter.searchTarget.displayName) {
            onFilterChange(filter.copy(searchTarget = ShaftSearchTarget.PartialMatchForTags))
        })
    }
    if (filter.keywordUsersBucket != KeywordUsersBucket.None) {
        add(ActiveFilterBadge(filter.keywordUsersBucket.displayLabel()) {
            onFilterChange(filter.copy(keywordUsersBucket = KeywordUsersBucket.None))
        })
    }
    filter.bookmarkRange?.let { range ->
        add(ActiveFilterBadge("收藏 ${range.displayLabel()}") {
            onFilterChange(filter.copy(bookmarkRange = null))
        })
    }
    if (filterDimensionActive(filter, FilterDimension.DURATION)) {
        add(ActiveFilterBadge("时间 · ${filterDimensionSummary(filter, FilterDimension.DURATION)}") {
            onFilterChange(clearFilterDimension(filter, FilterDimension.DURATION))
        })
    }
    if (filter.contentType != IllustContentType.IllustAndMangaAndUgoira) {
        add(ActiveFilterBadge(filter.contentType.displayName) {
            onFilterChange(filter.copy(contentType = IllustContentType.IllustAndMangaAndUgoira))
        })
    }
    if (filter.aiMode != ShaftAiMode.All) {
        add(ActiveFilterBadge(filter.aiMode.displayName, tertiary = true) {
            onFilterChange(filter.copy(aiMode = ShaftAiMode.All))
        })
    }
    if (filter.r18Mode != ShaftR18Mode.All) {
        add(ActiveFilterBadge(filter.r18Mode.displayName, tertiary = true) {
            onFilterChange(filter.copy(r18Mode = ShaftR18Mode.All))
        })
    }
    filter.ratioPattern?.let { rp ->
        add(ActiveFilterBadge(rp.displayName) {
            onFilterChange(filter.copy(ratioPattern = null))
        })
    }
    filter.resolutionBucket?.let { rb ->
        add(ActiveFilterBadge(rb.displayName) {
            onFilterChange(filter.copy(resolutionBucket = null))
        })
    }
    filter.tool?.let { t ->
        add(ActiveFilterBadge("工具 · $t") {
            onFilterChange(filter.copy(tool = null))
        })
    }
    filter.lang?.let { code ->
        val langName = searchOptions?.illust?.lang?.options?.firstOrNull { it.code == code }?.name ?: code
        add(ActiveFilterBadge("语种 · $langName") {
            onFilterChange(filter.copy(lang = null))
        })
    }
    if (filter.bookmarkFilter) {
        add(ActiveFilterBadge("过滤已收藏", tertiary = true) {
            onFilterChange(filter.copy(bookmarkFilter = false))
        })
    }
    if (!filter.includePotentialViolationWorks) {
        add(ActiveFilterBadge("屏蔽疑似违规", tertiary = true) {
            onFilterChange(filter.copy(includePotentialViolationWorks = true))
        })
    }
}

/**
 * 顶部「当前生效条件」焦点带：仅当有非默认筛选生效时亮起，一眼扫清全部生效项。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ActiveFilterHeroRibbon(
    badges: List<ActiveFilterBadge>,
    isCompact: Boolean,
) {
    val motion = motionScheme
    AnimatedVisibility(
        visible = badges.isNotEmpty(),
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
    ) {
        Surface(
            shape = shapes.large,
            color = colorScheme.secondaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 10.dp else 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                badges.forEach { badge ->
                    val bg = if (badge.tertiary) colorScheme.tertiaryContainer else colorScheme.primaryContainer
                    val fg = if (badge.tertiary) colorScheme.onTertiaryContainer else colorScheme.onPrimaryContainer
                    Surface(shape = CircleShape, color = bg) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = badge.label,
                                style = typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = fg,
                                maxLines = 1
                            )
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清除 ${badge.label}",
                                tint = fg.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = badge.onClear)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 分区标题行：未生效时保持沉静，一旦生效亮起语义圆点与当前值提示。
 */
@Composable
internal fun FilterGroupHeader(
    title: String,
    activeValue: String? = null,
    useTertiary: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val accent = if (useTertiary) colorScheme.tertiary else colorScheme.primary
    val isActive = activeValue != null
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Text(
                text = title,
                style = typography.labelMedium,
                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isActive) colorScheme.onSurface else colorScheme.onSurfaceVariant
            )
            if (activeValue != null) {
                Text(
                    text = activeValue,
                    style = typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * 1. Expressive 离散步进滑块（专用于 `users入り` 有序数值门槛，彻底告别 9 个挤在一起的小标签）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UsersIriExpressiveSlider(
    selected: KeywordUsersBucket,
    onSelect: (KeywordUsersBucket) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val buckets = KeywordUsersBucket.entries
    val currentIndex = buckets.indexOf(selected).coerceAtLeast(0)
    val isActive = selected != KeywordUsersBucket.None
    val tickLabels = listOf(0 to "不限", 2 to "1k", 4 to "5k", 6 to "10k", 8 to "50k", 9 to "100k")

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        FilterGroupHeader(
            title = "users入り 热度门槛",
            activeValue = if (isActive) selected.displayLabel() else null,
            trailing = {
                if (isActive) {
                    Text(
                        text = "清除",
                        style = typography.labelSmall,
                        color = colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelect(KeywordUsersBucket.None) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                } else {
                    Text(
                        text = "非会员可用",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                }
            }
        )
        Slider(
            value = currentIndex.toFloat(),
            onValueChange = { raw ->
                val idx = raw.roundToInt().coerceIn(0, buckets.lastIndex)
                if (idx != currentIndex) {
                    haptic.performSegmentTick()
                    onSelect(buckets[idx])
                }
            },
            valueRange = 0f..buckets.lastIndex.toFloat(),
            steps = buckets.size - 2,
            colors = SliderDefaults.colors(
                thumbColor = if (isActive) colorScheme.primary else colorScheme.outline,
                activeTrackColor = if (isActive) colorScheme.primary else colorScheme.surfaceContainerHighest,
                inactiveTrackColor = colorScheme.surfaceContainerHighest,
                activeTickColor = colorScheme.onPrimary.copy(alpha = 0.55f),
                inactiveTickColor = colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            tickLabels.forEach { (idx, text) ->
                val isTickActive = currentIndex == idx && isActive
                Text(
                    text = text,
                    style = typography.labelSmall,
                    fontWeight = if (isTickActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isTickActive) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            haptic.performSegmentTick()
                            onSelect(buckets[idx])
                        }
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

/**
 * 2. Expressive 时间轴里程碑轨道（专用于投稿时间：24h — 1周 — 1月 — 半年 — 1年 + 指定日期）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DurationTimelineTrack(
    selectedBucket: DurationBucket?,
    hasCustomDate: Boolean,
    showCustomDate: Boolean,
    onSelectBucket: (DurationBucket?) -> Unit,
    onToggleCustomDate: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val milestones = remember {
        listOf(
            DurationBucket.Last24Hours to "24h",
            DurationBucket.LastWeek to "1周",
            DurationBucket.LastMonth to "1月",
            DurationBucket.LastHalfYear to "半年",
            DurationBucket.LastYear to "1年",
        )
    }
    val selectedIdx = milestones.indexOfFirst { it.first == selectedBucket }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.weight(1f).height(34.dp),
            contentAlignment = Alignment.Center
        ) {
            // 背景连续时间轨
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceContainerHighest)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                milestones.forEachIndexed { idx, (bucket, label) ->
                    val isSelected = idx == selectedIdx
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "timeline_node_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "timeline_node_fg"
                    )
                    val radius by animateDpAsState(
                        targetValue = if (isSelected) 16.dp else 10.dp,
                        animationSpec = motion.defaultSpatialSpec(),
                        label = "timeline_node_radius"
                    )
                    Surface(
                        shape = RoundedCornerShape(radius),
                        color = bg,
                        modifier = Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(radius))
                            .clickable {
                                haptic.performSegmentTick()
                                onSelectBucket(if (isSelected) null else bucket)
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = fg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 右侧独立「指定日期」胶囊开关
        val customActive = hasCustomDate || showCustomDate
        Surface(
            shape = CircleShape,
            color = if (hasCustomDate) colorScheme.primaryContainer
            else if (showCustomDate) colorScheme.secondaryContainer
            else colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .height(28.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performSegmentTick()
                    onToggleCustomDate()
                }
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (hasCustomDate) "已指定" else "指定",
                    style = typography.labelSmall,
                    fontWeight = if (customActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (hasCustomDate) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 3. Expressive 图形化长宽比选择器（真实横向/纵向/方形画框几何线框，再次点击即取消）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AspectRatioGeometrySelector(
    selected: RatioPattern?,
    onSelect: (RatioPattern?) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val specs = remember {
        listOf(
            Triple(RatioPattern.Landscape, "横图", 20.dp to 12.dp),
            Triple(RatioPattern.Portrait, "竖图", 12.dp to 18.dp),
            Triple(RatioPattern.Square, "方形", 15.dp to 15.dp),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        specs.forEach { (pattern, label, dims) ->
            val isSelected = selected == pattern
            val bg by animateColorAsState(
                targetValue = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
                animationSpec = motion.fastEffectsSpec(),
                label = "ratio_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                animationSpec = motion.fastEffectsSpec(),
                label = "ratio_fg"
            )
            val corner by animateDpAsState(
                targetValue = if (isSelected) 14.dp else 10.dp,
                animationSpec = motion.defaultSpatialSpec(),
                label = "ratio_corner"
            )
            val shape = RoundedCornerShape(corner)
            Surface(
                shape = shape,
                color = bg,
                border = if (isSelected) BorderStroke(1.2.dp, colorScheme.primary) else null,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(shape)
                    .clickable {
                        haptic.performSegmentTick()
                        onSelect(if (isSelected) null else pattern)
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
                ) {
                    RatioFrameGlyph(
                        width = dims.first,
                        height = dims.second,
                        active = isSelected,
                        tint = if (isSelected) colorScheme.primary else fg.copy(alpha = 0.72f)
                    )
                    Text(
                        text = label,
                        style = typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun RatioFrameGlyph(width: Dp, height: Dp, active: Boolean, tint: Color) {
    val frameShape = RoundedCornerShape(3.dp)
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .clip(frameShape)
            .background(if (active) tint.copy(alpha = 0.28f) else Color.Transparent)
            .border(width = 1.5.dp, color = tint, shape = frameShape)
    )
}

/**
 * 4. 沉静默认胶囊选择器（未选时全部沉静，绝不把「不限/全部」点成亮绿；再次点击已选项可取消）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuietSelectablePill(
    label: String,
    selected: Boolean,
    useTertiary: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val activeBg = if (useTertiary) colorScheme.tertiaryContainer else colorScheme.primaryContainer
    val activeFg = if (useTertiary) colorScheme.onTertiaryContainer else colorScheme.onPrimaryContainer
    val activeBorder = if (useTertiary) colorScheme.tertiary else colorScheme.primary

    val bg by animateColorAsState(
        targetValue = if (selected) activeBg else colorScheme.surfaceContainerHighest,
        animationSpec = motion.fastEffectsSpec(),
        label = "pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) activeFg else colorScheme.onSurfaceVariant,
        animationSpec = motion.fastEffectsSpec(),
        label = "pill_fg"
    )
    val radius by animateDpAsState(
        targetValue = if (selected) 16.dp else 9.dp,
        animationSpec = motion.defaultSpatialSpec(),
        label = "pill_radius"
    )
    val pillShape = RoundedCornerShape(radius)

    Surface(
        shape = pillShape,
        color = bg,
        border = if (selected) BorderStroke(1.dp, activeBorder.copy(alpha = 0.55f)) else null,
        modifier = modifier
            .height(30.dp)
            .clip(pillShape)
            .clickable {
                haptic.performSegmentTick()
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            if (selected) {
                Icon(
                    painterResource(Res.drawable.check),
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 5. 原生 Material 3 Expressive 开关行（带形变勾/叉滑块，专用于布尔净化开关）。
 */
@Composable
internal fun ExpressiveSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.medium)
            .clickable {
                haptic.performToggle(!checked)
                onCheckedChange(!checked)
            }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = typography.bodySmall,
                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                color = if (checked) colorScheme.tertiary else colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                haptic.performToggle(it)
                onCheckedChange(it)
            },
            thumbContent = {
                Icon(
                    painter = painterResource(if (checked) Res.drawable.check else Res.drawable.clear),
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            },
            colors = switchColors
        )
    }
}

/**
 * 6. 紧凑下拉选择胶囊（用于匹配目标、绘画工具、语种：默认沉静，非默认高亮）。
 */
@Composable
internal fun ExpressiveDropdownPill(
    label: String,
    valueText: String,
    isActive: Boolean,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val bg: Color = if (isActive) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
    val fg: Color = if (isActive) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant

    Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = bg,
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(CircleShape)
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$label · $valueText",
                    style = typography.labelSmall,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painterResource(Res.drawable.arrow_down),
                    contentDescription = null,
                    tint = fg.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = shapes.large,
            containerColor = colorScheme.surfaceContainerHigh
        ) {
            options.forEach { (key, display) ->
                val isCurrent = display == valueText
                DropdownMenuItem(
                    text = {
                        Text(
                            text = display,
                            style = typography.bodySmall,
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCurrent) colorScheme.primary else colorScheme.onSurface
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(key)
                    }
                )
            }
        }
    }
}

@Composable
internal fun InlineCapsuleInput(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest,
        modifier = modifier.height(30.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = typography.labelSmall.copy(color = colorScheme.onSurface),
                cursorBrush = SolidColor(colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
