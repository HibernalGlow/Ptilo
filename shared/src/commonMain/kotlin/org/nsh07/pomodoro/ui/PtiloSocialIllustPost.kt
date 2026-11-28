package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PtiloSocialIllustPost(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    onSelectPage: (Int) -> Unit = {},
    onLongClick: (() -> Unit)? = null
) {
    val highlightedDetailId by PtiloDetailHighlightStore.highlightedIllustId.collectAsState()
    val isHighlighted = selected || (illust.id == highlightedDetailId)

    val baseCorner = settings.cardCornerRadiusDp.coerceIn(14, 28)
    val cornerRadius by animateDpAsState(
        targetValue = (baseCorner + if (isHighlighted) 6 else 0).dp,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "socialPostCorner"
    )
    val containerColor by animateColorAsState(
        targetValue = if (isHighlighted) colorScheme.primaryContainer.copy(alpha = 0.32f) else colorScheme.surfaceContainerLow,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "socialPostColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isHighlighted) 2.5.dp else 0.dp,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "socialPostBorderWidth"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isHighlighted) colorScheme.primary else Color.Transparent,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "socialPostBorderColor"
    )
    val postBorder = remember(borderWidth, borderColor) {
        if (borderWidth > 0.dp && borderColor.alpha > 0f) BorderStroke(borderWidth, borderColor) else null
    }
    val postShape = RoundedCornerShape(cornerRadius)
    val handleSelectPage: (Int) -> Unit = { page ->
        PtiloDetailHighlightStore.markDetailEntered(illust.id)
        onSelectPage(page)
    }
    Surface(
        shape = postShape,
        color = containerColor,
        contentColor = if (isHighlighted) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        border = postBorder,
        modifier = Modifier
            .widthIn(max = SocialFeedMaxWidth)
            .fillMaxWidth()
            .zIndex(if (isHighlighted) 1f else 0f)
            .clip(postShape)
            .ptiloSecondaryMenuTrigger(onLongClick)
            .combinedClickable(
                onClick = {
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    onClick()
                },
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val information = settings.socialCardInformation
            if (information.style != CardInfoStyle.MINIMAL) SocialPostAuthor(illust, settings, onOpenArtist)
            SocialPostMedia(illust, settings, onDownload, onOpenArtist, handleSelectPage, onLongClick = onLongClick)
            SocialPostCaptionBelow(illust, information)
            SocialPostFooter(illust, information, compact = false, onDownload = onDownload, settings = settings, onOpenArtist = onOpenArtist)
        }
    }
}

@Composable
internal fun SocialPostCaptionBelow(
    illust: IllustSummaryDto,
    information: CardInformationPreferences,
    compact: Boolean = false
) {
    if (information.style != CardInfoStyle.BELOW) return
    PtiloCardTitle(
        illust, information,
        style = if (compact) typography.titleSmall else typography.titleMediumEmphasized,
        maxLines = if (compact) 2 else 3
    )
    if (information.showTags) PtiloCardTags(illust)
}

@Composable
internal fun SocialPostFooter(
    illust: IllustSummaryDto,
    information: CardInformationPreferences,
    compact: Boolean,
    onDownload: () -> Unit,
    settings: PtiloSettings = PtiloSettings(),
    onOpenArtist: (() -> Unit)? = null
) {
    if (information.style != CardInfoStyle.BELOW) return
    val bookmarked = rememberSocialPostBookmark(illust)
    val stats = buildSocialStatsLine(illust, information, compact)
    val hasBadges = information.showBadges && (illust.isR18 || illust.isAi || illust.isUgoira)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val metadata: @Composable () -> Unit = {
            val content: @Composable () -> Unit = {
                if (hasBadges) SocialPostBadges(illust)
                if (stats.isNotEmpty()) Text(
                    text = stats, style = typography.labelMedium, color = colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (compact) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) { content() }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
            }
        }
        if (maxWidth < if (information.showQuickDownload) 182.dp else 130.dp) {
            Column(Modifier.fillMaxWidth()) {
                if (hasBadges || stats.isNotEmpty()) metadata()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    SocialPostActions(illust, settings, information, bookmarked, onDownload, onOpenArtist)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) { if (hasBadges || stats.isNotEmpty()) metadata() }
                SocialPostActions(illust, settings, information, bookmarked, onDownload, onOpenArtist)
            }
        }
    }
}

internal fun buildSocialAuthorSubtitle(illust: IllustSummaryDto): String {
    val parts = buildList {
        val series = illust.seriesTitle?.takeIf { it.isNotBlank() }
        if (series != null) {
            add("系列 · $series")
        } else if (illust.seriesId != null) {
            add("系列作品")
        }
        val datePart = illust.createDate.take(10).takeIf { it.length == 10 }
        if (datePart != null) add(datePart)
    }
    return parts.joinToString(" · ").ifBlank { "插画作品" }
}

internal fun buildSocialStatsLine(illust: IllustSummaryDto, information: CardInformationPreferences, compact: Boolean): String = buildList {
    if (information.showBookmarks) {
        add("收藏 ${formatCompactCount(illust.totalBookmarks)}")
        if (!compact && illust.totalViews > 0) {
            add("浏览 ${formatCompactCount(illust.totalViews)}")
        }
    }
    if (illust.pageCount > 1) {
        add("${illust.pageCount} 张")
    }
}.joinToString(" · ")

internal fun formatCompactCount(count: Int): String = when {
    count >= 10_000 -> {
        val w = count / 1000
        "${w / 10}.${w % 10}w"
    }
    count >= 1_000 -> {
        val k = count / 100
        "${k / 10}.${k % 10}k"
    }
    else -> count.toString()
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
private fun SocialPostActions(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    information: CardInformationPreferences,
    bookmarked: Boolean,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)?
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PtiloBookmarkArtistAnchor(
            illust = illust,
            settings = settings,
            bookmarked = bookmarked,
            sourceKey = "social:${illust.id}",
            onOpenArtist = onOpenArtist,
            placement = BookmarkArtistCuePlacement.START_ATTACHED
        ) { notifyBookmarkTap, heartModifier ->
            FilledTonalIconToggleButton(
                checked = bookmarked,
                onCheckedChange = {
                    notifyBookmarkTap()
                    PtiloBookmarkStore.toggle(illust)
                },
                shapes = IconButtonDefaults.toggleableShapes(),
                colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                    containerColor = colorScheme.surfaceContainerHighest,
                    contentColor = colorScheme.onSurfaceVariant,
                    checkedContainerColor = colorScheme.tertiaryContainer,
                    checkedContentColor = colorScheme.onTertiaryContainer
                ),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    painter = painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                    contentDescription = if (bookmarked) "取消收藏" else "收藏",
                    modifier = heartModifier.size(18.dp)
                )
            }
        }
        if (information.showQuickDownload) {
            FilledTonalIconButton(
                onClick = onDownload,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(painterResource(Res.drawable.download), contentDescription = "下载", modifier = Modifier.size(18.dp))
            }
        }
    }
}
