package org.nsh07.pomodoro.ui.extended

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PtiloFeatureIsolator
import org.nsh07.pomodoro.ui.rememberPtiloSafeScope
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.PtiloP1UseCases
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.UgoiraClipExportFormat
import org.ptilo.core.contracts.UgoiraClipRangeDto
import org.ptilo.core.contracts.UgoiraClipSpecDto
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.NovelExportOptions
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.SnapshotArchiveManifest
import org.ptilo.core.domain.UgoiraClipSource
import org.ptilo.core.domain.buildUniqueLazyKeys

/**
 * 离线快照（`.shaftsnap`）管理弹窗（P1：故障隔离 + MD3E）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloSnapshotManagerDialog(
    useCases: PtiloP1UseCases,
    onOpenIllust: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p1:snapshots", "离线快照管理")
    var snapshots by remember { mutableStateOf<List<SnapshotArchiveManifest>>(emptyList()) }
    var includeAuto by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(true) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun reload() {
        scope.launch {
            loading = true
            val res = useCases.listSnapshots(includeAuto)
            if (res.ok && res.data != null) snapshots = res.data!!
            else statusMsg = res.error?.message ?: "读取快照列表失败"
            loading = false
        }
    }

    LaunchedEffect(includeAuto) { reload() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("离线快照库 (.shaftsnap)", style = typography.titleLargeEmphasized) },
        text = {
            PtiloFeatureIsolator("p1:snapshots", "离线快照管理", trackAsActive = false, onRetry = ::reload) {
                Column(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 440.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = includeAuto,
                            onClick = { includeAuto = !includeAuto },
                            label = { Text("包含自动快照") },
                            shape = CircleShape
                        )
                        Text("共 ${snapshots.size} 项", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    }
                    statusMsg?.let { Text(it, style = typography.bodySmall, color = colorScheme.primary) }
                    when {
                        loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        snapshots.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("暂无离线快照", color = colorScheme.onSurfaceVariant)
                        }
                        else -> SnapshotListContent(
                            snapshots = snapshots,
                            onOpenIllust = onOpenIllust,
                            onPromote = { id ->
                                scope.launch {
                                    val r = useCases.promoteAutoSnapshot(id)
                                    statusMsg = if (r.ok) "已转为永久快照" else r.error?.message
                                    reload()
                                }
                            },
                            onDelete = { id ->
                                scope.launch {
                                    useCases.deleteSnapshot(id)
                                    reload()
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
internal fun SnapshotListContent(
    snapshots: List<SnapshotArchiveManifest>,
    onOpenIllust: (Long) -> Unit,
    onPromote: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val keyed = remember(snapshots) { buildUniqueLazyKeys(snapshots) { "snap_${it.snapshotId}" }.zip(snapshots) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(keyed, key = { it.first }) { (_, snap) ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(snap.title?.ifBlank { "作品 #${snap.illustId}" } ?: "作品 #${snap.illustId}", style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (snap.isAuto) {
                            AssistChip(onClick = { onPromote(snap.snapshotId) }, label = { Text("转永久") }, shape = CircleShape)
                        }
                    }
                    Text(
                        "${snap.authorName.orEmpty()} · ${snap.fileCount} 文件 · ${(snap.totalSize / 1024L).coerceAtLeast(1)} KB",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onOpenIllust(snap.illustId) }) { Text("查看作品") }
                        TextButton(onClick = { onDelete(snap.snapshotId) }) { Text("删除", color = colorScheme.error) }
                    }
                }
            }
        }
    }
}

/**
 * 小说多格式导出弹窗（TXT / MD / HTML / EPUB / PDF）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloNovelExportDialog(
    novel: PixivNovel,
    content: NovelContent,
    useCases: PtiloP1UseCases,
    onExported: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p1:novel_export", "小说导出", novel.id)
    var selectedFormat by remember { mutableStateOf(NovelExportFormatKind.EPUB) }
    var exporting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("导出小说", style = typography.titleLargeEmphasized) },
        text = {
            PtiloFeatureIsolator("p1:novel_export", "小说导出", trackAsActive = false) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(novel.title, style = typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        NovelExportFormatKind.entries.forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt.name) },
                                shape = CircleShape
                            )
                        }
                    }
                    errorMsg?.let { Text(it, color = colorScheme.error, style = typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !exporting,
                shape = CircleShape,
                onClick = {
                    scope.launch {
                        exporting = true
                        errorMsg = null
                        val res = useCases.exportNovel(novel, content, NovelExportOptions(format = selectedFormat))
                        exporting = false
                        if (res.ok && res.data != null) {
                            onExported(res.data!!.outputPath)
                            onDismiss()
                        } else {
                            errorMsg = res.error?.message ?: "导出失败"
                        }
                    }
                }
            ) { Text(if (exporting) "导出中..." else "开始导出") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/**
 * 动图逐帧裁剪导出弹窗（直接复用上游 `ClipRanges`）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloUgoiraClipDialog(
    source: UgoiraClipSource,
    useCases: PtiloP1UseCases,
    onExported: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("p1:ugoira_clip", "动图裁剪", source.illustId)
    val maxIdx = (source.frameCount - 1).coerceAtLeast(0)
    var range by remember(source.illustId, maxIdx) { mutableStateOf(0f..maxIdx.toFloat()) }
    var speed by remember { mutableStateOf(1.0f) }
    var exporting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("动图逐帧裁剪", style = typography.titleLargeEmphasized) },
        text = {
            PtiloFeatureIsolator("p1:ugoira_clip", "动图裁剪", trackAsActive = false) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("帧区间：#${range.start.toInt()} ~ #${range.endInclusive.toInt()}（共 ${source.frameCount} 帧）", style = typography.bodyMedium)
                    if (maxIdx > 0) {
                        RangeSlider(
                            value = range,
                            onValueChange = { range = it },
                            valueRange = 0f..maxIdx.toFloat()
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { s ->
                            FilterChip(selected = speed == s, onClick = { speed = s }, label = { Text("${s}x") }, shape = CircleShape)
                        }
                    }
                    errorMsg?.let { Text(it, color = colorScheme.error, style = typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !exporting && source.frameCount > 0,
                shape = CircleShape,
                onClick = {
                    scope.launch {
                        exporting = true
                        errorMsg = null
                        val spec = UgoiraClipSpecDto(
                            illustId = source.illustId,
                            range = UgoiraClipRangeDto(range.start.toInt(), range.endInclusive.toInt(), source.frameCount),
                            format = UgoiraClipExportFormat.ZIP,
                            speedMultiplier = speed
                        )
                        val res = useCases.exportUgoiraClip(source, spec)
                        exporting = false
                        if (res.ok && res.data != null) {
                            onExported(res.data!!.output.path)
                            onDismiss()
                        } else {
                            errorMsg = res.error?.message ?: "动图裁剪失败"
                        }
                    }
                }
            ) { Text(if (exporting) "导出中..." else "导出裁剪包") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Preview(name = "离线快照卡片 · 360dp", widthDp = 360, heightDp = 240)
@Composable
private fun SnapshotListPreview() {
    TomatoTheme {
        Surface(Modifier.fillMaxSize().padding(12.dp)) {
            SnapshotListContent(
                snapshots = listOf(
                    SnapshotArchiveManifest("snap_1", 1001L, isAuto = true, title = "晨光下的海边", authorName = "Alice", fileCount = 5, totalSize = 820_000L),
                    SnapshotArchiveManifest("snap_2", 1002L, isAuto = false, title = "夏夜烟火", authorName = "Bob", fileCount = 3, totalSize = 410_000L)
                ),
                onOpenIllust = {},
                onPromote = {},
                onDelete = {}
            )
        }
    }
}
