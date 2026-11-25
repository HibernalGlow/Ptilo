package org.nsh07.pomodoro.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.patrykandpatrick.vico.compose.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberFadingEdges
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.DashedShape
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.statsScreen.components.HEATMAP_CELL_GAP
import org.nsh07.pomodoro.ui.statsScreen.components.HEATMAP_CELL_SIZE
import org.nsh07.pomodoro.ui.statsScreen.components.HorizontalStackedBar
import org.ptilo.core.domain.statistics.HourlyHeatmapCell
import org.ptilo.plugins.host.ContributedStatsWidget
import java.time.DayOfWeek
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

data class PtiloHeatmapCell(
    val epochDay: Long,
    val dateLabel: String,
    val count: Int,
    val detailLabel: String
)

/**
 * 复用 Tomato `HeatmapWithWeekLabels` 的 MD3E 圆角邻接热力图交互模式，解耦 `Stat` 依赖。
 */
@Composable
fun PtiloActivityHeatmap(
    cells: List<PtiloHeatmapCell?>,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState((cells.size - 1).coerceAtLeast(0)),
    cellSize: Dp = HEATMAP_CELL_SIZE,
    gap: Dp = HEATMAP_CELL_GAP
) {
    val locale = LocalLocaleList.current.firstOrNull()?.platformLocale ?: Locale.SIMPLIFIED_CHINESE
    val shapes = shapes
    val daysOfWeek = remember(locale) {
        DayOfWeek.entries.map { it.getDisplayName(JTextStyle.NARROW, locale) }
    }
    val maxVal = remember(cells) { (cells.maxOfOrNull { it?.count ?: 0 } ?: 1).coerceAtLeast(1) }
    var activeTooltipIndex by remember { mutableIntStateOf(-1) }

    Row(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            daysOfWeek.forEach { label ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(cellSize)) {
                    Text(text = label, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                }
            }
        }
        LazyHorizontalGrid(
            state = state,
            rows = GridCells.Fixed(7),
            modifier = Modifier
                .height(cellSize * 7 + gap * 6)
                .clip(shapes.small.copy(topEnd = CornerSize(0), bottomEnd = CornerSize(0))),
            contentPadding = PaddingValues(horizontal = 6.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            itemsIndexed(
                items = cells,
                key = { index, it -> it?.epochDay ?: "spacer_$index" }
            ) { index, cell ->
                if (cell == null) {
                    Spacer(Modifier.size(cellSize))
                } else {
                    val shape = remember(cells, index) {
                        val top = cells.getOrNull(index - 1) != null && index % 7 != 0
                        val end = cells.getOrNull(index + 7) != null
                        val bottom = cells.getOrNull(index + 1) != null && index % 7 != 6
                        val start = cells.getOrNull(index - 7) != null
                        RoundedCornerShape(
                            topStart = if (top || start) shapes.extraSmall.topStart else shapes.small.topStart,
                            topEnd = if (top || end) shapes.extraSmall.topEnd else shapes.small.topEnd,
                            bottomStart = if (bottom || start) shapes.extraSmall.bottomStart else shapes.small.bottomStart,
                            bottomEnd = if (bottom || end) shapes.extraSmall.bottomEnd else shapes.small.bottomEnd
                        )
                    }
                    val isTooltipVisible = activeTooltipIndex == index
                    val bg = if (cell.count > 0) {
                        colorScheme.primary.copy(alpha = 0.28f + 0.72f * (cell.count.toFloat() / maxVal))
                    } else {
                        colorScheme.surfaceVariant
                    }

                    Box(
                        Modifier
                            .size(cellSize)
                            .background(bg, if (!isTooltipVisible) shape else CircleShape)
                            .clickable { activeTooltipIndex = if (isTooltipVisible) -1 else index }
                    ) {
                        if (isTooltipVisible) {
                            Popup(
                                alignment = Alignment.TopCenter,
                                offset = IntOffset(0, -76),
                                onDismissRequest = { activeTooltipIndex = -1 }
                            ) {
                                Surface(
                                    shape = shapes.medium,
                                    color = colorScheme.inverseSurface,
                                    contentColor = colorScheme.inverseOnSurface,
                                    shadowElevation = 4.dp
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        Text(cell.dateLabel, style = typography.labelMedium)
                                        Text(cell.detailLabel, style = typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 复用 Tomato `TimeLineChart` 的 Vico Compose M3 曲线图配置，用于浏览趋势与月度增长。
 */
@Composable
fun PtiloCountLineChart(
    values: List<Int>,
    labels: List<String>,
    unitSuffix: String = "次",
    modifier: Modifier = Modifier
) {
    // Vico throws on a blank CartesianValueFormatter result. When there is no series (e.g. an
    // account with no monthly growth yet), avoid feeding the chart a synthetic single point
    // with no matching label — render a deterministic empty state instead of crashing.
    if (values.isEmpty() || labels.isEmpty()) {
        Box(
            modifier = modifier.fillMaxWidth().height(200.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("暂无趋势数据", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
        }
        return
    }

    val motion = motionScheme
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(values) {
        modelProducer.runTransaction {
            lineModel { series(values) }
        }
    }

    // Keep the x axis readable (roughly six labels) and anchor the first/last labels, instead of
    // relying on a formatter that returns an empty string for values outside the labels range.
    val bottomItemPlacer = remember(labels.size) {
        HorizontalAxis.ItemPlacer.aligned(
            spacing = { (labels.size / 6f).toInt().coerceAtLeast(1) },
            shiftExtremeLabels = true
        )
    }

    ProvideVicoTheme(rememberM3VicoTheme()) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                rememberLineCartesianLayer(
                    LineCartesianLayer.LineProvider.series(
                        LineCartesianLayer.rememberLine(
                            fill = LineCartesianLayer.LineFill.single(Fill(colorScheme.primary)),
                            stroke = LineCartesianLayer.LineStroke.Continuous(2.5.dp, StrokeCap.Round),
                            interpolator = LineCartesianLayer.Interpolator.catmullRom()
                        )
                    ),
                    pointSpacing = 18.dp
                ),
                startAxis = VerticalAxis.rememberStart(
                    line = rememberLineComponent(Fill.Transparent, 6.dp),
                    label = rememberTextComponent(typography.bodySmall.copy(colorScheme.onSurfaceVariant)),
                    tick = null,
                    guideline = null,
                    itemPlacer = VerticalAxis.ItemPlacer.count({ 4 }),
                    valueFormatter = CartesianValueFormatter { _, v, _ -> v.toInt().toString() }
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    line = rememberLineComponent(Fill.Transparent, 6.dp),
                    label = rememberTextComponent(typography.bodySmall.copy(colorScheme.onSurfaceVariant)),
                    tick = null,
                    guideline = null,
                    itemPlacer = bottomItemPlacer,
                    // Never return blank — Vico throws for blank formatter output. Fall back to
                    // the index so out-of-range x values can never freeze the screen.
                    valueFormatter = CartesianValueFormatter { _, v, _ ->
                        val index = v.toInt()
                        labels.getOrNull(index)?.takeIf { it.isNotBlank() } ?: index.toString()
                    }
                ),
                marker = rememberDefaultCartesianMarker(
                    rememberTextComponent(
                        TextStyle(
                            fontFamily = typography.bodyLarge.fontFamily,
                            color = colorScheme.inverseOnSurface,
                            fontSize = typography.bodySmall.fontSize
                        ),
                        background = rememberShapeComponent(fill = Fill(colorScheme.inverseSurface), shape = shapes.small),
                        padding = Insets(vertical = 4.dp, horizontal = 8.dp),
                        margins = Insets(bottom = 2.dp)
                    ),
                    valueFormatter = { _, targets ->
                        val first = targets.firstOrNull() as? LineCartesianLayerMarkerTarget
                        val entry = first?.points?.firstOrNull()?.entry
                        val idx = entry?.x?.toInt() ?: 0
                        val count = entry?.y?.toInt() ?: 0
                        val date = labels.getOrNull(idx).orEmpty()
                        if (date.isNotEmpty()) "$date · $count $unitSuffix" else "$count $unitSuffix"
                    },
                    indicator = { ShapeComponent(fill = Fill(it), shape = CircleShape, margins = Insets(3.dp)) },
                    guideline = rememberLineComponent(
                        fill = Fill(colorScheme.primary),
                        shape = DashedShape(CircleShape, 2.dp, 2.dp)
                    )
                ),
                fadingEdges = rememberFadingEdges()
            ),
            modelProducer = modelProducer,
            zoomState = rememberVicoZoomState(zoomEnabled = true, initialZoom = Zoom.Content, minZoom = Zoom.Content),
            scrollState = rememberVicoScrollState(scrollEnabled = true, initialScroll = Scroll.Absolute.End, autoScrollCondition = AutoScrollCondition.OnModelGrowth),
            animationSpec = motion.defaultSpatialSpec(),
            modifier = modifier.fillMaxWidth().height(200.dp)
        )
    }
}

/**
 * 星期 × 小时二维分布热力图。
 */
@Composable
fun PtiloHourlyHeatmap(
    cells: List<HourlyHeatmapCell>,
    modifier: Modifier = Modifier
) {
    val maxCount = remember(cells) { (cells.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1) }
    val lookup = remember(cells) { cells.associateBy { it.dayOfWeek to it.hour } }
    val dayNames = listOf("一", "二", "三", "四", "五", "六", "日")

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Spacer(Modifier.width(20.dp))
            for (h in 0 until 24 step 3) {
                Text(
                    text = h.toString().padStart(2, '0'),
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(3f)
                )
            }
        }
        for (dow in 1..7) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = dayNames[dow - 1],
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(20.dp)
                )
                for (hour in 0 until 24) {
                    val count = lookup[dow to hour]?.count ?: 0
                    val bg = if (count > 0) {
                        colorScheme.tertiary.copy(alpha = 0.25f + 0.75f * (count.toFloat() / maxCount))
                    } else {
                        colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(bg)
                    )
                }
            }
        }
    }
}

/**
 * 复用 Tomato `HorizontalStackedBar` 渲染通用比例条与图例。
 */
@Composable
fun PtiloLabeledRatioBar(
    segments: List<Pair<String, Long>>,
    modifier: Modifier = Modifier
) {
    val nonZero = remember(segments) { segments.filter { it.second > 0L } }
    val values = remember(nonZero) { nonZero.map { it.second } }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalStackedBar(
            values = values,
            minutesFormat = "%dm",
            hoursMinutesFormat = "%dh %dm",
            labelFormatter = { index, value, total ->
                val label = nonZero.getOrNull(index)?.first.orEmpty()
                val pct = if (total > 0L) (value * 100f / total) else 0f
                "$label · $value (${"%.1f".format(pct)}%)"
            },
            height = 28.dp,
            modifier = Modifier.fillMaxWidth()
        )
        if (nonZero.isNotEmpty()) {
            val total = nonZero.sumOf { it.second }.coerceAtLeast(1L)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                nonZero.take(5).forEach { (label, count) ->
                    val pct = (count * 100f / total)
                    Text(
                        text = "$label $count (${"%.0f".format(pct)}%)",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 渲染 Zipline 插件通过 `PtiloStatsWidgetService` 注入的扩展统计组件。
 */
@Composable
fun PtiloPluginStatsWidgetCard(
    widget: ContributedStatsWidget,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(widget.spec.title, style = typography.titleMedium)
                    if (widget.spec.subtitle.isNotBlank()) {
                        Text(widget.spec.subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                }
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                    Text(
                        text = widget.pluginId,
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (widget.spec.metrics.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    widget.spec.metrics.take(4).forEach { metric ->
                        Surface(
                            shape = shapes.medium,
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(metric.value, style = typography.titleMedium, color = colorScheme.primary)
                                Text(metric.label, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                if (metric.hint.isNotBlank()) {
                                    Text(metric.hint, style = typography.labelSmall, color = colorScheme.outline)
                                }
                            }
                        }
                    }
                }
            }
            if (widget.spec.items.isNotEmpty()) {
                val maxVal = (widget.spec.items.maxOfOrNull { it.value } ?: 1f).coerceAtLeast(0.001f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    widget.spec.items.take(10).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = item.label,
                                style = typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(min = 72.dp, max = 120.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((item.value / maxVal).coerceIn(0.02f, 1f))
                                        .background(colorScheme.primary, CircleShape)
                                )
                            }
                            Text(
                                text = item.displayValue.ifBlank { item.value.toInt().toString() },
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (widget.spec.note.isNotBlank()) {
                Text(widget.spec.note, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Preview(name = "Count line chart — populated")
@Composable
private fun PtiloCountLineChartPreview() {
    TomatoTheme {
        Surface {
            PtiloCountLineChart(
                values = listOf(3, 5, 2, 8, 6, 11, 9, 14, 7, 12),
                labels = (1..10).map { "11-%02d".format(it) },
                unitSuffix = "件"
            )
        }
    }
}

@Preview(name = "Count line chart — empty (previous crash case)")
@Composable
private fun PtiloCountLineChartEmptyPreview() {
    TomatoTheme {
        Surface {
            PtiloCountLineChart(values = emptyList(), labels = emptyList())
        }
    }
}
