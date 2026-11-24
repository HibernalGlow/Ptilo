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
// import org.ptilo.core.domain.DetailSpotlightToolbarDock
import org.ptilo.core.domain.PtiloSettings
import org.nsh07.pomodoro.ui.danmaku.danmakuSettingsSection
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.style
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
            SettingJumpSection("缩略图底栏外观", 2, Res.drawable.style),
            SettingJumpSection("弹幕与多源样式", 4, Res.drawable.bolt),
            SettingJumpSection("Expressive 形状系统", 7, Res.drawable.palette)
        )
    }
    DetailPaneScaffold(
        title = "外观与详情",
        subtitle = "界面语言、作品详情展开方式、弹幕多源样式与 Expressive 形状动效",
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
                shapes = segmentedListItemShapes(0, 3)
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
                        /* 弹出模式（大图弹开与退出方式）设置项已注释停用，统一使用空间自适应滑动详情模式
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            var editedPlatform by remember { mutableStateOf(ptiloDockPlatform) }
                            val editedProfile = settings.artworkDetail.spotlightProfile(editedPlatform)
                            val updateEditedProfile: (org.ptilo.core.domain.DetailSpotlightProfile) -> Unit = { next ->
                                onUpdateSettings(settings.copy(
                                    artworkDetail = settings.artworkDetail.withSpotlightProfile(editedPlatform, next)
                                ))
                            }
                            Text("大图弹开与退出方式（按端分别设置）", style = typography.bodyMedium)
                            Text(
                                "详情页顶栏仅保留当前场景的快捷入口；桌面端与移动端可独立配置默认弹开场景、工具条位置与退出交互",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                            PtiloDisableSelection {
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    org.ptilo.core.domain.DockPlatform.entries.forEachIndexed { idx, platform ->
                                        val isCurrent = platform == ptiloDockPlatform
                                        SegmentedButton(
                                            selected = editedPlatform == platform,
                                            onClick = { editedPlatform = platform },
                                            shape = SegmentedButtonDefaults.itemShape(idx, org.ptilo.core.domain.DockPlatform.entries.size),
                                            label = {
                                                Text(
                                                    if (isCurrent) "${platform.label}（当前）" else platform.label,
                                                    style = typography.labelMedium
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            PtiloDisableSelection {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    org.ptilo.core.domain.DetailSpotlightContext.entries.forEach { ctx ->
                                        val enabled = editedProfile.isDefaultFor(ctx)
                                        FilterChip(
                                            selected = enabled,
                                            onClick = {
                                                updateEditedProfile(editedProfile.withContextDefault(ctx, !enabled))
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
                                        "默认开启：大图弹开时在图片下方或侧边显示等同于全屏查看器的单行工具条，少一步点击",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                PtiloDisableSelection {
                                    Switch(
                                        checked = editedProfile.showToolbar,
                                        onCheckedChange = { updateEditedProfile(editedProfile.copy(showToolbar = it)) }
                                    )
                                }
                            }
                            if (editedProfile.showToolbar) {
                                PtiloDisableSelection {
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        DetailSpotlightToolbarDock.entries.forEachIndexed { idx, dock ->
                                            SegmentedButton(
                                                selected = editedProfile.toolbarDock == dock,
                                                onClick = { updateEditedProfile(editedProfile.copy(toolbarDock = dock)) },
                                                shape = SegmentedButtonDefaults.itemShape(idx, DetailSpotlightToolbarDock.entries.size),
                                                label = { Text(dock.displayName, style = typography.labelMedium) }
                                            )
                                        }
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("无感自然退出（滚轮滑动或点击具体按钮）", style = typography.bodyMedium)
                                    Text(
                                        "开启后不再遮罩拦截边缘区域，也不通过悬停退出；直接滚动详情区或点击按钮、标签、相关作品即可自然收起大图并立即生效",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                PtiloDisableSelection {
                                    Switch(
                                        checked = editedProfile.seamlessExit,
                                        onCheckedChange = { updateEditedProfile(editedProfile.copy(seamlessExit = it)) }
                                    )
                                }
                            }
                            if (editedPlatform == org.ptilo.core.domain.DockPlatform.DESKTOP) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("侧栏弹开时允许超出侧栏宽度", style = typography.bodyMedium)
                                        Text(
                                            "开启后在侧栏模式下悬停或默认弹开大图时，预览面板会平滑向外加宽以展示更大画幅",
                                            style = typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    PtiloDisableSelection {
                                        Switch(
                                            checked = editedProfile.overflowSidebar,
                                            onCheckedChange = { updateEditedProfile(editedProfile.copy(overflowSidebar = it)) }
                                        )
                                    }
                                }
                                if (!editedProfile.seamlessExit) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("悬停边缘或移出安全区自动恢复详情", style = typography.bodyMedium)
                                            Text(
                                                "开启后鼠标移出「图片 + 快捷工具条」安全区或悬停在边缘区域一段时间即自动恢复标准布局",
                                                style = typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        }
                                        PtiloDisableSelection {
                                            Switch(
                                                checked = editedProfile.hoverToRestore,
                                                onCheckedChange = { updateEditedProfile(editedProfile.copy(hoverToRestore = it)) }
                                            )
                                        }
                                    }
                                    if (editedProfile.hoverToRestore) {
                                        var hoverDelayDraft by remember(editedPlatform, editedProfile.hoverRestoreDelayMs) {
                                            mutableFloatStateOf(
                                                editedProfile.hoverRestoreDelayMs.coerceIn(200, 1200).toFloat()
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("自动恢复延迟", style = typography.bodyMedium)
                                            PtiloDisableSelection {
                                                Slider(
                                                    value = hoverDelayDraft,
                                                    onValueChange = { hoverDelayDraft = it },
                                                    valueRange = 200f..1000f,
                                                    steps = 15,
                                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                                    onValueChangeFinished = {
                                                        val snapped = ((hoverDelayDraft / 50f).roundToInt() * 50).coerceIn(200, 1200)
                                                        updateEditedProfile(editedProfile.copy(hoverRestoreDelayMs = snapped))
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
                            } else {
                                Text(
                                    "移动端默认支持下滑大图弹开；关闭无感自然退出时可通过边缘上滑/左滑或轻点恢复详情。",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        */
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
                shapes = segmentedListItemShapes(1, 3)
            )
        }
        // 2
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.style), contentDescription = null) },
                content = { Text("多图缩略图底栏外观与细节") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("自定义数字角标位置（默认居右更顺手）、缩略图尺寸与数量、容器与形状形变风格，支持详情页快速调出")
                        PtiloThumbnailBarSettingsEditor(
                            settings = settings,
                            onUpdateSettings = onUpdateSettings
                        )
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 3)
            )
        }

        danmakuSettingsSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )

        expressiveShapeSystemSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )
    }
}
