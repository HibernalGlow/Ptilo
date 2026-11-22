package org.nsh07.pomodoro.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.widgets.WidgetSelectablePill
import org.nsh07.pomodoro.ui.widgets.WidgetTinyBadge
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetAccentRole
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetCardShell
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetDescriptor
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import org.ptilo.core.domain.statistics.ActivityMetricType
import org.ptilo.core.domain.statistics.StatisticsSnapshot
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.view_day

object StatsWidgetIds {
    const val VIEWS = "stats_views"
    const val BOOKMARKS = "stats_bookmarks"
    const val ARTISTS_TAGS = "stats_artists_tags"
    const val DOWNLOADS = "stats_downloads"
    const val TREND_CHART = "stats_trend_chart"
    const val HEATMAP = "stats_heatmap"
    const val TOP_TAGS = "stats_top_tags"
    const val SOURCE_FUNNEL = "stats_source_funnel"
}

val DEFAULT_STATS_WIDGET_PLACEMENTS: List<WidgetPlacement> = listOf(
    WidgetPlacement(StatsWidgetIds.VIEWS, cols = 1, rows = 1, visible = true),
    WidgetPlacement(StatsWidgetIds.BOOKMARKS, cols = 1, rows = 1, visible = true),
    WidgetPlacement(StatsWidgetIds.ARTISTS_TAGS, cols = 1, rows = 1, visible = true),
    WidgetPlacement(StatsWidgetIds.DOWNLOADS, cols = 1, rows = 1, visible = true),
    WidgetPlacement(StatsWidgetIds.TREND_CHART, cols = 2, rows = 2, visible = true),
    WidgetPlacement(StatsWidgetIds.HEATMAP, cols = 2, rows = 2, visible = true),
    WidgetPlacement(StatsWidgetIds.TOP_TAGS, cols = 2, rows = 2, visible = true),
    WidgetPlacement(StatsWidgetIds.SOURCE_FUNNEL, cols = 2, rows = 2, visible = true)
)

private val STATS_METRIC_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1
)

