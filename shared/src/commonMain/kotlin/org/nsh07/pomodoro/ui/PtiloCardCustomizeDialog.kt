package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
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
                PtiloCardInformationEditor(settings, onUpdateSettings)
                HorizontalDivider()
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
                                    cardShowTags = false,
                                    socialCardInformation = CardInformationPreferences(),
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
