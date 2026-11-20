package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.refresh

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadsPage(
    tasks: List<DownloadTaskDto>,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onCancel: (String) -> Unit,
    onOpenFolder: () -> Unit
) {
    val orderedFilters = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.DOWNLOAD_FILTER).map { key ->
            when (key) {
                "RUNNING" -> 1
                "COMPLETED" -> 2
                "FAILED" -> 3
                else -> 0
            }
        }
    }
    var filterIndex by remember { mutableIntStateOf(orderedFilters.firstOrNull() ?: 0) } // 0=全部, 1=进行中, 2=已完成, 3=失败/取消
    val runningCount = tasks.count { it.state == "QUEUED" || it.state == "RUNNING" }
    val completedCount = tasks.count { it.state == "COMPLETED" }
    val failedCount = tasks.count { it.state == "FAILED" || it.state == "CANCELLED" }
    val filteredTasks = remember(tasks, filterIndex) {
        when (filterIndex) {
            1 -> tasks.filter { it.state == "QUEUED" || it.state == "RUNNING" }
            2 -> tasks.filter { it.state == "COMPLETED" }
            3 -> tasks.filter { it.state == "FAILED" || it.state == "CANCELLED" }
            else -> tasks
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("下载中心", style = typography.headlineSmallEmphasized, color = colorScheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = onRefresh, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
                FilledTonalButton(onClick = onOpenFolder, shape = CircleShape) {
                    Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("打开下载目录")
                }
            }
        }

        // Expressive 顶部三联统计卡片（仿 Tomato StatsScreen）
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DownloadMetricCard("进行中", runningCount, colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f))
            DownloadMetricCard("已完成", completedCount, colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Modifier.weight(1f))
            DownloadMetricCard("失败 / 取消", failedCount, colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
        }

        // 状态筛选：手机 / 窄屏下自动换行，四个筛选项全部可见，避免分段按钮压缩文字或裁切。
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            orderedFilters.forEach { targetFilter ->
                val label = when (targetFilter) {
                    1 -> "进行中 ($runningCount)"
                    2 -> "已完成 ($completedCount)"
                    3 -> "失败 ($failedCount)"
                    else -> "全部 (${tasks.size})"
                }
                PtiloMobileTabChip(
                    label = label,
                    selected = filterIndex == targetFilter,
                    onClick = { filterIndex = targetFilter }
                )
            }
        }

        if (filteredTasks.isEmpty()) {
            ExpressiveEmptyCard(
                title = if (tasks.isEmpty()) "暂无下载任务" else "当前筛选下无任务",
                subtitle = "通过桌面端或命令行 `ptilo download` 创建的任务都会实时同步在此。",
                actionLabel = null,
                onAction = {}
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(filteredTasks, key = { _, t -> t.taskId }) { index, t ->
                    val progress = if (t.totalBytes > 0L) (t.downloadedBytes.toFloat() / t.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    SegmentedListItem(
                        onClick = {},
                        leadingContent = { Icon(painterResource(Res.drawable.arrow_down), contentDescription = null) },
                        content = { Text("${t.title}  [${t.state}]", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "#${t.workId} • ${t.downloadedBytes / 1024} / ${(t.totalBytes.coerceAtLeast(t.downloadedBytes)) / 1024} KB" +
                                        (t.errorMessage?.let { " • $it" } ?: "")
                                )
                                if (t.state == "RUNNING" || t.state == "QUEUED") {
                                    LinearWavyProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth().semantics {
                                            contentDescription = "下载进度 ${(progress * 100).toInt()}%"
                                        }
                                    )
                                }
                            }
                        },
                        trailingContent = if (t.state == "QUEUED" || t.state == "RUNNING") {
                            { TextButton(onClick = { onCancel(t.taskId) }) { Text("取消") } }
                        } else null,
                        colors = listItemColors,
                        shapes = segmentedListItemShapes(index, filteredTasks.size)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DownloadMetricCard(
    label: String,
    value: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = shapes.largeIncreased, color = containerColor, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(value.toString(), style = typography.headlineMediumEmphasized, color = contentColor)
        }
    }
}
