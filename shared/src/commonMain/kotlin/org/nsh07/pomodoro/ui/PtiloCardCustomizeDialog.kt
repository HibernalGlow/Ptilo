package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt

/**
 * 快捷画框与卡片显示自定义弹窗（Material 3 Expressive 规范）：
 * - 提供实时画框预览样张
 * - 支持比例、信息样式、最小列宽、圆角、网格间距、画框描边、阴影层级、叠层透明度、标题行数及元素开关
 */
@Composable
fun PtiloCardCustomizeDialog(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.expressiveDialogEntrance(),
        shape = shapes.extraLargeIncreased,
        title = { Text("画框与插画卡片精细自定义", style = typography.titleLargeEmphasized) },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 实时画框预览
                CardFrameLivePreview(settings = settings)

                PtiloFeedPresentationSettings(settings = settings, onUpdateSettings = onUpdateSettings)

                HorizontalDivider()

                Text("图片裁剪比例", style = typography.labelLarge, color = colorScheme.primary)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CardAspectMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.cardAspectMode == mode,
                            onClick = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode))) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardAspectMode.entries.size),
                            label = { Text(mode.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Text("信息展示样式", style = typography.labelLarge, color = colorScheme.primary)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CardInfoStyle.entries.forEachIndexed { idx, style ->
                        SegmentedButton(
                            selected = settings.cardInfoStyle == style,
                            onClick = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardInfoStyle = style))) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardInfoStyle.entries.size),
                            label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                FrameSliderRow("卡片最小列宽（密度）", "${settings.cardMinWidthDp} dp", settings.cardMinWidthDp.toFloat(), 140f..320f) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardMinWidthDp = it.roundToInt())))
                }
                FrameSliderRow("画框圆角半径", "${settings.cardCornerRadiusDp} dp", settings.cardCornerRadiusDp.toFloat(), 4f..32f) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardCornerRadiusDp = it.roundToInt())))
                }
                FrameSliderRow("瀑布流网格间距", "${settings.cardGridSpacingDp} dp", settings.cardGridSpacingDp.toFloat(), 4f..24f) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardGridSpacingDp = it.roundToInt())))
                }
                FrameSliderRow("画框描边宽度", "${settings.cardBorderWidthDp} dp", settings.cardBorderWidthDp.toFloat(), 0f..4f) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardBorderWidthDp = it.roundToInt())))
                }
                FrameSliderRow("卡片阴影层级", "${settings.cardElevationDp} dp", settings.cardElevationDp.toFloat(), 0f..8f) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardElevationDp = it.roundToInt())))
                }
                if (settings.cardInfoStyle == CardInfoStyle.OVERLAY) {
                    FrameSliderRow("底部叠层透明度", "${(settings.cardOverlayOpacity * 100).roundToInt()}%", settings.cardOverlayOpacity, 0.2f..0.95f) {
                        onUpdateSettings(settings.copy(cards = settings.cards.copy(cardOverlayOpacity = it)))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("标题最大行数", style = typography.bodyMedium)
                    SingleChoiceSegmentedButtonRow {
                        listOf(1 to "1 行", 2 to "2 行").forEachIndexed { idx, (lines, label) ->
                            SegmentedButton(
                                selected = settings.cardTitleMaxLines == lines,
                                onClick = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardTitleMaxLines = lines))) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                                label = { Text(label) }
                            )
                        }
                    }
                }

                HorizontalDivider()
                Text("卡片元素开关", style = typography.labelLarge, color = colorScheme.primary)

                CardSwitchRow("显示作品标题", settings.cardShowTitle) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowTitle = it)))
                }
                CardSwitchRow("显示画师名称", settings.cardShowAuthor) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowAuthor = it)))
                }
                CardSwitchRow("显示画师头像", settings.cardShowAuthorAvatar) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowAuthorAvatar = it)))
                }
                CardSwitchRow("显示收藏热度", settings.cardShowBookmarks) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowBookmarks = it)))
                }
                CardSwitchRow("显示多页 / AI / R-18 / 系列角标", settings.cardShowBadges) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowBadges = it)))
                }
                CardSwitchRow("显示快捷下载按钮（可选）", settings.cardShowQuickDownload) {
                    onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowQuickDownload = it)))
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        onUpdateSettings(
                            settings.copy(
                                cards = settings.cards.copy(
                                    cardAspectMode = CardAspectMode.MASONRY,
                                    cardInfoStyle = CardInfoStyle.BELOW,
                                    cardMinWidthDp = 210,
                                    cardCornerRadiusDp = 18,
                                    cardGridSpacingDp = 12,
                                    cardBorderWidthDp = 0,
                                    cardElevationDp = 1,
                                    cardOverlayOpacity = 0.62f,
                                    cardTitleMaxLines = 1,
                                    cardShowTitle = true,
                                    cardShowAuthor = true,
                                    cardShowAuthorAvatar = true,
                                    cardShowBookmarks = true,
                                    cardShowBadges = true,
                                    cardShowQuickDownload = false,
                                ),
                            )
                        )
                    }
                ) { Text("恢复默认") }
                Button(onClick = onDismiss, shape = CircleShape) { Text("完成") }
            }
        }
    )
}

