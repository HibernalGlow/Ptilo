package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

@Composable
internal fun PtiloIllustFeedLayout(
    items: List<IllustSummaryDto>,
    settings: PtiloSettings,
    layoutMode: FeedLayoutMode,
    selectedId: Long?,
    bottomPadding: Dp,
    hasMore: Boolean = false,
    isLoading: Boolean = false,
    minCardWidth: Dp,
    spacing: Dp,
    autoLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier,
    multiSelectMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onLongClickIllust: ((IllustSummaryDto) -> Unit)? = null,
    itemKey: (Int, IllustSummaryDto) -> Any = { _, illust -> illust.id },
    loadMoreLabel: String = "加载更多作品",
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    itemContent: @Composable (IllustSummaryDto, @Composable () -> Unit) -> Unit = { _, card -> card() },
    onViewportChange: ((Int, Int) -> Unit)? = null
) {
    val card: @Composable (IllustSummaryDto) -> Unit = { illust ->
        itemContent(illust) {
            val selected = if (multiSelectMode) illust.id in selectedIds else illust.id == selectedId
            val open = { onSelectIllust(illust) }
            val openPage = { index: Int ->
                if (!multiSelectMode) settings.rememberSocialImagePage(illust.id, index)
                open()
            }
            val download = { onQuickDownload(illust) }
            val longClick = onLongClickIllust?.let { handler -> { handler(illust) } }
            when (layoutMode) {
                FeedLayoutMode.MASONRY -> PtiloIllustMasonryCard(
                    illust = illust,
                    settings = settings,
                    selected = selected,
                    multiSelectMode = multiSelectMode,
                    onClick = open,
                    onLongClick = longClick,
                    onDownload = download
                )
                FeedLayoutMode.SOCIAL -> PtiloSocialIllustPost(
                    illust = illust,
                    settings = settings,
                    selected = selected,
                    onClick = open,
                    onDownload = download,
                    onSelectPage = openPage,
                    onLongClick = longClick
                )
            }
        }
    }
    val endContent = footer ?: if (hasMore) {
        @Composable {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                    Text(if (isLoading) "正在加载更多..." else loadMoreLabel)
                }
            }
        }
    } else null
    val shouldAutoLoad = autoLoadMore && hasMore && !isLoading && items.isNotEmpty()
    val padding = PaddingValues(bottom = bottomPadding)
    val arrangement = Arrangement.spacedBy(spacing)

    when {
        layoutMode == FeedLayoutMode.MASONRY -> {
            val state = rememberLazyStaggeredGridState()
            ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, onViewportChange)
            FeedLoadMoreEffect(state, shouldAutoLoad, onLoadMore) {
                with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
            }
            LazyVerticalStaggeredGrid(
                state = state,
                columns = StaggeredGridCells.Adaptive(minCardWidth),
                contentPadding = padding,
                horizontalArrangement = arrangement,
                verticalItemSpacing = spacing,
                modifier = modifier.fillMaxSize()
            ) {
                if (header != null) item(span = StaggeredGridItemSpan.FullLine) { header() }
                itemsIndexed(items, key = itemKey) { _, illust -> card(illust) }
                if (endContent != null) item(span = StaggeredGridItemSpan.FullLine) { endContent() }
            }
        }
        settings.mergeSingleImagePosts -> PtiloAdaptiveSocialFeed(
            items = items,
            illustOf = { it },
            itemKey = itemKey,
            settings = settings,
            selectedId = selectedId,
            padding = padding,
            spacing = spacing,
            autoLoad = shouldAutoLoad,
            onLoadMore = onLoadMore,
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload,
            modifier = modifier,
            header = header,
            footer = endContent,
            itemContent = itemContent,
            renderPost = card
        )
        settings.socialPostColumnMode == SocialPostColumnMode.DOUBLE -> {
            val socialMinWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX).dp
            BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                val columns = if (maxWidth >= socialMinWidth * 2 + spacing) {
                    GridCells.Adaptive(minSize = socialMinWidth)
                } else {
                    GridCells.Fixed(2)
                }
                val state = rememberLazyGridState()
                ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, onViewportChange)
                FeedLoadMoreEffect(state, shouldAutoLoad, onLoadMore) {
                    with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
                }
                LazyVerticalGrid(
                    state = state,
                    columns = columns,
                    contentPadding = padding,
                    horizontalArrangement = arrangement,
                    verticalArrangement = arrangement,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
                    itemsIndexed(items, key = itemKey, span = { _, illust ->
                        GridItemSpan(socialPostSpan(illust, maxLineSpan))
                    }) { _, illust -> card(illust) }
                    if (endContent != null) item(span = { GridItemSpan(maxLineSpan) }) { endContent() }
                }
            }
        }
        else -> {
            val state = rememberLazyListState()
            ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, onViewportChange)
            FeedLoadMoreEffect(state, shouldAutoLoad, onLoadMore) {
                with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
            }
            LazyColumn(
                state = state,
                contentPadding = padding,
                verticalArrangement = arrangement,
                modifier = modifier.fillMaxSize()
            ) {
                if (header != null) item { header() }
                itemsIndexed(items, key = itemKey) { _, illust -> card(illust) }
                if (endContent != null) item { endContent() }
            }
        }
    }
}

internal fun isNearFeedEnd(total: Int, lastVisible: Int?): Boolean =
    lastVisible != null && lastVisible >= total - 6

@Composable
internal fun FeedLoadMoreEffect(
    state: Any,
    enabled: Boolean,
    onLoadMore: () -> Unit,
    isNearEnd: () -> Boolean
) {
    val loadMore by rememberUpdatedState(onLoadMore)
    val nearEnd by rememberUpdatedState(isNearEnd)
    if (enabled) {
        LaunchedEffect(state) {
            snapshotFlow { nearEnd() }.collect { if (it) loadMore() }
        }
    }
}
