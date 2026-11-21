package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

@Composable
internal fun PtiloFeedPresentationSettings(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("各入口信息流布局", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        FeedLayoutChoiceRow("发现页", settings.discoverFeedLayout) {
            onUpdateSettings(settings.copy(discoverFeedLayout = it))
        }
        FeedLayoutChoiceRow("动态页", settings.followingFeedLayout) {
            onUpdateSettings(settings.copy(followingFeedLayout = it))
        }
        FeedLayoutChoiceRow("搜索页", settings.searchFeedLayout) {
            onUpdateSettings(settings.copy(searchFeedLayout = it))
        }
        FeedLayoutChoiceRow("榜单页", settings.rankingFeedLayout) {
            onUpdateSettings(settings.copy(rankingFeedLayout = it))
        }
        FeedLayoutChoiceRow("推荐页", settings.recommendationsFeedLayout) {
            onUpdateSettings(settings.copy(recommendationsFeedLayout = it))
        }
        FeedLayoutChoiceRow("收藏与库", settings.libraryFeedLayout) {
            onUpdateSettings(settings.copy(libraryFeedLayout = it))
        }
        FeedLayoutChoiceRow("稍后观看", settings.watchLaterFeedLayout) {
            onUpdateSettings(settings.copy(watchLaterFeedLayout = it))
        }
        FeedLayoutChoiceRow("历史记录", settings.historyFeedLayout) {
            onUpdateSettings(settings.copy(historyFeedLayout = it))
        }
        FeedLayoutChoiceRow("R-18", settings.r18FeedLayout) {
            onUpdateSettings(settings.copy(r18FeedLayout = it))
        }

        Text("社交信息流媒体", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        EnumChoiceRow(
            label = "多图排列",
            selected = settings.multiImageLayoutMode,
            options = MultiImageLayoutMode.entries,
            onSelected = { onUpdateSettings(settings.copy(multiImageLayoutMode = it)) }
        )
        EnumChoiceRow(
            label = "单图帖子列数",
            selected = settings.socialPostColumnMode,
            options = SocialPostColumnMode.entries,
            onSelected = { onUpdateSettings(settings.copy(socialPostColumnMode = it)) }
        )
    }
}

@Composable
private fun FeedLayoutChoiceRow(
    label: String,
    selected: FeedLayoutMode,
    onSelected: (FeedLayoutMode) -> Unit
) {
    EnumChoiceRow(label, selected, FeedLayoutMode.entries, onSelected)
}

@Composable
private fun <T> EnumChoiceRow(
    label: String,
    selected: T,
    options: List<T>,
    onSelected: (T) -> Unit
) where T : Enum<T> {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1.3f)) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = selected == option,
                    onClick = { onSelected(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    label = {
                        Text(
                            text = (option as? FeedLayoutMode)?.displayName
                                ?: (option as? MultiImageLayoutMode)?.displayName
                                ?: (option as? SocialPostColumnMode)?.displayName
                                ?: option.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}
