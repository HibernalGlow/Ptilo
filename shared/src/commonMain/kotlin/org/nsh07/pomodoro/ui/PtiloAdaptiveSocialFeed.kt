package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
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
                                onDownload = { onQuickDownload(illust) }
                            )
                        }
                    }
                }
                first != null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    val maxWidth = if (isMergeableSinglePost(first)) 460.dp else SocialFeedMaxWidth
                    Box(Modifier.widthIn(max = maxWidth).fillMaxWidth()) { renderPost(anchor) }
                }
                else -> renderPost(anchor)
            }
        }
        if (footer != null) item { footer() }
    }
}

internal val SocialFeedMaxWidth = 840.dp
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
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = SocialFeedMaxWidth).fillMaxWidth()) {
            val available = (maxWidth - GroupPadding * 2 - GroupGutter).coerceAtLeast(1.dp)
            val share = if (available >= 380.dp) {
                (firstRatio / (firstRatio + secondRatio)).coerceIn(0.38f, 0.62f)
            } else 0.5f
            val mediaHeight = minOf(
                (available * share - TilePadding * 2) / firstRatio,
                (available * (1f - share) - TilePadding * 2) / secondRatio,
                360.dp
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
    val mediaUrl = remember(illust.pageUrls, illust.previewUrl) { resolveIllustMediaUrls(illust).firstOrNull().orEmpty() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) colorScheme.secondaryContainer else colorScheme.surfaceContainerLow,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "compactTileColor"
    )
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = containerColor,
        contentColor = if (selected) colorScheme.onSecondaryContainer else colorScheme.onSurface,
        border = if (selected) BorderStroke(1.dp, colorScheme.primary) else null
    ) {
        Column(
            Modifier.padding(TilePadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SocialPostAuthor(illust, settings, compact = true)
            PtiloAsyncImage(
                url = mediaUrl,
                settings = settings,
                contentDescription = illust.title.ifBlank { "插画作品" },
                contentScale = ContentScale.Fit,
                backgroundColor = colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().height(mediaHeight).clip(shapes.small)
            )
            SocialPostTitle(illust, settings, compact = true)
            SocialPostFooter(illust, settings, compact = true, onDownload)
        }
    }
}
