package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.cardInformation
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.archive_filled
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border

internal const val MASONRY_MIN_ASPECT_RATIO = 0.60f
internal const val MASONRY_MAX_ASPECT_RATIO = 1.25f
internal const val MASONRY_LANDSCAPE_DAMPING = 0.32f
internal val MASONRY_CARD_MIN_IMAGE_HEIGHT = 144.dp
internal val MASONRY_CARD_MIN_SAFE_CLEARANCE = 44.dp

/**
 * 卡片图片宽高比算法：
 * - SQUARE: 1:1 固定正方形
 * - PORTRAIT: 3:4 固定纵向
 * - LANDSCAPE: 4:3 固定横向
 * - MASONRY: 瀑布流智能自适应。竖图下限约束在 0.60，横向宽图引入阻尼平滑压缩（最大不超过 1.25）。
 *   解决横图按原宽高比（16:9 达 1.75）在瀑布流中被严重压缩变矮、导致画面主体被文字和操作按钮完全遮挡的问题。
 */
internal fun ptiloIllustAspectRatio(illust: IllustSummaryDto, aspectMode: CardAspectMode): Float = when (aspectMode) {
    CardAspectMode.SQUARE -> 1f
    CardAspectMode.PORTRAIT -> 0.75f
    CardAspectMode.LANDSCAPE -> 1.33f
    CardAspectMode.MASONRY -> if (illust.width > 0 && illust.height > 0) {
        val raw = illust.width.toFloat() / illust.height.toFloat()
        if (raw <= 1f) {
            raw.coerceIn(MASONRY_MIN_ASPECT_RATIO, 1f)
        } else {
            (1f + (raw - 1f) * MASONRY_LANDSCAPE_DAMPING).coerceIn(1f, MASONRY_MAX_ASPECT_RATIO)
        }
    } else 0.85f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PtiloIllustMasonryCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    multiSelectMode: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val openArtistFromLocal = LocalPtiloOpenArtist.current
    val resolvedOpenArtist: (() -> Unit)? = onOpenArtist ?: if (illust.authorId > 0L && openArtistFromLocal != null) {
        { openArtistFromLocal(illust.authorId, illust.authorName) }
    } else null
    val highlightedDetailId by PtiloDetailHighlightStore.highlightedIllustId.collectAsState()
    val isHighlighted = if (multiSelectMode) selected else (selected || illust.id == highlightedDetailId)

    val ratio = remember(illust.id, illust.width, illust.height, settings.cardAspectMode) {
        ptiloIllustAspectRatio(illust, settings.cardAspectMode)
    }
    val baseCorner = settings.cardCornerRadiusDp.coerceIn(8, 28)
    val cornerRadius by animateDpAsState(
        targetValue = if (isHighlighted) (baseCorner + 8).coerceAtMost(32).dp else baseCorner.dp,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "cardCorner"
    )
    val isRelatedInsert = illust.recommendedFromIllustId != null
    val cardContainerColor by animateColorAsState(
        targetValue = when {
            isHighlighted -> colorScheme.primaryContainer.copy(alpha = 0.52f)
            isRelatedInsert -> colorScheme.tertiaryContainer.copy(alpha = 0.24f)
            else -> colorScheme.surfaceBright
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cardColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = when {
            isHighlighted -> 2.5.dp
            isRelatedInsert -> 1.2.dp
            else -> 0.dp
        },
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "cardBorderWidth"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isHighlighted -> colorScheme.primary
            isRelatedInsert -> colorScheme.tertiary.copy(alpha = 0.58f)
            else -> Color.Transparent
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cardBorderColor"
    )
    val cardBorder = remember(borderWidth, borderColor) {
        if (borderWidth > 0.dp && borderColor.alpha > 0f) BorderStroke(borderWidth, borderColor) else null
    }
    val cardShape = RoundedCornerShape(cornerRadius)
    val information = remember(settings) { settings.cardInformation(FeedLayoutMode.MASONRY) }
    val subtitleText = remember(illust.authorName, illust.totalBookmarks, settings.cardShowAuthor, settings.cardShowBookmarks) {
        buildList {
            if (settings.cardShowAuthor && illust.authorName.isNotBlank()) add(illust.authorName)
            if (settings.cardShowBookmarks) add("收藏 ${illust.totalBookmarks}")
        }.joinToString(" · ")
    }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val bookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
    val keptIds by PtiloKeepStore.keptIds.collectAsState()
    val isKept = keptIds.contains(illust.id)
    // 接口已明确说收藏着的条目，补进本地快照，供推荐历史等冷启动场景使用。
    if (!LocalInspectionMode.current) {
        LaunchedEffect(illust.id, illust.isBookmarked, bookmarked) {
            PtiloBookmarkStore.seedBookmarked(illust.id, illust.isBookmarked)
            PtiloArtistStatusStore.observeIllustSignals(
                illust = illust,
                isBookmarked = bookmarked,
                isWorkOrTagMuted = PtiloMuteStore.isWorkMuted(illust.id) || illust.tags.any { PtiloMuteStore.isTagMuted(it) }
            )
            org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordImpression(illust)
        }
    }

    Surface(
        shape = cardShape,
        color = cardContainerColor,
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isHighlighted) 1f else 0f)
            .clip(cardShape)
            .combinedClickable(
                onClick = {
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    onClick()
                },
                onLongClick = onLongClick
            )
    ) {
        Column {
            // 收藏触发插入的相关推荐来源标识条（同时兼容 BELOW / OVERLAY / MINIMAL 与推荐历史）
            if (isRelatedInsert) {
                val sourceLabel = illust.recommendedFromTitle?.takeIf { it.isNotBlank() }
                    ?: "#${illust.recommendedFromIllustId}"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.tertiaryContainer.copy(alpha = 0.90f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.bolt),
                        contentDescription = null,
                        tint = colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "关联推荐 · 源自《$sourceLabel》",
                        style = typography.labelSmall,
                        color = colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .defaultMinSize(minHeight = MASONRY_CARD_MIN_IMAGE_HEIGHT)
            ) {
                val containerHeight = maxHeight
                val isLandscape = ratio > 1.02f
                val isConstrainedHeight = containerHeight < 168.dp
                val isTightCard = isLandscape || isConstrainedHeight

                // 预留顶部角标与徽标高度
                val topReservedHeight = if (settings.cardShowBadges || isKept || multiSelectMode) 30.dp else 0.dp
                // 保障图片中央最小净空安全距离（不受任何文字与按钮遮挡）
                val minSafeClearance = maxOf(MASONRY_CARD_MIN_SAFE_CLEARANCE, containerHeight * 0.35f)
                // 底部浮层最大高度预算，严格避免遮罩漫延到画面上半部
                val maxOverlayHeight = (containerHeight - topReservedHeight - minSafeClearance).coerceIn(36.dp, containerHeight * 0.50f)

                PtiloAsyncImage(
                    url = illust.previewUrl,
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    // 与详情页首图共享同一组键，点开后画面连续放大到悬浮居中详情。
                    modifier = Modifier.fillMaxSize().ptiloSharedArtwork(illust.id)
                )
                if (settings.cardShowBadges) {
                    val badgePad = if (isTightCard) 6.dp else 8.dp
                    val badgeInnerH = if (isTightCard) 5.dp else 7.dp
                    val badgeInnerV = if (isTightCard) 1.5.dp else 2.dp
                    val badgeCorner = if (isTightCard) 6.dp else 8.dp
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(badgePad),
                        horizontalArrangement = Arrangement.spacedBy(if (isTightCard) 3.dp else 4.dp)
                    ) {
                        if (illust.pageCount > 1) {
                            Surface(shape = RoundedCornerShape(badgeCorner), color = Color.Black.copy(alpha = 0.68f)) {
                                Text("${illust.pageCount}P", style = typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = badgeInnerH, vertical = badgeInnerV))
                            }
                        }
                        if (illust.seriesId != null) {
                            Surface(shape = RoundedCornerShape(badgeCorner), color = colorScheme.secondaryContainer) {
                                Text("系列", style = typography.labelSmall, color = colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = badgeInnerH, vertical = badgeInnerV))
                            }
                        }
                        if (illust.isAi) {
                            Surface(shape = RoundedCornerShape(badgeCorner), color = colorScheme.tertiaryContainer) {
                                Text("AI", style = typography.labelSmall, color = colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = badgeInnerH, vertical = badgeInnerV))
                            }
                        }
                        if (illust.isR18) {
                            Surface(shape = RoundedCornerShape(badgeCorner), color = colorScheme.errorContainer) {
                                Text("R-18", style = typography.labelSmall, color = colorScheme.onErrorContainer, modifier = Modifier.padding(horizontal = badgeInnerH, vertical = badgeInnerV))
                            }
                        }
                    }
                }
                if (isKept && !multiSelectMode) {
                    val badgePad = if (isTightCard) 6.dp else 8.dp
                    Surface(
                        shape = RoundedCornerShape(if (isTightCard) 6.dp else 8.dp),
                        color = colorScheme.secondaryContainer.copy(alpha = 0.92f),
                        contentColor = colorScheme.onSecondaryContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(badgePad)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = if (isTightCard) 5.dp else 6.dp, vertical = if (isTightCard) 3.dp else 4.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.archive_filled),
                                contentDescription = "已留存",
                                modifier = Modifier.size(if (isTightCard) 12.dp else 13.dp)
                            )
                        }
                    }
                }
                if (multiSelectMode) {
                    val checkShape = rememberRoleMorphShape(ExpressiveShapeRole.FEATURE_BADGE, groupKey = "card_multiselect", index = (illust.id % 16L).toInt())
                    val checkSize = if (isTightCard) 24.dp else 26.dp
                    val badgePad = if (isTightCard) 6.dp else 8.dp
                    Surface(
                        shape = if (selected) checkShape else RoundedCornerShape(if (isTightCard) 7.dp else 9.dp),
                        color = if (selected) colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(2.dp, if (selected) colorScheme.primary else Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.align(Alignment.TopEnd).padding(badgePad).size(checkSize)
                    ) {
                        if (selected) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painterResource(Res.drawable.check), contentDescription = "已选中", tint = colorScheme.onPrimary, modifier = Modifier.size(if (isTightCard) 12.dp else 14.dp))
                            }
                        }
                    }
                }

                // 底部渐变叠层模式（OVERLAY）
                if (settings.cardInfoStyle == CardInfoStyle.OVERLAY) {
                    PtiloCardImageOverlay(
                        opacity = information.overlayOpacity,
                        compact = isTightCard,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .heightIn(max = maxOverlayHeight)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(if (isTightCard) 2.dp else 3.dp)
                            ) {
                                val allowTwoTagLines = !isTightCard && containerHeight >= 220.dp
                                val maxOverlayTitleLines = when {
                                    isTightCard -> 1
                                    containerHeight < 250.dp -> 1
                                    containerHeight < 300.dp -> 2
                                    else -> 3
                                }
                                PtiloCardTitle(
                                    illust = illust,
                                    information = information,
                                    color = Color.White,
                                    maxLines = maxOverlayTitleLines
                                )
                                // 确保安全可视距离：紧凑横向卡仅在高度充裕且有余量时才展示紧凑标签，高度吃紧时优先将画面净空还给插画
                                val showOverlayTags = information.showTags && (!isTightCard || containerHeight >= 165.dp)
                                if (showOverlayTags) {
                                    PtiloCardTags(
                                        illust = illust,
                                        color = Color.White,
                                        compact = isTightCard,
                                        maxLines = if (allowTwoTagLines) 2 else 1
                                    )
                                }
                                if (settings.cardShowAuthorAvatar || subtitleText.isNotEmpty()) {
                                    PtiloArtistIdentityRow(
                                        authorId = illust.authorId,
                                        authorName = illust.authorName,
                                        authorAvatarUrl = illust.authorAvatarUrl,
                                        settings = settings,
                                        showAvatar = settings.cardShowAuthorAvatar,
                                        displayText = subtitleText,
                                        avatarSize = if (isTightCard) 18.dp else 20.dp,
                                        overlay = true,
                                        textStyle = if (isTightCard) typography.labelSmall else typography.bodySmall,
                                        onClick = resolvedOpenArtist
                                    )
                                }
                            }
                            PtiloCardQuickActions(
                                illust = illust,
                                settings = settings,
                                bookmarked = bookmarked,
                                onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                                onDownload = onDownload,
                                onOpenArtist = resolvedOpenArtist,
                                overlay = true
                            )
                        }
                    }
                } else if (settings.cardInfoStyle == CardInfoStyle.MINIMAL) {
                    // 纯图极简模式：右下角保留收藏按钮（下载按钮由设置决定是否显示）
                    PtiloCardQuickActions(
                        illust = illust,
                        settings = settings,
                        bookmarked = bookmarked,
                        onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                        onDownload = onDownload,
                        onOpenArtist = resolvedOpenArtist,
                        overlay = true,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(if (isTightCard) 6.dp else 8.dp)
                    )
                }
            }

            // 卡片下方独立信息栏模式（BELOW）：窄卡自动切换上下紧凑排版，避免收藏按钮挤压文字区
            if (settings.cardInfoStyle == CardInfoStyle.BELOW) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val cardWidth = this.maxWidth
                    val isNarrowCard = cardWidth < 132.dp
                    if (isNarrowCard) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PtiloCardTitle(illust, information)
                            if (information.showTags && cardWidth >= 112.dp) {
                                PtiloCardTags(illust, overlay = false)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                    if (settings.cardShowAuthorAvatar || subtitleText.isNotEmpty()) {
                                        PtiloArtistIdentityRow(
                                            authorId = illust.authorId,
                                            authorName = illust.authorName,
                                            authorAvatarUrl = illust.authorAvatarUrl,
                                            settings = settings,
                                            showAvatar = settings.cardShowAuthorAvatar && cardWidth >= 104.dp,
                                            displayText = subtitleText,
                                            avatarSize = 18.dp,
                                            overlay = false,
                                            textStyle = typography.labelSmall,
                                            onClick = resolvedOpenArtist
                                        )
                                    }
                                }
                                PtiloCardQuickActions(
                                    illust = illust,
                                    settings = settings,
                                    bookmarked = bookmarked,
                                    onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                                    onDownload = onDownload,
                                    onOpenArtist = resolvedOpenArtist,
                                    overlay = false
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PtiloCardTitle(illust, information)
                                if (information.showTags) PtiloCardTags(illust, overlay = false)
                                if (settings.cardShowAuthorAvatar || subtitleText.isNotEmpty()) {
                                    PtiloArtistIdentityRow(
                                        authorId = illust.authorId,
                                        authorName = illust.authorName,
                                        authorAvatarUrl = illust.authorAvatarUrl,
                                        settings = settings,
                                        showAvatar = settings.cardShowAuthorAvatar,
                                        displayText = subtitleText,
                                        avatarSize = 22.dp,
                                        overlay = false,
                                        textStyle = typography.bodySmall,
                                        onClick = resolvedOpenArtist
                                    )
                                }
                            }
                            PtiloCardQuickActions(
                                illust = illust,
                                settings = settings,
                                bookmarked = bookmarked,
                                onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                                onDownload = onDownload,
                                onOpenArtist = resolvedOpenArtist,
                                overlay = false
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PtiloCardQuickActions(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    overlay: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = if (overlay) Color.Black.copy(alpha = 0.52f) else colorScheme.secondaryContainer
    val contentColor = if (overlay) Color.White else colorScheme.onSecondaryContainer
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PtiloBookmarkArtistAnchor(
            illust = illust,
            settings = settings,
            bookmarked = bookmarked,
            sourceKey = "masonry:${illust.id}",
            onOpenArtist = onOpenArtist,
            placement = BookmarkArtistCuePlacement.START_ATTACHED,
            compact = true,
            overlayStyle = overlay
        ) { notifyBookmarkTap, heartModifier ->
            PtiloExpressiveBookmarkButton(
                bookmarked = bookmarked,
                onClick = {
                    notifyBookmarkTap()
                    onToggleBookmark()
                },
                overlay = overlay,
                heartModifier = heartModifier,
                size = 32.dp,
                iconSize = 16.dp
            )
        }
        if (settings.cardShowQuickDownload) {
            PtiloExpressiveIconAction(
                icon = Res.drawable.download,
                contentDescription = "下载",
                tooltipText = null,
                onClick = onDownload,
                size = 32.dp,
                iconSize = 15.dp,
                containerColor = containerColor,
                contentColor = contentColor,
                morphGroupKey = "masonry_dl"
            )
        }
    }
}
