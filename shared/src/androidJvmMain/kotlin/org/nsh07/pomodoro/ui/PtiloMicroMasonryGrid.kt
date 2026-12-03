package org.nsh07.pomodoro.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.floor

internal const val MICRO_MASONRY_MIN_READABLE_COL_DP = 116f
internal const val MICRO_MASONRY_LARGER_COL_DP = 124f
internal const val MICRO_MASONRY_FOCUS_STAGE_COL_DP = 144f
internal const val MICRO_MASONRY_CRAMPED_FALLBACK_DP = 84f
internal const val MICRO_MASONRY_MIN_RATIO = 0.62f
internal const val MICRO_MASONRY_MAX_RATIO = 1.65f
internal const val FILMSTRIP_MIN_RATIO = 0.75f
internal const val FILMSTRIP_MAX_RATIO = 1.45f

internal data class MicroMasonryPlan(
    val columns: Int,
    val columnWidthDp: Float,
    val gapDp: Float
)

/**
 * 解析作品真实宽高比并限幅，避免超长条漫或超窄横幅破坏微型瀑布流或胶片带节奏。
 */
internal fun resolvePreviewAspectRatio(
    width: Int,
    height: Int,
    minRatio: Float = MICRO_MASONRY_MIN_RATIO,
    maxRatio: Float = MICRO_MASONRY_MAX_RATIO
): Float {
    if (width <= 0 || height <= 0) return 0.88f
    return (width.toFloat() / height.toFloat()).coerceIn(minRatio, maxRatio)
}

/**
 * 可读下限优先的微型瀑布流列数与列宽规划：
 * - 手动模式：按用户目标列宽反推列数，同时保留真实宽高比；
 * - 自动模式：以可读最小列宽（默认 116dp / 宽余量 124dp / 专注舞台 144dp）反推列数，宁少勿挤；
 *   仅在极窄容器（不足两列可读宽）时才降级到 84dp 双列或单列。
 */
internal fun computeMicroMasonryPlan(
    widthDp: Float,
    manualTileSizeDp: Float? = null,
    preferLargerTiles: Boolean = false,
    focusStage: Boolean = false,
    gapDp: Float = 8f
): MicroMasonryPlan {
    val safeWidth = widthDp.coerceAtLeast(DETAIL_PREVIEW_TILE_MIN_DP.toFloat())
    if (manualTileSizeDp != null) {
        val target = manualTileSizeDp.coerceIn(
            DETAIL_PREVIEW_TILE_MIN_DP.toFloat(),
            minOf(DETAIL_PREVIEW_TILE_MAX_DP.toFloat(), safeWidth)
        )
        val cols = floor((safeWidth + gapDp) / (target + gapDp)).toInt().coerceAtLeast(1)
        val colWidth = ((safeWidth - (cols - 1) * gapDp) / cols).coerceAtLeast(DETAIL_PREVIEW_TILE_MIN_DP.toFloat())
        return MicroMasonryPlan(columns = cols, columnWidthDp = colWidth, gapDp = gapDp)
    }

    val minReadable = when {
        focusStage -> MICRO_MASONRY_FOCUS_STAGE_COL_DP
        preferLargerTiles -> MICRO_MASONRY_LARGER_COL_DP
        else -> MICRO_MASONRY_MIN_READABLE_COL_DP
    }
    val maxCols = when {
        focusStage -> 5
        preferLargerTiles -> 3
        else -> 3
    }
    val columns = when {
        safeWidth >= minReadable * 2f + gapDp -> {
            floor((safeWidth + gapDp) / (minReadable + gapDp)).toInt().coerceIn(2, maxCols)
        }
        safeWidth >= MICRO_MASONRY_CRAMPED_FALLBACK_DP * 2f + gapDp -> 2
        else -> 1
    }
    val colWidth = ((safeWidth - (columns - 1) * gapDp) / columns).coerceAtLeast(DETAIL_PREVIEW_TILE_MIN_DP.toFloat())
    return MicroMasonryPlan(columns = columns, columnWidthDp = colWidth, gapDp = gapDp)
}

/**
 * 紧凑收起态「等高变宽胶片带」行高计算：空间充裕时保持 84~96dp 清晰高度，极矮时平滑缩小。
 */
internal fun computeFilmstripRowHeightDp(
    widthDp: Float,
    availableHeightDp: Float,
    preferLargerTiles: Boolean = false,
    manualTileSizeDp: Float? = null
): Float {
    val safeWidth = widthDp.coerceAtLeast(DETAIL_PREVIEW_TILE_MIN_DP.toFloat())
    if (manualTileSizeDp != null) {
        return manualTileSizeDp.coerceIn(
            DETAIL_PREVIEW_TILE_MIN_DP.toFloat(),
            minOf(DETAIL_PREVIEW_TILE_MAX_DP.toFloat(), safeWidth)
        )
    }
    val desired = when {
        preferLargerTiles -> 96f
        safeWidth >= 440f -> 92f
        else -> 84f
    }
    return if (availableHeightDp in 1f..<desired) {
        availableHeightDp.coerceAtLeast(48f)
    } else {
        desired
    }
}

