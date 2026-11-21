package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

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
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    itemContent: @Composable (IllustSummaryDto, @Composable () -> Unit) -> Unit = { _, card -> card() },
    renderPost: @Composable (T) -> Unit
) {
    val rows = remember(items) { groupSocialFeedRows(items, illustOf) }
    val state = rememberLazyListState()
    FeedLoadMoreEffect(state, autoLoad, onLoadMore) {
        with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
    }
    LazyColumn(
        state = state,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(spacing),
        modifier = modifier.fillMaxSize()
    ) {
        if (header != null) item { header() }
        items(rows, key = { itemKey(it.anchorIndex, items[it.anchorIndex]) }) { row ->
            val anchor = items[row.anchorIndex]
            val first = illustOf(anchor)
            val second = row.partnerIndex?.let { illustOf(items[it]) }
            when {
                first != null && second != null -> CompactSocialPostGroup(first, second) { illust, mediaHeight ->
                    itemContent(illust) {
                        CompactSocialPostTile(
                            illust, settings, mediaHeight, selected = illust.id == selectedId,
                            onOpen = { onSelectIllust(illust) },
                            onDownload = { onQuickDownload(illust) }
                        )
                    }
                }
                first != null && isMergeableSinglePost(first) -> Box(Modifier.widthIn(max = 360.dp)) {
                    renderPost(anchor)
                }
                else -> renderPost(anchor)
            }
        }
        if (footer != null) item { footer() }
    }
}

@Composable
private fun CompactSocialPostGroup(
    first: IllustSummaryDto,
    second: IllustSummaryDto,
    tile: @Composable (IllustSummaryDto, Dp) -> Unit
) {
    val gutter = 4.dp
    val firstRatio = illustMediaAspectRatio(first)
    val secondRatio = illustMediaAspectRatio(second)
    val firstShare = (firstRatio / (firstRatio + secondRatio)).coerceIn(0.38f, 0.62f)
    BoxWithConstraints(Modifier.widthIn(max = 880.dp).fillMaxWidth()) {
        val width = (maxWidth - gutter).coerceAtLeast(1.dp)
        val height = minOf(width * firstShare / firstRatio, width * (1f - firstShare) / secondRatio, 400.dp)
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(gutter)
            ) {
                Box(Modifier.weight(firstShare)) { tile(first, height) }
                Box(Modifier.weight(1f - firstShare)) { tile(second, height) }
            }
        }
    }
}

@Composable
private fun CompactSocialPostTile(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    mediaHeight: Dp,
    selected: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit
) {
    val bookmarked = rememberSocialPostBookmark(illust)
    val mediaUrl = remember(illust) { resolveIllustMediaUrls(illust).firstOrNull().orEmpty() }
    val openArtist = LocalPtiloOpenArtist.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column {
            PtiloAsyncImage(
                url = mediaUrl,
                settings = settings,
                contentDescription = illust.title.ifBlank { "插画作品" },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(mediaHeight.coerceAtLeast(48.dp))
                    .clickable(role = Role.Button, onClickLabel = "打开作品", onClick = onOpen)
            )
            val artistLine = illust.authorName.ifBlank { "未知画师" } +
                if (settings.cardShowBadges && illust.isR18) " · R-18" else ""
            val artistAction = if (openArtist != null && illust.authorId > 0) {
                Modifier.clickable(role = Role.Button, onClickLabel = "查看画师") {
                    openArtist(illust.authorId, illust.authorName)
                }
            } else Modifier
            Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                if (settings.cardShowTitle && illust.title.isNotBlank()) {
                    Text(illust.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (settings.cardShowAuthor) {
                    Text(
                        artistLine, modifier = artistAction,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (settings.cardShowBookmarks) {
                    Text("收藏 ${illust.totalBookmarks}", style = MaterialTheme.typography.labelSmall)
                }
            }
            Box(Modifier.align(Alignment.End)) {
                SocialPostActions(illust, settings, bookmarked, onDownload)
            }
        }
    }
}
