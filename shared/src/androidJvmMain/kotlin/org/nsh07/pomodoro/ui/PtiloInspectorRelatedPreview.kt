package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import kotlin.math.ceil
import kotlin.math.floor

private const val THUMBNAIL_GAP = 6f
private const val MIN_THUMBNAIL_SIZE = 48f
private const val SINGLE_ROW_MAX_THUMBNAIL_SIZE = 68f
private const val EXPANDED_MAX_THUMBNAIL_SIZE = 88f

internal data class InspectorRelatedTiles(
    val columns: Int,
    val rows: Int,
    val sizeDp: Float
)

/**
 * 默认严格保持单行横向滚动（避免挤占主图显示区域）；展开后按列宽平铺展示全部相关作品。
 */
internal fun inspectorRelatedTiles(
    widthDp: Float,
    heightDp: Float,
    itemCount: Int,
    expanded: Boolean = false
): InspectorRelatedTiles {
    val safeWidth = widthDp.coerceAtLeast(MIN_THUMBNAIL_SIZE)
    val columns = floor((safeWidth + THUMBNAIL_GAP) / (MIN_THUMBNAIL_SIZE + THUMBNAIL_GAP)).toInt().coerceIn(1, 5)
    val sizeFromWidth = (safeWidth - (columns - 1) * THUMBNAIL_GAP) / columns
    return if (!expanded) {
        val maxSingleRowSize = minOf(
            SINGLE_ROW_MAX_THUMBNAIL_SIZE,
            heightDp.coerceAtLeast(MIN_THUMBNAIL_SIZE)
        )
        val size = minOf(sizeFromWidth, maxSingleRowSize).coerceAtLeast(MIN_THUMBNAIL_SIZE)
        InspectorRelatedTiles(columns = columns, rows = 1, sizeDp = size)
    } else {
        val size = sizeFromWidth.coerceIn(MIN_THUMBNAIL_SIZE, EXPANDED_MAX_THUMBNAIL_SIZE)
        val rowsByCount = ceil(itemCount.coerceAtLeast(1).toFloat() / columns).toInt().coerceAtLeast(1)
        val rowsByHeight = floor((heightDp + THUMBNAIL_GAP) / (size + THUMBNAIL_GAP)).toInt().coerceAtLeast(1)
        val rows = minOf(rowsByCount, rowsByHeight)
        InspectorRelatedTiles(columns = columns, rows = rows, sizeDp = size)
    }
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorRelatedPreviewContent(
    items: List<IllustSummaryDto>,
    availableHeight: Dp,
    onSelect: (IllustSummaryDto) -> Unit,
    showTitle: Boolean = true,
    initialExpanded: Boolean = false,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    var expanded by remember(items.firstOrNull()?.id, items.size, initialExpanded) {
        mutableStateOf(initialExpanded)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
    ) {
        val titleHeight = if (showTitle) 28f else 0f
        val plan = inspectorRelatedTiles(
            widthDp = maxWidth.value,
            heightDp = availableHeight.value - titleHeight,
            itemCount = items.size,
            expanded = expanded
        )
        val canExpand = items.size > plan.columns || expanded

        Column(verticalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp)) {
            if (showTitle) {
                DetailSectionHeader(
                    title = "相关作品推荐",
                    badgeText = "${items.size}",
                    accentColor = colorScheme.secondary,
                    trailingAction = if (canExpand) {
                        {
                            RelatedExpandToggleChip(
                                expanded = expanded,
                                onToggle = { expanded = !expanded }
                            )
                        }
                    } else null
                )
            } else if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RelatedExpandToggleChip(
                        expanded = true,
                        onToggle = { expanded = false }
                    )
                }
            }

            if (!expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { work ->
                        key(work.id) {
                            RelatedThumbnailTile(
                                work = work,
                                onSelect = onSelect,
                                modifier = Modifier.size(plan.sizeDp.dp),
                                image = image
                            )
                        }
                    }
                    if (!showTitle && canExpand) {
                        RelatedExpandToggleChip(
                            expanded = false,
                            onToggle = { expanded = true }
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp)) {
                    items.chunked(plan.columns).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp)
                        ) {
                            rowItems.forEach { work ->
                                key(work.id) {
                                    RelatedThumbnailTile(
                                        work = work,
                                        onSelect = onSelect,
                                        modifier = Modifier.weight(1f).height(plan.sizeDp.dp),
                                        image = image
                                    )
                                }
                            }
                            repeat(plan.columns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RelatedExpandToggleChip(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "related_expand_arrow"
    )
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = if (expanded) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (expanded) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
        modifier = Modifier.heightIn(min = 24.dp).semantics {
            contentDescription = if (expanded) "收起相关作品推荐" else "展开全部相关作品推荐"
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (expanded) "收起" else "展开",
                style = typography.labelSmall
            )
            Icon(
                painter = painterResource(Res.drawable.arrow_down),
                contentDescription = null,
                modifier = Modifier
                    .size(13.dp)
                    .graphicsLayer { rotationZ = arrowRotation }
            )
        }
    }
}

@Composable
private fun RelatedThumbnailTile(
    work: IllustSummaryDto,
    onSelect: (IllustSummaryDto) -> Unit,
    modifier: Modifier,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    Surface(
        onClick = { onSelect(work) },
        shape = shapes.medium,
        color = colorScheme.surfaceContainerHighest,
        modifier = modifier.semantics {
            contentDescription = work.title.ifBlank { "作品 #${work.id}" }
        }
    ) {
        Box(Modifier.padding(4.dp)) { image(work) }
    }
}