@Composable
internal fun CardFrameLivePreview(settings: PtiloSettings) {
    val shape = RoundedCornerShape(settings.cardCornerRadiusDp.dp)
    val border = if (settings.cardBorderWidthDp > 0) BorderStroke(settings.cardBorderWidthDp.dp, colorScheme.outlineVariant) else null

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = shape,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = settings.cardElevationDp.dp,
            shadowElevation = settings.cardElevationDp.dp,
            border = border,
            modifier = Modifier.width(196.dp)
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .clip(if (settings.cardInfoStyle == CardInfoStyle.BELOW) RoundedCornerShape(topStart = settings.cardCornerRadiusDp.dp, topEnd = settings.cardCornerRadiusDp.dp) else shape)
                        .background(colorScheme.primaryContainer)
                ) {
                    if (settings.cardShowBadges) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.tertiaryContainer,
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        ) {
                            Text("3P", style = typography.labelSmall, color = colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                    }
                    if (settings.cardInfoStyle == CardInfoStyle.OVERLAY) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomStart)
                                .background(Color.Black.copy(alpha = settings.cardOverlayOpacity))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Column {
                                if (settings.cardShowTitle) {
                                    Text("夏夜星轨与海风", style = typography.labelMedium, color = Color.White, maxLines = settings.cardTitleMaxLines, overflow = TextOverflow.Ellipsis)
                                }
                                if (settings.cardShowAuthorAvatar || settings.cardShowAuthor || settings.cardShowBookmarks) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (settings.cardShowAuthorAvatar) {
                                            PtiloAuthorAvatar(
                                                avatarUrl = "",
                                                authorName = "Heca",
                                                settings = settings,
                                                size = 16.dp,
                                                borderColor = Color.White.copy(alpha = 0.35f)
                                            )
                                        }
                                        val sub = listOfNotNull(
                                            if (settings.cardShowAuthor) "Heca" else null,
                                            if (settings.cardShowBookmarks) "收藏 4,820" else null
                                        ).joinToString(" · ")
                                        if (sub.isNotEmpty()) {
                                            Text(text = sub, style = typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (settings.cardInfoStyle == CardInfoStyle.BELOW) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (settings.cardShowTitle) {
                            Text("夏夜星轨与海风", style = typography.labelMedium, color = colorScheme.onSurface, maxLines = settings.cardTitleMaxLines, overflow = TextOverflow.Ellipsis)
                        }
                        if (settings.cardShowAuthorAvatar || settings.cardShowAuthor || settings.cardShowBookmarks) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (settings.cardShowAuthorAvatar) {
                                    PtiloAuthorAvatar(
                                        avatarUrl = "",
                                        authorName = "Heca",
                                        settings = settings,
                                        size = 18.dp
                                    )
                                }
                                val sub = listOfNotNull(
                                    if (settings.cardShowAuthor) "Heca" else null,
                                    if (settings.cardShowBookmarks) "收藏 4,820" else null
                                ).joinToString(" · ")
                                if (sub.isNotEmpty()) {
                                    Text(text = sub, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = typography.labelLarge)
            Text(valueText, style = typography.labelLarge, color = colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@Composable
private fun CardSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
