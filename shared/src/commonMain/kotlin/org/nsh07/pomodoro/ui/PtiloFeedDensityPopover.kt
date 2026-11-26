package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode
import kotlin.math.roundToInt

internal const val WATERFALL_MIN_WIDTH_MIN = 140
internal const val WATERFALL_MIN_WIDTH_MAX = 320
internal const val WATERFALL_MIN_WIDTH_DEFAULT = 210
internal const val WATERFALL_SPACING_MIN = 4
internal const val WATERFALL_SPACING_MAX = 24
internal const val WATERFALL_SPACING_DEFAULT = 12
internal const val SOCIAL_MIN_WIDTH_MIN = 220
internal const val SOCIAL_MIN_WIDTH_MAX = 760
internal const val SOCIAL_MIN_WIDTH_DEFAULT = 460
internal const val SOCIAL_MULTI_COLUMN_THRESHOLD_MIN = 320
internal const val SOCIAL_MULTI_COLUMN_THRESHOLD_MAX = 1200
internal const val SOCIAL_MULTI_COLUMN_THRESHOLD_DEFAULT = 600

private enum class SocialDensityArrangement(val label: String) {
    SINGLE("单列"),
    DOUBLE("双列"),
    MERGED("合并"),
}

private fun PtiloSettings.currentSocialArrangement(): SocialDensityArrangement = when {
    mergeSingleImagePosts -> SocialDensityArrangement.MERGED
    socialPostColumnMode == SocialPostColumnMode.DOUBLE -> SocialDensityArrangement.DOUBLE
    else -> SocialDensityArrangement.SINGLE
}

internal fun waterfallDensityTierLabel(widthDp: Int): String = when {
    widthDp <= 170 -> "紧凑"
    widthDp <= 240 -> "适中"
    else -> "宽松"
}

internal fun socialDensityTierLabel(widthDp: Int): String = when {
    widthDp <= 380 -> "紧凑"
    widthDp <= 540 -> "适中"
    else -> "宽松"
}

private fun CardAspectMode.compactLabel(): String = when (this) {
    CardAspectMode.MASONRY -> "原比例"
    CardAspectMode.SQUARE -> "1:1"
    CardAspectMode.PORTRAIT -> "3:4"
    CardAspectMode.LANDSCAPE -> "4:3"
}

