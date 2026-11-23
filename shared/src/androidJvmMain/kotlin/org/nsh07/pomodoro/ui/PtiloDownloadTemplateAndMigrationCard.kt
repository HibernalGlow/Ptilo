package org.nsh07.pomodoro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.MigrationConflictResolution
import org.ptilo.core.application.MigrationExecutionReport
import org.ptilo.core.application.MigrationItemStatus
import org.ptilo.core.application.MigrationPreview
import org.ptilo.core.domain.DateGroupingMode
import org.ptilo.core.domain.DateGroupingSource
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.DirectoryTemplatePreset
import org.ptilo.core.domain.download.DownloadPathPlanner

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DirectoryTemplateAndMigrationSection(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onPreviewMigration: (suspend () -> MigrationPreview)? = null,
    onExecuteMigration: ((MigrationPreview, MigrationConflictResolution) -> MigrationExecutionReport)? = null,
    onUndoMigration: (() -> MigrationExecutionReport)? = null,
    canUndoMigration: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    var activePreview by remember { mutableStateOf<MigrationPreview?>(null) }
    var lastReport by remember { mutableStateOf<MigrationExecutionReport?>(null) }
    var conflictResolution by remember { mutableStateOf(MigrationConflictResolution.SKIP) }
    var isScanning by remember { mutableStateOf(false) }

    activePreview?.let { preview ->
        MigrationPreviewDialog(
            preview = preview,
            conflictResolution = conflictResolution,
            onConflictResolutionChange = { conflictResolution = it },
            onDismiss = { activePreview = null },
            onConfirm = {
                lastReport = onExecuteMigration?.invoke(preview, conflictResolution)
                activePreview = null
            }
        )
    }

    val preview = remember(
        settings.download.directoryTemplate,
        settings.download.dateGroupingMode,
        settings.download.dateGroupingSource,
        settings.download.saveForSeparateAuthorStatus,
        settings.download.AIDivideSave,
        settings.download.r18DivideSave,
        settings.download.createIllustSubfolder,
        settings.fileNameTemplate,
        settings.downloadPageIndexFrom1,
        settings.downloadPadPageNumber,
    ) {
        DownloadPathPlanner.preview(settings.download)
    }

    SegmentedListItem(
        onClick = {},
        colors = listItemColors,
        shapes = segmentedListItemShapes(0, 1),
        content = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                Text(
                    text = "目录预设与日期归档",
                    style = typography.labelLarge,
                    color = colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DirectoryTemplatePreset.entries.forEach { preset ->
                        val selected = settings.download.directoryTemplate == preset.template
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateSettings(
                                    settings.copy(
                                        download = settings.download.copy(
                                            directoryTemplate = preset.template
                                        )
                                    )
                                )
                            },
                            label = { Text(preset.displayName, maxLines = 1) },
                            shape = CircleShape
                        )
                    }
                }

                Text("日期目录粒度（未手写目录模板时生效）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DateGroupingMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = settings.download.dateGroupingMode == mode,
                            onClick = {
                                onUpdateSettings(
                                    settings.copy(
                                        download = settings.download.copy(
                                            directoryTemplate = "",
                                            dateGroupingMode = mode
                                        )
                                    )
                                )
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = DateGroupingMode.entries.size),
                            label = { Text(mode.displayName.removeSuffix("（推荐）"), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    DateGroupingSource.entries.forEachIndexed { idx, source ->
                        SegmentedButton(
                            selected = settings.download.dateGroupingSource == source,
                            onClick = {
                                onUpdateSettings(
                                    settings.copy(
                                        download = settings.download.copy(
                                            dateGroupingSource = source
                                        )
                                    )
                                )
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = DateGroupingSource.entries.size),
                            label = { Text("日期来源：${source.displayName}", maxLines = 1) }
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.download.directoryTemplate,
                    onValueChange = {
                        onUpdateSettings(settings.copy(download = settings.download.copy(directoryTemplate = it)))
                    },
                    label = { Text("目录模板（留空则由快捷开关与日期规则自动合成）") },
                    placeholder = { Text(DirectoryTemplatePreset.RECOMMENDED_AUTHOR_FIRST.template) },
                    singleLine = true,
                    shape = shapes.large,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("点击插入变量 / 条件块到目录模板", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tokens = listOf(
                        "{downloaded:yyyy}/{downloaded:MM}" to "下载年月",
                        "{created:yyyy}/{created:MM}" to "投稿年月",
                        "{author}_{author_id}" to "作者_ID",
                        "[?AI:AI/]" to "AI条件",
                        "[?R18:R-18/]" to "R18条件",
                        "[?R18G:R-18G/]" to "R18G条件",
                        "[?Original:Original/]" to "原创条件",
                        "{title}_{id}" to "作品文件夹",
                    )
                    tokens.forEach { (token, label) ->
                        AssistChip(
                            onClick = {
                                val current = settings.download.directoryTemplate.trimEnd('/')
                                val appended = if (current.isBlank()) token else "$current/$token"
                                onUpdateSettings(
                                    settings.copy(download = settings.download.copy(directoryTemplate = appended.replace("//", "/")))
                                )
                            },
                            label = { Text(label, style = typography.labelSmall) },
                            shape = CircleShape
                        )
                    }
                }

                Surface(
                    shape = shapes.medium,
                    color = colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "实时路径预览",
                            style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "目录：${preview.relativeDirectory.ifBlank { "(根目录)" }}",
                            style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "文件：${preview.fileName}",
                            style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "完整：${preview.relativePath}",
                            style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = colorScheme.primary
                        )
                    }
                }

                if (onPreviewMigration != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            enabled = !isScanning,
                            onClick = {
                                scope.launch {
                                    isScanning = true
                                    activePreview = runCatching { onPreviewMigration() }.getOrNull()
                                    isScanning = false
                                }
                            },
                            shape = shapes.medium
                        ) {
                            Text(if (isScanning) "扫描下载记录中…" else "预览并迁移已有文件")
                        }
                        if (canUndoMigration || lastReport?.canUndo == true) {
                            OutlinedButton(
                                onClick = { lastReport = onUndoMigration?.invoke() },
                                shape = shapes.medium
                            ) {
                                Text("撤销上次迁移")
                            }
                        }
                    }
                }

                lastReport?.let { rep ->
                    Text(
                        text = "迁移结果：已移动 ${rep.movedCount}，跳过 ${rep.skippedCount}，失败 ${rep.failedCount}",
                        style = typography.bodySmall,
                        color = if (rep.failedCount > 0) colorScheme.error else colorScheme.primary
                    )
                }
            }
        }
    )
}

