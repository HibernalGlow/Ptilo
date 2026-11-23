package org.nsh07.pomodoro.ui.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.BookmarkTagMigrationResultDto

/** 标签列表条目。count 用于迁移前的「将影响 N 部作品」提示。 */
data class BookmarkTagItem(val name: String, val count: Int = 0)

enum class BookmarkTagPhase { LIST, CONFIRM, MIGRATING, RESULT }

data class BookmarkTagManagerUiState(
    val tags: List<BookmarkTagItem> = emptyList(),
    val workType: String = "all",
    val restrict: String = "all",
    val search: String = "",
    val phase: BookmarkTagPhase = BookmarkTagPhase.LIST,
    val pendingTag: String = "",
    val pendingOperation: String = "rename",
    val newTagName: String = "",
    val scanned: Int = 0,
    val updated: Int = 0,
    val failed: Int = 0,
    val result: BookmarkTagMigrationResultDto? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

private fun BookmarkTagManagerUiState.visibleTags(): List<BookmarkTagItem> {
    val q = search.trim()
    return if (q.isEmpty()) tags else tags.filter { it.name.contains(q, ignoreCase = true) }
}

private fun BookmarkTagManagerUiState.scopeLabel(): String {
    val type = when (workType) {
        "illust" -> "插画"
        "novel" -> "小说"
        else -> "插画 + 小说"
    }
    val privacy = when (restrict) {
        "public" -> "公开"
        "private" -> "私密"
        else -> "公开 + 私密"
    }
    return "$type · $privacy"
}

/**
 * 收藏标签管理入口。手机用 Bottom Sheet，平板/桌面用 Dialog。
 * 真机验证表明小标签迁移在 1 次写入内完成，因此确认页直接展示受影响作品数，迁移页展示实时计数。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloBookmarkTagManagerSheet(
    isPhone: Boolean,
    loadTags: suspend (workType: String, restrict: String) -> List<BookmarkTagItem>,
    migrate: suspend (
        tag: String,
        newTag: String?,
        workType: String,
        restrict: String,
        onProgress: (scanned: Int, updated: Int, failed: Int) -> Unit
    ) -> BookmarkTagMigrationResultDto,
    onDismiss: () -> Unit,
    initialWorkType: String = "all",
    initialRestrict: String = "all"
) {
    val loadTagsNow by rememberUpdatedState(loadTags)
    val migrateNow by rememberUpdatedState(migrate)
    val scope = rememberCoroutineScope()
    var state by remember {
        mutableStateOf(BookmarkTagManagerUiState(workType = initialWorkType, restrict = initialRestrict))
    }

    fun reload(type: String = state.workType, privacy: String = state.restrict) {
        scope.launch {
            state = state.copy(isLoading = true, error = null)
            runCatching { loadTagsNow(type, privacy) }
                .onSuccess { state = state.copy(tags = it, isLoading = false, workType = type, restrict = privacy) }
                .onFailure { state = state.copy(isLoading = false, error = it.message ?: "加载收藏标签失败") }
        }
    }

    LaunchedEffect(Unit) { reload() }

    fun request(tag: String, operation: String) {
        state = state.copy(
            phase = BookmarkTagPhase.CONFIRM,
            pendingTag = tag,
            pendingOperation = operation,
            newTagName = if (operation == "rename") tag else "",
            error = null
        )
    }

    fun confirm() {
        scope.launch {
            state = state.copy(phase = BookmarkTagPhase.MIGRATING, scanned = 0, updated = 0, failed = 0, error = null)
            val newTag = if (state.pendingOperation == "rename") state.newTagName.trim().takeIf { it.isNotEmpty() } else null
            runCatching {
                migrateNow(state.pendingTag, newTag, state.workType, state.restrict) { scanned, updated, failed ->
                    state = state.copy(scanned = scanned, updated = updated, failed = failed)
                }
            }.onSuccess { result ->
                state = state.copy(phase = BookmarkTagPhase.RESULT, result = result, scanned = result.scanned, updated = result.updated, failed = result.failed)
                reload()
            }.onFailure { err ->
                state = state.copy(phase = BookmarkTagPhase.LIST, error = err.message ?: "迁移失败")
            }
        }
    }

    val content: @Composable () -> Unit = {
        PtiloBookmarkTagManagerContent(
            state = state,
            onSearch = { state = state.copy(search = it) },
            onWorkType = { reload(type = it) },
            onRestrict = { reload(privacy = it) },
            onRename = { request(it, "rename") },
            onDelete = { request(it, "delete") },
            onNewTagChange = { state = state.copy(newTagName = it) },
            onConfirm = { confirm() },
            onCancel = { state = state.copy(phase = BookmarkTagPhase.LIST, error = null) },
            onDone = { state = state.copy(phase = BookmarkTagPhase.LIST, result = null) },
            onDismiss = onDismiss
        )
    }

    if (isPhone) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = MaterialTheme.shapes.extraLarge,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) { content() }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(24.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 3.dp
            ) { content() }
        }
    }
}

/** 无状态内容：可直接用于 IDE Preview，不触发网络或存储。 */
@Composable
fun PtiloBookmarkTagManagerContent(
    state: BookmarkTagManagerUiState,
    onSearch: (String) -> Unit = {},
    onWorkType: (String) -> Unit = {},
    onRestrict: (String) -> Unit = {},
    onRename: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    onNewTagChange: (String) -> Unit = {},
    onConfirm: () -> Unit = {},
    onCancel: () -> Unit = {},
    onDone: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val motion = MaterialTheme.motionScheme
    Column(
        modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "管理收藏标签",
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.semantics { heading() }
                )
                Text(state.scopeLabel(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("关闭") }
        }

        AnimatedContent(
            targetState = state.phase,
            transitionSpec = {
                (slideInHorizontally(animationSpec = motion.defaultSpatialSpec()) { it / 12 } + fadeIn(animationSpec = motion.fastEffectsSpec())) togetherWith
                    (slideOutHorizontally(animationSpec = motion.defaultSpatialSpec()) { -it / 12 } + fadeOut(animationSpec = motion.fastEffectsSpec()))
            },
            label = "bookmark-tag-phase"
        ) { phase ->
            when (phase) {
                BookmarkTagPhase.LIST -> TagListStage(state, onSearch, onWorkType, onRestrict, onRename, onDelete)
                BookmarkTagPhase.CONFIRM -> ConfirmStage(state, onNewTagChange, onConfirm, onCancel)
                BookmarkTagPhase.MIGRATING -> ProgressStage(state)
                BookmarkTagPhase.RESULT -> ResultStage(state, onDone)
            }
        }
    }
}