/**
 * 锚定在形态切换按钮旁的轻量密度调节浮层（无全屏遮罩，调节时可直接预览当前界面密度变化）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloFeedDensityPopover(
    expanded: Boolean,
    currentMode: FeedLayoutMode,
    settings: PtiloSettings,
    onSelectMode: (FeedLayoutMode) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = shapes.extraLarge,
        containerColor = colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        PtiloFeedDensityPanelContent(
            currentMode = currentMode,
            settings = settings,
            onSelectMode = onSelectMode,
            onUpdateSettings = onUpdateSettings
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloFeedDensityPanelContent(
    currentMode: FeedLayoutMode,
    settings: PtiloSettings,
    onSelectMode: (FeedLayoutMode) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val waterfallWidth = settings.cardMinWidthDp.coerceIn(WATERFALL_MIN_WIDTH_MIN, WATERFALL_MIN_WIDTH_MAX)
    val gridSpacing = settings.cardGridSpacingDp.coerceIn(WATERFALL_SPACING_MIN, WATERFALL_SPACING_MAX)
    val socialWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX)
    val multiColumnThreshold = settings.socialMultiColumnThresholdDp.coerceIn(
        SOCIAL_MULTI_COLUMN_THRESHOLD_MIN,
        SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
    )
    val socialArrangement = settings.currentSocialArrangement()

    Column(
        modifier = modifier
            .width(308.dp)
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "形态与显示样式",
                style = typography.titleSmallEmphasized,
                color = colorScheme.onSurface
            )
            TextButton(
                onClick = {
                    onUpdateSettings(
                        settings.copy(
                            cards = settings.cards.copy(
                                cardAspectMode = CardAspectMode.MASONRY,
                                cardMinWidthDp = WATERFALL_MIN_WIDTH_DEFAULT,
                                cardGridSpacingDp = WATERFALL_SPACING_DEFAULT
                            ),
                            feedPresentation = settings.feedPresentation.copy(
                                masonryMultiImageCarousel = true,
                                socialFeedMinWidthDp = SOCIAL_MIN_WIDTH_DEFAULT,
                                socialMultiColumnThresholdDp = SOCIAL_MULTI_COLUMN_THRESHOLD_DEFAULT,
                                socialPostColumnMode = SocialPostColumnMode.SINGLE,
                                mergeSingleImagePosts = false
                            )
                        )
                    )
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.heightIn(min = 32.dp)
            ) {
                Text("重置", style = typography.labelMedium)
            }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            FeedLayoutMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = currentMode == mode,
                    onClick = { onSelectMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = FeedLayoutMode.entries.size),
                    label = {
                        Text(
                            text = if (mode == FeedLayoutMode.SOCIAL) "信息流" else mode.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        DensitySectionCard(
            title = "瀑布流样式与密度",
            active = currentMode == FeedLayoutMode.MASONRY
        ) {
            DensitySliderRow(
                label = "卡片列宽",
                valueText = "${waterfallDensityTierLabel(waterfallWidth)} · $waterfallWidth dp",
                value = waterfallWidth.toFloat(),
                valueRange = WATERFALL_MIN_WIDTH_MIN.toFloat()..WATERFALL_MIN_WIDTH_MAX.toFloat(),
                onValueChange = { next ->
                    onUpdateSettings(
                        settings.copy(cards = settings.cards.copy(cardMinWidthDp = next.roundToInt()))
                    )
                }
            )
            DensitySliderRow(
                label = "网格间距",
                valueText = "$gridSpacing dp",
                value = gridSpacing.toFloat(),
                valueRange = WATERFALL_SPACING_MIN.toFloat()..WATERFALL_SPACING_MAX.toFloat(),
                onValueChange = { next ->
                    onUpdateSettings(
                        settings.copy(cards = settings.cards.copy(cardGridSpacingDp = next.roundToInt()))
                    )
                }
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("画幅宽高比", style = typography.bodySmall, color = colorScheme.onSurface)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CardAspectMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = settings.cardAspectMode == mode,
                            onClick = {
                                onUpdateSettings(
                                    settings.copy(cards = settings.cards.copy(cardAspectMode = mode))
                                )
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = CardAspectMode.entries.size
                            ),
                            label = { Text(mode.compactLabel(), maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .toggleable(
                        value = settings.feedPresentation.masonryMultiImageCarousel,
                        role = Role.Switch,
                        onValueChange = { enabled ->
                            onUpdateSettings(
                                settings.copy(
                                    feedPresentation = settings.feedPresentation.copy(
                                        masonryMultiImageCarousel = enabled
                                    )
                                )
                            )
                        }
                    ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("多图轮播预览", style = typography.bodySmall, color = colorScheme.onSurface)
                    Text(
                        "多图作品使用 Expressive 轮播展示",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(checked = settings.feedPresentation.masonryMultiImageCarousel, onCheckedChange = null)
            }
        }

        DensitySectionCard(
            title = "信息流密度",
            active = currentMode == FeedLayoutMode.SOCIAL
        ) {
            DensitySliderRow(
                label = "帖子列宽",
                valueText = "${socialDensityTierLabel(socialWidth)} · $socialWidth dp",
                value = socialWidth.toFloat(),
                valueRange = SOCIAL_MIN_WIDTH_MIN.toFloat()..SOCIAL_MIN_WIDTH_MAX.toFloat(),
                onValueChange = { next ->
                    onUpdateSettings(
                        settings.copy(
                            feedPresentation = settings.feedPresentation.copy(
                                socialFeedMinWidthDp = next.roundToInt()
                            )
                        )
                    )
                }
            )
            DensitySliderRow(
                label = "外层多列阈值",
                valueText = "$multiColumnThreshold dp",
                value = multiColumnThreshold.toFloat(),
                valueRange = SOCIAL_MULTI_COLUMN_THRESHOLD_MIN.toFloat()..SOCIAL_MULTI_COLUMN_THRESHOLD_MAX.toFloat(),
                onValueChange = { next ->
                    onUpdateSettings(
                        settings.copy(
                            feedPresentation = settings.feedPresentation.copy(
                                socialMultiColumnThresholdDp = next.roundToInt()
                            )
                        )
                    )
                }
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SocialDensityArrangement.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = socialArrangement == option,
                        onClick = {
                            val nextFeed = when (option) {
                                SocialDensityArrangement.SINGLE -> settings.feedPresentation.copy(
                                    mergeSingleImagePosts = false,
                                    socialPostColumnMode = SocialPostColumnMode.SINGLE
                                )
                                SocialDensityArrangement.DOUBLE -> settings.feedPresentation.copy(
                                    mergeSingleImagePosts = false,
                                    socialPostColumnMode = SocialPostColumnMode.DOUBLE
                                )
                                SocialDensityArrangement.MERGED -> settings.feedPresentation.copy(
                                    mergeSingleImagePosts = true
                                )
                            }
                            onUpdateSettings(settings.copy(feedPresentation = nextFeed))
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = SocialDensityArrangement.entries.size
                        ),
                        label = { Text(option.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DensitySectionCard(
    title: String,
    active: Boolean,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shapes.large,
        color = if (active) colorScheme.secondaryContainer.copy(alpha = 0.36f) else colorScheme.surfaceContainer,
        border = if (active) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = typography.labelLarge,
                    color = if (active) colorScheme.primary else colorScheme.onSurfaceVariant
                )
                if (active) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer
                    ) {
                        Text(
                            text = "当前",
                            style = typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun DensitySliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = typography.bodySmall, color = colorScheme.onSurface)
            Text(valueText, style = typography.labelMedium, color = colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Preview(name = "Density Popover · Masonry Light")
@Composable
private fun FeedDensityPanelMasonryPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.surfaceContainerHigh, shape = shapes.extraLarge) {
            PtiloFeedDensityPanelContent(
                currentMode = FeedLayoutMode.MASONRY,
                settings = PtiloSettings(),
                onSelectMode = {},
                onUpdateSettings = {}
            )
        }
    }
}

@Preview(name = "Density Popover · Social Dark")
@Composable
private fun FeedDensityPanelSocialDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = colorScheme.surfaceContainerHigh, shape = shapes.extraLarge) {
            PtiloFeedDensityPanelContent(
                currentMode = FeedLayoutMode.SOCIAL,
                settings = PtiloSettings(),
                onSelectMode = {},
                onUpdateSettings = {}
            )
        }
    }
}
