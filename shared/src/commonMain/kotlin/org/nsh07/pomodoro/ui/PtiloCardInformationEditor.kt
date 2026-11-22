package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.cardInformation
import org.ptilo.core.domain.withCardInformation
import kotlin.math.roundToInt

@Composable
internal fun PtiloCardInformationEditor(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    var layout by rememberSaveable { mutableStateOf(FeedLayoutMode.MASONRY) }
    val information = settings.cardInformation(layout)
    val update = { next: CardInformationPreferences ->
        onUpdateSettings(settings.withCardInformation(layout, next))
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("卡片信息样式", style = typography.titleMediumEmphasized, color = colorScheme.primary)
        Text("两种布局使用同一套样式，分别保存设置。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            FeedLayoutMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = layout == mode,
                    onClick = { layout = mode },
                    shape = SegmentedButtonDefaults.itemShape(index, FeedLayoutMode.entries.size),
                    label = { Text(mode.displayName, maxLines = 1) }
                )
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            CardInfoStyle.entries.forEachIndexed { index, style ->
                SegmentedButton(
                    selected = information.style == style,
                    onClick = { update(information.copy(style = style)) },
                    shape = SegmentedButtonDefaults.itemShape(index, CardInfoStyle.entries.size),
                    label = { Text(style.shortLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
        CardFrameLivePreview(settings, layout)
        if (information.style == CardInfoStyle.OVERLAY) {
            Text("叠层不透明度 · ${(information.overlayOpacity * 100).roundToInt()}%", style = typography.labelLarge)
            Slider(value = information.overlayOpacity, onValueChange = { update(information.copy(overlayOpacity = it)) }, valueRange = 0.2f..0.95f)
        }
        if (information.style != CardInfoStyle.MINIMAL) {
            CardVisibilitySwitch("作品标题", information.showTitle) { update(information.copy(showTitle = it)) }
            if (information.showTitle) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("标题最大行数", Modifier.weight(1f), style = typography.bodyMedium)
                    SingleChoiceSegmentedButtonRow {
                        (1..3).forEach { lines ->
                            SegmentedButton(
                                selected = information.titleMaxLines == lines,
                                onClick = { update(information.copy(titleMaxLines = lines)) },
                                shape = SegmentedButtonDefaults.itemShape(lines - 1, 3),
                                label = { Text("$lines 行", maxLines = 1) }
                            )
                        }
                    }
                }
            }
            CardVisibilitySwitch("作品标签", information.showTags) { update(information.copy(showTags = it)) }
            CardVisibilitySwitch(if (layout == FeedLayoutMode.SOCIAL) "画师名称与简介" else "画师名称", information.showAuthor) {
                update(information.copy(showAuthor = it))
            }
            CardVisibilitySwitch("画师头像", information.showAuthorAvatar) { update(information.copy(showAuthorAvatar = it)) }
            CardVisibilitySwitch("收藏热度", information.showBookmarks) { update(information.copy(showBookmarks = it)) }
        }
        CardVisibilitySwitch("作品角标", information.showBadges) { update(information.copy(showBadges = it)) }
        CardVisibilitySwitch("快捷下载按钮", information.showQuickDownload) { update(information.copy(showQuickDownload = it)) }
    }
}

@Composable
private fun CardVisibilitySwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), style = typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun CardInfoStyle.shortLabel(): String = when (this) {
    CardInfoStyle.BELOW -> "图下信息栏"
    CardInfoStyle.OVERLAY -> "图片叠层"
    CardInfoStyle.MINIMAL -> "纯图"
}
