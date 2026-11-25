package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.keyboard_arrow_right

/** 推荐画师「更多」视图中一位画师及其已加载的作品。 */
internal data class RecommendedArtistSection(
    val artist: UserSummaryDto,
    val works: List<IllustSummaryDto> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false
)

/**
 * 推荐画师分组视图：每位画师一个分节标题，下面按设置展示其若干作品。
 * 直接复用全站信息流的瀑布流卡片与社交信息流贴文，并共享 [FeedLayoutMode] 切换。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloRecommendedArtistsFeed(
    sections: List<RecommendedArtistSection>,
    settings: PtiloSettings,
    layoutMode: FeedLayoutMode,
    selectedId: Long?,
    previewCount: Int,
    hasMore: Boolean,
    loadingMore: Boolean,
    loadError: String?,
    onLoadMore: () -> Unit,
    onArtistShown: (UserSummaryDto) -> Unit,
    onRetryArtist: (UserSummaryDto) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
    minCardWidth: Dp = 150.dp,
    spacing: Dp = 10.dp
) {
    val padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    val autoLoad = hasMore && !loadingMore && loadError == null

    if (layoutMode == FeedLayoutMode.MASONRY) {
        val state = rememberLazyStaggeredGridState()
        FeedLoadMoreEffect(state, autoLoad, onLoadMore) {
            with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
        }
        LazyVerticalStaggeredGrid(
            state = state,
            columns = StaggeredGridCells.Adaptive(minCardWidth),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalItemSpacing = spacing,
            modifier = modifier.fillMaxSize()
        ) {
            sections.forEach { section ->
                item(key = "artist_${section.artist.id}", span = StaggeredGridItemSpan.FullLine) {
                    ArtistSectionHeader(section, settings, previewCount, onArtistShown, onRetryArtist, onOpenArtist)
                }
                section.works.forEach { illust ->
                    item(key = "work_${section.artist.id}_${illust.id}") {
                        PtiloIllustMasonryCard(
                            illust = illust,
                            settings = settings,
                            selected = illust.id == selectedId,
                            onClick = { onSelectIllust(illust) },
                            onDownload = { onQuickDownload(illust) },
                            onSelectPage = { index ->
                                settings.rememberSocialImagePage(illust.id, index)
                                onSelectIllust(illust)
                            }
                        )
                    }
                }
                if (section.works.isEmpty()) {
                    item(key = "status_${section.artist.id}", span = StaggeredGridItemSpan.FullLine) {
                        ArtistWorksStatus(section)
                    }
                }
            }
            if (hasMore || loadingMore || loadError != null) {
                item(key = "artist_footer", span = StaggeredGridItemSpan.FullLine) {
                    ArtistFooter(hasMore, loadingMore, loadError, onLoadMore)
                }
            }
        }
    } else {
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
            sections.forEach { section ->
                item(key = "artist_${section.artist.id}") {
                    ArtistSectionHeader(section, settings, previewCount, onArtistShown, onRetryArtist, onOpenArtist)
                }
                items(section.works, key = { "work_${section.artist.id}_${it.id}" }) { illust ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = SocialFeedMaxWidth).fillMaxWidth()) {
                            PtiloSocialIllustPost(
                                illust = illust,
                                settings = settings,
                                selected = illust.id == selectedId,
                                onClick = { onSelectIllust(illust) },
                                onDownload = { onQuickDownload(illust) },
                                onSelectPage = { index -> settings.rememberSocialImagePage(illust.id, index); onSelectIllust(illust) }
                            )
                        }
                    }
                }
                if (section.works.isEmpty()) {
                    item(key = "status_${section.artist.id}") { ArtistWorksStatus(section) }
                }
            }
            if (hasMore || loadingMore || loadError != null) {
                item(key = "artist_footer") { ArtistFooter(hasMore, loadingMore, loadError, onLoadMore) }
            }
        }
    }
}

@Composable
private fun ArtistSectionHeader(
    section: RecommendedArtistSection,
    settings: PtiloSettings,
    previewCount: Int,
    onArtistShown: (UserSummaryDto) -> Unit,
    onRetryArtist: (UserSummaryDto) -> Unit,
    onOpenArtist: (Long, String) -> Unit
) {
    LaunchedEffect(section.artist.id, previewCount) { onArtistShown(section.artist) }
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "查看画师 ${section.artist.name}") {
                    onOpenArtist(section.artist.id, section.artist.name)
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PtiloAuthorAvatar(
                avatarUrl = section.artist.avatarUrl,
                authorName = section.artist.name,
                settings = settings,
                size = 40.dp,
                borderColor = colorScheme.primary.copy(alpha = 0.25f)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = section.artist.name,
                    style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        section.artist.account.takeIf { it.isNotBlank() }?.let { append("@$it · ") }
                        append(
                            when {
                                section.failed -> "作品加载失败"
                                section.loading -> "正在加载作品…"
                                else -> "${section.works.size} 张作品"
                            }
                        )
                    },
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (section.failed) {
                TextButton(onClick = { onRetryArtist(section.artist) }) { Text("重试") }
            } else {
                Icon(
                    painter = painterResource(Res.drawable.keyboard_arrow_right),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistWorksStatus(section: RecommendedArtistSection) {
    if (section.loading) {
        LinearWavyProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
    } else if (!section.failed) {
        Text(
            text = "该画师暂无可展示的公开作品",
            style = typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistFooter(
    hasMore: Boolean,
    loadingMore: Boolean,
    loadError: String?,
    onLoadMore: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when {
            loadingMore -> LinearWavyProgressIndicator(Modifier.fillMaxWidth(0.4f))
            loadError != null -> {
                Text(loadError, style = typography.bodySmall, color = colorScheme.error)
                TextButton(onClick = onLoadMore) { Text("重试") }
            }
            hasMore -> FilledTonalButton(onClick = onLoadMore, shape = CircleShape) {
                Text("加载更多画师")
            }
        }
    }
}
