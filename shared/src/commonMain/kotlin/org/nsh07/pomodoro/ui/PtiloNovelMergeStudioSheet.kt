package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.NovelMergeChapterHeaderStyle
import org.ptilo.core.contracts.NovelMergeSortMode
import org.ptilo.core.domain.MergedNovelExportOptions
import org.ptilo.core.domain.NovelMergeCandidate
import org.ptilo.core.domain.NovelMergeSortEngine

enum class NovelBulkDownloadMode(val label: String) {
    MERGE_INTO_ONE("内置合并为单本"),
    DOWNLOAD_SEPARATELY("批量逐篇下载")
}

data class NovelBulkActionRequest(
    val mode: NovelBulkDownloadMode,
    val orderedNovelIds: List<Long>,
    val format: NovelExportFormatKind,
    val mergeOptions: MergedNovelExportOptions
)

@Composable
fun PtiloNovelMergeStudioDialog(
    candidates: List<NovelMergeCandidate>,
    initialSelectedIds: Set<Long> = candidates.map { it.novelId }.toSet(),
    initialMode: NovelBulkDownloadMode = NovelBulkDownloadMode.MERGE_INTO_ONE,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (NovelBulkActionRequest) -> Unit
) {
    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
        ) {
            PtiloNovelMergeStudioContent(
                candidates = candidates,
                initialSelectedIds = initialSelectedIds,
                initialMode = initialMode,
                busy = busy,
                onDismiss = onDismiss,
                onConfirm = onConfirm
            )
        }
    }
}

@Composable
fun PtiloNovelMergeStudioHost(
    candidates: List<NovelMergeCandidate>?,
    downloadUseCases: org.ptilo.core.application.DownloadAndTaskUseCases,
    onDismiss: () -> Unit,
    onCompleted: () -> Unit = {},
    onShowMessage: (String?) -> Unit
) {
    val active = candidates ?: return
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var busy by remember(active) { mutableStateOf(false) }
    PtiloNovelMergeStudioDialog(
        candidates = active,
        busy = busy,
        onDismiss = onDismiss,
        onConfirm = { request ->
            if (busy) return@PtiloNovelMergeStudioDialog
            busy = true
            scope.launch {
                try {
                    val res = if (request.mode == NovelBulkDownloadMode.MERGE_INTO_ONE) {
                        onShowMessage("正在拉取并合并 ${request.orderedNovelIds.size} 篇小说...")
                        downloadUseCases.downloadAndMergeNovels(request.orderedNovelIds, request.mergeOptions)
                    } else {
                        onShowMessage("正在批量下载 ${request.orderedNovelIds.size} 篇小说...")
                        downloadUseCases.downloadNovelsBatch(request.orderedNovelIds, request.format)
                    }
                    if (res.ok) {
                        val data = res.data
                        val msg = if (request.mode == NovelBulkDownloadMode.MERGE_INTO_ONE) {
                            "已合并 ${data?.completedCount ?: 0} 篇小说 → ${data?.mergedOutputPath?.substringAfterLast('/') ?: request.format.name}"
                        } else {
                            "已完成 ${data?.completedCount ?: 0} / ${request.orderedNovelIds.size} 篇小说下载"
                        }
                        onShowMessage(msg)
                        onCompleted()
                        onDismiss()
                    } else {
                        onShowMessage(res.error?.message ?: "操作失败")
                    }
                } finally {
                    busy = false
                }
            }
        }
    )
}

