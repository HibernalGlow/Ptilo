package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.view_day

@Composable
internal fun CardsSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenCardCustomize: () -> Unit = {}
) {
    val jumpSections = remember {
        listOf(
            SettingJumpSection("裁剪比例与密度", 0, Res.drawable.grid_view),
            SettingJumpSection("信息元素与推荐画师", 3, Res.drawable.view_day),
            SettingJumpSection("画框视觉参数", 6, Res.drawable.palette)
        )
    }

    DetailPaneScaffold(
        title = "画框与卡片",
        subtitle = "瀑布流/信息流裁剪比例、列宽密度、卡片信息元素、画框圆角与推荐画师",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "插画卡片显示自定义",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenCardCustomize) {
                    Text("打开卡片预览弹窗", maxLines = 1, softWrap = false)
                }
            }
        }
        // 1
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
                content = { Text("图片裁剪比例") },
                supportingContent = {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        val allModes = CardAspectMode.entries
                        val rows = if (maxWidth < 340.dp) allModes.chunked(2) else listOf(allModes)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            rows.forEach { rowModes ->
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    rowModes.forEachIndexed { idx, mode ->
                                        SegmentedButton(
                                            selected = settings.cardAspectMode == mode,
                                            onClick = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode))) },
                                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = rowModes.size),
                                            label = { Text(mode.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 8)
            )
        }
        // 2
        item {
            SliderListItem(
                value = settings.cardMinWidthDp.toFloat(),
                valueRange = 140f..320f,
                enabled = true,
                label = "卡片最小列宽（密度）",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardMinWidthDp = it.roundToInt()))) }
            )
        }
        // 3
        item {
            PtiloCardInformationEditor(settings, onUpdateSettings)
        }
        // 4
        item {
            SliderListItem(
                value = settings.ptiloExtensions.recommendedArtistPreviewCount.toFloat(),
                valueRange = 2f..12f,
                enabled = true,
                label = "推荐画师每组作品数",
                trailingLabel = { "${it.roundToInt()} 张" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = {
                    onUpdateSettings(
                        settings.copy(
                            ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistPreviewCount = it.roundToInt())
                        )
                    )
                }
            )
        }
        // 5
        item {
            ExpressiveSwitchItem(
                checked = settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter,
                icon = Res.drawable.refresh,
                title = "切到动态时刷新推荐画师",
                description = "默认关闭：沿用上次缓存的推荐画师；开启后每次进入关注动态都会重新推荐一批",
                index = 0,
                count = 1,
                onCheckedChange = {
                    onUpdateSettings(
                        settings.copy(
                            ptiloExtensions = settings.ptiloExtensions.copy(
                                refreshRecommendedArtistsOnFollowingEnter = it
                            )
                        )
                    )
                }
            )
        }
        // 6
        item {
            SliderListItem(
                value = settings.cardCornerRadiusDp.toFloat(),
                valueRange = 4f..32f,
                enabled = true,
                label = "画框圆角大小",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.palette), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardCornerRadiusDp = it.roundToInt()))) }
            )
        }
        // 7
        item {
            SliderListItem(
                value = settings.cardGridSpacingDp.toFloat(),
                valueRange = 4f..24f,
                enabled = true,
                label = "画框网格间距",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardGridSpacingDp = it.roundToInt()))) }
            )
        }
        // 8
        item {
            SliderListItem(
                value = settings.cardBorderWidthDp.toFloat(),
                valueRange = 0f..4f,
                enabled = true,
                label = "画框描边宽度",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.contrast), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardBorderWidthDp = it.roundToInt()))) }
            )
        }
        // 9
        item {
            SliderListItem(
                value = settings.cardElevationDp.toFloat(),
                valueRange = 0f..8f,
                enabled = true,
                label = "画框阴影层级",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.view_day), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardElevationDp = it.roundToInt()))) }
            )
        }
    }
}
