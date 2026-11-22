package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightToolbarDock
import org.ptilo.core.domain.PtiloSettings
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.view_day

// DetailPaneScaffold 与 ExpressiveSwitchItem 已迁入 shared/commonMain/PtiloSettingsComponents.kt 供全端复用。

@Composable
internal fun AppearanceSettingsDetailPane(
    settings: PtiloSettings,
    appLanguage: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    val jumpSections = remember {
        listOf(
            SettingJumpSection("界面语言", 0, Res.drawable.language),
            SettingJumpSection("作品详情展开方式", 1, Res.drawable.view_day),
            SettingJumpSection("Expressive 形状系统", 3, Res.drawable.palette)
        )
    }
    DetailPaneScaffold(
        title = "外观与详情",
        subtitle = "界面语言、作品详情展开方式、侧栏停靠与 Expressive 形状动效",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.language), contentDescription = null) },
                content = { Text(s.languageTitle) },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Text(s.languageDesc)
                        val langs = listOf("zh" to "简体中文", "en" to "English", "ja" to "日本語")
                        PtiloDisableSelection {
                            SingleChoiceSegmentedButtonRow {
                                langs.forEachIndexed { idx, (code, label) ->
                                    SegmentedButton(
                                        selected = appLanguage.equals(code, ignoreCase = true),
                                        onClick = { onLanguageChange(code) },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = langs.size),
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2)
            )
        }
        // 1
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.view_day), contentDescription = null) },
                content = { Text("作品详情默认展开方式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("支持左右侧栏停靠、悬浮居中弹窗与底部圆顶展开，也可在详情页顶栏随时切换")
                        PtiloDisableSelection {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                DetailPresentationStyle.entries.forEachIndexed { idx, style ->
                                    SegmentedButton(
                                        selected = settings.detailPresentationStyle == style,
                                        onClick = { onUpdateSettings(settings.copy(
                                            artworkDetail = settings.artworkDetail.copy(detailPresentationStyle = style),
                                        )) },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = DetailPresentationStyle.entries.size),
                                        label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }
                        PtiloDisableSelection {
                            HideSingleArtworkTabSetting(
                                checked = settings.hideSingleArtworkTab,
                                onCheckedChange = { onUpdateSettings(settings.copy(
                                    artworkDetail = settings.artworkDetail.copy(hideSingleArtworkTab = it),
                                )) }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("按浏览场景设置默认弹开大图", style = typography.bodyMedium)
                            Text(
                                "鼠标悬停图片时会按比例放大并将信息栏推至边缘；可按场景控制打开详情时是否默认弹开（在详情页顶栏切换也会按当前场景记住）",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                            PtiloDisableSelection {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    org.ptilo.core.domain.DetailSpotlightContext.entries.forEach { ctx ->
                                        val enabled = settings.artworkDetail.isMediaSpotlightDefault(ctx)
                                        FilterChip(
                                            selected = enabled,
                                            onClick = {
                                                onUpdateSettings(settings.copy(
                                                    artworkDetail = settings.artworkDetail.withMediaSpotlightForContext(ctx, !enabled)
                                                ))
                                            },
                                            label = { Text(ctx.displayName, style = typography.labelMedium) },
                                            leadingIcon = if (enabled) {
                                                {
                                                    Icon(
                                                        painterResource(Res.drawable.check),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            } else null
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("弹开态显示快捷小工具条", style = typography.bodyMedium)
                                    Text(
                                        "默认开启：大图弹开时在底部悬浮等同于全屏查看器的单行工具条（收藏、下载、AI 增强、搜图、屏蔽等），少一步点击",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                PtiloDisableSelection {
                                    Switch(
                                        checked = settings.artworkDetail.detailMediaSpotlightShowToolbar,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(
                                                artworkDetail = settings.artworkDetail.copy(detailMediaSpotlightShowToolbar = it)
                                            ))
                                        }
                                    )
                                }
                            }
                            if (settings.artworkDetail.detailMediaSpotlightShowToolbar) {
                                PtiloDisableSelection {
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        DetailSpotlightToolbarDock.entries.forEachIndexed { idx, dock ->
                                            SegmentedButton(
                                                selected = settings.artworkDetail.detailMediaSpotlightToolbarDock == dock,
                                                onClick = {
                                                    onUpdateSettings(settings.copy(
                                                        artworkDetail = settings.artworkDetail.copy(detailMediaSpotlightToolbarDock = dock)
                                                    ))
                                                },
                                                shape = SegmentedButtonDefaults.itemShape(idx, DetailSpotlightToolbarDock.entries.size),
                                                label = { Text(dock.displayName, style = typography.labelMedium) }
                                            )
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("侧栏弹开时允许超出侧栏宽度", style = typography.bodyMedium)
                                    Text(
                                        "开启后在侧栏模式下悬停或默认弹开大图时，预览面板会平滑向外加宽以展示更大画幅，点击边缘恢复原侧栏宽度",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                PtiloDisableSelection {
                                    Switch(
                                        checked = settings.artworkDetail.detailMediaSpotlightOverflowSidebar,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(
                                                artworkDetail = settings.artworkDetail.copy(detailMediaSpotlightOverflowSidebar = it)
                                            ))
                                        }
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("移出图片安全区自动恢复详情", style = typography.bodyMedium)
                                    Text(
                                        "开启后鼠标移出「图片 + 快捷工具条」安全区域一段时间即可自动恢复标准布局（停留在工具条上不会触发）",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                PtiloDisableSelection {
                                    Switch(
                                        checked = settings.artworkDetail.detailMediaSpotlightHoverToRestore,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(
                                                artworkDetail = settings.artworkDetail.copy(detailMediaSpotlightHoverToRestore = it)
                                            ))
                                        }
                                    )
                                }
                            }
                            if (settings.artworkDetail.detailMediaSpotlightHoverToRestore) {
                                var hoverDelayDraft by remember(settings.artworkDetail.detailMediaSpotlightHoverRestoreDelayMs) {
                                    mutableFloatStateOf(
                                        settings.artworkDetail.detailMediaSpotlightHoverRestoreDelayMs
                                            .coerceIn(200, 1200).toFloat()
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("移出延迟时间", style = typography.bodyMedium)
                                    PtiloDisableSelection {
                                        Slider(
                                            value = hoverDelayDraft,
                                            onValueChange = { hoverDelayDraft = it },
                                            valueRange = 200f..1000f,
                                            steps = 15,
                                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                            onValueChangeFinished = {
                                                val snapped = ((hoverDelayDraft / 50f).roundToInt() * 50).coerceIn(200, 1200)
                                                onUpdateSettings(settings.copy(
                                                    artworkDetail = settings.artworkDetail.copy(
                                                        detailMediaSpotlightHoverRestoreDelayMs = snapped
                                                    )
                                                ))
                                            }
                                        )
                                    }
                                    val sec = ((hoverDelayDraft / 50f).roundToInt() * 50) / 1000f
                                    PtiloSelectionContainer {
                                        Text("${"%.2f".format(sec)} 秒", style = typography.labelMedium)
                                    }
                                }
                            }
                        }
                        if (settings.detailPresentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                            PtiloDisableSelection {
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    DetailSidebarSide.entries.forEachIndexed { idx, side ->
                                        SegmentedButton(
                                            selected = settings.detailSidebarSide == side,
                                            onClick = { onUpdateSettings(settings.copy(
                                                artworkDetail = settings.artworkDetail.copy(detailSidebarSide = side),
                                            )) },
                                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = DetailSidebarSide.entries.size),
                                            label = { Text(side.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("固定侧栏（Pin）", style = typography.bodyMedium)
                                    Text(
                                        if (settings.detailSidebarPinned) {
                                            "开启时详情栏停靠在主内容旁；关闭后以悬浮侧栏覆盖显示，不会挤占或重排底层界面"
                                        } else {
                                            "当前为悬浮侧栏模式：在左右侧弹出覆盖主界面，点击空白处关闭，不影响底层排版"
                                        },
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                PtiloDisableSelection {
                                    Switch(
                                        checked = settings.detailSidebarPinned,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = it)))
                                        }
                                    )
                                }
                            }
                            var sidebarWidthDraft by remember(settings.detailSidebarWidthDp) {
                                mutableFloatStateOf(
                                    settings.detailSidebarWidthDp.coerceIn(
                                        DETAIL_SIDEBAR_MIN_WIDTH_DP,
                                        DETAIL_SIDEBAR_MAX_WIDTH_DP
                                    ).toFloat()
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("侧栏宽度", style = typography.bodyMedium)
                                PtiloDisableSelection {
                                    Slider(
                                        value = sidebarWidthDraft,
                                        onValueChange = { sidebarWidthDraft = it },
                                        valueRange = DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat()..DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat(),
                                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                        onValueChangeFinished = {
                                            onUpdateSettings(settings.copy(
                                                artworkDetail = settings.artworkDetail.copy(
                                                    detailSidebarWidthDp = sidebarWidthDraft.roundToInt(),
                                                ),
                                            ))
                                        }
                                    )
                                }
                                PtiloSelectionContainer {
                                    Text("${sidebarWidthDraft.roundToInt()}dp", style = typography.labelMedium)
                                }
                            }
                            if (settings.detailSidebarPinned) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("未选中作品时显示占位面板", style = typography.bodyMedium)
                                        Text(
                                            "点击作品前也保留侧栏区域，避免内容宽度跳变；拖拽面板内侧边缘可调宽，轻点握把即可收起",
                                            style = typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    PtiloDisableSelection {
                                        Switch(
                                            checked = settings.detailSidebarPlaceholderEnabled,
                                            onCheckedChange = {
                                                onUpdateSettings(settings.copy(
                                                    artworkDetail = settings.artworkDetail.copy(
                                                        detailSidebarPlaceholderEnabled = it,
                                                    ),
                                                ))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
        }

        expressiveShapeSystemSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )
    }
}
