package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.pixivPublicationDay
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.query_stats
import kotlin.math.roundToInt

internal fun rankDate(ms: Long?): String = ms?.let { pixivPublicationDay(it).toString() } ?: "—"

internal fun rankShortDate(ms: Long?): String =
    ms?.let { pixivPublicationDay(it).toString().removePrefix("${pixivPublicationDay(currentTimeMillis()).year}-") } ?: "—"

internal fun formatCompactMetric(value: Long?): String {
    if (value == null) return "—"
    return when {
        value >= 100_000L -> "${(value / 1_000L)}k"
        value >= 10_000L -> "${(value / 100L) / 10.0}k"
        value >= 1_000L -> "${(value / 100L) / 10.0}k"
        else -> value.toString()
    }
}

internal fun CollectedPresetWork.toIllustSummary(): IllustSummaryDto = IllustSummaryDto(
    id = id,
    title = title,
    authorId = authorId,
    authorName = author,
    width = width,
    height = height,
    pageCount = pageCount.coerceAtLeast(1),
    totalBookmarks = bookmarks?.toInt() ?: 0,
    totalViews = views?.toInt() ?: 0,
    isBookmarked = isBookmarked,
    isAi = aiType == 2,
    isR18 = restriction > 0,
    tags = tags,
    previewUrl = thumb,
    type = type,
    authorAvatarUrl = authorAvatarUrl,
    createDate = publishedDay.orEmpty()
)

