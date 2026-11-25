package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardInformationPreferences

@Composable
internal fun PtiloCardImageOverlay(
    opacity: Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    content: @Composable () -> Unit
) {
    // A dark scrim and white text remain legible over either bright or dark artwork.
    // 在紧凑/横向卡片下，渐变起点下移（从 0.48f 开始过渡），padding 紧致，留出更多图片上方净空。
    val topStop = if (compact) 0.48f else 0.36f
    val topPadding = if (compact) 6.dp else 9.dp
    val bottomPadding = if (compact) 4.dp else 5.dp
    val horizontalPadding = if (compact) 7.dp else 9.dp
    Box(
        modifier.fillMaxWidth().background(
            Brush.verticalGradient(
                0f to Color.Transparent,
                topStop to Color.Black.copy(alpha = opacity.coerceIn(0.2f, 0.95f).coerceAtLeast(0.48f)),
                1f to Color.Black.copy(alpha = (opacity + 0.21f).coerceIn(0.74f, 1f))
            )
        ).padding(horizontal = horizontalPadding).padding(top = topPadding, bottom = bottomPadding)
    ) { content() }
}

@Composable
internal fun PtiloCardTitle(
    illust: IllustSummaryDto,
    information: CardInformationPreferences,
    color: Color = colorScheme.onSurface,
    style: TextStyle = typography.titleSmall,
    maxLines: Int = 3
) {
    if (!information.showTitle) return
    Text(
        illust.title.ifBlank { "无题" },
        style = style,
        color = color,
        maxLines = information.titleMaxLines.coerceIn(1, maxLines),
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun PtiloCardTags(
    illust: IllustSummaryDto,
    color: Color = colorScheme.onSurfaceVariant,
    overlay: Boolean = color == Color.White,
    compact: Boolean = false,
    maxLines: Int = if (compact) 1 else 2
) {
    PtiloExpressiveCardTags(
        illust = illust,
        overlay = overlay,
        compact = compact,
        maxLines = maxLines
    )
}

internal fun cardTagLine(tags: List<String>): String = tags.asSequence()
    .map { it.trim().trimStart('#') }
    .filter { it.isNotBlank() && !it.equals("R-18", ignoreCase = true) }
    .distinct()
    .take(4)
    .joinToString("  ") { "#$it" }
