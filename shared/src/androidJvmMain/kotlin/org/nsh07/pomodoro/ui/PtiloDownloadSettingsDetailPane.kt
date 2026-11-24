package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.download.DownloadNaming
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.mobile_text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    var editCaptionLength by remember { mutableStateOf(false) }
    if (editCaptionLength) {
        CaptionLengthDialog(
            minimum = settings.autoExportCaptionMinLength,
            onDismiss = { editCaptionLength = false },
            onSave = {
                onUpdateSettings(settings.copy(download = settings.download.copy(autoExportCaptionMinLength = it)))
                editCaptionLength = false
            }
        )
    }
    val jumpSections = remember {
        listOf(
            SettingJumpSection("基础与命名模板", 0, Res.drawable.bolt),
            SettingJumpSection("动图保存格式", 8, Res.drawable.grid_view),
            SettingJumpSection("分流与自动操作", 11, Res.drawable.check),
            SettingJumpSection("简介导出与独立路径", 20, Res.drawable.folder)
        )
    }
    DetailPaneScaffold(
        title = s.catDownloadTitle,
        subtitle = s.downloadPaneSub,
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 第 1 组：并发任务数与默认目录 / 命名模板
        item {
            Text(
                text = "下载基础配置",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            PtiloDisableSelection {
                SliderListItem(
                    value = settings.downloadConcurrentTasks.toFloat(),
                    valueRange = 1f..8f,
                    enabled = true,
                    label = s.concurrentTasksLabel,
                    trailingLabel = { "${it.roundToInt()} ${s.threadsUnit}" },
                    trailingIcon = { Icon(painterResource(Res.drawable.bolt), null) },
                    shape = topListItemShape,
                    onValueChangeFinished = { onUpdateSettings(settings.copy(
                        download = settings.download.copy(downloadConcurrentTasks = it.roundToInt()),
                    )) }
                )
            }
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        val defaultDirHint = remember { defaultPlatformFileSystem().defaultDownloadsDir() }
                        OutlinedTextField(
                            value = settings.desktopDownloadDir,
                            onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(desktopDownloadDir = it))) },
                            label = { Text("保存基础目录（留空为默认）") },
                            placeholder = { Text(defaultDirHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = if (settings.desktopDownloadDir.isNotBlank()) {
                                {
                                    IconButton(onClick = {
                                        onUpdateSettings(settings.copy(download = settings.download.copy(desktopDownloadDir = "")))
                                    }) {
                                        Icon(painterResource(Res.drawable.clear), "恢复默认目录")
                                    }
                                }
                            } else null,
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.fileNameTemplate,
                            onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(fileNameTemplate = it))) },
                            label = { Text(s.fileTemplateLabel) },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val previewName = remember(
                            settings.fileNameTemplate, settings.downloadPageIndexFrom1, settings.downloadPadPageNumber
                        ) {
                            DownloadNaming.renderIllustPath(
                                template = settings.fileNameTemplate,
                                id = 123456,
                                title = "示例作品",
                                pageIndex = 0,
                                totalPages = 3,
                                ext = "jpg",
                                authorName = "示例画师",
                                pageIndexFrom1 = settings.downloadPageIndexFrom1,
                                padPageNumber = settings.downloadPadPageNumber,
                            )
                        }
                        PtiloSelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "预览：$previewName",
                                    style = typography.bodySmall,
                                    color = colorScheme.primary
                                )
                                Text(
                                    text = "变量：{id} {title} {page} {author} {ext} · 条件块 [?p>1:_p{page}] · 补零 {page:000}",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }
        illustrationNamingOptions(settings, onUpdateSettings)

        item { Spacer(Modifier.height(14.dp)) }

        // 第 2 组：动图保存格式 (Ugoira Save Format)
        item {
            Text(
                text = "动图保存格式",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 1),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("动图默认打包/转码格式", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        PtiloDisableSelection {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                val formats = listOf("ZIP 原始帧" to 0, "GIF 动图" to 1, "WebP 动图" to 2)
                                formats.forEachIndexed { idx, (label, value) ->
                                    SegmentedButton(
                                        selected = settings.ugoiraSaveFormat == value,
                                        onClick = {
                                            onUpdateSettings(
                                                settings.copy(
                                                    download = settings.download.copy(ugoiraSaveFormat = value),
                                                    shaftNative = settings.shaftNative.copy(ugoiraSaveFormat = value),
                                                )
                                            )
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = formats.size),
                                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 3 组：目录分流与自动操作开关 (Shaft 原生选项)
        item {
            Text(
                text = "分类分流与自动操作",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.r18DivideSave,
                icon = Res.drawable.folder,
                title = "R-18 分目录保存",
                description = "R-18 / R-18G 作品自动保存至独立的 R-18 子文件夹",
                index = 0, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(r18DivideSave = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.AIDivideSave,
                icon = Res.drawable.bolt,
                title = "AI 作品分目录保存",
                description = "AI 生成作品自动保存至独立的 AI 子文件夹",
                index = 1, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(AIDivideSave = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.saveForSeparateAuthorStatus != 0,
                icon = Res.drawable.folder,
                title = "按作者建立文件夹",
                description = "在保存目录下按「作者名_作者ID」建立独立文件夹归档",
                index = 2, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(
                    download = settings.download.copy(saveForSeparateAuthorStatus = if (it) 1 else 0),
                )) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.directDownloadAllImage,
                icon = Res.drawable.grid_view,
                title = "直接下载全部图片",
                description = "多图画集自动下载全部页码；关闭时仅下载首图",
                index = 3, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(directDownloadAllImage = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.autoPostLikeWhenDownload,
                icon = Res.drawable.favorite,
                title = "下载时自动点赞",
                description = "成功下载插画或漫画后自动为该作品发送点赞",
                index = 4, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(autoPostLikeWhenDownload = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.autoDownloadAfterStar,
                icon = Res.drawable.bookmark,
                title = "收藏后自动下载",
                description = "在画廊或详情页添加收藏时自动启动作品下载",
                index = 5, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(autoDownloadAfterStar = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.writeTagsToImageExif,
                icon = Res.drawable.check,
                title = "写入 EXIF 标签",
                description = "将作品标签、画师与标题信息写入下载图片的 EXIF 元数据",
                index = 6, count = 7,
                onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(writeTagsToImageExif = it))) }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        item {
            ExpressiveSwitchItem(
                checked = settings.autoExportIllustCaption,
                icon = Res.drawable.mobile_text,
                title = "自动导出作品简介",
                description = "插画和漫画 · TXT",
                index = 0, count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(autoExportIllustCaption = it))) },
            )
        }
        item {
            SegmentedListItem(
                onClick = { editCaptionLength = true },
                enabled = settings.autoExportIllustCaption,
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = { Text("简介最少字数") },
                trailingContent = { Text(settings.autoExportCaptionMinLength.coerceAtLeast(1).toString()) },
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 4 组：分类自定义存储路径 (Custom Bucket Paths)
        item {
            Text(
                text = "各类型独立保存路径",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 1),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Text("覆盖默认路径（留空表示使用默认下载根目录）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = settings.illustPath,
                            onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(illustPath = it))) },
                            label = { Text("插画保存路径（illustPath）") },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.novelPath,
                            onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(novelPath = it))) },
                            label = { Text("小说保存路径（novelPath）") },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.gifResultPath,
                            onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(gifResultPath = it))) },
                            label = { Text("动图导出路径 GIF/WebP（gifResultPath）") },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings.gifZipPath,
                            onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(gifZipPath = it))) },
                            label = { Text("动图 ZIP 导出路径（gifZipPath）") },
                            singleLine = true,
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun CaptionLengthDialog(minimum: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var input by remember { mutableStateOf(minimum.coerceAtLeast(1).toString()) }
    val value = input.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("简介最少字数") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("字数") },
                singleLine = true,
                isError = input.isNotEmpty() && value == null,
                supportingText = if (value == null) ({ Text("请输入大于 0 的整数") }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(enabled = value != null, onClick = { value?.let(onSave) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
