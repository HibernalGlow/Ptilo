package org.nsh07.pomodoro.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.statistics.ActivityMetricType
import org.ptilo.core.domain.statistics.StatisticsSnapshot
import org.ptilo.core.domain.statistics.TagPreferenceStat
import org.ptilo.plugins.host.ContributedStatsWidget

@Composable
internal fun StatsSectionCard(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = shapes.largeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = typography.titleMedium)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
internal fun StatsOverviewTab(
    snapshot: StatisticsSnapshot,
    widgets: List<ContributedStatsWidget>
) {
    val ov = snapshot.overview
    val dailyValues = remember(snapshot.dailySeries) { snapshot.dailySeries.map { it.views } }
    val dailyLabels = remember(snapshot.dailySeries) { snapshot.dailySeries.map { it.dateIso.takeLast(5) } }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatsSectionCard(
            title = "活动趋势",
            subtitle = "最近活跃：${ov.lastActiveDateIso ?: "暂无"} · 连续 ${ov.activeStreakDays} 天 · 今日 ${ov.todayViews} / 本周 ${ov.weekViews} / 本月 ${ov.monthViews}"
        ) {
            PtiloCountLineChart(
                values = dailyValues,
                labels = dailyLabels,
                unitSuffix = "次浏览"
            )
        }

        StatsSectionCard(
            title = "活跃概览",
            subtitle = "累计搜索 ${ov.totalSearches} 次 · 推荐可视曝光 ${ov.totalRecommendImpressions} 次 · 接触标签 ${ov.uniqueTagsViewed} 个"
        ) {
            val cells = remember(snapshot.dailySeries) { buildAlignedHeatmapCells(snapshot, ActivityMetricType.BROWSE) }
            PtiloActivityHeatmap(cells = cells, modifier = Modifier.fillMaxWidth())
        }

        widgets.forEach { PtiloPluginStatsWidgetCard(it) }
    }
}

@Composable
internal fun StatsBrowsingTab(
    snapshot: StatisticsSnapshot,
    widgets: List<ContributedStatsWidget>
) {
    var selectedMetric by remember { mutableStateOf(ActivityMetricType.BROWSE) }
    val cells = remember(snapshot.dailySeries, selectedMetric) {
        buildAlignedHeatmapCells(snapshot, selectedMetric)
    }
    val sess = snapshot.sessionStats
    val avgMinutes = (sess.avgDurationMs / 60_000.0)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatsSectionCard(
            title = "活动日历 (Activity Heatmap)",
            subtitle = "点击方块查看当日详情",
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActivityMetricType.entries.forEach { metric ->
                        FilterChip(
                            selected = selectedMetric == metric,
                            onClick = { selectedMetric = metric },
                            label = { Text(metric.displayName, style = typography.labelSmall) }
                        )
                    }
                }
            }
        ) {
            PtiloActivityHeatmap(cells = cells, modifier = Modifier.fillMaxWidth())
        }

        StatsSectionCard(
            title = "时间分布 (星期 × 小时)",
            subtitle = "识别工作日与周末的活跃时段"
        ) {
            PtiloHourlyHeatmap(cells = snapshot.hourlyHeatmap)
        }

        StatsSectionCard(
            title = "会话与作品形式分布",
            subtitle = "共 ${sess.totalSessions} 次会话 · 平均每次 ${"%.1f".format(sess.avgWorksPerSession)} 作品 · 前台平均 ${"%.1f".format(avgMinutes)} 分钟"
        ) {
            PtiloLabeledRatioBar(
                segments = listOf(
                    "单图" to sess.singlePageViews.toLong(),
                    "多图" to sess.multiPageViews.toLong(),
                    "漫画" to sess.mangaViews.toLong(),
                    "动图" to sess.ugoiraViews.toLong(),
                    "小说" to sess.novelViews.toLong()
                )
            )
        }

        widgets.forEach { PtiloPluginStatsWidgetCard(it) }
    }
}

