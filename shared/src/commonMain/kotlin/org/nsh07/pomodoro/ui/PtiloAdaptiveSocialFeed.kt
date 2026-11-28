package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.PtiloSettings

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun <T> PtiloAdaptiveSocialFeed(
    items: List<T>,
    illustOf: (T) -> IllustSummaryDto?,
    itemKey: (Int, T) -> Any,
    settings: PtiloSettings,
    selectedId: Long?,
    padding: PaddingValues,
    spacing: Dp,
    autoLoad: Boolean,
    onLoadMore: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onLongClickIllust: ((IllustSummaryDto) -> Unit)? = null,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    itemContent: @Composable (IllustSummaryDto, @Composable () -> Unit) -> Unit = { _, card -> card() },
    onViewportChange: ((Int, Int) -> Unit)? = null,
    progressController: PtiloFeedProgressController? = null,
    resolveItemIndex: (Int) -> Int = { it },
    renderPost: @Composable (T) -> Unit
) {
    val motion = motionScheme
    val rows = remember(items) { groupSocialFeedRows(items, illustOf) }
    val hasHeader = header != null
    val reportRowViewport: ((Int, Int) -> Unit)? = if (progressController != null || onViewportChange != null) {
        { rowIndex, offset ->
            val adjustedRow = if (hasHeader) (rowIndex - 1).coerceAtLeast(0) else rowIndex
            val anchorItemIndex = rows.getOrNull(adjustedRow)?.anchorIndex ?: adjustedRow
            onViewportChange?.invoke(anchorItemIndex + (if (hasHeader) 1 else 0), offset)
        }
    } else null
    val resolveRowScrollTarget: (Int, Float) -> Int = { targetItemIndex, ratio ->
        if (targetItemIndex == 0 && ratio == 0f) {
            0
        } else {
            val mappedIndex = resolveItemIndex(targetItemIndex)
            val rowIdx = rows.indexOfFirst { it.anchorIndex == mappedIndex || it.partnerIndex == mappedIndex }
                .takeIf { it != -1 }
                ?: mappedIndex.coerceIn(0, rows.lastIndex.coerceAtLeast(0))
            rowIdx + (if (hasHeader) 1 else 0)
        }
    }

    @Composable
    fun RenderSocialRow(row: SocialFeedRow) {
        val anchor = items[row.anchorIndex]
        val first = illustOf(anchor)
        val second = row.partnerIndex?.let { illustOf(items[it]) }
        when {
            first != null && second != null -> CompactSocialPostGroup(
                first = first,
                second = second,
                settings = settings
            ) { illust, mediaHeight ->
                key(illust.id) {
                    itemContent(illust) {
                        CompactSocialPostTile(
                            illust = illust,
                            settings = settings,
                            mediaHeight = mediaHeight,
                            selected = illust.id == selectedId,
                            onOpen = { onSelectIllust(illust) },
                            onDownload = { onQuickDownload(illust) },
                            onLongClick = onLongClickIllust?.let { handler -> { handler(illust) } }
                        )
                    }
                }
            }
            first != null -> Box(Modifier.fillMaxWidth()) { renderPost(anchor) }
            else -> renderPost(anchor)
        }
    }

    val socialMinWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX).dp
    val multiColumnThreshold = settings.socialMultiColumnThresholdDp.coerceIn(
        SOCIAL_MULTI_COLUMN_THRESHOLD_MIN,
        SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
    ).dp
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth >= multiColumnThreshold) {
            val gridState = rememberPtiloSafeStaggeredGridState()
            val effectiveMinWidth = resolveSocialGridCellMinWidth(maxWidth, spacing, socialMinWidth)
            LaunchedEffect(gridState, progressController, rows, hasHeader) {
                progressController?.bindScroller { index, offsetRatio ->
                    gridState.animateScrollToItem(resolveRowScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                }
            }
            PtiloScrollToTopEffect { gridState.animateScrollToItem(0) }
            ViewportChangeEffect({ gridState.firstVisibleItemIndex }, { gridState.firstVisibleItemScrollOffset }, reportRowViewport)
            LaunchedEffect(gridState.isScrollInProgress) {
                if (gridState.isScrollInProgress) PtiloBookmarkArtistCueStore.dismiss()
            }
            FeedLoadMoreEffect(gridState, autoLoad, onLoadMore) {
                gridState.layoutInfo?.let { info ->
                    isNearFeedEnd(info.totalItemsCount, info.visibleItemsInfo.maxOfOrNull { it.index })
                } ?: false
            }
            PtiloSafeLazyVerticalStaggeredGrid(
                minCellWidth = effectiveMinWidth,
                state = gridState,
                contentPadding = padding,
                horizontalSpacing = spacing,
                verticalItemSpacing = spacing,
                modifier = Modifier
                    .fillMaxSize()
                    .ptiloStepScroll(
                        enabled = settings.feedPresentation.socialSwipeStepScroll,
                        thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp,
                        state = gridState
                    )
            ) {
                if (header != null) item(span = StaggeredGridItemSpan.FullLine) { header() }
                items(rows, key = { itemKey(it.anchorIndex, items[it.anchorIndex]) }) { row ->
                    Box(
                        Modifier.animateItem(
                            fadeInSpec = motion.fastEffectsSpec(),
                            placementSpec = motion.defaultSpatialSpec(),
                            fadeOutSpec = motion.fastEffectsSpec()
                        )
                    ) {
                        RenderSocialRow(row)
                    }
                }
                if (footer != null) item(span = StaggeredGridItemSpan.FullLine) { footer() }
            }
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(listState, progressController, rows, hasHeader) {
                progressController?.bindScroller { index, offsetRatio ->
                    listState.animateScrollToItem(resolveRowScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                }
            }
            PtiloScrollToTopEffect { listState.animateScrollToItem(0) }
            ViewportChangeEffect({ listState.firstVisibleItemIndex }, { listState.firstVisibleItemScrollOffset }, reportRowViewport)
            LaunchedEffect(listState.isScrollInProgress) {
                if (listState.isScrollInProgress) PtiloBookmarkArtistCueStore.dismiss()
            }
            FeedLoadMoreEffect(listState, autoLoad, onLoadMore) {
                with(listState.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
            }
            LazyColumn(
                state = listState,
                contentPadding = padding,
                verticalArrangement = Arrangement.spacedBy(spacing),
                modifier = Modifier
                    .fillMaxSize()
                    .ptiloStepScroll(
                        enabled = settings.feedPresentation.socialSwipeStepScroll,
                        thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp,
                        state = listState
                    )
            ) {
                if (header != null) item { header() }
                items(rows, key = { itemKey(it.anchorIndex, items[it.anchorIndex]) }) { row ->
                    Box(
                        Modifier.animateItem(
                            fadeInSpec = motion.fastEffectsSpec(),
                            placementSpec = motion.defaultSpatialSpec(),
                            fadeOutSpec = motion.fastEffectsSpec()
                        )
                    ) {
                        RenderSocialRow(row)
                    }
                }
                if (footer != null) item { footer() }
            }
        }
    }
}

internal val SocialFeedMaxWidth = 960.dp
private val GroupPadding = 8.dp
private val TilePadding = 7.dp
private val GroupGutter = 4.dp

@Composable
private fun CompactSocialPostGroup(
    first: IllustSummaryDto,
    second: IllustSummaryDto,
    settings: PtiloSettings,
    tile: @Composable (IllustSummaryDto, Dp) -> Unit
) {
    val firstRatio = illustMediaAspectRatio(first)
    val secondRatio = illustMediaAspectRatio(second)
    BoxWithConstraints(Modifier.widthIn(max = SocialFeedMaxWidth).fillMaxWidth()) {
        val available = (maxWidth - GroupPadding * 2 - GroupGutter).coerceAtLeast(1.dp)
        val share = if (available >= 380.dp) {
            (firstRatio / (firstRatio + secondRatio)).coerceIn(0.38f, 0.62f)
        } else 0.5f
        val maxMediaHeight = (settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX) * 0.72f).dp
        val mediaHeight = minOf(
            (available * share - TilePadding * 2) / firstRatio,
            (available * (1f - share) - TilePadding * 2) / secondRatio,
            maxMediaHeight
        ).coerceAtLeast(64.dp)
        Surface(
            shape = RoundedCornerShape(settings.cardCornerRadiusDp.coerceIn(16, 30).dp),
            color = colorScheme.surfaceContainerLow
        ) {
            Row(
                Modifier.fillMaxWidth().padding(GroupPadding),
                horizontalArrangement = Arrangement.spacedBy(GroupGutter),
                verticalAlignment = Alignment.Top
            ) {
                Box(Modifier.weight(share)) { tile(first, mediaHeight) }
                Box(Modifier.weight(1f - share)) { tile(second, mediaHeight) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactSocialPostTile(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    mediaHeight: Dp,
    selected: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val highlightedDetailId by PtiloDetailHighlightStore.highlightedIllustId.collectAsState()
    val isHighlighted = selected || (illust.id == highlightedDetailId)

    val mediaUrl = remember(illust.pageUrls, illust.previewUrl) { resolveIllustMediaUrls(illust).firstOrNull().orEmpty() }
    val containerColor by animateColorAsState(
        targetValue = if (isHighlighted) colorScheme.primaryContainer.copy(alpha = 0.35f) else colorScheme.surfaceContainerLow,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "compactTileColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isHighlighted) 2.5.dp else 0.dp,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "compactTileBorderWidth"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isHighlighted) colorScheme.primary else Color.Transparent,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "compactTileBorderColor"
    )
    val tileBorder = remember(borderWidth, borderColor) {
        if (borderWidth > 0.dp && borderColor.alpha > 0f) BorderStroke(borderWidth, borderColor) else null
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isHighlighted) 1f else 0f)
            .clip(shapes.medium)
            .ptiloSecondaryMenuTrigger(onLongClick)
            .combinedClickable(
                onClick = {
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    onOpen()
                },
                onLongClick = onLongClick
            ),
        shape = shapes.medium,
        color = containerColor,
        contentColor = if (isHighlighted) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        border = tileBorder
    ) {
        Column(
            Modifier.padding(TilePadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val information = settings.socialCardInformation
            if (information.style != CardInfoStyle.MINIMAL) SocialPostAuthor(illust, settings, compact = true)
            SocialPostImage(
                url = mediaUrl,
                settings = settings,
                contentDescription = illust.title.ifBlank { "插画作品" },
                modifier = Modifier.fillMaxWidth().height(mediaHeight),
                shape = shapes.small,
                overlayIllust = illust,
                compact = true,
                onDownload = onDownload
            )
            SocialPostCaptionBelow(illust, information, compact = true)
            SocialPostFooter(illust, information, compact = true, onDownload = onDownload, settings = settings)
        }
    }
}
