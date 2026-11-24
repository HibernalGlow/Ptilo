package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.PtiloNovelFeedList
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.infrastructure.network.shaft.ShaftSeriesRankItem
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DiscoverSubChannelView(
    channel: ShaftDiscoverSubChannel,
    shelfState: PtiloDiscoverShelfState,
    settings: PtiloSettings,
    gridMinDp: Dp,
    bottomPadding: Dp,
    horizontalPad: Dp,
    selectedId: Long?,
    onBack: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onArticleClick: (SpotlightArticleDto) -> Unit,
    modifier: Modifier = Modifier
) {
    val navigation = LocalNovelNavigation.current
    val openArtistFromLocal = LocalPtiloOpenArtist.current
    val downloadUseCases: DownloadAndTaskUseCases = koinInject()
    var activeSeriesDialog by remember(channel) { mutableStateOf<ShaftSeriesRankItem?>(null) }

    val isNovelMode = channel != ShaftDiscoverSubChannel.SERIES_RANK && shelfState.subChannelWorkType.value == "novel"
    val isEmpty = shelfState.subChannelItems.value.isEmpty() &&
        shelfState.subChannelNovels.value.isEmpty() &&
        shelfState.subChannelArticles.value.isEmpty() &&
        shelfState.subChannelUsers.value.isEmpty() &&
        shelfState.subChannelArtistRanks.value.isEmpty() &&
        shelfState.subChannelSeriesRanks.value.isEmpty()

    activeSeriesDialog?.let { series ->
        if (series.type == "novel" && navigation != null) {
            PtiloNovelSeriesDialog(
                seriesId = series.seriesId,
                initialTitle = series.title,
                pixivUseCases = navigation.pixiv,
                onOpenNovel = { novelId -> navigation.open(novelId, null) },
                onDismiss = { activeSeriesDialog = null }
            )
        } else if (navigation != null) {
            PtiloIllustSeriesDialog(
                seriesId = series.seriesId,
                initialTitle = series.title,
                settings = settings,
                pixivUseCases = navigation.pixiv,
                downloadUseCases = downloadUseCases,
                onSelectIllust = onSelectIllust,
                onShowMessage = {},
                onDismiss = { activeSeriesDialog = null }
            )
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val recallRequest = if (navigation == null) null else when {
            channel.isUser && shelfState.subChannelUsers.value.isNotEmpty() -> ptiloRecallRequest(
                PtiloRecallSourceIds.RANKING_ARTISTS, navigation.accountId,
                "contentType" to RecallContentTypes.ARTIST,
                "sort" to if (channel == ShaftDiscoverSubChannel.ARTIST_AVG_RANK) "avg" else "total"
            )
            shelfState.subChannelItems.value.isNotEmpty() && PtiloDiscoverWorkShelf.forChannel(channel) != null ->
                discoverShelfRecallRequest(channel, navigation.accountId)
            else -> null
        }
        DiscoverSubChannelHeader(
            channel = channel,
            onBack = onBack,
            recallRequest = recallRequest,
            onRecall = { navigation?.openRecall(it) },
            trailing = {
                if (!channel.isArticle && !channel.isUser && channel != ShaftDiscoverSubChannel.SERIES_RANK && !isNovelMode) {
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.DISCOVER, settings)
                }
            }
        )

        DiscoverRankFilterBar(channel = channel, shelfState = shelfState)

        when {
            shelfState.subChannelLoading.value && isEmpty -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator(
                        modifier = Modifier.semantics { contentDescription = "正在加载${channel.title}" }
                    )
                }
            }
            shelfState.subChannelError.value != null && isEmpty -> {
                ExpressiveEmptyCard(
                    title = "${channel.title}加载失败",
                    subtitle = shelfState.subChannelError.value.orEmpty(),
                    actionLabel = "重试",
                    onAction = { shelfState.openSubChannel(channel) }
                )
            }
            channel.isArticle -> {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 232.dp),
                    contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(shelfState.subChannelArticles.value, key = { it.id }) { article ->
                        PixivisionCard(
                            article = article,
                            settings = settings,
                            onClick = { onArticleClick(article) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            channel == ShaftDiscoverSubChannel.SERIES_RANK -> {
                DiscoverSeriesRankList(
                    items = shelfState.subChannelSeriesRanks.value,
                    settings = settings,
                    bottomPadding = bottomPadding,
                    hasMore = shelfState.subChannelNextCursor.value != null,
                    isLoading = shelfState.subChannelLoading.value,
                    onLoadMore = { shelfState.loadMoreSubChannel() },
                    onOpenSeries = { activeSeriesDialog = it },
                    onOpenAuthor = { uid, name -> openArtistFromLocal?.invoke(uid, name) }
                )
            }
            channel.isUser && shelfState.subChannelArtistRanks.value.isNotEmpty() -> {
                DiscoverArtistRankList(
                    items = shelfState.subChannelArtistRanks.value,
                    settings = settings,
                    bottomPadding = bottomPadding,
                    hasMore = shelfState.subChannelNextCursor.value != null,
                    isLoading = shelfState.subChannelLoading.value,
                    onLoadMore = { shelfState.loadMoreSubChannel() },
                    onOpenArtist = { uid, name -> openArtistFromLocal?.invoke(uid, name) },
                    onSelectIllust = onSelectIllust
                )
            }
            channel.isUser -> {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 180.dp),
                    contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(shelfState.subChannelUsers.value, key = { it.id }) { user ->
                        Surface(
                            onClick = { openArtistFromLocal?.invoke(user.id, user.name) },
                            shape = shapes.largeIncreased,
                            color = colorScheme.surfaceContainerLow,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth().semantics {
                                role = Role.Button
                                contentDescription = "画师：${user.name}，账号：@${user.account}"
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PtiloAuthorAvatar(
                                    avatarUrl = user.avatarUrl,
                                    authorName = user.name,
                                    settings = settings,
                                    size = 46.dp
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = user.name,
                                        style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${user.account}",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
            isNovelMode -> {
                val novels = shelfState.subChannelNovels.value
                PtiloNovelFeedList(
                    snapshot = FeedSnapshot(
                        items = novels.map { NovelFeedEntry(it) },
                        nextCursor = shelfState.subChannelNextCursor.value,
                        loading = shelfState.subChannelLoading.value,
                        loaded = !shelfState.subChannelLoading.value,
                        error = shelfState.subChannelError.value
                    ),
                    bottomPadding = bottomPadding + 20.dp,
                    onRefresh = { shelfState.openSubChannel(channel) },
                    onRetry = { shelfState.openSubChannel(channel) },
                    onLoadMore = { shelfState.loadMoreSubChannel() },
                    onOpenNovel = { novel -> navigation?.selectNovel?.invoke(novel) },
                    onOpenAuthor = { uid, name -> openArtistFromLocal?.invoke(uid, name) },
                    onSearchTag = { tag -> navigation?.search?.invoke(tag) }
                )
            }
            else -> {
                key(channel, shelfState.subChannelWorkType.value) {
                    PtiloIllustFeedLayout(
                        items = shelfState.subChannelItems.value,
                        settings = settings,
                        layoutMode = settings.discoverFeedLayout,
                        selectedId = selectedId,
                        bottomPadding = bottomPadding + 20.dp,
                        minCardWidth = gridMinDp,
                        spacing = 8.dp,
                        hasMore = shelfState.subChannelNextCursor.value != null,
                        isLoading = shelfState.subChannelLoading.value,
                        autoLoadMore = settings.autoLoadMoreRecommendations && shelfState.subChannelError.value == null,
                        onLoadMore = { shelfState.loadMoreSubChannel() },
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload
                    )
                }
            }
        }
    }
}

private fun discoverShelfRecallRequest(channel: ShaftDiscoverSubChannel, accountId: Long?) = ptiloRecallRequest(
    PtiloRecallSourceIds.DISCOVER_WORKS, accountId,
    "contentType" to RecallContentTypes.ARTWORK,
    "shelf" to channel.name
)

@Composable
private fun DiscoverSubChannelHeader(
    channel: ShaftDiscoverSubChannel,
    onBack: () -> Unit,
    recallRequest: RecallSessionRequest?,
    onRecall: (RecallSessionRequest) -> Unit,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FilledTonalIconButton(
            onClick = onBack,
            shape = CircleShape,
            modifier = Modifier.size(48.dp).semantics {
                role = Role.Button
                contentDescription = "返回发现页"
            }
        ) {
            Icon(painterResource(Res.drawable.arrow_back), contentDescription = null)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = channel.title,
                style = typography.titleLargeEmphasized,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (channel.subtitle.isNotBlank()) {
                Text(
                    text = channel.subtitle,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (recallRequest != null) {
            PtiloRecallEntryAction(recallRequest, onRecall, contentDescription = "回顾${channel.title}")
        }
        trailing()
    }
}

@Preview(name = "发现子频道 · 回顾入口 · 360dp", widthDp = 360, heightDp = 112)
@Composable
private fun DiscoverSubChannelHeaderPreview() {
    val channel = ShaftDiscoverSubChannel.BOOKMARK_RANK
    TomatoTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.TopCenter) {
                DiscoverSubChannelHeader(
                    channel = channel,
                    onBack = {},
                    recallRequest = discoverShelfRecallRequest(channel, 1L),
                    onRecall = {},
                    trailing = {
                        CompositionLocalProvider(LocalPtiloUpdateFeedLayout provides { _, _ -> }) {
                            PtiloFeedLayoutSwitch(FeedLayoutDestination.DISCOVER, PtiloSettings())
                        }
                    }
                )
            }
        }
    }
}
