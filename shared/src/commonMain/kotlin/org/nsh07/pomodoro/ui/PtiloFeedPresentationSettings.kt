package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(discoverFeedLayout = it)))
        }
        FeedLayoutChoiceRow("动态页", settings.followingFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(followingFeedLayout = it)))
        }
        FeedLayoutChoiceRow("搜索页", settings.searchFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(searchFeedLayout = it)))
        }
        FeedLayoutChoiceRow("榜单页", settings.rankingFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(rankingFeedLayout = it)))
        }
        FeedLayoutChoiceRow("推荐页", settings.recommendationsFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(recommendationsFeedLayout = it)))
        }
        FeedLayoutChoiceRow("我的收藏", settings.libraryFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(libraryFeedLayout = it)))
        }
        FeedLayoutChoiceRow("稍后观看", settings.watchLaterFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(watchLaterFeedLayout = it)))
        }
        FeedLayoutChoiceRow("浏览历史", settings.historyFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(historyFeedLayout = it)))
        }
        FeedLayoutChoiceRow("推荐历史", settings.recommendationHistoryFeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(recommendationHistoryFeedLayout = it)))
        }
        FeedLayoutChoiceRow("R-18", settings.r18FeedLayout) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(r18FeedLayout = it)))
        }

        Text("社交信息流媒体", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        EnumChoiceRow(
            label = "多图排列",
            selected = settings.multiImageLayoutMode,
            options = MultiImageLayoutMode.entries,
            optionLabel = { it.displayName },
            onSelected = { onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(multiImageLayoutMode = it))) }
        )
        MergeSingleImagePostsSetting(settings.mergeSingleImagePosts) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(mergeSingleImagePosts = it)))
        }
        if (!settings.mergeSingleImagePosts) {
            EnumChoiceRow(
                label = "单图帖子列数",
                selected = settings.socialPostColumnMode,
                options = SocialPostColumnMode.entries,
                optionLabel = { it.displayName },
                onSelected = { onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(socialPostColumnMode = it))) }
            )
        }
    }
}

@Composable
internal fun MergeSingleImagePostsSetting(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("单图帖自适应合并", style = MaterialTheme.typography.bodyMedium)
            Text(
                "向后寻找单图帖并排显示，可跳过多图帖；每张图仍对应原作品。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun FeedLayoutChoiceRow(
    label: String,
    selected: FeedLayoutMode,
    onSelected: (FeedLayoutMode) -> Unit
) {
    EnumChoiceRow(label, selected, FeedLayoutMode.entries, { it.displayName }, onSelected)
}

@Composable
private fun <T> EnumChoiceRow(
    label: String,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit
) where T : Enum<T> {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = selected == option,
                    onClick = { onSelected(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    label = {
                        Text(
                            text = optionLabel(option),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}