@Composable
fun PtiloDownloadsTabHost(
    tasks: List<org.ptilo.core.contracts.DownloadTaskDto>,
    settings: org.ptilo.core.domain.PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedIllustId: Long?,
    bottomPadding: androidx.compose.ui.unit.Dp,
    downloadUseCases: org.ptilo.core.application.DownloadAndTaskUseCases,
    onTasksUpdated: (List<org.ptilo.core.contracts.DownloadTaskDto>) -> Unit,
    onRetry: (String?) -> Unit,
    onOpenDownloadedWork: (org.ptilo.core.contracts.DownloadTaskDto) -> Unit,
    onShowMessage: (String?) -> Unit
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var mergeCandidates by remember { mutableStateOf<List<NovelMergeCandidate>?>(null) }
    val refresh = { onTasksUpdated(downloadUseCases.listTasks().data?.items.orEmpty()) }
    DownloadsPage(
        tasks = tasks,
        settings = settings,
        bottomPadding = bottomPadding,
        onRefresh = refresh,
        onCancel = { downloadUseCases.cancelTask(it); refresh() },
        onOpenFolder = {
            val fs = org.ptilo.core.domain.defaultPlatformFileSystem()
            val dirPath = fs.ensureDirectory(settings.desktopDownloadDir.ifBlank { fs.defaultDownloadsDir() })
            if (!openPtiloLocalDirectory(dirPath)) onShowMessage("下载目录：$dirPath")
        },
        windowTier = windowTier,
        selectedIllustId = selectedIllustId,
        onRetry = onRetry,
        onPause = { downloadUseCases.pauseTask(it); refresh() },
        onResume = { scope.launch { downloadUseCases.resumeTask(it); refresh() } },
        onOpenIllust = onOpenDownloadedWork,
        onOpenNovel = onOpenDownloadedWork,
        onPauseAll = {
            val r = downloadUseCases.pauseAllTasks()
            refresh()
            onShowMessage("已暂停 ${r.data?.size ?: 0} 个任务")
        },
        onResumeAll = {
            scope.launch {
                val r = downloadUseCases.resumeAllTasks()
                refresh()
                onShowMessage("已继续 ${r.data?.size ?: 0} 个任务")
            }
        },
        onClearCompleted = {
            val r = downloadUseCases.clearCompletedTasks()
            refresh()
            onShowMessage("已清理 ${r.data ?: 0} 条已完成/取消记录")
        },
        onExportLinks = {
            val r = downloadUseCases.exportDownloadLinks()
            onShowMessage(if (r.ok) "已导出 ${r.data?.count ?: 0} 条直链：${r.data?.savedFilePath ?: ""}" else r.error?.message)
        },
        onOpenNovelMerge = {
            val candidates = tasks
                .filter { it.workType.equals("novel", ignoreCase = true) && !it.title.startsWith("[合集]") }
                .distinctBy { it.workId }
                .map { NovelMergeCandidate(novelId = it.workId, title = it.title, authorName = it.authorName) }
            if (candidates.isEmpty()) onShowMessage("暂无可合并的已下载小说")
            else mergeCandidates = candidates
        }
    )
    PtiloNovelMergeStudioHost(
        candidates = mergeCandidates,
        downloadUseCases = downloadUseCases,
        onDismiss = { mergeCandidates = null },
        onCompleted = refresh,
        onShowMessage = onShowMessage
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloNovelMergeStudioContent(
    candidates: List<NovelMergeCandidate>,
    initialSelectedIds: Set<Long> = candidates.map { it.novelId }.toSet(),
    initialMode: NovelBulkDownloadMode = NovelBulkDownloadMode.MERGE_INTO_ONE,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (NovelBulkActionRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(initialMode) }
    var selectedIds by remember(candidates) { mutableStateOf(initialSelectedIds) }
    var sortMode by remember { mutableStateOf(NovelMergeSortMode.SMART_AUTO) }
    var customOrder by remember(candidates) { mutableStateOf(candidates.map { it.novelId }) }
    var format by remember { mutableStateOf(NovelExportFormatKind.EPUB) }
    var headerStyle by remember { mutableStateOf(NovelMergeChapterHeaderStyle.DETAILED) }
    var numberChapters by remember { mutableStateOf(true) }
    var includeSourceIndex by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var bookTitle by remember { mutableStateOf("") }
    var titleTouched by remember { mutableStateOf(false) }

    val selectedCandidates = remember(candidates, selectedIds) {
        candidates.filter { it.novelId in selectedIds }
    }
    val orderedSelected = remember(selectedCandidates, sortMode, customOrder) {
        NovelMergeSortEngine.sort(selectedCandidates, sortMode, customOrder)
    }

    LaunchedEffect(orderedSelected) {
        if (!titleTouched) {
            bookTitle = NovelMergeSortEngine.suggestBookTitle(orderedSelected)
        }
    }

    val visibleCandidates = remember(candidates, searchQuery, sortMode, customOrder, selectedIds) {
        val base = NovelMergeSortEngine.sort(candidates, sortMode, customOrder)
        val q = searchQuery.trim()
        if (q.isEmpty()) base else base.filter { item ->
            item.title.contains(q, ignoreCase = true) ||
                item.authorName.contains(q, ignoreCase = true) ||
                item.seriesTitle.orEmpty().contains(q, ignoreCase = true) ||
                item.novelId.toString().contains(q)
        }
    }

    val distinctSeriesCount = remember(selectedCandidates) {
        selectedCandidates.mapNotNull { it.seriesTitle?.takeIf(String::isNotBlank) }.distinct().size
    }
    val totalWords = remember(selectedCandidates) {
        selectedCandidates.sumOf { it.textLength }
    }

    fun applyManualMove(novelId: Long, targetDelta: Int, moveToTop: Boolean = false) {
        val currentOrder = if (sortMode == NovelMergeSortMode.CUSTOM) {
            customOrder.toMutableList()
        } else {
            NovelMergeSortEngine.sort(candidates, sortMode, customOrder).map { it.novelId }.toMutableList()
        }
        val idx = currentOrder.indexOf(novelId)
        if (idx < 0) return
        currentOrder.removeAt(idx)
        val nextIdx = if (moveToTop) 0 else (idx + targetDelta).coerceIn(0, currentOrder.size)
        currentOrder.add(nextIdx, novelId)
        customOrder = currentOrder
        sortMode = NovelMergeSortMode.CUSTOM
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 顶栏：标题 + 全选/清空 + 关闭
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "小说批量下载与跨系列合并工坊",
                    style = typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "支持将不同系列、不同作者的任意小说自由排序并合并为单本",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val allSelected = candidates.isNotEmpty() && selectedIds.size == candidates.size
            TextButton(
                onClick = {
                    selectedIds = if (allSelected) emptySet() else candidates.map { it.novelId }.toSet()
                },
                enabled = candidates.isNotEmpty() && !busy,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(if (allSelected) "全不选" else "全选")
            }
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("关闭")
            }
        }

        // 模式切换 + 格式选择
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PtiloConnectedTabGroup(
                items = NovelBulkDownloadMode.entries,
                selectedItem = mode,
                label = { it.label },
                onSelect = { mode = it },
                compact = true
            )
            PtiloConnectedTabGroup(
                items = NovelExportFormatKind.entries,
                selectedItem = format,
                label = { it.name },
                onSelect = { format = it },
                checkedContainerColor = colorScheme.secondaryContainer,
                checkedContentColor = colorScheme.onSecondaryContainer,
                compact = true
            )
        }

        // 合并专属配置区（书名 + 智能排序）
        if (mode == NovelBulkDownloadMode.MERGE_INTO_ONE) {
            OutlinedTextField(
                value = bookTitle,
                onValueChange = {
                    bookTitle = it
                    titleTouched = it.isNotBlank()
                },
                label = { Text("合集书名") },
                placeholder = { Text("留空自动根据系列/作者命名") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "排序策略：${sortMode.displayName}",
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NovelMergeSortMode.entries.forEach { option ->
                        FilterChip(
                            selected = sortMode == option,
                            onClick = { sortMode = option },
                            label = { Text(option.displayName, style = typography.labelSmall) }
                        )
                    }
                }
                Text(
                    text = sortMode.description,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 章节头信息与开关
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NovelMergeChapterHeaderStyle.entries.forEach { style ->
                    FilterChip(
                        selected = headerStyle == style,
                        onClick = { headerStyle = style },
                        label = { Text(style.displayName, style = typography.labelSmall) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Switch(checked = numberChapters, onCheckedChange = { numberChapters = it })
                    Text("章节编号", style = typography.labelMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Switch(checked = includeSourceIndex, onCheckedChange = { includeSourceIndex = it })
                    Text("合集索引页", style = typography.labelMedium)
                }
            }
        }

        // 列表内筛选框
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("按标题 / 作者 / 系列 / ID 筛选...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // 竖向小说列表（对齐 Shaft NovelBulkSelectV3：小封面/序号 + 标题 + 作者/系列/字数 + 手动排序）
        val orderLookup = remember(orderedSelected) {
            orderedSelected.withIndex().associate { it.value.novelId to (it.index + 1) }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(visibleCandidates, key = { _, item -> item.novelId }) { index, item ->
                val checked = item.novelId in selectedIds
                val chapterNo = orderLookup[item.novelId]
                Surface(
                    onClick = {
                        selectedIds = if (checked) selectedIds - item.novelId else selectedIds + item.novelId
                    },
                    shape = shapes.medium,
                    color = if (checked) colorScheme.primaryContainer.copy(alpha = 0.42f) else colorScheme.surfaceContainerLow,
                    border = if (checked) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { next ->
                                selectedIds = if (next) selectedIds + item.novelId else selectedIds - item.novelId
                            }
                        )
                        if (mode == NovelBulkDownloadMode.MERGE_INTO_ONE && chapterNo != null) {
                            Surface(shape = CircleShape, color = colorScheme.primary) {
                                Text(
                                    text = chapterNo.toString().padStart(2, '0'),
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title.ifBlank { "小说 #${item.novelId}" },
                                style = typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildList {
                                if (item.authorName.isNotBlank()) add(item.authorName)
                                item.seriesTitle?.takeIf { it.isNotBlank() }?.let { add("系列：$it") }
                                if (item.textLength > 0) add("${item.textLength} 字")
                                if (item.totalBookmarks > 0) add("♥ ${item.totalBookmarks}")
                            }.joinToString(" · ")
                            Text(
                                text = meta.ifBlank { "#${item.novelId}" },
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (mode == NovelBulkDownloadMode.MERGE_INTO_ONE && checked) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(
                                    onClick = { applyManualMove(item.novelId, targetDelta = -1) },
                                    enabled = index > 0 && !busy,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.size(width = 30.dp, height = 28.dp)
                                ) { Text("↑") }
                                TextButton(
                                    onClick = { applyManualMove(item.novelId, targetDelta = 1) },
                                    enabled = index < visibleCandidates.lastIndex && !busy,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.size(width = 30.dp, height = 28.dp)
                                ) { Text("↓") }
                                TextButton(
                                    onClick = { applyManualMove(item.novelId, targetDelta = 0, moveToTop = true) },
                                    enabled = index > 0 && !busy,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.size(width = 34.dp, height = 28.dp)
                                ) { Text("顶") }
                            }
                        }
                    }
                }
            }
        }

        // 底栏汇总 + 确认按钮（360dp 窄屏安全）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "已选 ${selectedCandidates.size} / ${candidates.size} 篇" +
                        if (distinctSeriesCount > 0) " · $distinctSeriesCount 系列" else "",
                    style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (totalWords > 0) {
                    Text(
                        text = "合计约 $totalWords 字 · 导出 ${format.name}",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Button(
                onClick = {
                    val orderedIds = orderedSelected.map { it.novelId }
                    onConfirm(
                        NovelBulkActionRequest(
                            mode = mode,
                            orderedNovelIds = orderedIds,
                            format = format,
                            mergeOptions = MergedNovelExportOptions(
                                bookTitle = bookTitle.trim(),
                                format = format,
                                sortMode = sortMode,
                                customOrderIds = if (sortMode == NovelMergeSortMode.CUSTOM) orderedIds else emptyList(),
                                numberChapters = numberChapters,
                                includeChapterMetadata = headerStyle != NovelMergeChapterHeaderStyle.MINIMAL,
                                includeSourceIndex = includeSourceIndex,
                                headerStyle = headerStyle
                            )
                        )
                    )
                },
                enabled = orderedSelected.isNotEmpty() && !busy,
                shape = CircleShape
            ) {
                Text(
                    text = when {
                        busy -> "处理中..."
                        mode == NovelBulkDownloadMode.MERGE_INTO_ONE -> "合并导出 (${orderedSelected.size})"
                        else -> "批量下载 (${orderedSelected.size})"
                    },
                    maxLines = 1
                )
            }
        }
    }
}