private val STATS_CHART_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2,
    WidgetSpan.EXPANDED_4X2
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun buildStatsWidgetDescriptors(
    snapshot: StatisticsSnapshot,
    onSearchTag: (String) -> Unit,
    onJumpTab: (Int) -> Unit
): Map<String, PtiloWidgetDescriptor> {
    val ov = snapshot.overview
    val dailyValues = snapshot.dailySeries.map { it.views }
    val dailyLabels = snapshot.dailySeries.map { it.dateIso.takeLast(5) }

    return mapOf(
        StatsWidgetIds.VIEWS to PtiloWidgetDescriptor(
            id = StatsWidgetIds.VIEWS,
            title = "浏览作品",
            subtitle = "独立 ${ov.uniqueWorksViewed} 件",
            defaultSpan = WidgetSpan.COMPACT_1X1,
            supportedSpans = STATS_METRIC_SPANS,
            accentRole = PtiloWidgetAccentRole.PRIMARY
        ) {
            StatsMetricWidget(
                scope = this,
                icon = Res.drawable.view_day,
                title = "浏览作品",
                value = ov.totalViews.toString(),
                caption = "独立 ${ov.uniqueWorksViewed} 件",
                secondaryTag = "今日 ${ov.todayViews}",
                accentRole = PtiloWidgetAccentRole.PRIMARY,
                index = 0,
                onClick = { onJumpTab(1) }
            )
        },
        StatsWidgetIds.BOOKMARKS to PtiloWidgetDescriptor(
            id = StatsWidgetIds.BOOKMARKS,
            title = "收藏作品",
            subtitle = "取消 ${ov.totalUnbookmarks} 次",
            defaultSpan = WidgetSpan.COMPACT_1X1,
            supportedSpans = STATS_METRIC_SPANS,
            accentRole = PtiloWidgetAccentRole.SECONDARY
        ) {
            val rate = if (ov.totalViews > 0) "${(ov.totalBookmarks * 100 / ov.totalViews)}%" else "0%"
            StatsMetricWidget(
                scope = this,
                icon = Res.drawable.favorite,
                title = "收藏作品",
                value = ov.totalBookmarks.toString(),
                caption = "取消 ${ov.totalUnbookmarks} 次",
                secondaryTag = "转化 $rate",
                accentRole = PtiloWidgetAccentRole.SECONDARY,
                index = 1,
                onClick = { onJumpTab(2) }
            )
        },
        StatsWidgetIds.ARTISTS_TAGS to PtiloWidgetDescriptor(
            id = StatsWidgetIds.ARTISTS_TAGS,
            title = "画师与标签",
            subtitle = "接触标签 ${ov.uniqueTagsViewed} 个",
            defaultSpan = WidgetSpan.COMPACT_1X1,
            supportedSpans = STATS_METRIC_SPANS,
            accentRole = PtiloWidgetAccentRole.TERTIARY
        ) {
            StatsMetricWidget(
                scope = this,
                icon = Res.drawable.pfp,
                title = "浏览画师",
                value = ov.uniqueAuthorsViewed.toString(),
                caption = "标签 ${ov.uniqueTagsViewed} 个",
                secondaryTag = "搜索 ${ov.totalSearches}",
                accentRole = PtiloWidgetAccentRole.TERTIARY,
                index = 2,
                onClick = { onJumpTab(2) }
            )
        },
        StatsWidgetIds.DOWNLOADS to PtiloWidgetDescriptor(
            id = StatsWidgetIds.DOWNLOADS,
            title = "下载作品",
            subtitle = formatBytes(ov.totalDownloadBytes),
            defaultSpan = WidgetSpan.COMPACT_1X1,
            supportedSpans = STATS_METRIC_SPANS,
            accentRole = PtiloWidgetAccentRole.NEUTRAL
        ) {
            StatsMetricWidget(
                scope = this,
                icon = Res.drawable.download,
                title = "下载作品",
                value = ov.totalDownloads.toString(),
                caption = formatBytes(ov.totalDownloadBytes),
                secondaryTag = "本地图库",
                accentRole = PtiloWidgetAccentRole.NEUTRAL,
                index = 3,
                onClick = { onJumpTab(4) }
            )
        },
        StatsWidgetIds.TREND_CHART to PtiloWidgetDescriptor(
            id = StatsWidgetIds.TREND_CHART,
            title = "活动趋势",
            subtitle = "连续 ${ov.activeStreakDays} 天 · 本周 ${ov.weekViews}",
            defaultSpan = WidgetSpan.SQUARE_2X2,
            supportedSpans = STATS_CHART_SPANS,
            accentRole = PtiloWidgetAccentRole.PRIMARY
        ) {
            PtiloWidgetCardShell(
                scope = this,
                icon = Res.drawable.monitoring,
                title = "活动趋势",
                subtitle = if (!isCompact) "连续 ${ov.activeStreakDays} 天 · 今日 ${ov.todayViews} / 本月 ${ov.monthViews}" else null,
                accentRole = PtiloWidgetAccentRole.PRIMARY,
                index = 4,
                onOpenFullView = if (!isCompact) ({ onJumpTab(1) }) else null
            ) {
                when {
                    isCompact -> {
                        Spacer(Modifier.weight(1f))
                        Text("${ov.todayViews}", style = typography.headlineSmallEmphasized, color = colorScheme.primary, maxLines = 1)
                        Text("连续 ${ov.activeStreakDays} 天活跃", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    isWide -> {
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WidgetTinyBadge("今日 ${ov.todayViews}", colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f))
                            WidgetTinyBadge("本周 ${ov.weekViews}", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Modifier.weight(1f))
                            WidgetTinyBadge("本月 ${ov.monthViews}", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer, Modifier.weight(1f))
                        }
                    }
                    else -> {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            PtiloCountLineChart(
                                values = dailyValues,
                                labels = dailyLabels,
                                unitSuffix = "次浏览"
                            )
                        }
                    }
                }
            }
        },
        StatsWidgetIds.HEATMAP to PtiloWidgetDescriptor(
            id = StatsWidgetIds.HEATMAP,
            title = "活动日历",
            subtitle = "浏览 / 收藏 / 下载热力分布",
            defaultSpan = WidgetSpan.SQUARE_2X2,
            supportedSpans = STATS_CHART_SPANS,
            accentRole = PtiloWidgetAccentRole.TERTIARY
        ) {
            var metric by remember { mutableStateOf(ActivityMetricType.BROWSE) }
            val cells = remember(snapshot.dailySeries, metric) {
                buildAlignedHeatmapCellsForWidget(snapshot, metric)
            }
            PtiloWidgetCardShell(
                scope = this,
                icon = Res.drawable.query_stats,
                title = "活动日历",
                subtitle = if (!isCompact) "最近活跃 ${ov.lastActiveDateIso ?: "暂无"}" else null,
                accentRole = PtiloWidgetAccentRole.TERTIARY,
                index = 5,
                onOpenFullView = if (!isCompact) ({ onJumpTab(1) }) else null
            ) {
                when {
                    isCompact -> {
                        Spacer(Modifier.weight(1f))
                        Text(ov.lastActiveDateIso?.takeLast(5) ?: "暂无", style = typography.titleSmallEmphasized, color = colorScheme.tertiary, maxLines = 1)
                        Text("点击切换视图", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    isWide -> {
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActivityMetricType.entries.forEach { item ->
                                WidgetSelectablePill(item.displayName, metric == item, { metric = item }, Modifier.weight(1f))
                            }
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActivityMetricType.entries.forEach { item ->
                                WidgetSelectablePill(item.displayName, metric == item, { metric = item }, Modifier.weight(1f))
                            }
                        }
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                            PtiloActivityHeatmap(cells = cells, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        },
        StatsWidgetIds.TOP_TAGS to PtiloWidgetDescriptor(
            id = StatsWidgetIds.TOP_TAGS,
            title = "热门标签偏好",
            subtitle = "点击标签直接搜索",
            defaultSpan = WidgetSpan.SQUARE_2X2,
            supportedSpans = STATS_CHART_SPANS,
            accentRole = PtiloWidgetAccentRole.SECONDARY
        ) {
            var tagMode by remember { mutableIntStateOf(0) }
            val list = remember(snapshot, tagMode) {
                when (tagMode) {
                    1 -> snapshot.topTagsByBookmarks
                    2 -> snapshot.topTagsByRate
                    else -> snapshot.topTagsByViews
                }
            }
            PtiloWidgetCardShell(
                scope = this,
                icon = Res.drawable.favorite,
                title = "标签偏好",
                subtitle = if (!isCompact) "点击标签直接检索" else null,
                accentRole = PtiloWidgetAccentRole.SECONDARY,
                index = 6,
                onOpenFullView = if (!isCompact) ({ onJumpTab(2) }) else null
            ) {
                when {
                    isCompact -> {
                        Spacer(Modifier.weight(1f))
                        Text(list.firstOrNull()?.tag?.let { "#$it" } ?: "暂无数据", style = typography.titleSmallEmphasized, color = colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("共 ${ov.uniqueTagsViewed} 个标签", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    isWide -> {
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            list.take(3).forEach { tag ->
                                WidgetSelectablePill("#${tag.tag}", false, { if (!isEditing) onSearchTag(tag.tag) }, Modifier.weight(1f))
                            }
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("浏览 Top", "收藏 Top", "收藏率").forEachIndexed { idx, label ->
                                WidgetSelectablePill(label, tagMode == idx, { tagMode = idx }, Modifier.weight(1f))
                            }
                        }
                        if (list.isEmpty()) {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                                Text("继续浏览与收藏后会自动生成标签榜单。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                            }
                        } else {
                            val maxVal = (list.maxOfOrNull { if (tagMode == 1) it.bookmarks.toFloat() else it.views.toFloat() } ?: 1f).coerceAtLeast(1f)
                            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                list.take(if (isExpanded) 5 else 4).forEach { item ->
                                    val bar = if (tagMode == 1) item.bookmarks.toFloat() else item.views.toFloat()
                                    Surface(
                                        onClick = { if (!isEditing) onSearchTag(item.tag) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = colorScheme.surfaceContainerHigh
                                    ) {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("#${item.tag}", style = typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp))
                                            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(colorScheme.surfaceVariant)) {
                                                Box(Modifier.fillMaxHeight().fillMaxWidth((bar / maxVal).coerceIn(0.05f, 1f)).background(colorScheme.secondary, CircleShape))
                                            }
                                            Text("${item.views}/${item.bookmarks}", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        StatsWidgetIds.SOURCE_FUNNEL to PtiloWidgetDescriptor(
            id = StatsWidgetIds.SOURCE_FUNNEL,
            title = "来源转化漏斗",
            subtitle = "各入口曝光与收藏转化",
            defaultSpan = WidgetSpan.SQUARE_2X2,
            supportedSpans = STATS_CHART_SPANS,
            accentRole = PtiloWidgetAccentRole.PRIMARY
        ) {
            val conversions = snapshot.sourceConversions
            PtiloWidgetCardShell(
                scope = this,
                icon = Res.drawable.query_stats,
                title = "来源转化",
                subtitle = if (!isCompact) "曝光 -> 打开 -> 收藏转化" else null,
                accentRole = PtiloWidgetAccentRole.PRIMARY,
                index = 7,
                onOpenFullView = if (!isCompact) ({ onJumpTab(3) }) else null
            ) {
                when {
                    isCompact -> {
                        Spacer(Modifier.weight(1f))
                        Text("${conversions.size} 入口", style = typography.titleSmallEmphasized, color = colorScheme.primary, maxLines = 1)
                        Text(conversions.firstOrNull()?.source?.displayName ?: "暂无转化记录", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    isWide -> {
                        Spacer(Modifier.weight(1f))
                        if (conversions.isEmpty()) {
                            Text("暂无来源转化数据", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        } else {
                            PtiloLabeledRatioBar(segments = conversions.take(4).map { it.source.displayName to it.opens.toLong() })
                        }
                    }
                    else -> {
                        if (conversions.isEmpty()) {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) {
                                Text("暂无来源转化数据。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                            }
                        } else {
                            PtiloLabeledRatioBar(segments = conversions.map { it.source.displayName to it.opens.toLong() })
                            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                conversions.take(if (isExpanded) 5 else 3).forEach { item ->
                                    Surface(shape = RoundedCornerShape(10.dp), color = colorScheme.surfaceContainerHigh) {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(item.source.displayName, style = typography.labelMedium)
                                            Text("打开 ${item.opens} · 藏 ${item.bookmarks}", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatsMetricWidget(
    scope: PtiloWidgetScope,
    icon: org.jetbrains.compose.resources.DrawableResource,
    title: String,
    value: String,
    caption: String,
    secondaryTag: String,
    accentRole: PtiloWidgetAccentRole,
    index: Int,
    onClick: () -> Unit
) {
    PtiloWidgetCardShell(
        scope = scope,
        icon = icon,
        title = title,
        subtitle = if (!scope.isCompact) caption else null,
        badgeText = if (scope.isWide) secondaryTag else null,
        accentRole = accentRole,
        index = index,
        onCardClick = onClick
    ) {
        Spacer(Modifier.weight(1f))
        if (scope.isCompact) {
            Text(value, style = typography.headlineSmallEmphasized, color = colorScheme.primary, maxLines = 1)
            Text(caption, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(value, style = typography.headlineMediumEmphasized, color = colorScheme.primary, maxLines = 1)
                WidgetTinyBadge(secondaryTag, colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun buildAlignedHeatmapCellsForWidget(
    snapshot: StatisticsSnapshot,
    metric: ActivityMetricType
): List<PtiloHeatmapCell?> {
    val series = snapshot.dailySeries
    if (series.isEmpty()) return emptyList()
    val firstDowOffset = (((series.first().epochDay + 3) % 7 + 7) % 7).toInt()
    return buildList {
        repeat(firstDowOffset) { add(null) }
        series.forEach { day ->
            val count = day.countFor(metric)
            add(PtiloHeatmapCell(day.epochDay, day.dateIso, count, "${metric.displayName} $count 次 · 独立作品 ${day.uniqueWorks}"))
        }
    }
}
