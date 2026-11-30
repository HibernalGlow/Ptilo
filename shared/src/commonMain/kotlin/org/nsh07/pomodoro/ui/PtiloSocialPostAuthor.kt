package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun SocialPostAuthor(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onOpenArtist: (() -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val information = settings.socialCardInformation
    if (!information.showAuthor && !information.showAuthorAvatar) return
    val profile = socialArtistProfile(
        illust.authorId,
        enabled = compact && (information.showAuthor || illust.authorAvatarUrl.isBlank())
    )
    val name = illust.authorName.ifBlank { profile?.name.orEmpty().ifBlank { "未知画师" } }
    val biography = remember(profile?.comment) { compactArtistBio(profile?.comment.orEmpty()) }
    val account = profile?.account?.takeIf { it.isNotBlank() }?.let { "@$it" }
    val subtitle = if (compact) biography.ifBlank { account ?: "暂无简介" } else buildSocialAuthorSubtitle(illust)
    val open = LocalPtiloOpenArtist.current
    val artistAction = onOpenArtist ?: if (open != null && illust.authorId != 0L) {
        { open(illust.authorId, name) }
    } else null
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shapes.medium)
            .then(if (artistAction == null) Modifier else Modifier.clickable(
                role = Role.Button, onClickLabel = "查看画师 $name", onClick = artistAction
            )),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (compact) 36.dp else 48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val artistStatus = rememberArtistStatus(illust.authorId)
            if (information.showAuthorAvatar) {
                PtiloArtistStateAvatar(
                    avatarUrl = if (LocalInspectionMode.current) "" else illust.authorAvatarUrl.ifBlank { profile?.avatarUrl.orEmpty() },
                    authorName = name,
                    settings = settings,
                    status = artistStatus,
                    size = if (compact) 36.dp else 44.dp
                )
            }
            if (information.showAuthor) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PtiloArtistIdentityRow(
                        authorId = illust.authorId,
                        authorName = name,
                        authorAvatarUrl = "",
                        settings = settings,
                        showAvatar = false,
                        displayText = name,
                        textStyle = typography.titleSmall,
                        statusOverride = artistStatus
                    )
                    if (!compact) SocialAuthorSubtitle(subtitle)
                }
            }
        }
        if (compact && information.showAuthor) {
            // Give the bio the full tile width and keep paired artwork aligned as profiles load.
            SocialAuthorSubtitle(subtitle, lines = 2)
        }
    }
}

@Composable
private fun SocialAuthorSubtitle(text: String, lines: Int = 1) {
    Text(
        text,
        style = typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
        minLines = lines,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun SocialPostBadges(illust: IllustSummaryDto) {
    if (!illust.isR18 && !illust.isAi && !illust.isUgoira) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (illust.isR18) SocialPostBadge("R-18", colorScheme.errorContainer, colorScheme.onErrorContainer)
        if (illust.isAi) SocialPostBadge("AI", colorScheme.tertiaryContainer, colorScheme.onTertiaryContainer)
        if (illust.isUgoira) SocialPostBadge("动图", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun SocialPostBadge(text: String, background: Color, content: Color) {
    Surface(shape = CircleShape, color = background, contentColor = content) {
        Text(text, style = typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
    }
}
