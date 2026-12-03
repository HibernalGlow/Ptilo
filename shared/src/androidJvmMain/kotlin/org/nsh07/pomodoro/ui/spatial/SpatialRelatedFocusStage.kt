package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailPreviewTileSizeChip
import org.nsh07.pomodoro.ui.DetailPreviewTileSizeControlBar
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloMasonryThumbnailImage
import org.nsh07.pomodoro.ui.PtiloPreviewMasonryCard
import org.nsh07.pomodoro.ui.computeMicroMasonryPlan
import org.nsh07.pomodoro.ui.resolveManualPreviewTileSizeDp
import org.nsh07.pomodoro.ui.resolvePreviewAspectRatio
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear

/**
 * 专注瀑布流舞台（Focus Masonry Stage）：
 * 当用户在详情页点击「放大」或触底拉透进入推荐探索时，推荐区以 MD3E 浮层占据画布 84%+ 面积，
 * 原图退居顶部紧凑锚点胶囊（点击或按 Esc 立即返回），并支持按真实宽高比流畅浏览与无限续载。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialRelatedFocusStageOverlay(
    visible: Boolean,
    primaryIllust: IllustSummaryDto,
    primaryThumbUrl: String,
    items: List<IllustSummaryDto>,
    settings: PtiloSettings,
    isCompact: Boolean,
    hasMoreRelated: Boolean,
    loadingMoreRelated: Boolean,
    onLoadMoreRelated: (() -> Unit)?,
    onSelectWork: (IllustSummaryDto) -> Unit,
    onLongClickWork: ((IllustSummaryDto) -> Unit)?,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motionScheme.fastEffectsSpec()) + scaleIn(motionScheme.defaultSpatialSpec(), initialScale = 0.94f),
        exit = fadeOut(motionScheme.fastEffectsSpec()) + scaleOut(motionScheme.fastSpatialSpec(), targetScale = 0.96f),
        modifier = modifier.fillMaxSize()
    ) {
        var showSizeControls by remember { mutableStateOf(false) }
        val gridState = rememberLazyStaggeredGridState()
        val manualTileSizeDp = resolveManualPreviewTileSizeDp(settings)

        val shouldAutoLoadMore by remember(items.size, hasMoreRelated, loadingMoreRelated) {
            derivedStateOf {
                if (!hasMoreRelated || loadingMoreRelated || items.isEmpty()) return@derivedStateOf false
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisible >= (items.size - 4).coerceAtLeast(0)
            }
        }
        LaunchedEffect(shouldAutoLoadMore) {
            if (shouldAutoLoadMore) {
                onLoadMoreRelated?.invoke()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.scrim.copy(alpha = 0.44f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(if (isCompact) 24.dp else 28.dp),
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth(if (isCompact) 0.95f else 0.88f)
                    .fillMaxHeight(if (isCompact) 0.90f else 0.88f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 顶部原图锚点胶囊 + 尺寸控制 + 返回按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                ) {
                                    PtiloAsyncImage(
                                        url = primaryThumbUrl,
                                        settings = settings,
                                        contentDescription = primaryIllust.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "相关作品推荐 · ${items.size}",
                                        style = typography.titleSmallEmphasized,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "源自《${primaryIllust.title.ifBlank { "无题" }}》 · 点此返回原图",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        DetailPreviewTileSizeChip(
                            settings = settings,
                            expanded = showSizeControls,
                            onToggle = { showSizeControls = !showSizeControls }
                        )

                        FilledTonalIconButton(
                            onClick = onDismiss,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.clear),
                                contentDescription = "返回原图",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DetailPreviewTileSizeControlBar(
                        visible = showSizeControls,
                        settings = settings,
                        onUpdateSettings = onUpdateSettings
                    )

                    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val plan = computeMicroMasonryPlan(
                            widthDp = maxWidth.value,
                            manualTileSizeDp = manualTileSizeDp,
                            focusStage = true,
                            gapDp = 10f
                        )
                        LazyVerticalStaggeredGrid(
                            state = gridState,
                            columns = StaggeredGridCells.Fixed(plan.columns),
                            horizontalArrangement = Arrangement.spacedBy(plan.gapDp.dp),
                            verticalItemSpacing = plan.gapDp.dp,
                            contentPadding = PaddingValues(bottom = 12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items, key = { "focus_related_${it.id}" }) { work ->
                                val ratio = resolvePreviewAspectRatio(work.width, work.height)
                                PtiloPreviewMasonryCard(
                                    work = work,
                                    onSelect = { selected ->
                                        onDismiss()
                                        onSelectWork(selected)
                                    },
                                    onLongClick = onLongClickWork,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(ratio)
                                ) { target ->
                                    PtiloMasonryThumbnailImage(work = target, settings = settings)
                                }
                            }

                            if (onLoadMoreRelated != null && (hasMoreRelated || loadingMoreRelated)) {
                                item(span = StaggeredGridItemSpan.FullLine, key = "focus_related_load_more") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (loadingMoreRelated) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                Text(
                                                    text = "正在加载更多相关推荐…",
                                                    style = typography.labelMedium,
                                                    color = colorScheme.onSurfaceVariant
                                                )
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = onLoadMoreRelated,
                                                shape = CircleShape,
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = colorScheme.secondaryContainer,
                                                    contentColor = colorScheme.onSecondaryContainer
                                                ),
                                                modifier = Modifier.height(36.dp)
                                            ) {
                                                Text("加载更多相关推荐", style = typography.labelMedium)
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
    }
}
