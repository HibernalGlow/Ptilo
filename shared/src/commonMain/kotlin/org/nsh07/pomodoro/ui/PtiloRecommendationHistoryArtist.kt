package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.keyboard_arrow_right

/**
 * 推荐历史中的一条画师记录：复用画师头像与列表面板样式，
 * 数据来自推荐历史里 `artist` 类型的批次快照。
 */
@Composable
internal fun ArtistRecommendationHistoryRow(
    snapshot: IllustSummaryDto,
    settings: PtiloSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val name = snapshot.authorName.ifBlank { snapshot.title }
    val account = snapshot.tags.firstOrNull().orEmpty()
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "查看画师 $name", onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PtiloAuthorAvatar(
                avatarUrl = snapshot.previewUrl.ifBlank { snapshot.authorAvatarUrl },
                authorName = name,
                settings = settings,
                size = 44.dp,
                borderColor = colorScheme.primary.copy(alpha = 0.25f)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = name,
                    style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (account.isNotBlank()) {
                    Text(
                        text = "@$account",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                painter = painterResource(Res.drawable.keyboard_arrow_right),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Preview(name = "Artist recommendation history · light", widthDp = 420)
@Composable
private fun ArtistRecommendationHistoryRowPreview() = ArtistRecommendationHistoryPreview(dark = false)

@Preview(name = "Artist recommendation history · dark", widthDp = 420)
@Composable
private fun ArtistRecommendationHistoryRowDarkPreview() = ArtistRecommendationHistoryPreview(dark = true)

@Composable
private fun ArtistRecommendationHistoryPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            ArtistRecommendationHistoryRow(
                snapshot = IllustSummaryDto(
                    id = 11L,
                    title = "海风与纸",
                    authorId = 11L,
                    authorName = "海风与纸",
                    width = 0,
                    height = 0,
                    pageCount = 0,
                    totalBookmarks = 0,
                    totalViews = 0,
                    isBookmarked = false,
                    isAi = false,
                    isR18 = false,
                    tags = listOf("paperwind"),
                    previewUrl = "",
                    type = "artist"
                ),
                settings = PtiloSettings(),
                onClick = {}
            )
        }
    }
}
