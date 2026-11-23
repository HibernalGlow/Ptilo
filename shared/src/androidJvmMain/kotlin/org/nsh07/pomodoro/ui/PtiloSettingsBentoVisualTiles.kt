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
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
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
    val miniRadius = (settings.cardCornerRadiusDp * 0.72f).coerceIn(5f, 18f).dp
    val miniGap = (settings.cardGridSpacingDp * 0.45f).coerceIn(5f, 10f).dp
    val miniBorderWidth = (settings.cardBorderWidthDp * 0.6f).coerceIn(0f, 2f).dp
    val miniShape = RoundedCornerShape(miniRadius)
    val frameBorder = if (miniBorderWidth > 0.dp) {
        BorderStroke(miniBorderWidth, colorScheme.onPrimaryContainer.copy(alpha = 0.28f))
    } else null

    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 32.dp,
        pressedCornerRadius = 18.dp,
        containerColor = colorScheme.primaryContainer,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colorScheme.primaryContainer,
                            colorScheme.secondaryContainer.copy(alpha = 0.88f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(miniGap),
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(bottom = 48.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(miniGap),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.primary, colorScheme.tertiary),
                        badgeText = "3P",
                        decorShape = TopicShape.SUNNY,
                        modifier = Modifier.fillMaxWidth().weight(1.26f)
                    )
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.surfaceContainerLowest, colorScheme.tertiaryContainer),
                        badgeText = null,
                        decorShape = TopicShape.CLOVER_4_LEAF,
                        modifier = Modifier.fillMaxWidth().weight(0.74f)
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(miniGap),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.tertiaryContainer, colorScheme.primary.copy(alpha = 0.72f)),
                        badgeText = null,
                        decorShape = TopicShape.FLOWER,
                        modifier = Modifier.fillMaxWidth().weight(0.84f)
                    )
                    MiniArtworkCard(
                        shape = miniShape,
                        border = frameBorder,
                        gradient = listOf(colorScheme.secondary, colorScheme.primary.copy(alpha = 0.85f)),
                        badgeText = "AI",
                        decorShape = TopicShape.COOKIE_7_SIDED,
                        modifier = Modifier.fillMaxWidth().weight(1.16f)
                    )
                }
            }

            Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                Text(
                    text = "画框与卡片",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "圆角 ${settings.cardCornerRadiusDp}dp · ${settings.cardAspectMode.displayName}",
                    style = typography.labelSmall,
                    color = colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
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
    decorShape: TopicShape,
    modifier: Modifier = Modifier
) {
    Surface(shape = shape, border = border, color = Color.Transparent, modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(gradient))
                .padding(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .align(Alignment.TopStart)
                    .clip(decorShape.toShape())
                    .background(Color.White.copy(alpha = 0.34f))
            )
            if (badgeText != null) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Text(
                        text = badgeText,
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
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
                        .width(20.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.78f))
                )
                Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(colorScheme.onPrimary))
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
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 30.dp,
        containerColor = colorScheme.tertiaryContainer,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 3 枚交叠的真实 M3E 雕塑色块（曲奇 + 花朵 + 柔星爆）
                Box(modifier = Modifier.width(74.dp).height(34.dp), contentAlignment = Alignment.CenterStart) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(TopicShape.COOKIE_9_SIDED.toShape())
                            .background(colorScheme.primary)
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = 21.dp)
                            .size(32.dp)
                            .clip(TopicShape.FLOWER.toShape())
                            .background(colorScheme.secondary)
                    )
                    Box(
                        modifier = Modifier
                            .offset(x = 42.dp)
                            .size(32.dp)
                            .clip(TopicShape.SOFT_BURST.toShape())
                            .background(colorScheme.tertiary)
                    )
                }
                Surface(shape = CircleShape, color = colorScheme.onTertiaryContainer.copy(alpha = 0.14f)) {
                    Text(
                        text = modeLabel,
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "主题配色",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onTertiaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = presetName,
                    style = typography.labelSmall,
                    color = colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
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
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 30.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Aa",
                        fontFamily = LocalAppFonts.current.topBarTitle,
                        fontSize = (settings.novelFontSize.coerceIn(14, 24) * 1.45f).sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Black,
                        color = colorScheme.primary
                    )
                    Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                        Text(
                            text = "$modeLabel · $directionTag",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                // Expressive 3x3 九宫格点击区（中枢用花朵高亮）
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(3) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(3) { col ->
                                val isCenter = row == 1 && col == 1
                                val isSideEdge = col == 0 || col == 2
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(if (isCenter) TopicShape.FLOWER.toShape() else RoundedCornerShape(3.5.dp))
                                        .background(
                                            when {
                                                isCenter -> colorScheme.tertiary
                                                isSideEdge -> colorScheme.primary.copy(alpha = 0.72f)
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
                    style = typography.titleMediumEmphasized,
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
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 28.dp,
        containerColor = colorScheme.secondaryContainer.copy(alpha = 0.78f),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorScheme.surfaceContainerLow)
                    .padding(7.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
                ) {
                    if (settings.topBarShowLogo) {
                        Box(Modifier.size(9.dp).clip(TopicShape.COOKIE_9_SIDED.toShape()).background(colorScheme.primary))
                    }
                    if (settings.topBarShowSearch) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(colorScheme.surfaceContainerHighest)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colorScheme.secondary))
                }
                if (bubblesOn) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(18.dp)
                            .clip(TopicShape.SUNNY.toShape())
                            .background(colorScheme.tertiary)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primaryContainer)
                        .padding(horizontal = 11.dp)
                ) {
                    Box(Modifier.width(14.dp).height(6.dp).clip(CircleShape).background(colorScheme.primary))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.45f)))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(colorScheme.onPrimaryContainer.copy(alpha = 0.45f)))
                }
            }
            Column {
                Text(
                    text = "导航与气泡",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${dockProfile.style.displayName}${if (bubblesOn) " · 气泡开" else ""}",
                    style = typography.labelSmall,
                    color = colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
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
    val heroDecorShape = rememberRoleMorphShape(ExpressiveShapeRole.HERO_DECOR, groupKey = "settings_bento", index = 0)
    val langTag = when {
        appLanguage.equals("en", ignoreCase = true) -> "EN"
        appLanguage.equals("ja", ignoreCase = true) -> "日本語"
        else -> "中文"
    }
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 28.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(58.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colorScheme.surfaceContainerLow)
                        .padding(6.dp)
                ) {
                    when (settings.detailPresentationStyle) {
                        DetailPresentationStyle.SIDE_PANEL -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(colorScheme.surfaceContainerHighest))
                                Box(Modifier.weight(0.78f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(colorScheme.primary))
                            }
                        }
                        DetailPresentationStyle.FLOATING_CENTER -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colorScheme.primary)
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(0.70f)
                                    .align(Alignment.BottomCenter)
                                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 5.dp, bottomEnd = 5.dp))
                                    .background(colorScheme.primary)
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(22.dp).clip(heroDecorShape).background(colorScheme.primaryContainer))
                    Box(Modifier.size(20.dp).clip(TopicShape.CLOVER_4_LEAF.toShape()).background(colorScheme.tertiaryContainer))
                    Text(langTag, fontSize = 9.sp, lineHeight = 10.sp, color = colorScheme.primary, fontWeight = FontWeight.ExtraBold)
                }
            }
            Column {
                Text(
                    text = "外观与详情",
                    style = typography.titleMediumEmphasized,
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
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 36.dp,
        pressedCornerRadius = 20.dp,
        containerColor = colorScheme.secondaryContainer,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "快速回顾",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSecondaryContainer,
                    maxLines = 1
                )
                Text(
                    text = "$autoText · 关注动态与未读积压清理",
                    style = typography.labelSmall,
                    color = colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.width(66.dp).height(54.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 46.dp)
                        .offset(x = (-10).dp, y = 2.dp)
                        .rotate(-10f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colorScheme.tertiaryContainer)
                )
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 48.dp)
                        .offset(x = 8.dp)
                        .rotate(7f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(colorScheme.primary)
                        .border(2.dp, colorScheme.secondaryContainer, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(TopicShape.COOKIE_9_SIDED.toShape())
                            .background(colorScheme.primaryContainer)
                    ) {
                        Icon(
                            painterResource(Res.drawable.check),
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}
