package org.nsh07.pomodoro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.ceil
import kotlin.math.floor

private const val THUMBNAIL_GAP = 6f
private const val MIN_THUMBNAIL_SIZE = 48f
private const val MAX_THUMBNAIL_SIZE = 104f

internal data class InspectorRelatedTiles(val columns: Int, val rows: Int, val sizeDp: Float)

/** Add rows only within the preview's budget. The last row can reveal the rest horizontally. */
internal fun inspectorRelatedTiles(widthDp: Float, heightDp: Float, itemCount: Int): InspectorRelatedTiles {
    val columns = floor((widthDp + THUMBNAIL_GAP) / (MIN_THUMBNAIL_SIZE + THUMBNAIL_GAP)).toInt().coerceIn(1, 5)
    val availableRows = floor((heightDp + THUMBNAIL_GAP) / (68f + THUMBNAIL_GAP)).toInt().coerceAtLeast(1)
    val rows = minOf(availableRows, ceil(itemCount.toFloat() / columns).toInt().coerceAtLeast(1))
    val sizeFromWidth = (widthDp - (columns - 1) * THUMBNAIL_GAP) / columns
    val sizeFromHeight = (heightDp - (rows - 1) * THUMBNAIL_GAP) / rows
    val size = minOf(sizeFromWidth, sizeFromHeight.coerceAtLeast(MIN_THUMBNAIL_SIZE), MAX_THUMBNAIL_SIZE)
    return InspectorRelatedTiles(columns, rows, size.coerceAtLeast(0f))
}

@Composable
internal fun InspectorRelatedPreview(
    items: List<IllustSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    availableHeight: Dp,
    onSelect: (IllustSummaryDto) -> Unit,
    onRetry: () -> Unit,
    showTitle: Boolean = true
) {
    if (items.isNotEmpty()) {
        InspectorRelatedPreviewContent(items, availableHeight, onSelect, showTitle) { work ->
            PtiloAsyncImage(
                work.previewUrl, settings, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(), backgroundColor = Color.Transparent
            )
        }
    } else {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            when (status) {
                InspectorLoadStatus.Loading -> Text("正在加载相关推荐…", style = typography.bodySmall)
                InspectorLoadStatus.Ready -> Text("暂无相关推荐", style = typography.bodySmall)
                InspectorLoadStatus.Failed -> TextButton(onClick = onRetry) { Text("相关推荐加载失败 · 重试") }
            }
        }
    }
}

@Composable
internal fun InspectorRelatedPreviewContent(
    items: List<IllustSummaryDto>,
    availableHeight: Dp,
    onSelect: (IllustSummaryDto) -> Unit,
    showTitle: Boolean = true,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val titleHeight = if (showTitle) 28f else 0f
        val plan = inspectorRelatedTiles(maxWidth.value, availableHeight.value - titleHeight, items.size)
        Column(verticalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp)) {
            if (showTitle) DetailSectionHeader("相关作品推荐", "${items.size}", colorScheme.secondary)
            repeat(plan.rows) { row ->
                val start = row * plan.columns
                val isLast = row == plan.rows - 1
                val end = if (isLast) items.size else minOf(start + plan.columns, items.size)
                Row(
                    modifier = Modifier.fillMaxWidth().then(
                        if (isLast) Modifier.horizontalScroll(rememberScrollState()) else Modifier
                    ),
                    horizontalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp)
                ) {
                    items.subList(start, end).forEach { work ->
                        key(work.id) {
                            Surface(
                                onClick = { onSelect(work) },
                                shape = shapes.medium,
                                color = colorScheme.surfaceContainerHighest,
                                modifier = Modifier.size(plan.sizeDp.dp).semantics {
                                    contentDescription = work.title.ifBlank { "作品 #${work.id}" }
                                }
                            ) { Box(Modifier.padding(4.dp)) { image(work) } }
                        }
                    }
                }
            }
        }
    }
}
