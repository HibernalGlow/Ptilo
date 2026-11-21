package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.keyboard_arrow_right

@Composable
fun ShelfSectionHeader(
    title: String,
    actionText: String = "查看全部",
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
            color = colorScheme.onSurface
        )
        TextButton(
            onClick = onActionClick,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(actionText, style = typography.labelMedium, color = colorScheme.primary)
            Spacer(Modifier.width(2.dp))
            Icon(
                painter = painterResource(Res.drawable.keyboard_arrow_right),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colorScheme.primary
            )
        }
    }
}

@Composable
fun DiscoverHeroModuleCard(
    title: String,
    subtitle: String,
    icon: DrawableResource,
    containerColor: Color,
    iconBgColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(72.dp),
        shape = shapes.large,
        color = containerColor,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape).background(iconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = iconTint
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                painter = painterResource(Res.drawable.keyboard_arrow_right),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun PrimeTagCard(
    item: PrimeTagIndexItem,
    settings: PtiloSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(136.dp).height(126.dp),
        shape = shapes.medium,
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 3-preview thumbnail strip
            Row(
                modifier = Modifier.fillMaxWidth().height(62.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val urls = item.previewSquareUrls.take(3)
                for (i in 0 until 3) {
                    val url = urls.getOrNull(i).orEmpty()
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp))
                            .background(colorScheme.surfaceContainerHighest)
                    ) {
                        if (url.isNotBlank()) {
                            PtiloAsyncImage(
                                url = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                settings = settings,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(
                    text = item.displayName,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!item.tag.translated_name.isNullOrBlank() && item.tag.translated_name != item.tag.name) {
                    Text(
                        text = item.tag.name,
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PixivisionCard(
    article: SpotlightArticleDto,
    settings: PtiloSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(220.dp).height(168.dp),
        shape = shapes.large,
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                if (article.thumbnailUrl.isNotBlank()) {
                    PtiloAsyncImage(
                        url = article.thumbnailUrl,
                        contentDescription = article.title,
                        contentScale = ContentScale.Crop,
                        settings = settings,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (article.category.isNotBlank() || article.subcategoryLabel.isNotBlank()) {
                    Surface(
                        color = colorScheme.primary.copy(alpha = 0.85f),
                        shape = CircleShape,
                        modifier = Modifier.padding(6.dp).align(Alignment.TopStart)
                    ) {
                        Text(
                            text = article.subcategoryLabel.ifBlank { article.category },
                            style = typography.labelSmall.copy(fontSize = 10.sp),
                            color = colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = article.title,
                    style = typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (article.publishDate.isNotBlank()) {
                    Text(
                        text = article.publishDate.substringBefore("T"),
                        style = typography.labelSmall.copy(fontSize = 10.sp),
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun DiscoverIllustHorizontalCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    badgeText: String? = null,
    onClick: () -> Unit,
    onQuickDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(148.dp).height(198.dp),
        shape = shapes.large,
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PtiloAsyncImage(
                url = illust.previewUrl,
                contentDescription = illust.title,
                contentScale = ContentScale.Crop,
                settings = settings,
                modifier = Modifier.fillMaxSize()
            )

            // Scrim
            Box(
                modifier = Modifier.fillMaxWidth().height(80.dp).align(Alignment.BottomCenter).background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
            )

            // Top Badge if any
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    color = colorScheme.primaryContainer.copy(alpha = 0.9f),
                    shape = CircleShape,
                    modifier = Modifier.padding(6.dp).align(Alignment.TopStart)
                ) {
                    Text(
                        text = badgeText,
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Quick download button on top right
            IconButton(
                onClick = onQuickDownload,
                modifier = Modifier.size(28.dp).padding(4.dp).align(Alignment.TopEnd)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.download),
                    contentDescription = "下载",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }

            // Bottom info
            val openArtistFromLocal = LocalPtiloOpenArtist.current
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = illust.title,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .then(
                            if (illust.authorId > 0L && openArtistFromLocal != null) {
                                Modifier.clickable { openArtistFromLocal(illust.authorId, illust.authorName) }
                            } else Modifier
                        )
                        .padding(vertical = 1.dp)
                ) {
                    if (settings.cardShowAuthorAvatar) {
                        PtiloAuthorAvatar(
                            avatarUrl = illust.authorAvatarUrl,
                            authorName = illust.authorName,
                            settings = settings,
                            size = 16.dp,
                            borderColor = Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = illust.authorName,
                        style = typography.labelSmall.copy(fontSize = 11.sp),
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
