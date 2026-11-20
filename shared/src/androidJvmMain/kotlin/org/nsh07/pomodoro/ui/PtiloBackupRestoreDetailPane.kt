package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.restore

/**
 * 独立备份与恢复界面（复用 Tomato `BackupRestoreScreen` 的 SegmentedListItem 分组结构）：
 * 支持原生文件对话框保存/恢复本地 JSON 备份，同时保留 Android Shaft JSON 剪贴板互导。
 */
@Composable
internal fun BackupRestoreDetailPane(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onExportJson: () -> String,
    onImportJson: (String) -> Boolean
) {
    val s = LocalPtiloStrings.current
    var jsonText by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    DetailPaneScaffold(title = s.catBackupTitle, subtitle = s.backupPaneSub, bottomPadding = bottomPadding, onBack = onBack) {
        item {
            SegmentedListItem(
                onClick = {
                    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                    val payload = onExportJson()
                    val saved = savePtiloTextFile(s.exportFileTitle, "ptilo-backup-$stamp.json", payload)
                    if (saved == null) {
                        jsonText = payload
                        statusMessage = "已生成备份 JSON，可直接在下方复制保存"
                    } else {
                        saved.onSuccess { path ->
                            jsonText = payload
                            statusMessage = "${s.backupFileSaved}$path"
                        }.onFailure { err ->
                            statusMessage = "${s.restoreFailed}${err.message}"
                        }
                    }
                },
                leadingContent = { Icon(painterResource(Res.drawable.backup), contentDescription = null) },
                content = { Text(s.exportFileTitle) },
                supportingContent = { Text(s.exportFileDesc) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2)
            )
        }
        item {
            SegmentedListItem(
                onClick = {
                    val picked = pickPtiloTextFile(s.importFileTitle, ".json")
                    if (picked != null) {
                        val raw = picked.second.toString(Charsets.UTF_8)
                        jsonText = raw
                        statusMessage = if (onImportJson(raw)) s.restoreFileSuccess else "${s.restoreFailed}JSON"
                    } else {
                        statusMessage = "可在下方输入框粘贴 Shaft / Ptilo JSON 后点击导入"
                    }
                },
                leadingContent = { Icon(painterResource(Res.drawable.restore), contentDescription = null) },
                content = { Text(s.importFileTitle) },
                supportingContent = { Text(s.importFileDesc) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2)
            )
        }

        statusMessage?.let { msg ->
            item { Spacer(Modifier.height(10.dp)) }
            item {
                Surface(shape = shapes.large, color = colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = msg,
                        style = typography.bodyMedium,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }

        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(s.shaftJsonTitle, style = typography.titleSmall)
                        Text(s.shaftJsonHint, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = jsonText,
                            onValueChange = { jsonText = it },
                            label = { Text("Shaft / Ptilo JSON") },
                            shape = shapes.large,
                            modifier = Modifier.fillMaxWidth().height(170.dp)
                        )
                    }
                }
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Button(
                            onClick = {
                                if (jsonText.isNotBlank()) {
                                    statusMessage = if (onImportJson(jsonText)) s.restoreFileSuccess else "${s.restoreFailed}JSON"
                                }
                            },
                            shape = CircleShape
                        ) { Text(s.importJsonBtn) }
                        FilledTonalButton(
                            onClick = { jsonText = onExportJson() },
                            shape = CircleShape
                        ) { Text(s.exportJsonBtn) }
                    }
                }
            )
        }
    }
}
