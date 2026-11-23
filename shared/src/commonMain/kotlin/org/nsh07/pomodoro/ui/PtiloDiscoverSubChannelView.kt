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
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings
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
    val isEmpty = shelfState.subChannelItems.value.isEmpty() &&
        shelfState.subChannelArticles.value.isEmpty() &&
        shelfState.subChannelUsers.value.isEmpty()

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Expressive SubChannel Header Bar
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
            if (channel.isUser && navigation != null && shelfState.subChannelUsers.value.isNotEmpty()) {
                PtiloRecallEntryAction(
                    request = ptiloRecallRequest(
                        PtiloRecallSourceIds.RANKING_ARTISTS, navigation.accountId,
                        "contentType" to "artist",
                        "sort" to if (channel == ShaftDiscoverSubChannel.ARTIST_AVG_RANK) "avg" else "total"
                    ),
                    onOpen = navigation::openRecall,
                    contentDescription = "回顾${channel.title}"
                )
            }
            if (!channel.isArticle && !channel.isUser) {
                PtiloFeedLayoutSwitch(FeedLayoutDestination.DISCOVER, settings)
            }
        }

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
            else -> {
                key(channel) {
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
