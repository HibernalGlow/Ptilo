package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check

@Composable
internal fun CardsHeroBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val miniRadius = (settings.cardCornerRadiusDp * 0.65f).coerceIn(4f, 16f).dp
    val miniGap = (settings.cardGridSpacingDp * 0.45f).coerceIn(4f, 10f).dp
    val miniBorderWidth = (settings.cardBorderWidthDp * 0.6f).coerceIn(0f, 2f).dp
    val miniShape = RoundedCornerShape(miniRadius)
    val frameBorder = if (miniBorderWidth > 0.dp) {
        BorderStroke(miniBorderWidth, colorScheme.outline.copy(alpha = 0.55f))
    } else null

    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colorScheme.primaryContainer.copy(alpha = 0.42f),
                            colorScheme.surfaceContainerLow
                        )
                    )
                )
                .padding(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(miniGap),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(bottom = 44.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(miniGap),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.primary.copy(alpha = 0.72f), colorScheme.tertiaryContainer),
                        badgeText = "3P",
                        modifier = Modifier.fillMaxWidth().weight(1.25f)
                    )
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.secondaryContainer, colorScheme.primaryContainer),
                        badgeText = null,
                        modifier = Modifier.fillMaxWidth().weight(0.75f)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(miniGap),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.tertiary.copy(alpha = 0.65f), colorScheme.secondaryContainer),
                        badgeText = null,
                        modifier = Modifier.fillMaxWidth().weight(0.85f)
                    )
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.primaryContainer, colorScheme.secondary.copy(alpha = 0.58f)),
                        badgeText = "AI",
                        modifier = Modifier.fillMaxWidth().weight(1.15f)
                    )
                }
            }

            Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                Text(
                    text = "画框与卡片",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "圆角 ${settings.cardCornerRadiusDp}dp · ${settings.cardAspectMode.displayName}",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniArtworkCard(
    shape: RoundedCornerShape,
    border: BorderStroke?,
    gradient: List<Color>,
    badgeText: String?,
    modifier: Modifier = Modifier
) {
    Surface(shape = shape, border = border, color = Color.Transparent, modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(gradient))
                .padding(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .align(Alignment.TopStart)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
            )
            if (badgeText != null) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surface.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width(22.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.65f))
                )
                Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(colorScheme.primary))
            }
        }
    }
}

@Composable
internal fun ThemeBentoTile(
    presetName: String,
    appTheme: String,
    blackTheme: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val modeLabel = when {
        blackTheme -> "OLED"
        appTheme == "dark" -> "深色"
        appTheme == "light" -> "浅色"
        else -> "自动"
    }
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(64.dp).height(28.dp), contentAlignment = Alignment.CenterStart) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary)
                            .border(2.dp, colorScheme.surfaceContainerLow, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = 18.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(colorScheme.secondary)
                            .border(2.dp, colorScheme.surfaceContainerLow, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = 36.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(colorScheme.tertiary)
                            .border(2.dp, colorScheme.surfaceContainerLow, CircleShape)
                    )
                }
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                    Text(
                        text = modeLabel,
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "主题配色",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = presetName,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ReaderBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val directionTag = if (settings.ptiloExtensions.readerReadingDirection == 2) "RTL" else "LTR"
    val modeLabel = when (settings.ptiloExtensions.imageReaderMode) {
        ImageReaderMode.PAGED -> "分页"
        ImageReaderMode.ADAPTIVE -> "自适应"
        ImageReaderMode.ENGINE -> "引擎"
    }
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Aa",
                        fontSize = (settings.novelFontSize.coerceIn(14, 24) * 0.92f).sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                    Text(
                        text = "$modeLabel · $directionTag",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(3) { col ->
                                val isCenter = row == 1 && col == 1
                                val isSideEdge = col == 0 || col == 2
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(RoundedCornerShape(2.5.dp))
                                        .background(
                                            when {
                                                isCenter -> colorScheme.tertiary
                                                isSideEdge -> colorScheme.primary.copy(alpha = 0.55f)
                                                else -> colorScheme.surfaceContainerHighest
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }
            Column {
                Text(
                    text = "阅读器与操作",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${settings.novelFontSize}sp · 九宫格与轮盘",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun NavigationBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dockProfile = settings.activeDockProfile
    val bubblesOn = settings.navigation.specialPanelBubblesEnabled
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colorScheme.surfaceContainerHigh)
                    .padding(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
                ) {
                    if (settings.topBarShowLogo) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(colorScheme.primary))
                    }
                    if (settings.topBarShowSearch) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(colorScheme.surfaceContainerLowest)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.size(7.dp).clip(CircleShape).background(colorScheme.outlineVariant))
                }
                if (bubblesOn) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(colorScheme.tertiary)
                            .border(1.5.dp, colorScheme.surfaceContainerHigh, CircleShape)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp)
                ) {
                    Box(Modifier.width(12.dp).height(5.dp).clip(CircleShape).background(colorScheme.primary))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.45f)))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.45f)))
                }
            }
            Column {
                Text(
                    text = "导航与气泡",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${dockProfile.style.displayName}${if (bubblesOn) " · 气泡开" else ""}",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun AppearanceBentoTile(
    settings: PtiloSettings,
    appLanguage: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val langTag = when {
        appLanguage.equals("en", ignoreCase = true) -> "EN"
        appLanguage.equals("ja", ignoreCase = true) -> "日本語"
        else -> "中文"
    }
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.surfaceContainerHigh)
                        .padding(5.dp)
                ) {
                    when (settings.detailPresentationStyle) {
                        DetailPresentationStyle.SIDE_PANEL -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(colorScheme.surfaceContainerLowest))
                                Box(Modifier.weight(0.75f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(colorScheme.primary.copy(alpha = 0.65f)))
                            }
                        }
                        DetailPresentationStyle.FLOATING_CENTER -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colorScheme.primary.copy(alpha = 0.72f))
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(0.68f)
                                    .align(Alignment.BottomCenter)
                                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                    .background(colorScheme.primary.copy(alpha = 0.72f))
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(colorScheme.primaryContainer))
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, bottomEnd = 8.dp, topEnd = 3.dp, bottomStart = 3.dp))
                            .background(colorScheme.tertiaryContainer)
                    )
                    Text(langTag, fontSize = 9.sp, lineHeight = 10.sp, color = colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
            Column {
                Text(
                    text = "外观与详情",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${settings.detailPresentationStyle.displayName} · 形状动效",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun QuickReviewBannerBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val autoText = if (settings.ptiloExtensions.completeBatchAdvances) "完成后自动下一批" else "手动切批"
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "快速回顾",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = "$autoText · 关注动态与未读积压清理",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.width(56.dp).height(46.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 40.dp)
                        .offset(x = (-8).dp, y = 2.dp)
                        .rotate(-8f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colorScheme.secondaryContainer)
                )
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 42.dp)
                        .offset(x = 6.dp)
                        .rotate(6f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(colorScheme.primaryContainer, colorScheme.tertiaryContainer)
                            )
                        )
                        .border(1.5.dp, colorScheme.surfaceContainerLow, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(Res.drawable.check),
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