private val PresetRunStatus.label: String get() = when (this) {
    PresetRunStatus.QUEUED -> "排队中"
    PresetRunStatus.DISCOVERING -> "发现作品中"
    PresetRunStatus.UPDATING -> "更新热度中"
    PresetRunStatus.PAUSED -> "已暂停"
    PresetRunStatus.PARTIAL -> "部分完成"
    PresetRunStatus.COMPLETED -> "已同步"
    PresetRunStatus.FAILED -> "采集失败"
    PresetRunStatus.CANCELLED -> "已取消"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PresetRankingSummary(
    title: String,
    archived: Boolean,
    totals: PresetRankTotals?,
    run: PresetCollectionRun?,
    busy: Boolean,
    error: String?,
    primaryLabel: String = "立即更新",
    canControl: Boolean = false,
    hasVersions: Boolean = false,
    hasRows: Boolean = false,
    onPrimaryAction: () -> Unit = {},
    onPause: () -> Unit = {},
    onCancel: () -> Unit = {},
    onOpenBackfill: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenVersions: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    onExportJson: () -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val running = busy || run?.status in setOf(PresetRunStatus.DISCOVERING, PresetRunStatus.UPDATING)

    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            style = typography.titleMediumEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (archived) {
                            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                Text(
                                    text = "已归档",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        } else if (running && run != null) {
                            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                                Text(
                                    text = "${run.status.label} · ${run.pages}页",
                                    style = typography.labelSmall,
                                    color = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val statsLine = buildList {
                        totals?.let { t ->
                            add("${t.count} 篇")
                            t.medianBookmarks?.let { add("中位 ${it.roundToInt()}") }
                            if (t.totalViews > 0) add("总览 ${formatCompactMetric(t.totalViews)}")
                            if (t.count > t.measured) add("待测 ${t.count - t.measured}")
                            if (t.lastObservedAt != null) add("${rankShortDate(t.lastObservedAt)} 更新")
                        }
                    }.joinToString(" · ")
                    if (statsLine.isNotEmpty()) {
                        Text(
                            text = statsLine,
                            style = typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!archived) {
                    if (running) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (run?.status != PresetRunStatus.PAUSED) {
                                FilledTonalButton(
                                    onClick = onPause,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp)
                                ) { Text("暂停", style = typography.labelMedium) }
                            }
                            TextButton(
                                onClick = onCancel,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) { Text("取消", style = typography.labelMedium) }
                        }
                    } else {
                        Button(
                            enabled = !busy,
                            onClick = onPrimaryAction,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(primaryLabel, style = typography.labelLarge, maxLines = 1)
                        }
                    }
                }

                if (!archived || hasVersions || hasRows) {
                    Box {
                        FilledTonalIconButton(
                            onClick = { menuExpanded = true },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.menu),
                                contentDescription = "更多操作",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            shape = shapes.large,
                            containerColor = colorScheme.surfaceContainerHigh
                        ) {
                            if (!archived) {
                                DropdownMenuItem(
                                    text = { Text("自定义采集范围（可不限时间）") },
                                    enabled = !busy,
                                    onClick = { menuExpanded = false; onOpenBackfill() }
                                )
                                DropdownMenuItem(
                                    text = { Text("采集与刷新设置") },
                                    onClick = { menuExpanded = false; onOpenSettings() }
                                )
                            }
                            if (hasRows) {
                                DropdownMenuItem(
                                    text = { Text("复制排行榜 CSV") },
                                    onClick = { menuExpanded = false; onExportCsv() }
                                )
                                DropdownMenuItem(
                                    text = { Text("复制排行榜 JSON") },
                                    onClick = { menuExpanded = false; onExportJson() }
                                )
                            }
                            if (hasVersions) {
                                DropdownMenuItem(
                                    text = { Text("历史版本") },
                                    onClick = { menuExpanded = false; onOpenVersions() }
                                )
                            }
                            if (canControl && !running) {
                                DropdownMenuItem(
                                    text = { Text("取消中断任务", color = colorScheme.error) },
                                    onClick = { menuExpanded = false; onCancel() }
                                )
                            }
                        }
                    }
                }
            }

            if (running) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .semantics { contentDescription = "采集正在运行" }
                )
            }

            val notice = when {
                error != null -> error to true
                run?.reason == "coverage_incomplete" -> "部分日期触及 Pixiv 搜索深度上限，可缩小区间补采" to false
                run?.reason == "check_account" -> "账号状态异常，请重新登录后继续" to true
                run?.reason == "rate_limit" -> "触发限流，已保存断点等待重试" to false
                run?.reason in setOf("page_budget", "detail_budget", "detail_retry") -> "已保存进度断点，点击继续采集即可完成余下作品" to false
                else -> null
            }
            if (notice != null) {
                Text(
                    text = notice.first,
                    style = typography.labelSmall,
                    color = if (notice.second) colorScheme.error else colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private val sortLabels = listOf(
    PresetRankSort.BOOKMARKS to "收藏",
    PresetRankSort.VIEWS to "浏览",
    PresetRankSort.RATE to "收藏率",
    PresetRankSort.PUBLISHED to "最新",
    PresetRankSort.BOOKMARK_GROWTH to "收藏增速",
    PresetRankSort.VIEW_GROWTH to "浏览增速",
    PresetRankSort.FORMULA to "自定义"
)

private enum class RankTimelinePreset(val label: String, val days: Int?) {
    ALL("全部", null),
    DAY("24h", 1),
    WEEK("1周", 7),
    MONTH("1月", 30),
    HALF_YEAR("半年", 180),
    YEAR("1年", 365)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PresetRankingFilters(
    query: PresetRankQuery,
    change: (PresetRankQuery) -> Unit,
    dates: () -> Unit,
    formula: () -> Unit,
    secondaryFilterCount: Int = 0,
    onOpenSecondaryFilter: (() -> Unit)? = null,
    layoutSwitcher: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val today = remember { pixivPublicationDay(currentTimeMillis()) }
    val hasEpochRange = query.fromEpochMs != null || query.toEpochMs != null
    val matchedPreset = remember(query.fromDay, query.toDay, hasEpochRange, today) {
        when {
            hasEpochRange -> null
            query.fromDay == null && query.toDay == null -> RankTimelinePreset.ALL
            query.toDay == today.toString() -> RankTimelinePreset.entries.firstOrNull { preset ->
                preset.days != null && query.fromDay == LocalDate.fromEpochDays(today.toEpochDays() - (preset.days - 1)).toString()
            }
            else -> null
        }
    }
    val hasCustomDate = (hasEpochRange || query.fromDay != null || query.toDay != null) && matchedPreset == null
    val customRangeLabel = remember(query.fromDay, query.toDay, query.fromEpochMs, query.toEpochMs, today) {
        when {
            hasEpochRange -> {
                val s = query.fromEpochMs?.let { ExpressiveDateTime.fromEpochMillis(it).toIsoDateTime().removePrefix("${today.year}-") } ?: "起"
                val e = query.toEpochMs?.let { ExpressiveDateTime.fromEpochMillis(it).toIsoDateTime().removePrefix("${today.year}-") } ?: "今"
                "$s~$e"
            }
            hasCustomDate -> "${query.fromDay?.removePrefix("${today.year}-") ?: "起"}~${query.toDay?.removePrefix("${today.year}-") ?: "今"}"
            else -> "时间范围"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 排序胶囊条 + 现有瀑布流/信息流切换器 + 结果二次筛选入口
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            layoutSwitcher?.invoke()
            if (onOpenSecondaryFilter != null) {
                val active = secondaryFilterCount > 0
                Surface(
                    shape = CircleShape,
                    color = if (active) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    border = if (active) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptic.performSegmentTick()
                            onOpenSecondaryFilter()
                        }
                ) {
                    Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (active) "二次筛选 ($secondaryFilterCount)" else "二次筛选",
                            style = typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                sortLabels.forEach { (sort, label) ->
                    val selected = query.sort == sort
                    val bg by animateColorAsState(
                        targetValue = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "rank_sort_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                        animationSpec = motion.fastEffectsSpec(),
                        label = "rank_sort_fg"
                    )
                    val radius by animateDpAsState(
                        targetValue = if (selected) 16.dp else 10.dp,
                        animationSpec = motion.defaultSpatialSpec(),
                        label = "rank_sort_radius"
                    )
                    val shape = RoundedCornerShape(radius)
                    Surface(
                        shape = shape,
                        color = bg,
                        border = if (selected) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.5f)) else null,
                        modifier = Modifier
                            .height(30.dp)
                            .clip(shape)
                            .clickable {
                                haptic.performSegmentTick()
                                if (sort == PresetRankSort.FORMULA && selected) formula()
                                else change(query.copy(sort = sort))
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                maxLines = 1
                            )
                        }
                    }
                }
                if (query.sort == PresetRankSort.FORMULA) {
                    AssistChip(onClick = formula, label = { Text("调权重", style = typography.labelSmall) }, shape = CircleShape)
                }
            }
        }

        // 增速窗口快捷切换（仅在增速排序下展开）
        AnimatedVisibility(
            visible = query.sort == PresetRankSort.BOOKMARK_GROWTH || query.sort == PresetRankSort.VIEW_GROWTH,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("对比周期", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                listOf(1L to "24 小时", 7L to "7 天", 30L to "30 天").forEach { (days, label) ->
                    val active = query.periodMs == days * 86_400_000L
                    FilterChip(
                        selected = active,
                        onClick = { change(query.copy(periodMs = days * 86_400_000L)) },
                        label = { Text(label, style = typography.labelSmall) },
                        shape = CircleShape
                    )
                }
            }
        }

        // 参考搜索页 DurationTimelineTrack 的 Expressive 里程碑时间轴条，右侧按钮打开统一 Expressive 日期时间范围选择器
        PresetRankingTimelineTrack(
            selected = matchedPreset,
            hasCustomDate = hasCustomDate,
            showCustomDate = hasCustomDate,
            customLabel = customRangeLabel,
            onSelectPreset = { preset ->
                if (preset.days == null) {
                    change(query.copy(fromDay = null, toDay = null, fromEpochMs = null, toEpochMs = null))
                } else {
                    val start = LocalDate.fromEpochDays(today.toEpochDays() - (preset.days - 1)).toString()
                    change(query.copy(fromDay = start, toDay = today.toString(), fromEpochMs = null, toEpochMs = null))
                }
            },
            onToggleCustom = dates
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PresetRankingTimelineTrack(
    selected: RankTimelinePreset?,
    hasCustomDate: Boolean,
    showCustomDate: Boolean,
    customLabel: String,
    onSelectPreset: (RankTimelinePreset) -> Unit,
    onToggleCustom: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.weight(1f).height(30.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceContainerHighest)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RankTimelinePreset.entries.forEach { preset ->
                    val isSelected = selected == preset
                    val isAllDefault = isSelected && preset == RankTimelinePreset.ALL
                    val bg by animateColorAsState(
                        targetValue = when {
                            isAllDefault -> colorScheme.secondaryContainer
                            isSelected -> colorScheme.primary
                            else -> colorScheme.surfaceContainerHigh
                        },
                        animationSpec = motion.fastEffectsSpec(),
                        label = "rank_tl_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = when {
                            isAllDefault -> colorScheme.onSecondaryContainer
                            isSelected -> colorScheme.onPrimary
                            else -> colorScheme.onSurfaceVariant
                        },
                        animationSpec = motion.fastEffectsSpec(),
                        label = "rank_tl_fg"
                    )
                    val radius by animateDpAsState(
                        targetValue = if (isSelected) 15.dp else 9.dp,
                        animationSpec = motion.defaultSpatialSpec(),
                        label = "rank_tl_radius"
                    )
                    Surface(
                        shape = RoundedCornerShape(radius),
                        color = bg,
                        modifier = Modifier
                            .height(26.dp)
                            .clip(RoundedCornerShape(radius))
                            .clickable {
                                haptic.performSegmentTick()
                                onSelectPreset(preset)
                            }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = preset.label,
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
        Surface(
            shape = CircleShape,
            color = when {
                hasCustomDate -> colorScheme.primaryContainer
                showCustomDate -> colorScheme.secondaryContainer
                else -> colorScheme.surfaceContainerHigh
            },
            modifier = Modifier
                .height(26.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performSegmentTick()
                    onToggleCustom()
                }
        ) {
            Box(modifier = Modifier.padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = customLabel,
                    style = typography.labelSmall,
                    fontWeight = if (hasCustomDate || showCustomDate) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (hasCustomDate) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RankCapsuleInput(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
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

/**
 * 复用现有瀑布流/信息流卡片之上的「排名特殊展示」叠层：
 * Top 3 采用高对比 Expressive 徽标，点击徽标可查看该作品的热度快照与增长曲线。
 */
@Composable
internal fun PresetRankBadgeOverlay(
    rank: Int,
    row: PresetRankRow,
    sort: PresetRankSort,
    onInspectMetrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeBg = when (rank) {
        1 -> colorScheme.primary
        2 -> colorScheme.secondaryContainer
        3 -> colorScheme.tertiaryContainer
        else -> Color.Black.copy(alpha = 0.66f)
    }
    val badgeFg = when (rank) {
        1 -> colorScheme.onPrimary
        2 -> colorScheme.onSecondaryContainer
        3 -> colorScheme.onTertiaryContainer
        else -> Color.White
    }
    val metricText = remember(row, sort) {
        when (sort) {
            PresetRankSort.BOOKMARKS -> formatCompactMetric(row.work.bookmarks)
            PresetRankSort.VIEWS -> "${formatCompactMetric(row.work.views)} 览"
            PresetRankSort.RATE -> row.score?.let { "${(it * 10).roundToInt() / 10.0}%" } ?: "—"
            PresetRankSort.BOOKMARK_GROWTH, PresetRankSort.VIEW_GROWTH -> row.score?.let { "+${formatCompactMetric(it.toLong())}" } ?: "—"
            PresetRankSort.PUBLISHED -> row.work.publishedDay?.takeLast(5) ?: "—"
            PresetRankSort.FORMULA -> row.score?.let { formatCompactMetric(it.roundToLongOrNull()) } ?: "—"
        }
    }

    Surface(
        shape = CircleShape,
        color = badgeBg,
        shadowElevation = if (rank <= 3) 3.dp else 0.dp,
        border = if (rank == 1) BorderStroke(1.dp, colorScheme.onPrimary.copy(alpha = 0.28f)) else null,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onInspectMetrics)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "#$rank",
                style = typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeFg
            )
            Text(
                text = "· $metricText",
                style = typography.labelSmall,
                color = badgeFg.copy(alpha = 0.92f),
                maxLines = 1
            )
            Icon(
                painterResource(Res.drawable.query_stats),
                contentDescription = "查看热度快照",
                tint = badgeFg.copy(alpha = 0.85f),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

private fun Double.roundToLongOrNull(): Long? = if (isNaN() || isInfinite()) null else kotlin.math.round(this).toLong()

@Composable
internal fun PresetRankingFormulaDialog(initial: PresetRankWeights, close: () -> Unit, apply: (PresetRankWeights) -> Unit) {
    var weights by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = close,
        shape = shapes.extraLargeIncreased,
        title = { Text("自定义热度公式") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "均衡" to PresetRankWeights(1.0, 0.01, 100.0),
                        "收藏" to PresetRankWeights(1.0, 0.0, 0.0),
                        "曝光" to PresetRankWeights(0.0, 1.0, 0.0),
                        "转化" to PresetRankWeights(0.0, 0.0, 100.0)
                    ).forEach { (label, preset) ->
                        FilledTonalButton(
                            onClick = { weights = preset },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) { Text(label, style = typography.labelSmall) }
                    }
                }
                RankingWeight("收藏", weights.bookmarks, 10f) { weights = weights.copy(bookmarks = it) }
                RankingWeight("浏览", weights.views, 1f) { weights = weights.copy(views = it) }
                RankingWeight("收藏率百分点", weights.rate, 100f) { weights = weights.copy(rate = it) }
            }
        },
        confirmButton = { Button(onClick = { apply(weights) }, shape = CircleShape) { Text("应用") } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } }
    )
}

@Composable
private fun RankingWeight(name: String, value: Double, max: Float, change: (Double) -> Unit) {
    Text("$name × ${(value * 100).roundToInt() / 100.0}", style = typography.labelMedium)
    Slider(
        value.toFloat().coerceIn(0f, max),
        { change(it.toDouble()) },
        valueRange = 0f..max,
        modifier = Modifier.semantics { contentDescription = "$name 权重" }
    )
}

@Composable
internal fun PresetWorkHistoryDialog(
    row: PresetRankRow,
    samples: List<PresetWorkSample>,
    onOpenDetail: (() -> Unit)? = null,
    close: () -> Unit
) {
    var views by remember(row.work.id) { mutableStateOf(false) }
    val bookmarkCount = row.work.bookmarks
    val viewCount = row.work.views
    val rate = if (bookmarkCount != null && viewCount != null && viewCount > 0) {
        "${((bookmarkCount * 1000.0) / viewCount).roundToInt() / 10.0}%"
    } else "—"

    AlertDialog(
        onDismissRequest = close,
        shape = shapes.extraLargeIncreased,
        title = { Text(row.work.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = shapes.large, color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "收藏 ${row.work.bookmarks ?: "—"} · 浏览 ${row.work.views ?: "—"} · 收藏率 $rate",
                            style = typography.labelLarge,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "${row.work.author} · 发布 ${row.work.publishedDay ?: "—"} · 采样 ${rankDate(row.observedAt)}",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (samples.size >= 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!views, { views = false }, label = { Text("收藏趋势") }, shape = CircleShape)
                        FilterChip(views, { views = true }, label = { Text("浏览趋势") }, shape = CircleShape)
                    }
                    val line = colorScheme.primary
                    val min = samples.minOf { if (views) it.views else it.bookmarks }
                    val max = samples.maxOf { if (views) it.views else it.bookmarks }
                    val span = (max - min).coerceAtLeast(1).toFloat()
                    val first = samples.first().capturedAt
                    val time = (samples.last().capturedAt - first).coerceAtLeast(1)
                    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = "${samples.size} 次采样，范围 $min 至 $max" }) {
                        fun point(s: PresetWorkSample) = Offset(
                            (s.capturedAt - first).toFloat() / time * size.width,
                            size.height * (1 - ((if (views) s.views else s.bookmarks) - min) / span)
                        )
                        samples.zipWithNext().forEach { (a, b) -> drawLine(line, point(a), point(b), strokeWidth = 2.5.dp.toPx()) }
                    }
                    Text(
                        text = "${rankDate(first)} 至 ${rankDate(samples.last().capturedAt)} · ${samples.size} 次快照 ($min–$max)",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "已记录当前快照，下次更新后会自动绘制热度增长曲线。",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (onOpenDetail != null) {
                Button(onClick = { close(); onOpenDetail() }, shape = CircleShape) { Text("查看作品") }
            } else {
                TextButton(onClick = close) { Text("关闭") }
            }
        },
        dismissButton = if (onOpenDetail != null) ({ TextButton(onClick = close) { Text("关闭") } }) else null
    )
}
