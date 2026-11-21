package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation

@Composable
internal fun QuickReviewSettingsItem() {
    val accountId = LocalNovelNavigation.current?.accountId
    key(accountId) {
        var saved by remember { mutableStateOf<QuickReviewPreferences?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var hasBatch by remember { mutableStateOf(false) }
        var retry by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(retry) {
            try {
                val loaded = quickReviewTransaction { it.preferences(accountId) to (it.currentBatch(accountId) != null) }
                saved = loaded.first; hasBatch = loaded.second; error = null
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "回顾设置读取失败" }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            saved?.let { preferences ->
                QuickReviewSettingsContent(preferences, accountId != null, onSave = { next ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                hasBatch = quickReviewTransaction {
                                    it.savePreferences(accountId, next)
                                    it.currentBatch(accountId) != null
                                }
                                invalidateReviewMarks(); saved = next; error = null
                            }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "回顾设置未保存，请重试" }
                            finally { busy = false }
                        }
                    }
                }, busy = busy)
                QuickReviewResetSection(hasBatch, accountId != null, busy) { resetScope ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                quickReviewTransaction { it.resetReadState(accountId, resetScope) }
                                invalidateReviewMarks(); hasBatch = false; error = null
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "已读记录未重置，请重试" }
                            finally { busy = false }
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (saved == null && error != null) TextButton(onClick = { retry++ }) { Text("重试") }
        }
    }
}

internal fun parseReviewSize(text: String): Int? = if (text.isBlank()) 0 else text.toIntOrNull()?.takeIf { it > 0 }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewSettingsContent(
    saved: QuickReviewPreferences,
    hasAccount: Boolean,
    onSave: (QuickReviewPreferences) -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    saveLabel: String = "保存回顾偏好"
) {
    var layout by rememberSaveable(saved.layout) { mutableStateOf(saved.layout) }
    var source by rememberSaveable(saved.source) { mutableStateOf(saved.source) }
    var size by rememberSaveable(saved.batchSize) { mutableStateOf(saved.batchSize.takeIf { it > 0 }?.toString().orEmpty()) }
    var filterRead by rememberSaveable(saved.filterRead) { mutableStateOf(saved.filterRead) }
    var includePartial by rememberSaveable(saved.includePartialImages) { mutableStateOf(saved.includePartialImages) }
    var media by rememberSaveable(saved.media) { mutableStateOf(saved.media) }
    val parsed = parseReviewSize(size)
    val next = parsed?.let { QuickReviewPreferences(layout, source, it, filterRead, includePartial, media) }
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("快速回顾", style = MaterialTheme.typography.titleLarge)
            Text("作品类型", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickReviewMedia.entries.forEach { option ->
                    FilterChip(media == option, { media = option }, { Text(option.label) }, enabled = !busy)
                }
            }
            Text("作品来源", style = MaterialTheme.typography.titleSmall)
            if (hasAccount) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickReviewSource.entries.forEach { option ->
                        FilterChip(source == option, { source = option }, { Text(option.label) }, enabled = !busy)
                    }
                }
            } else Text("未登录时使用本机浏览历史；登录后可选关注动态与收藏。")
            ReviewFilterSwitch("过滤已读内容", filterRead, !busy, onChange = { filterRead = it })
            if (hasAccount && source == QuickReviewSource.BOOKMARKS && filterRead && (media == QuickReviewMedia.NOVELS || !includePartial)) {
                Text("收藏默认计为已读；已重置的作品可重新回顾。", style = MaterialTheme.typography.bodySmall)
            }
            if (media == QuickReviewMedia.ILLUSTRATIONS) {
                ReviewFilterSwitch(
                    "保留首张已读、尚未看完的图组", includePartial, filterRead && !busy,
                    modifier = Modifier.padding(start = 16.dp),
                    description = "即使首张已读，也从第一张未读图片开始回顾。",
                    onChange = { includePartial = it }
                )
            }
            Text("浏览布局", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickReviewLayout.entries.forEach { option ->
                    FilterChip(layout == option, { layout = option }, { Text(option.label) }, enabled = !busy)
                }
            }
            OutlinedTextField(size, { size = it }, singleLine = true, enabled = !busy,
                label = { Text("每批作品数") }, placeholder = { Text("不限") }, isError = parsed == null,
                supportingText = { Text(if (parsed == null) "请输入正整数，或留空表示不限。" else "按作品计数，图组算 1 件；留空不限。更改后重新生成批次，实际数量受来源与过滤影响。") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(onClick = { next?.let(onSave) }, enabled = !busy && next != null && next != saved) { Text(saveLabel) }
        }
    }
}

internal val QuickReviewLayout.label get() = if (this == QuickReviewLayout.GRID) "网格总览" else "逐件回顾"
internal val QuickReviewSource.label get() = when (this) {
    QuickReviewSource.FOLLOWING -> "关注动态"
    QuickReviewSource.BOOKMARKS -> "收藏"
    QuickReviewSource.HISTORY -> "浏览历史"
    QuickReviewSource.BOTH -> "收藏与历史"
}

internal val QuickReviewMedia.label get() = if (this == QuickReviewMedia.ILLUSTRATIONS) "图片" else "小说"

@Composable
private fun ReviewFilterSwitch(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    onChange: (Boolean) -> Unit
) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = color) }
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}