internal fun computeFilmstripItemWidthDp(
    rowHeightDp: Float,
    width: Int,
    height: Int
): Float = rowHeightDp * resolvePreviewAspectRatio(width, height, FILMSTRIP_MIN_RATIO, FILMSTRIP_MAX_RATIO)

/**
 * 最短列优先（Shortest-Column-First）贪心分配，保证微型瀑布流各列底部基本齐平且无嵌套滚动冲突。
 */
internal fun <T> distributeMicroMasonryColumns(
    items: List<T>,
    columns: Int,
    aspectRatioOf: (T) -> Float,
    gapRatio: Float = 0.08f
): List<List<T>> {
    val safeCols = columns.coerceAtLeast(1)
    if (safeCols == 1) return listOf(items)
    val buckets = List(safeCols) { mutableListOf<T>() }
    val heights = FloatArray(safeCols)
    for (item in items) {
        var shortestIdx = 0
        var shortestHeight = heights[0]
        for (i in 1 until safeCols) {
            if (heights[i] < shortestHeight) {
                shortestHeight = heights[i]
                shortestIdx = i
            }
        }
        buckets[shortestIdx].add(item)
        val ratio = aspectRatioOf(item).coerceIn(MICRO_MASONRY_MIN_RATIO, MICRO_MASONRY_MAX_RATIO)
        heights[shortestIdx] += (1f / ratio) + gapRatio
    }
    return buckets
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PtiloMicroMasonryGrid(
    items: List<IllustSummaryDto>,
    columns: Int,
    gapDp: Float,
    onSelect: (IllustSummaryDto) -> Unit,
    onLongClick: ((IllustSummaryDto) -> Unit)? = null,
    keyPrefix: String = "masonry",
    modifier: Modifier = Modifier,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    val buckets = remember(items, columns) {
        distributeMicroMasonryColumns(
            items = items,
            columns = columns,
            aspectRatioOf = { resolvePreviewAspectRatio(it.width, it.height) }
        )
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gapDp.dp),
        verticalAlignment = Alignment.Top
    ) {
        buckets.forEachIndexed { colIndex, columnItems ->
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(gapDp.dp)
            ) {
                columnItems.forEach { work ->
                    key("${keyPrefix}_${colIndex}_${work.id}") {
                        val ratio = resolvePreviewAspectRatio(work.width, work.height)
                        PtiloPreviewMasonryCard(
                            work = work,
                            onSelect = onSelect,
                            onLongClick = onLongClick,
                            modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
                            image = image
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PtiloFilmstripRow(
    items: List<IllustSummaryDto>,
    rowHeightDp: Float,
    gapDp: Float,
    onSelect: (IllustSummaryDto) -> Unit,
    onLongClick: ((IllustSummaryDto) -> Unit)? = null,
    keyPrefix: String = "filmstrip",
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(gapDp.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { work ->
            key("${keyPrefix}_${work.id}") {
                val itemWidth = computeFilmstripItemWidthDp(rowHeightDp, work.width, work.height)
                PtiloPreviewMasonryCard(
                    work = work,
                    onSelect = onSelect,
                    onLongClick = onLongClick,
                    modifier = Modifier.width(itemWidth.dp).height(rowHeightDp.dp),
                    image = image
                )
            }
        }
        trailingContent?.invoke()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PtiloPreviewMasonryCard(
    work: IllustSummaryDto,
    onSelect: (IllustSummaryDto) -> Unit,
    onLongClick: ((IllustSummaryDto) -> Unit)? = null,
    modifier: Modifier,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    val openMenu: (() -> Unit)? = onLongClick?.let { handler -> { handler(work) } }
    Surface(
        shape = shapes.medium,
        color = colorScheme.surfaceContainerHighest,
        modifier = modifier
            .clip(shapes.medium)
            .ptiloSecondaryMenuTrigger(openMenu)
            .combinedClickable(
                onClick = { onSelect(work) },
                onLongClick = openMenu
            )
            .semantics {
                contentDescription = work.title.ifBlank { "作品 #${work.id}" }
            }
    ) {
        Box(Modifier.fillMaxSize()) {
            image(work)
            if (work.pageCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.scrim.copy(alpha = 0.56f),
                    contentColor = colorScheme.inverseOnSurface,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                ) {
                    Text(
                        text = "${work.pageCount}P",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PtiloMasonryThumbnailImage(
    work: IllustSummaryDto,
    settings: PtiloSettings
) {
    PtiloAsyncImage(
        url = work.previewUrl,
        settings = settings,
        contentDescription = work.title.ifBlank { null },
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
    )
}