@Composable
private fun TagListStage(
    state: BookmarkTagManagerUiState,
    onSearch: (String) -> Unit,
    onWorkType: (String) -> Unit,
    onRestrict: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "全部作品", "illust" to "插画", "novel" to "小说").forEach { (value, label) ->
                FilterChip(
                    selected = state.workType == value,
                    onClick = { onWorkType(value) },
                    label = { Text(label) },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "全部可见性", "public" to "公开", "private" to "私密").forEach { (value, label) ->
                FilterChip(
                    selected = state.restrict == value,
                    onClick = { onRestrict(value) },
                    label = { Text(label) },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }
        }
        OutlinedTextField(
            value = state.search,
            onValueChange = onSearch,
            label = { Text("搜索标签") },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        )
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

        val tags = state.visibleTags()
        if (state.isLoading && tags.isEmpty()) {
            Text("正在加载标签…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (tags.isEmpty()) {
            Text("当前范围没有收藏标签", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tags, key = { it.name }) { tag ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tag.name, style = MaterialTheme.typography.bodyLarge)
                                Text("${tag.count} 部作品", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onRename(tag.name) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("重命名") }
                            TextButton(onClick = { onDelete(tag.name) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("删除") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmStage(
    state: BookmarkTagManagerUiState,
    onNewTagChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val affected = state.tags.firstOrNull { it.name == state.pendingTag }?.count ?: 0
    val isRename = state.pendingOperation == "rename"
    val newName = state.newTagName.trim()
    val canConfirm = !isRename || (newName.isNotEmpty() && newName != state.pendingTag)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (isRename) "重命名收藏标签" else "删除收藏标签",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            "「${state.pendingTag}」在 ${state.scopeLabel()} 下约影响 $affected 部作品。Pixiv 没有标签实体接口，会逐条改写这些作品的收藏标签；其他标签保持不变。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isRename) {
            OutlinedTextField(
                value = state.newTagName,
                onValueChange = onNewTagChange,
                label = { Text("新标签名") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Text("删除不可撤销；当最后一部作品不再带该标签时，它会从标签列表中消失。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") }
            Button(
                onClick = onConfirm,
                enabled = canConfirm,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(if (isRename) "确认重命名" else "确认删除") }
        }
    }
}

@Composable
private fun ProgressStage(state: BookmarkTagManagerUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("正在迁移标签…", style = MaterialTheme.typography.titleMedium)
        LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(
            "已扫描 ${state.scanned} · 已更新 ${state.updated} · 失败 ${state.failed}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("可关闭窗口中断；已完成的写入是幂等的，重新执行不会重复添加标签。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ResultStage(state: BookmarkTagManagerUiState, onDone: () -> Unit) {
    val result = state.result
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("迁移完成", style = MaterialTheme.typography.titleMedium)
        Text(
            "${result?.operation ?: ""} ${result?.tag.orEmpty()}${result?.newTag?.let { " → $it" }.orEmpty()}：扫描 ${state.scanned}，更新 ${state.updated}，失败 ${state.failed}",
            style = MaterialTheme.typography.bodyMedium
        )
        if (result?.failures?.isNotEmpty() == true) {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    result.failures.take(5).forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer) }
                }
            }
        }
        Button(onClick = onDone, shape = CircleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("完成") }
    }
}

@Preview(name = "Bookmark tags — phone light", widthDp = 400, heightDp = 780)
@Composable
private fun PtiloBookmarkTagManagerPhonePreview() = PtiloBookmarkTagManagerPreview(false)

@Preview(name = "Bookmark tags — expanded dark", widthDp = 720, heightDp = 820)
@Composable
private fun PtiloBookmarkTagManagerDarkPreview() = PtiloBookmarkTagManagerPreview(true)

@Composable
private fun PtiloBookmarkTagManagerPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            PtiloBookmarkTagManagerContent(
                state = BookmarkTagManagerUiState(
                    tags = listOf(
                        BookmarkTagItem("genshin", 1),
                        BookmarkTagItem("原神", 1),
                        BookmarkTagItem("珊瑚宮心海", 1)
                    ),
                    workType = "illust",
                    restrict = "public"
                )
            )
        }
    }
}