@Composable
private fun MigrationPreviewDialog(
    preview: MigrationPreview,
    conflictResolution: MigrationConflictResolution,
    onConflictResolutionChange: (MigrationConflictResolution) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("目录迁移预览") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text("可迁移：${preview.readyCount}", style = typography.titleSmall, color = colorScheme.primary)
                    Text("冲突：${preview.conflictCount}", style = typography.titleSmall, color = colorScheme.error)
                    Text("缺失：${preview.missingCount}", style = typography.titleSmall, color = colorScheme.onSurfaceVariant)
                }
                if (preview.conflictCount > 0) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf(
                            MigrationConflictResolution.SKIP to "跳过冲突文件",
                            MigrationConflictResolution.OVERWRITE to "覆盖目标文件",
                        )
                        options.forEachIndexed { idx, (res, label) ->
                            SegmentedButton(
                                selected = conflictResolution == res,
                                onClick = { onConflictResolutionChange(res) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = options.size),
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }
                preview.items.filter { it.status == MigrationItemStatus.READY || it.status == MigrationItemStatus.CONFLICT }
                    .take(3)
                    .forEach { item ->
                        Text(
                            text = "${item.title}\n→ ${item.targetPath}",
                            style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
            }
        },
        confirmButton = {
            Button(enabled = preview.hasMovableItems, onClick = onConfirm) {
                Text("确认迁移")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
