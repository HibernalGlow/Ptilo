package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.ceil

private const val THUMBNAIL_GAP = 6f

internal data class InspectorRelatedTiles(
    val columns: Int,
    val rows: Int,
    val sizeDp: Float
)

/**
 * 默认收起态保持等高变宽胶片带（不挤占主图）；展开态采用可读下限优先（≥116dp）的微型瀑布流列数规划。
 */
internal fun inspectorRelatedTiles(
    widthDp: Float,
    heightDp: Float,
    itemCount: Int,
    expanded: Boolean = false,
    preferLargerTiles: Boolean = false,
    manualTileSizeDp: Float? = null
): InspectorRelatedTiles {
    val safeWidth = widthDp.coerceAtLeast(DETAIL_PREVIEW_TILE_MIN_DP.toFloat())
    val masonryPlan = computeMicroMasonryPlan(
        widthDp = safeWidth,
        manualTileSizeDp = manualTileSizeDp,
        preferLargerTiles = preferLargerTiles,
        gapDp = THUMBNAIL_GAP
    )
    if (!expanded) {
        val rowHeight = computeFilmstripRowHeightDp(
            widthDp = safeWidth,
            availableHeightDp = heightDp,
            preferLargerTiles = preferLargerTiles,
            manualTileSizeDp = manualTileSizeDp
        )
        return InspectorRelatedTiles(columns = masonryPlan.columns, rows = 1, sizeDp = rowHeight)
    }
    val rowsByCount = ceil(itemCount.coerceAtLeast(1).toFloat() / masonryPlan.columns).toInt().coerceAtLeast(1)
    val effectiveSize = manualTileSizeDp?.coerceIn(
        DETAIL_PREVIEW_TILE_MIN_DP.toFloat(),
        minOf(DETAIL_PREVIEW_TILE_MAX_DP.toFloat(), safeWidth)
    ) ?: masonryPlan.columnWidthDp
    return InspectorRelatedTiles(columns = masonryPlan.columns, rows = rowsByCount, sizeDp = effectiveSize)
}

@Composable
internal fun InspectorRelatedPreview(
    items: List<IllustSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    availableHeight: Dp,
    onSelect: (IllustSummaryDto) -> Unit,
    onRetry: () -> Unit,
    showTitle: Boolean = true,
    initialExpanded: Boolean = false,
    preferLargerTiles: Boolean = false,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onLongClick: ((IllustSummaryDto) -> Unit)? = null,
    onOpenFocusStage: (() -> Unit)? = null
) {
    val manualTileSizeDp = resolveManualPreviewTileSizeDp(settings)
    if (items.isNotEmpty()) {
        InspectorRelatedPreviewContent(
            items = items,
            availableHeight = availableHeight,
            onSelect = onSelect,
            showTitle = showTitle,
            initialExpanded = initialExpanded,
            preferLargerTiles = preferLargerTiles,
            manualTileSizeDp = manualTileSizeDp,
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onLongClick = onLongClick,
            onOpenFocusStage = onOpenFocusStage
        ) { work ->
            PtiloMasonryThumbnailImage(work = work, settings = settings)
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
    initialExpanded: Boolean = false,
    preferLargerTiles: Boolean = false,
    manualTileSizeDp: Float? = null,
    settings: PtiloSettings? = null,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onLongClick: ((IllustSummaryDto) -> Unit)? = null,
    onOpenFocusStage: (() -> Unit)? = null,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    var expanded by remember(items.firstOrNull()?.id, items.size, initialExpanded) {
        mutableStateOf(initialExpanded)
    }
    var showSizeControls by remember { mutableStateOf(false) }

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
            expanded = expanded,
            preferLargerTiles = preferLargerTiles,
            manualTileSizeDp = manualTileSizeDp
        )
        val canExpand = items.size > plan.columns || expanded

        Column(verticalArrangement = Arrangement.spacedBy(THUMBNAIL_GAP.dp)) {
            if (showTitle) {
                DetailSectionHeader(
                    title = "相关作品推荐",
                    badgeText = "${items.size}",
                    accentColor = colorScheme.secondary,
                    trailingAction = if (canExpand || onOpenFocusStage != null || (settings != null && onUpdateSettings != null)) {
                        {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (onOpenFocusStage != null) {
                                    Surface(
                                        onClick = onOpenFocusStage,
                                        shape = CircleShape,
                                        color = colorScheme.secondaryContainer,
                                        contentColor = colorScheme.onSecondaryContainer,
                                        modifier = Modifier.heightIn(min = 24.dp).semantics {
                                            contentDescription = "在专注瀑布流舞台中放大浏览相关作品推荐"
                                        }
                                    ) {
                                        Text(
                                            text = "放大",
                                            style = typography.labelSmall,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (settings != null && onUpdateSettings != null) {
                                    DetailPreviewTileSizeChip(
                                        settings = settings,
                                        expanded = showSizeControls,
                                        onToggle = { showSizeControls = !showSizeControls }
                                    )
                                }
                                if (canExpand) {
                                    DetailExpandToggleChip(
                                        expanded = expanded,
                                        onToggle = { expanded = !expanded },
                                        contentLabel = "相关作品推荐"
                                    )
                                }
                            }
                        }
                    } else null
                )
            } else if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DetailExpandToggleChip(
                        expanded = true,
                        onToggle = { expanded = false },
                        contentLabel = "相关作品推荐"
                    )
                }
            }

            if (showTitle && settings != null && onUpdateSettings != null) {
                DetailPreviewTileSizeControlBar(
                    visible = showSizeControls,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
            }

            if (!expanded) {
                PtiloFilmstripRow(
                    items = items,
                    rowHeightDp = plan.sizeDp,
                    gapDp = THUMBNAIL_GAP,
                    onSelect = onSelect,
                    onLongClick = onLongClick,
                    keyPrefix = "related_strip",
                    trailingContent = if (!showTitle && canExpand) {
                        {
                            DetailExpandToggleChip(
                                expanded = false,
                                onToggle = { expanded = true },
                                contentLabel = "相关作品推荐"
                            )
                        }
                    } else null,
                    image = image
                )
            } else {
                PtiloMicroMasonryGrid(
                    items = items,
                    columns = plan.columns,
                    gapDp = THUMBNAIL_GAP,
                    onSelect = onSelect,
                    onLongClick = onLongClick,
                    keyPrefix = "related_masonry",
                    image = image
                )
            }
        }
    }
}