@Composable
internal fun StatsInterestsTab(
    snapshot: StatisticsSnapshot,
    widgets: List<ContributedStatsWidget>,
    onSearchTag: (String) -> Unit
) {
    var tagMode by remember { mutableIntStateOf(0) }
    val tagModes = listOf("浏览 Top 20", "收藏 Top 20", "收藏率", "近期增长", "看过未收")
    val tagList: List<TagPreferenceStat> = remember(snapshot, tagMode) {
        when (tagMode) {
            0 -> snapshot.topTagsByViews
            1 -> snapshot.topTagsByBookmarks
            2 -> snapshot.topTagsByRate
            3 -> snapshot.risingTags
            else -> snapshot.unbookmarkedViewedTags
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatsSectionCard(
            title = "标签偏好分析",
            subtitle = "区分浏览热度与真实收藏率，点击标签可直接跳转搜索"
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tagModes.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = tagMode == idx,
                        onClick = { tagMode = idx },
                        label = { Text(label, style = typography.labelSmall) }
                    )
                }
            }
            if (tagList.isEmpty()) {
                Text("暂无足够标签事件，继续浏览和收藏后会自动统计。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            } else {
                val maxVal = (tagList.maxOfOrNull {
                    when (tagMode) {
                        1 -> it.bookmarks.toFloat()
                        2 -> (it.bookmarkRate * 100).toFloat()
                        3 -> it.recentDelta.toFloat()
                        else -> it.views.toFloat()
                    }
                } ?: 1f).coerceAtLeast(1f)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tagList.forEach { item ->
                        val barVal = when (tagMode) {
                            1 -> item.bookmarks.toFloat()
                            2 -> (item.bookmarkRate * 100).toFloat()
                            3 -> item.recentDelta.toFloat()
                            else -> item.views.toFloat()
                        }
                        Surface(
                            onClick = { onSearchTag(item.tag) },
                            shape = shapes.medium,
                            color = colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "#${item.tag}",
                                    style = typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(min = 90.dp, max = 160.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth((barVal / maxVal).coerceIn(0.03f, 1f))
                                            .background(colorScheme.primary, CircleShape)
                                    )
                                }
                                Text(
                                    text = "看 ${item.views} · 藏 ${item.bookmarks} (${"%.0f".format(item.bookmarkRate * 100)}%)",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        StatsSectionCard(
            title = "画师偏好排行",
            subtitle = "统计浏览、收藏转化与主页访问次数"
        ) {
            val artists = snapshot.topArtistsByViews
            if (artists.isEmpty()) {
                Text("暂无画师行为记录。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    artists.take(15).forEachIndexed { idx, artist ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${artist.authorName}",
                                style = typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "浏览 ${artist.views} · 收藏 ${artist.bookmarks} (${"%.0f".format(artist.bookmarkRate * 100)}%) · 下载 ${artist.downloads}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        widgets.forEach { PtiloPluginStatsWidgetCard(it) }
    }
}

@Composable
internal fun StatsDiscoveryTab(
    snapshot: StatisticsSnapshot,
    widgets: List<ContributedStatsWidget>
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatsSectionCard(
            title = "发现来源转化漏斗",
            subtitle = "按可视曝光 -> 打开作品 -> 收藏与下载对比各入口效率"
        ) {
            if (snapshot.sourceConversions.isEmpty()) {
                Text("暂无来源转化数据。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            } else {
                PtiloLabeledRatioBar(
                    segments = snapshot.sourceConversions.map { it.source.displayName to it.opens.toLong() }
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.sourceConversions.forEach { item ->
                        Surface(shape = shapes.medium, color = colorScheme.surfaceContainerHigh) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.source.displayName, style = typography.labelLarge)
                                Text(
                                    text = "曝光 ${item.impressions} · 打开 ${item.opens} · 收藏 ${item.bookmarks} (${"%.0f".format(item.bookmarkRate * 100)}%) · 下载 ${item.downloads}",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        StatsSectionCard(
            title = "搜索关键词效果",
            subtitle = "高频检索词与结果打开/收藏表现"
        ) {
            if (snapshot.topSearches.isEmpty()) {
                Text("暂无搜索记录。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.topSearches.take(15).forEach { q ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(q.query, style = typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(
                                text = "${q.searchCount} 次搜索 · 打开 ${q.opens} · 收藏 ${q.bookmarks}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        widgets.forEach { PtiloPluginStatsWidgetCard(it) }
    }
}

@Composable
internal fun StatsLibraryTab(
    snapshot: StatisticsSnapshot,
    widgets: List<ContributedStatsWidget>
) {
    val lib = snapshot.libraryStats
    val growthValues = remember(lib.monthlyGrowth) { lib.monthlyGrowth.map { it.newBookmarks + it.newDownloads } }
    val growthLabels = remember(lib.monthlyGrowth) { lib.monthlyGrowth.map { it.yearMonth } }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatsSectionCard(
            title = "本地图库与下载概况",
            subtitle = "已完成 ${lib.totalCompletedDownloads} 次下载 · 总容量 ${formatBytes(lib.totalDownloadBytes)} · 收藏后下载 ${lib.bookmarkedAndDownloaded} 件 · 取消收藏 ${lib.unbookmarkedCount} 次"
        ) {
            PtiloLabeledRatioBar(
                segments = listOf(
                    "单图下载" to lib.singlePageDownloads.toLong(),
                    "多图下载" to lib.multiPageDownloads.toLong(),
                    "漫画下载" to lib.mangaDownloads.toLong()
                )
            )
            if (lib.formatCounts.isNotEmpty()) {
                PtiloLabeledRatioBar(
                    segments = lib.formatCounts.entries.sortedByDescending { it.value }.map { it.key.uppercase() to it.value.toLong() }
                )
            }
        }

        StatsSectionCard(
            title = "月度图库增长曲线",
            subtitle = "按月统计新增收藏与本地下载作品数量"
        ) {
            PtiloCountLineChart(
                values = growthValues,
                labels = growthLabels,
                unitSuffix = "件"
            )
        }

        widgets.forEach { PtiloPluginStatsWidgetCard(it) }
    }
}

private fun buildAlignedHeatmapCells(
    snapshot: StatisticsSnapshot,
    metric: ActivityMetricType
): List<PtiloHeatmapCell?> {
    val series = snapshot.dailySeries
    if (series.isEmpty()) return emptyList()
    // epochDay 1970-01-01 was Thursday (ordinal 3). Align to Monday (ordinal 0).
    val firstDowOffset = (((series.first().epochDay + 3) % 7 + 7) % 7).toInt()
    return buildList {
        repeat(firstDowOffset) { add(null) }
        series.forEach { day ->
            val count = day.countFor(metric)
            add(
                PtiloHeatmapCell(
                    epochDay = day.epochDay,
                    dateLabel = day.dateIso,
                    count = count,
                    detailLabel = "${metric.displayName} $count 次 · 独立作品 ${day.uniqueWorks}"
                )
            )
        }
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "${"%.2f".format(bytes / 1_073_741_824.0)} GB"
    bytes >= 1_048_576L -> "${"%.1f".format(bytes / 1_048_576.0)} MB"
    bytes >= 1024L -> "${"%.0f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}

// Deterministic preview for the expressive stats card shell. The full statistics page depends on
// Koin injection and Vico's chart host, so it needs runtime verification rather than IDE Preview.
@Preview(name = "Stats section card")
@Composable
private fun StatsSectionCardPreview() {
    TomatoTheme {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                StatsSectionCard(
                    title = "本地图库与下载概况",
                    subtitle = "已完成 12 次下载 · 总容量 128.4 MB · 取消收藏 1 次"
                ) {
                    PtiloLabeledRatioBar(
                        segments = listOf(
                            "单图下载" to 8L,
                            "多图下载" to 3L,
                            "漫画下载" to 1L
                        )
                    )
                }
            }
        }
    }
}
