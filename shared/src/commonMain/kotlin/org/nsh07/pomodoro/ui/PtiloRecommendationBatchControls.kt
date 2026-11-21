package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.ptilo.core.application.parseRecommendationBatchLookup
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import kotlin.time.Instant

@Composable
internal fun RecommendationBatchLocatorDialog(
    initialValue: String,
    onDismiss: () -> Unit,
    onLocate: (RecommendationBatchLookup, String) -> Unit
) {
    var value by rememberSaveable { mutableStateOf(initialValue) }
    var error by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val lookup = try {
            parseRecommendationBatchLookup(value)
        } catch (invalid: IllegalArgumentException) {
            error = invalid.message
            return
        }
        onLocate(lookup, value.trim())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("定位推荐批次") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("在当前账号的全部本地历史中查找。唯一匹配会直接打开；多个匹配会列出供选择。")
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("批次 ID 或时间") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { Text(error ?: "ID 可输入前 4 位及以上；纯数字 ID 可加 #") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() })
                )
                Text("支持 10 位秒 / 13 位毫秒时间戳，或 UTC 日期时间：\n2026-11-20\n2026-11-20 12:30\n2026-11-20 12:30:45", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = ::submit, enabled = value.isNotBlank()) { Text("查找并跳转") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendationBatchIdentity(batch: RecommendationBatch, expanded: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(recommendationBatchTime(batch.createdAt), style = MaterialTheme.typography.titleMedium)
        if (expanded) {
            val clipboard = LocalClipboardManager.current
            var copied by remember(batch.id) { mutableStateOf<String?>(null) }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("批次 ID：${batch.id}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    Text("毫秒时间戳：${batch.createdAt}", style = MaterialTheme.typography.bodySmall)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { clipboard.setText(AnnotatedString(batch.id)); copied = "已复制批次 ID" }) { Text("复制批次 ID") }
                TextButton(onClick = { clipboard.setText(AnnotatedString(batch.createdAt.toString())); copied = "已复制毫秒时间戳" }) { Text("复制时间戳") }
            }
            copied?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        } else {
            Text("批次 #${batch.id.take(8)}", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
        }
    }
}

internal fun recommendationBatchTime(time: Long) =
    Instant.fromEpochMilliseconds(time).toString().removeSuffix("Z").replace('T', ' ') + " UTC"
