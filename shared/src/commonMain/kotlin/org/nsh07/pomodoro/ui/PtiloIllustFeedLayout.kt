package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    hasMore: Boolean,
    isLoading: Boolean,
    minCardWidth: Dp,
    spacing: Dp,
    autoLoadMore: Boolean = false,
    onLoadMore: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier
) {
    when (layoutMode) {
        FeedLayoutMode.MASONRY -> {
            val state = rememberLazyStaggeredGridState()
            FeedLoadMoreEffect(state, autoLoadMore, hasMore, isLoading, onLoadMore)
            LazyVerticalStaggeredGrid(
                state = state,
                columns = StaggeredGridCells.Adaptive(minSize = minCardWidth),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalItemSpacing = spacing,
                modifier = modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { illust ->
                    PtiloIllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
                if (hasMore) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        FeedLoadMoreButtonContent(hasMore, isLoading, onLoadMore)
                    }
                }
            }
        }
        FeedLayoutMode.SOCIAL -> {
            if (settings.socialPostColumnMode == SocialPostColumnMode.SINGLE) {
                val state = rememberLazyListState()
                FeedLoadMoreEffect(state, autoLoadMore, hasMore, isLoading, onLoadMore)
                LazyColumn(
                    state = state,
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    modifier = modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { illust ->
                        PtiloSocialIllustPost(
                            illust = illust,
                            settings = settings,
                            selected = illust.id == selectedId,
                            onClick = { onSelectIllust(illust) },
                            onDownload = { onQuickDownload(illust) }
                        )
                    }
                    item { FeedLoadMoreButtonContent(hasMore, isLoading, onLoadMore) }
                }
            } else {
                val state = rememberLazyGridState()
                FeedLoadMoreEffect(state, autoLoadMore, hasMore, isLoading, onLoadMore)
                LazyVerticalGrid(
                    state = state,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    modifier = modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { illust ->
                        PtiloSocialIllustPost(
                            illust = illust,
                            settings = settings,
                            selected = illust.id == selectedId,
                            onClick = { onSelectIllust(illust) },
                            onDownload = { onQuickDownload(illust) }
                        )
                    }
                    item { FeedLoadMoreButtonContent(hasMore, isLoading, onLoadMore) }
                }
            }
        }
    }
}

@Composable
private fun FeedLoadMoreButtonContent(
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit
) {
    if (hasMore) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                Text(if (isLoading) "正在加载更多..." else "加载更多作品")
            }
        }
    }
}

@Composable
private fun FeedLoadMoreEffect(
    state: LazyListState,
    autoLoadMore: Boolean,
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit
) {
    if (!autoLoadMore) return
    LaunchedEffect(state, hasMore, isLoading) {
        snapshotFlow {
            val info = state.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 5
        }.collect { nearBottom ->
            if (nearBottom && hasMore && !isLoading) onLoadMore()
        }
    }
}

@Composable
private fun FeedLoadMoreEffect(
    state: LazyGridState,
    autoLoadMore: Boolean,
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit
) {
    if (!autoLoadMore) return
    LaunchedEffect(state, hasMore, isLoading) {
        snapshotFlow {
            val info = state.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 5
        }.collect { nearBottom ->
            if (nearBottom && hasMore && !isLoading) onLoadMore()
        }
    }
}

@Composable
private fun FeedLoadMoreEffect(
    state: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState,
    autoLoadMore: Boolean,
    hasMore: Boolean,
    isLoading: Boolean,
    onLoadMore: () -> Unit
) {
    if (!autoLoadMore) return
    LaunchedEffect(state, hasMore, isLoading) {
        snapshotFlow {
            val info = state.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 5
        }.collect { nearBottom ->
            if (nearBottom && hasMore && !isLoading) onLoadMore()
        }
    }
}
