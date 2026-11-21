package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border

@Composable
internal fun PtiloSocialIllustPost(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)? = null
) {
    val bookmarked = rememberSocialPostBookmark(illust)
    val openArtist = LocalPtiloOpenArtist.current
    val resolvedArtistAction = onOpenArtist ?: openArtist?.takeIf { illust.authorId > 0L }?.let { open ->
        { open(illust.authorId, illust.authorName) }
    }
    val cardShape = RoundedCornerShape(settings.cardCornerRadiusDp.coerceIn(10, 30).dp)

    Surface(
        shape = cardShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
        else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SocialPostHeader(illust, settings, resolvedArtistAction)
            if (illust.title.isNotBlank()) {
                Text(
                    text = illust.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = settings.cardTitleMaxLines.coerceIn(1, 3),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
            SocialPostMedia(illust, settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        if (settings.cardShowBookmarks) append("收藏 ${illust.totalBookmarks}")
                        if (illust.pageCount > 1) {
                            if (isNotEmpty()) append(" · ")
                            append("${illust.pageCount} 张")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SocialPostActions(illust, settings, bookmarked, onDownload)
            }
        }
    }
}

@Composable
private fun SocialPostHeader(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onOpenArtist: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 12.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        val authorLabel = "查看画师 ${illust.authorName}"
        PtiloAuthorAvatar(
            avatarUrl = illust.authorAvatarUrl,
            authorName = illust.authorName,
            settings = settings,
            size = 48.dp,
            modifier = if (onOpenArtist == null) Modifier else Modifier
                .clickable(role = Role.Button, onClick = onOpenArtist)
                .semantics { contentDescription = authorLabel }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = illust.authorName.ifBlank { "未知画师" },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildList {
                    if (illust.isAi) add("AI")
                    if (illust.isR18) add("R-18")
                    if (illust.seriesId != null) add("系列")
                }.joinToString(" · ").ifBlank { "插画作品" },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (illust.pageCount > 1) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Text("${illust.pageCount}P", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
internal fun rememberSocialPostBookmark(illust: IllustSummaryDto): Boolean {
    if (LocalInspectionMode.current) return illust.isBookmarked
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    LaunchedEffect(illust.id, illust.isBookmarked) {
        PtiloBookmarkStore.seedBookmarked(illust.id, illust.isBookmarked)
        org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordImpression(illust)
    }

    return bookmarkOverrides[illust.id] ?: illust.isBookmarked
}

@Composable
internal fun SocialPostActions(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    bookmarked: Boolean,
    onDownload: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalIconButton(
            onClick = { PtiloBookmarkStore.toggle(illust) },
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                contentDescription = if (bookmarked) "取消收藏" else "收藏",
                modifier = Modifier.size(18.dp)
            )
        }
        if (settings.cardShowQuickDownload) {
            FilledTonalIconButton(
                onClick = onDownload,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.download),
                    contentDescription = "下载",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
