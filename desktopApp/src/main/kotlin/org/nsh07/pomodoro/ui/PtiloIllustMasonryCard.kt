package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down

@Composable
internal fun PtiloIllustMasonryCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit
) {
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
    val cardContainerColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primaryContainer.copy(alpha = 0.52f) else colorScheme.surfaceBright,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cardColor"
    )
    val cardShape = RoundedCornerShape(cornerRadius)
    val subtitleText = remember(illust.authorName, illust.totalBookmarks, settings.cardShowAuthor, settings.cardShowBookmarks) {
        buildList {
            if (settings.cardShowAuthor && illust.authorName.isNotBlank()) add(illust.authorName)
            if (settings.cardShowBookmarks) add("♥ ${illust.totalBookmarks}")
        }.joinToString(" · ")
    }
    val hasAnyMeta = settings.cardShowTitle || subtitleText.isNotEmpty() || settings.cardShowQuickDownload

    Surface(
        shape = cardShape,
        color = cardContainerColor,
        border = if (selected) BorderStroke(2.dp, colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().clip(cardShape).clickable(onClick = onClick)
    ) {
        Column {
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

                // 底部渐变叠层模式（OVERLAY）
                if (settings.cardInfoStyle == CardInfoStyle.OVERLAY && hasAnyMeta) {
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
                        Column(modifier = Modifier.weight(1f)) {
                            if (settings.cardShowTitle) {
                                Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (subtitleText.isNotEmpty()) {
                                Text(subtitleText, style = typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (settings.cardShowQuickDownload) {
                            FilledTonalIconButton(
                                onClick = onDownload,
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.55f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                } else if (settings.cardInfoStyle == CardInfoStyle.MINIMAL && settings.cardShowQuickDownload) {
                    // 纯图极简模式：仅在右下角保留克制的半透明快捷下载按钮
                    FilledTonalIconButton(
                        onClick = onDownload,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.48f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(30.dp)
                    ) {
                        Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(15.dp))
                    }
                }
            }

            // 卡片下方独立信息栏模式（BELOW）
            if (settings.cardInfoStyle == CardInfoStyle.BELOW && hasAnyMeta) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (settings.cardShowTitle) {
                            Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    if (settings.cardShowQuickDownload) {
                        FilledTonalIconButton(
                            onClick = onDownload,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
