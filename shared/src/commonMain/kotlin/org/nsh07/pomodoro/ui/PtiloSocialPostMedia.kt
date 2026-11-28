package org.nsh07.pomodoro.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SocialPostMedia(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onDownload: () -> Unit = {},
    onOpenArtist: (() -> Unit)? = null,
    onSelectPage: (Int) -> Unit = {},
    onLongClick: (() -> Unit)? = null
) {
    val urls = remember(illust.pageUrls, illust.previewUrl, illust.pageCount) { resolveIllustMediaUrls(illust) }
    val shape = RoundedCornerShape(settings.cardCornerRadiusDp.coerceIn(8, 18).dp)
    val ratio = illustMediaAspectRatio(illust)
    val socialDensityDp = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX)
    val singleImageMaxHeight = (socialDensityDp * 0.92f).dp
    val tiledImageHeight = (socialDensityDp * 0.42f).coerceIn(136f, 280f).dp
    when {
        urls.isEmpty() -> Box(
            modifier = Modifier.fillMaxWidth().height(96.dp).clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Text("暂无预览", style = MaterialTheme.typography.labelMedium)
            SocialPostImageOverlayContent(illust, settings, compact = false, onDownload = onDownload, onOpenArtist = onOpenArtist)
        }
        urls.size == 1 -> BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val imageWidth = minOf(maxWidth, singleImageMaxHeight * ratio)
            SocialPostImage(
                url = urls.single(),
                settings = settings,
                contentDescription = illust.title,
                modifier = Modifier.width(imageWidth).aspectRatio(ratio),
                shape = shape,
                overlayIllust = illust,
                onDownload = onDownload,
                onOpenArtist = onOpenArtist
            )
        }
        settings.multiImageLayoutMode == MultiImageLayoutMode.GRID ->
            SocialGridMedia(illust, urls, shape, settings, ratio.coerceIn(0.75f, 1.55f), onDownload, onOpenArtist, onSelectPage, onLongClick)
        else -> LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(urls, key = { index, url -> "${index}_$url" }) { index, url ->
                SocialPostImage(
                    url = url,
                    settings = settings,
                    contentDescription = "第 ${index + 1} 张图片，共 ${urls.size} 张",
                    modifier = Modifier.height(tiledImageHeight).width((tiledImageHeight * ratio).coerceIn(112.dp, 320.dp))
                        .ptiloSecondaryMenuTrigger(onLongClick)
                        .combinedClickable(
                            onClick = { onSelectPage(index) },
                            onLongClick = onLongClick
                        ),
                    shape = shape,
                    overlayIllust = illust.takeIf { index == 0 },
                    onDownload = onDownload,
                    onOpenArtist = onOpenArtist
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SocialGridMedia(
    illust: IllustSummaryDto,
    urls: List<String>,
    shape: Shape,
    settings: PtiloSettings,
    ratio: Float,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    onSelectPage: (Int) -> Unit = {},
    onLongClick: (() -> Unit)? = null
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val visible = if (expanded) urls else urls.take(INITIAL_SOCIAL_GRID_IMAGES)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        visible.chunked(2).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { columnIndex, url ->
                    val imageIndex = rowIndex * 2 + columnIndex + 1
                    SocialPostImage(
                        url = url,
                        settings = settings,
                        contentDescription = "第 $imageIndex 张图片，共 ${urls.size} 张",
                        modifier = Modifier.weight(1f).aspectRatio(ratio)
                            .ptiloSecondaryMenuTrigger(onLongClick)
                            .combinedClickable(
                                onClick = { onSelectPage(imageIndex - 1) },
                                onLongClick = onLongClick
                            ),
                        shape = shape,
                        overlayIllust = illust.takeIf { imageIndex == 1 },
                        onDownload = onDownload,
                        onOpenArtist = onOpenArtist
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (urls.size > INITIAL_SOCIAL_GRID_IMAGES) {
            FilledTonalButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).heightIn(min = 48.dp)
            ) {
                Text(if (expanded) "收起图片" else "展开其余 ${urls.size - INITIAL_SOCIAL_GRID_IMAGES} 张")
            }
        }
    }
}

@Composable
internal fun SocialPostImage(
    url: String,
    settings: PtiloSettings,
    contentDescription: String,
    modifier: Modifier,
    shape: Shape,
    overlayIllust: IllustSummaryDto?,
    compact: Boolean = false,
    onDownload: () -> Unit = {},
    onOpenArtist: (() -> Unit)? = null
) {
    BoxWithConstraints(modifier.clip(shape), contentAlignment = Alignment.Center) {
        PtiloAsyncImage(
            url = url,
            settings = settings,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        if (overlayIllust != null && settings.socialCardInformation.style != CardInfoStyle.BELOW) {
            // Anchor the scrim to the same fitted rectangle as the artwork, not the letterbox.
            val ratio = if (overlayIllust.width > 0 && overlayIllust.height > 0) {
                overlayIllust.width.toFloat() / overlayIllust.height
            } else illustMediaAspectRatio(overlayIllust)
            val imageWidth = minOf(maxWidth, maxHeight * ratio)
            val imageHeight = minOf(maxHeight, maxWidth / ratio)
            Box(Modifier.width(imageWidth).height(imageHeight)) {
                SocialPostImageOverlayContent(overlayIllust, settings, compact, onDownload, onOpenArtist)
            }
        }
    }
}

@Composable
private fun BoxScope.SocialPostImageOverlayContent(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    compact: Boolean,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)?
) {
    val information = settings.socialCardInformation
    if (information.showBadges) {
        Box(Modifier.align(Alignment.TopStart).padding(8.dp)) {
            SocialPostBadges(illust)
        }
    }
    when (information.style) {
        CardInfoStyle.OVERLAY -> SocialPostImageCaption(illust, settings, information, compact, onDownload, onOpenArtist, Modifier.align(Alignment.BottomCenter))
        CardInfoStyle.MINIMAL -> SocialPostOverlayActions(
            illust = illust,
            settings = settings,
            information = information,
            onDownload = onDownload,
            onOpenArtist = onOpenArtist,
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
        )
        CardInfoStyle.BELOW -> Unit
    }
}

@Composable
private fun SocialPostImageCaption(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    information: CardInformationPreferences,
    compact: Boolean,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    modifier: Modifier
) {
    val stats = buildList {
        if (information.showBookmarks) add("收藏 ${formatCompactCount(illust.totalBookmarks)}")
        if (illust.pageCount > 1) add("${illust.pageCount} 张")
    }.joinToString(" · ")
    val hasCaption = information.showTitle || (information.showTags && cardTagLine(illust.tags).isNotEmpty()) || stats.isNotEmpty()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val short = maxHeight < 110.dp
        PtiloCardImageOverlay(information.overlayOpacity, Modifier.heightIn(max = maxHeight)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (hasCaption) {
                        PtiloCardTitle(illust, information, color = Color.White, maxLines = if (short || compact) 1 else 3)
                        if (information.showTags) {
                            PtiloCardTags(illust, Color.White, compact = short || compact, maxLines = if (short || compact) 1 else 2)
                        }
                        if (stats.isNotEmpty()) {
                            Text(stats, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                SocialPostOverlayActions(
                    illust = illust,
                    settings = settings,
                    information = information,
                    onDownload = onDownload,
                    onOpenArtist = onOpenArtist
                )
            }
        }
    }
}

@Composable
private fun SocialPostOverlayActions(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    information: CardInformationPreferences,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val bookmarked = rememberSocialPostBookmark(illust)
    val containerColor = Color.Black.copy(alpha = 0.55f)
    val bookmarkContainerColor = if (bookmarked) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f) else containerColor
    val bookmarkContentColor = if (bookmarked) MaterialTheme.colorScheme.onTertiaryContainer else Color.White
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PtiloBookmarkArtistAnchor(
            illust = illust,
            settings = settings,
            bookmarked = bookmarked,
            sourceKey = "social_overlay:${illust.id}",
            onOpenArtist = onOpenArtist,
            placement = BookmarkArtistCuePlacement.START_ATTACHED,
            compact = true,
            overlayStyle = true
        ) { notifyBookmarkTap, heartModifier ->
            FilledTonalIconButton(
                onClick = {
                    notifyBookmarkTap()
                    PtiloBookmarkStore.toggle(illust)
                },
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = bookmarkContainerColor,
                    contentColor = bookmarkContentColor
                ),
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                    contentDescription = if (bookmarked) "取消收藏" else "收藏",
                    modifier = heartModifier.size(16.dp)
                )
            }
        }
        if (information.showQuickDownload) {
            FilledTonalIconButton(
                onClick = onDownload,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = containerColor,
                    contentColor = Color.White
                ),
                modifier = Modifier.size(30.dp)
            ) {
                Icon(painterResource(Res.drawable.download), contentDescription = "下载", modifier = Modifier.size(15.dp))
            }
        }
    }
}
