package org.nsh07.pomodoro.ui.recall

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallItem

/**
 * 异构 Recall 条目渲染器：按 `RecallItemKey.contentType` 分发插画、小说、画师（头像榜）等不同类型，
 * 不再强制把所有内容伪装成 `IllustSummaryDto`。
 */
@Composable
internal fun RecallHeterogeneousFeedList(
    items: List<RecallItem>,
    settings: PtiloSettings,
    bottomPadding: Dp,
    resolveIllust: (RecallItem) -> IllustSummaryDto?,
    resolveNovel: (RecallItem) -> NovelSummaryDto?,
    resolveArtist: (RecallItem) -> UserSummaryDto?,
    onOpenIllust: (IllustSummaryDto) -> Unit,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp) + PaddingValues(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.entryId }) { item ->
            when (item.key.contentType) {
                RecallContentTypes.ARTIST -> {
                    val artist = resolveArtist(item)
                    RecallArtistCard(
                        name = artist?.name ?: item.snapshot.title,
                        subtitle = item.snapshot.subtitle,
                        avatarUrl = artist?.avatarUrl ?: item.snapshot.coverUrl,
                        settings = settings,
                        followed = artist?.isFollowed == true,
                        onClick = { if (artist != null) onOpenArtist(artist) }
                    )
                }
                RecallContentTypes.NOVEL -> {
                    val novel = resolveNovel(item)
                    RecallGenericCard(
                        title = novel?.title ?: item.snapshot.title,
                        subtitle = "${novel?.authorName ?: item.snapshot.authorName} · ${item.snapshot.subtitle}",
                        tag = "小说",
                        onClick = { if (novel != null) onOpenNovel(novel) }
                    )
                }
                else -> {
                    val illust = resolveIllust(item)
                    RecallGenericCard(
                        title = illust?.title ?: item.snapshot.title,
                        subtitle = "${illust?.authorName ?: item.snapshot.authorName} · ${item.snapshot.subtitle}",
                        tag = "作品",
                        onClick = { if (illust != null) onOpenIllust(illust) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecallArtistCard(
    name: String,
    subtitle: String,
    avatarUrl: String,
    settings: PtiloSettings,
    followed: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PtiloAuthorAvatar(avatarUrl = avatarUrl, authorName = name, settings = settings, size = 44.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = name.ifBlank { "未知画师" },
                    style = typography.titleSmall,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (followed) {
                Surface(shape = RoundedCornerShape(10.dp), color = colorScheme.primaryContainer) {
                    Text(
                        text = "已关注",
                        style = typography.labelSmall,
                        color = colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecallGenericCard(
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = colorScheme.secondaryContainer) {
                Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(tag, style = typography.labelSmall, color = colorScheme.onSecondaryContainer)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private operator fun PaddingValues.plus(other: PaddingValues): PaddingValues = PaddingValues(
    top = calculateTopPadding() + other.calculateTopPadding(),
    bottom = calculateBottomPadding() + other.calculateBottomPadding()
)
