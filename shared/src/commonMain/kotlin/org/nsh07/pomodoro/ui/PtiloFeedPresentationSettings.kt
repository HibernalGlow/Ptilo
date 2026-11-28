package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode
import kotlin.math.roundToInt

@Composable
internal fun PtiloFeedPresentationSettings(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("各入口信息流布局", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        FeedLayoutDestination.entries.forEach { destination ->
            FeedLayoutChoiceRow(destination.label, destination.mode(settings)) {
                onUpdateSettings(destination.update(settings, it))
            }
        }

        Text("推荐画师预览", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("每位画师展示作品数", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${settings.ptiloExtensions.recommendedArtistPreviewCount} 张",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = settings.ptiloExtensions.recommendedArtistPreviewCount.toFloat(),
                onValueChange = {
                    onUpdateSettings(
                        settings.copy(
                            ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistPreviewCount = it.roundToInt())
                        )
                    )
                },
                valueRange = 2f..12f,
                steps = 9
            )
        }

        Text("社交信息流媒体", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val socialWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("信息流列宽（密度）", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${socialDensityTierLabel(socialWidth)} · $socialWidth dp",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = socialWidth.toFloat(),
                onValueChange = {
                    onUpdateSettings(
                        settings.copy(
                            feedPresentation = settings.feedPresentation.copy(socialFeedMinWidthDp = it.roundToInt())
                        )
                    )
                },
                valueRange = SOCIAL_MIN_WIDTH_MIN.toFloat()..SOCIAL_MIN_WIDTH_MAX.toFloat()
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val multiColumnThreshold = settings.socialMultiColumnThresholdDp.coerceIn(
                SOCIAL_MULTI_COLUMN_THRESHOLD_MIN,
                SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("外层多列触发阈值", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "$multiColumnThreshold dp",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                "可用宽度达到该值时，自适应合并与双列模式外层切为多列网格。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = multiColumnThreshold.toFloat(),
                onValueChange = {
                    onUpdateSettings(
                        settings.copy(
                            feedPresentation = settings.feedPresentation.copy(
                                socialMultiColumnThresholdDp = it.roundToInt()
                            )
                        )
                    )
                },
                valueRange = SOCIAL_MULTI_COLUMN_THRESHOLD_MIN.toFloat()..SOCIAL_MULTI_COLUMN_THRESHOLD_MAX.toFloat()
            )
        }
        MasonryMultiImageCarouselSetting(settings.feedPresentation.masonryMultiImageCarousel) {
            onUpdateSettings(settings.copy(feedPresentation = settings.feedPresentation.copy(masonryMultiImageCarousel = it)))
        }
        FeedStepScrollSettingsGroup(settings = settings, onUpdateSettings = onUpdateSettings)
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
        OpenSocialImageAtPageSetting(settings.ptiloExtensions.openSocialImageAtPage) {
            onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(openSocialImageAtPage = it)))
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
internal fun FeedStepScrollSettingsGroup(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val masonryEnabled = settings.feedPresentation.masonrySwipeStepScroll
    val socialEnabled = settings.feedPresentation.socialSwipeStepScroll
    val thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp
        .coerceIn(FEED_SWIPE_STEP_THRESHOLD_MIN, FEED_SWIPE_STEP_THRESHOLD_MAX)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FeedStepScrollSwitchRow(
            title = "瀑布流轻滑平滑翻项",
            subtitle = "开启后上滑一定距离自动平滑滚到下一行/下一项，下滑返回上一项",
            checked = masonryEnabled,
            onCheckedChange = {
                onUpdateSettings(
                    settings.copy(feedPresentation = settings.feedPresentation.copy(masonrySwipeStepScroll = it))
                )
            }
        )
        FeedStepScrollSwitchRow(
            title = "信息流轻滑平滑翻项",
            subtitle = "开启后上滑一定距离自动平滑滚到下一条帖子，下滑返回上一条",
            checked = socialEnabled,
            onCheckedChange = {
                onUpdateSettings(
                    settings.copy(feedPresentation = settings.feedPresentation.copy(socialSwipeStepScroll = it))
                )
            }
        )
        if (masonryEnabled || socialEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("轻滑翻项触发距离", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "$thresholdDp dp",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = thresholdDp.toFloat(),
                    onValueChange = {
                        onUpdateSettings(
                            settings.copy(
                                feedPresentation = settings.feedPresentation.copy(
                                    feedSwipeStepThresholdDp = it.roundToInt()
                                )
                            )
                        )
                    },
                    valueRange = FEED_SWIPE_STEP_THRESHOLD_MIN.toFloat()..FEED_SWIPE_STEP_THRESHOLD_MAX.toFloat()
                )
            }
        }
    }
}

@Composable
private fun FeedStepScrollSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
internal fun MasonryMultiImageCarouselSetting(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("瀑布流多图轮播", style = MaterialTheme.typography.bodyMedium)
            Text(
                "开启后多图作品在瀑布流卡片内使用 Expressive 轮播图滑动预览；关闭则仅显示第一张图。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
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
internal fun OpenSocialImageAtPageSetting(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("多图帖按点击图片定位", style = MaterialTheme.typography.bodyMedium)
            Text(
                "关闭后仍从第一张进入详情；开启时点击第几张就跳到第几张，返回详情仍保持该页。",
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        PtiloConnectedTabGroup(
            items = options,
            selectedItem = selected,
            label = optionLabel,
            onSelect = onSelected,
            fillWidth = true,
            wrapWhenNarrow = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
