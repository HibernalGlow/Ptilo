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
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt

/**
 * 快捷卡片显示自定义弹窗（Material 3 Expressive 规范）：
 * 在发现/搜索/收藏库顶栏一键打开，实时生效并持久化到 PtiloSettings。
 */
@Composable
fun PtiloCardCustomizeDialog(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLargeIncreased,
        title = { Text("自定义插画卡片显示", style = typography.titleLargeEmphasized) },
        text = {
            Column(
                modifier = Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("图片裁剪比例", style = typography.labelLarge, color = colorScheme.primary)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CardAspectMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.cardAspectMode == mode,
                            onClick = { onUpdateSettings(settings.copy(cardAspectMode = mode)) },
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
                            onClick = { onUpdateSettings(settings.copy(cardInfoStyle = style)) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardInfoStyle.entries.size),
                            label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("卡片最小列宽（密度）", style = typography.labelLarge)
                        Text("${settings.cardMinWidthDp} dp", style = typography.labelLarge, color = colorScheme.primary)
                    }
                    Slider(
                        value = settings.cardMinWidthDp.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(cardMinWidthDp = it.roundToInt())) },
                        valueRange = 140f..320f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("卡片圆角半径", style = typography.labelLarge)
                        Text("${settings.cardCornerRadiusDp} dp", style = typography.labelLarge, color = colorScheme.primary)
                    }
                    Slider(
                        value = settings.cardCornerRadiusDp.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(cardCornerRadiusDp = it.roundToInt())) },
                        valueRange = 8f..28f
                    )
                }

                HorizontalDivider()
                Text("卡片元素开关", style = typography.labelLarge, color = colorScheme.primary)

                CardSwitchRow("显示作品标题", settings.cardShowTitle) {
                    onUpdateSettings(settings.copy(cardShowTitle = it))
                }
                CardSwitchRow("显示画师名称", settings.cardShowAuthor) {
                    onUpdateSettings(settings.copy(cardShowAuthor = it))
                }
                CardSwitchRow("显示收藏热度 (♥)", settings.cardShowBookmarks) {
                    onUpdateSettings(settings.copy(cardShowBookmarks = it))
                }
                CardSwitchRow("显示多页 / AI / R-18 / 系列角标", settings.cardShowBadges) {
                    onUpdateSettings(settings.copy(cardShowBadges = it))
                }
                CardSwitchRow("显示快捷下载按钮（可选）", settings.cardShowQuickDownload) {
                    onUpdateSettings(settings.copy(cardShowQuickDownload = it))
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        onUpdateSettings(
                            settings.copy(
                                cardAspectMode = CardAspectMode.MASONRY,
                                cardInfoStyle = CardInfoStyle.BELOW,
                                cardMinWidthDp = 210,
                                cardCornerRadiusDp = 18,
                                cardShowTitle = true,
                                cardShowAuthor = true,
                                cardShowBookmarks = true,
                                cardShowBadges = true,
                                cardShowQuickDownload = false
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
