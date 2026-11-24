package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
// import org.nsh07.pomodoro.ui.settingsScreen.readerBindings.ReaderBindingsEditorHost
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ReaderBindingPreset
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.view_day

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    var showBindingEditor by remember { mutableStateOf(false) }

    val jumpSections = remember {
        listOf(
            SettingJumpSection("多图阅读与翻页", 0, Res.drawable.grid_view),
            // SettingJumpSection("操作绑定与九宫格轮盘", 4, Res.drawable.bolt),
            SettingJumpSection("小说阅读器", 4, Res.drawable.mobile_text)
        )
    }

    DetailPaneScaffold(
        title = "阅读器与操作",
        subtitle = "多图查看方式、阅读方向与小说阅读偏好",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0: 分区 1 — 多图阅读与翻页
        item {
            Text(
                text = "多图阅读与翻页",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 1: 默认全屏图片阅读器（原生 / Shaft 漫画阅读器 V3 / 多图自动进 V3）
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.bookmark), contentDescription = null) },
                content = { Text("点开图片默认阅读器") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("控制点击大图时默认进入原生查看器还是 Shaft 漫画阅读器 V3（阅读器内随时可一键切换）")
                        val viewerModes = org.ptilo.core.domain.FullscreenImageViewerMode.entries
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            viewerModes.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.ptiloExtensions.defaultImageViewerMode == mode,
                                    onClick = {
                                        onUpdateSettings(
                                            settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(defaultImageViewerMode = mode)
                                            )
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = viewerModes.size),
                                    modifier = Modifier.testTag("default_viewer_mode_${mode.name.lowercase()}"),
                                    label = {
                                        Text(
                                            when (mode) {
                                                org.ptilo.core.domain.FullscreenImageViewerMode.NATIVE -> "原生查看器"
                                                org.ptilo.core.domain.FullscreenImageViewerMode.COMIC_V3 -> "漫画 V3"
                                                org.ptilo.core.domain.FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE -> "多图自动 V3"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 3)
            )
        }
        // 2
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
                content = { Text("多图查看方式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("控制作品详情与画廊中的多图浏览引擎与排版方式")
                        val readerModes = listOf(ImageReaderMode.PAGED, ImageReaderMode.ADAPTIVE)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            readerModes.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.ptiloExtensions.imageReaderMode == mode,
                                    onClick = {
                                        onUpdateSettings(
                                            settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(imageReaderMode = mode)
                                            )
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = readerModes.size),
                                    modifier = Modifier.testTag("reader_mode_${mode.name.lowercase()}"),
                                    label = {
                                        Text(
                                            when (mode) {
                                                ImageReaderMode.PAGED -> "分页浏览"
                                                ImageReaderMode.ADAPTIVE -> "自适应多图"
                                                ImageReaderMode.ENGINE -> "引擎布局"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 3)
            )
        }
        // 3
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.view_day), contentDescription = null) },
                content = { Text("翻页阅读方向") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("左开适合常规图集，右开适合日漫阅读习惯")
                        val directions = listOf(1 to "左开（LTR）", 2 to "右开（RTL）")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            directions.forEachIndexed { idx, (value, label) ->
                                SegmentedButton(
                                    selected = settings.ptiloExtensions.readerReadingDirection == value,
                                    onClick = {
                                        onUpdateSettings(
                                            settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(readerReadingDirection = value)
                                            )
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = directions.size),
                                    modifier = Modifier.testTag("reader_direction_$value"),
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 3)
            )
        }

        // 3
        item { Spacer(Modifier.height(14.dp)) }

        /*
         * 操作绑定系统暂时停用，保留源码以备后续恢复。
         * Operation binding system commented out for now.
        // 4: 分区 2 — 操作绑定与九宫格/轮盘
        item {
            Text(
                text = "操作绑定与九宫格轮盘",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 5
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.menu), contentDescription = null) },
                content = { Text("操作绑定预设") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("按单手习惯快速切换点击热区、键盘与鼠标手势方案")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ReaderBindingPreset.entries.forEachIndexed { idx, preset ->
                                SegmentedButton(
                                    selected = settings.ptiloExtensions.readerBindingPreset == preset,
                                    onClick = {
                                        onUpdateSettings(
                                            settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(readerBindingPreset = preset)
                                            )
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = ReaderBindingPreset.entries.size),
                                    modifier = Modifier.testTag("reader_binding_${preset.name.lowercase()}"),
                                    label = {
                                        Text(
                                            when (preset) {
                                                ReaderBindingPreset.DEFAULT -> "默认"
                                                ReaderBindingPreset.RIGHT_HANDED -> "右手"
                                                ReaderBindingPreset.LEFT_HANDED -> "左手"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2)
            )
        }
        // 6
        item {
            val hasCustomBindings = settings.ptiloExtensions.readerBindingsJson.isNotBlank() ||
                settings.ptiloExtensions.readerRadialConfigJson.isNotBlank()
            SegmentedListItem(
                onClick = { showBindingEditor = true },
                modifier = Modifier.testTag("reader_open_binding_editor"),
                leadingContent = { Icon(painterResource(Res.drawable.bolt), contentDescription = null) },
                content = { Text("编辑操作绑定与轮盘") },
                supportingContent = {
                    Text(
                        if (hasCustomBindings) "已启用自定义按键、九宫格点击区与轮盘配置 · 支持 JSON 导入/导出"
                        else "自定义键盘、鼠标、触摸九宫格热区与快捷轮盘动作"
                    )
                },
                trailingContent = { Text("配置 >", color = colorScheme.primary, style = typography.labelMedium) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
        }

        // 7
        item { Spacer(Modifier.height(14.dp)) }
        */

        // 4: 分区 2 — 小说阅读器
        item {
            Text(
                text = "小说阅读器",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 9
        item {
            SliderListItem(
                value = settings.novelFontSize.coerceIn(12, 32).toFloat(),
                valueRange = 12f..32f,
                enabled = true,
                label = "小说正文字号",
                trailingLabel = { "${it.roundToInt()} sp" },
                trailingIcon = { Icon(painterResource(Res.drawable.mobile_text), null) },
                shape = topListItemShape,
                onValueChangeFinished = {
                    onUpdateSettings(
                        settings.copy(
                            novelReader = settings.novelReader.copy(novelFontSize = it.roundToInt())
                        )
                    )
                }
            )
        }
        // 10
        item {
            SliderListItem(
                value = settings.novelLineSpacing.coerceIn(1.2f, 2.4f),
                valueRange = 1.2f..2.4f,
                enabled = true,
                label = "小说行距倍数",
                trailingLabel = { "${"%.1f".format(it)}×" },
                trailingIcon = { Icon(painterResource(Res.drawable.view_day), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = {
                    val snapped = (it * 10f).roundToInt() / 10f
                    onUpdateSettings(
                        settings.copy(
                            novelReader = settings.novelReader.copy(novelLineSpacing = snapped)
                        )
                    )
                }
            )
        }
        // 11
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.mobile_text), contentDescription = null) },
                content = { Text("小说默认导出格式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("在小说阅读器内一键导出时默认使用的文件格式")
                        val formats = listOf("" to "每次询问", "txt" to "TXT", "md" to "Markdown", "epub" to "EPUB")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            formats.forEachIndexed { idx, (code, label) ->
                                SegmentedButton(
                                    selected = settings.defaultNovelExportFormat.equals(code, ignoreCase = true),
                                    onClick = {
                                        onUpdateSettings(
                                            settings.copy(
                                                novelReader = settings.novelReader.copy(defaultNovelExportFormat = code),
                                                shaftNative = settings.shaftNative.copy(defaultNovelExportFormat = code)
                                            )
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = formats.size),
                                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 5)
            )
        }
        // 12
        item {
            ExpressiveSwitchItem(
                checked = settings.novelListDirectToReader,
                icon = Res.drawable.bolt,
                title = "列表点击直接进入阅读器",
                description = "点击小说卡片时跳过简介详情页，直接打开正文阅读",
                index = 3,
                count = 5,
                onCheckedChange = {
                    onUpdateSettings(
                        settings.copy(
                            novelReader = settings.novelReader.copy(novelListDirectToReader = it)
                        )
                    )
                }
            )
        }
        // 13
        item {
            ExpressiveSwitchItem(
                checked = settings.showNovelCardTags,
                icon = Res.drawable.bookmark,
                title = "显示小说卡片标签",
                description = "在小说信息流卡片中展示作品标签",
                index = 4,
                count = 5,
                onCheckedChange = {
                    onUpdateSettings(
                        settings.copy(
                            novelReader = settings.novelReader.copy(showNovelCardTags = it)
                        )
                    )
                }
            )
        }
    }

    /*
    if (showBindingEditor) {
        ReaderBindingsEditorHost(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showBindingEditor = false },
            isPhone = onBack != null
        )
    }
    */
}
