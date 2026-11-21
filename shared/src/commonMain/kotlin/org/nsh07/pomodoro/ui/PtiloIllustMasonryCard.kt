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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border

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
    val ratio = remember(illust.id, illust.width, illust.height, settings.cardAspectMode) {
        when (settings.cardAspectMode) {
            CardAspectMode.SQUARE -> 1f
            CardAspectMode.PORTRAIT -> 0.75f
            CardAspectMode.LANDSCAPE -> 1.33f
            CardAspectMode.MASONRY -> if (illust.width > 0 && illust.height > 0) {
                (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.6f, 1.75f)
            } else 0.85f
        }
    }
    val baseCorner = settings.cardCornerRadiusDp.coerceIn(8, 28)
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) (baseCorner + 8).coerceAtMost(32).dp else baseCorner.dp,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "cardCorner"
    )
    val isRelatedInsert = illust.recommendedFromIllustId != null
    val cardContainerColor by animateColorAsState(
        targetValue = when {
            selected -> colorScheme.primaryContainer.copy(alpha = 0.52f)
            isRelatedInsert -> colorScheme.tertiaryContainer.copy(alpha = 0.24f)
            else -> colorScheme.surfaceBright
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cardColor"
    )
    val cardShape = RoundedCornerShape(cornerRadius)
    val subtitleText = remember(illust.authorName, illust.totalBookmarks, settings.cardShowAuthor, settings.cardShowBookmarks) {
        buildList {
            if (settings.cardShowAuthor && illust.authorName.isNotBlank()) add(illust.authorName)
            if (settings.cardShowBookmarks) add("收藏 ${illust.totalBookmarks}")
        }.joinToString(" · ")
    }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val bookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
    // 接口已明确说收藏着的条目，补进本地快照，供推荐历史等冷启动场景使用。
    if (!LocalInspectionMode.current) {
        LaunchedEffect(illust.id, illust.isBookmarked) {
            PtiloBookmarkStore.seedBookmarked(illust.id, illust.isBookmarked)
            org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordImpression(illust)
        }
    }

    Surface(
        shape = cardShape,
        color = cardContainerColor,
        border = when {
            selected -> BorderStroke(2.dp, colorScheme.primary)
            isRelatedInsert -> BorderStroke(1.2.dp, colorScheme.tertiary.copy(alpha = 0.58f))
            else -> null
        },
        modifier = Modifier.fillMaxWidth().clip(cardShape).combinedClickable(onClick = onClick, onLongClick = onLongClick)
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
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(ratio)) {
                PtiloAsyncImage(
                    url = illust.previewUrl,
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (settings.cardShowBadges) {
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (illust.pageCount > 1) {
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                                Text("${illust.pageCount}P", style = typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        if (illust.seriesId != null) {
                            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                Text("系列", style = typography.labelSmall, color = colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        if (illust.isAi) {
                            Surface(shape = CircleShape, color = colorScheme.tertiary) {
                                Text("AI", style = typography.labelSmall, color = colorScheme.onTertiary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        if (illust.isR18) {
                            Surface(shape = CircleShape, color = colorScheme.error) {
                                Text("R-18", style = typography.labelSmall, color = colorScheme.onError, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
                if (multiSelectMode) {
                    Surface(
                        shape = CircleShape,
                        color = if (selected) colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(2.dp, if (selected) colorScheme.primary else Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp)
                    ) {
                        if (selected) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(painterResource(Res.drawable.check), contentDescription = "已选中", tint = colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // 底部渐变叠层模式（OVERLAY）
                if (settings.cardInfoStyle == CardInfoStyle.OVERLAY) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (settings.cardShowTitle) {
                                Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, color = Color.White, maxLines = settings.cardTitleMaxLines, overflow = TextOverflow.Ellipsis)
                            }
                            if (settings.cardShowAuthorAvatar || subtitleText.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .then(if (resolvedOpenArtist != null) Modifier.clickable(onClick = resolvedOpenArtist) else Modifier)
                                        .padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
                                ) {
                                    if (settings.cardShowAuthorAvatar) {
                                        PtiloAuthorAvatar(
                                            avatarUrl = illust.authorAvatarUrl,
                                            authorName = illust.authorName,
                                            settings = settings,
                                            size = 20.dp,
                                            borderColor = Color.White.copy(alpha = 0.35f)
                                        )
                                    }
                                    if (subtitleText.isNotEmpty()) {
                                        Text(subtitleText, style = typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        PtiloCardQuickActions(
                            settings = settings,
                            bookmarked = bookmarked,
                            onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                            onDownload = onDownload,
                            overlay = true
                        )
                    }
                } else if (settings.cardInfoStyle == CardInfoStyle.MINIMAL) {
                    // 纯图极简模式：右下角保留收藏按钮（下载按钮由设置决定是否显示）
                    PtiloCardQuickActions(
                        settings = settings,
                        bookmarked = bookmarked,
                        onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                        onDownload = onDownload,
                        overlay = true,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    )
                }
            }

            // 卡片下方独立信息栏模式（BELOW）
            if (settings.cardInfoStyle == CardInfoStyle.BELOW) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (settings.cardShowTitle) {
                            Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, maxLines = settings.cardTitleMaxLines, overflow = TextOverflow.Ellipsis)
                        }
                        if (settings.cardShowAuthorAvatar || subtitleText.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .then(if (resolvedOpenArtist != null) Modifier.clickable(onClick = resolvedOpenArtist) else Modifier)
                                    .padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                if (settings.cardShowAuthorAvatar) {
                                    PtiloAuthorAvatar(
                                        avatarUrl = illust.authorAvatarUrl,
                                        authorName = illust.authorName,
                                        settings = settings,
                                        size = 22.dp
                                    )
                                }
                                if (subtitleText.isNotEmpty()) {
                                    Text(
                                        subtitleText,
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    PtiloCardQuickActions(
                        settings = settings,
                        bookmarked = bookmarked,
                        onToggleBookmark = { PtiloBookmarkStore.toggle(illust) },
                        onDownload = onDownload,
                        overlay = false
                    )
                }
            }
        }
    }
}

@Composable
private fun PtiloCardQuickActions(
    settings: PtiloSettings,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onDownload: () -> Unit,
    overlay: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = if (overlay) Color.Black.copy(alpha = 0.55f) else colorScheme.secondaryContainer
    val contentColor = if (overlay) Color.White else colorScheme.onSecondaryContainer
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(
            onClick = onToggleBookmark,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                contentDescription = if (bookmarked) "取消收藏" else "收藏",
                modifier = Modifier.size(16.dp)
            )
        }
        if (settings.cardShowQuickDownload) {
            FilledTonalIconButton(
                onClick = onDownload,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = containerColor,
                    contentColor = contentColor
                ),
                modifier = Modifier.size(30.dp)
            ) {
                Icon(painterResource(Res.drawable.download), contentDescription = "下载", modifier = Modifier.size(15.dp))
            }
        }
    }
}
