package org.nsh07.pomodoro.ui.mediaai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PtiloFeatureIsolator
import org.nsh07.pomodoro.ui.rememberPtiloSafeScope
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.buildUniqueLazyKeys

enum class MangaTranslatePageStatus(val label: String) {
    QUEUED("排队中"),
    RUNNING("翻译中"),
    DONE("已完成"),
    FAILED("失败"),
    CANCELLED("已取消")
}

data class MangaTranslatePageItem(
    val pageIndex: Int,
    val imageUrl: String,
    val status: MangaTranslatePageStatus = MangaTranslatePageStatus.QUEUED,
    val progress: Float = 0f,
    val stageText: String = "",
    val detectedBubbles: Int = 0,
    val errorMessage: String? = null
)

data class MangaBatchTranslateJob(
    val jobId: String,
    val illustId: Long,
    val title: String,
    val targetLang: String = "zh-CN",
    val pages: List<MangaTranslatePageItem>,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val completedCount: Int get() = pages.count { it.status == MangaTranslatePageStatus.DONE }
    val failedCount: Int get() = pages.count { it.status == MangaTranslatePageStatus.FAILED }
    val activePage: MangaTranslatePageItem? get() = pages.firstOrNull { it.status == MangaTranslatePageStatus.RUNNING }
    val isRunning: Boolean get() = pages.any { it.status == MangaTranslatePageStatus.RUNNING || it.status == MangaTranslatePageStatus.QUEUED }
    val overallProgress: Float
        get() {
            if (pages.isEmpty()) return 0f
            val sum = pages.sumOf { p ->
                when (p.status) {
                    MangaTranslatePageStatus.DONE -> 1.0
                    MangaTranslatePageStatus.RUNNING -> p.progress.coerceIn(0f, 1f).toDouble()
                    else -> 0.0
                }
            }
            return (sum / pages.size.toDouble()).toFloat().coerceIn(0f, 1f)
        }
}

/**
 * 漫画批量翻译队列中心（M2：对接 MediaAI `MangaPageTranslatePipeline` + `MediaAiModelCoordinator`）。
 * 采用 `SupervisorJob` + `PtiloFaultRegistry` 故障隔离：单页识别/翻译失败仅标记该页失败并继续后续页，绝不影响主应用。
 */
object PtiloMangaBatchTranslateStore {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + PtiloFaultRegistry.coroutineExceptionHandler(
            featureId = "mediaai:manga_translate",
            featureTitle = "漫画批量翻译中心",
            quarantine = false
        )
    )

    private val _jobs = MutableStateFlow<List<MangaBatchTranslateJob>>(emptyList())
    val jobs: StateFlow<List<MangaBatchTranslateJob>> = _jobs.asStateFlow()

    private val activeRunners = mutableMapOf<String, Job>()

    fun enqueueAndStart(
        illustId: Long,
        title: String,
        pageUrls: List<String>,
        targetLang: String = "zh-CN",
        translateSinglePage: suspend (
            pageIndex: Int,
            imageUrl: String,
            onProgress: (Float, String) -> Unit
        ) -> Result<Int>
    ): String {
        val jobId = "manga_${illustId}_${System.currentTimeMillis()}"
        val items = pageUrls.mapIndexed { idx, url -> MangaTranslatePageItem(pageIndex = idx, imageUrl = url) }
        val job = MangaBatchTranslateJob(
            jobId = jobId,
            illustId = illustId,
            title = title.ifBlank { "作品 #$illustId" },
            targetLang = targetLang,
            pages = items
        )
        _jobs.update { listOf(job) + it.take(15) }
        startRunner(jobId, translateSinglePage)
        return jobId
    }

    fun retryFailedPages(
        jobId: String,
        translateSinglePage: suspend (
            pageIndex: Int,
            imageUrl: String,
            onProgress: (Float, String) -> Unit
        ) -> Result<Int>
    ) {
        _jobs.update { list ->
            list.map { job ->
                if (job.jobId != jobId) job
                else job.copy(
                    pages = job.pages.map { p ->
                        if (p.status == MangaTranslatePageStatus.FAILED || p.status == MangaTranslatePageStatus.CANCELLED) {
                            p.copy(status = MangaTranslatePageStatus.QUEUED, progress = 0f, errorMessage = null, stageText = "")
                        } else p
                    }
                )
            }
        }
        startRunner(jobId, translateSinglePage)
    }

    fun cancelJob(jobId: String) {
        activeRunners.remove(jobId)?.cancel()
        _jobs.update { list ->
            list.map { job ->
                if (job.jobId != jobId) job
                else job.copy(
                    pages = job.pages.map { p ->
                        if (p.status == MangaTranslatePageStatus.QUEUED || p.status == MangaTranslatePageStatus.RUNNING) {
                            p.copy(status = MangaTranslatePageStatus.CANCELLED, stageText = "已取消")
                        } else p
                    }
                )
            }
        }
    }

    fun removeJob(jobId: String) {
        activeRunners.remove(jobId)?.cancel()
        _jobs.update { it.filterNot { j -> j.jobId == jobId } }
    }

    fun clearFinished() {
        _jobs.update { list -> list.filter { it.isRunning } }
    }

    private fun startRunner(
        jobId: String,
        translateSinglePage: suspend (Int, String, (Float, String) -> Unit) -> Result<Int>
    ) {
        activeRunners.remove(jobId)?.cancel()
        activeRunners[jobId] = scope.launch {
            try {
                while (true) {
                    val currentJob = _jobs.value.firstOrNull { it.jobId == jobId } ?: break
                    val nextPage = currentJob.pages.firstOrNull { it.status == MangaTranslatePageStatus.QUEUED } ?: break
                    updatePage(jobId, nextPage.pageIndex) {
                        it.copy(status = MangaTranslatePageStatus.RUNNING, progress = 0.05f, stageText = "准备识别气泡…", errorMessage = null)
                    }
                    val result = runCatching {
                        translateSinglePage(nextPage.pageIndex, nextPage.imageUrl) { pct, stage ->
                            updatePage(jobId, nextPage.pageIndex) {
                                it.copy(progress = pct.coerceIn(0f, 1f), stageText = stage)
                            }
                        }
                    }.getOrElse { err ->
                        if (err is CancellationException) throw err
                        Result.failure(err)
                    }
                    result.fold(
                        onSuccess = { bubbles ->
                            updatePage(jobId, nextPage.pageIndex) {
                                it.copy(
                                    status = MangaTranslatePageStatus.DONE,
                                    progress = 1f,
                                    detectedBubbles = bubbles,
                                    stageText = if (bubbles > 0) "已译 $bubbles 处气泡" else "无文字气泡"
                                )
                            }
                        },
                        onFailure = { err ->
                            updatePage(jobId, nextPage.pageIndex) {
                                it.copy(
                                    status = MangaTranslatePageStatus.FAILED,
                                    stageText = "翻译失败",
                                    errorMessage = err.message ?: "未知异常"
                                )
                            }
                        }
                    )
                }
            } finally {
                activeRunners.remove(jobId)
            }
        }
    }

    private fun updatePage(jobId: String, pageIndex: Int, transform: (MangaTranslatePageItem) -> MangaTranslatePageItem) {
        _jobs.update { list ->
            list.map { job ->
                if (job.jobId != jobId) job
                else job.copy(pages = job.pages.map { p -> if (p.pageIndex == pageIndex) transform(p) else p })
            }
        }
    }
}

/**
 * 悬浮在阅读器/主界面底部的漫画批量翻译浮动状态卡片（MD3E）。
 */
@Composable
fun PtiloMangaTranslateFloatingCard(
    jobs: List<MangaBatchTranslateJob>,
    onOpenCenter: () -> Unit,
    onCancelJob: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeJob = remember(jobs) { jobs.firstOrNull { it.isRunning } ?: jobs.firstOrNull { it.failedCount > 0 } }
    AnimatedVisibility(visible = activeJob != null, modifier = modifier) {
        val job = activeJob ?: return@AnimatedVisibility
        Surface(
            onClick = onOpenCenter,
            shape = RoundedCornerShape(22.dp),
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "漫画批量翻译 · ${job.title}",
                            style = typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = job.activePage?.let { "第 ${it.pageIndex + 1}/${job.pages.size} 页 · ${it.stageText}" }
                            ?: "完成 ${job.completedCount}/${job.pages.size} 页" + if (job.failedCount > 0) " · ${job.failedCount} 页失败" else ""
                        Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (job.isRunning) {
                        TextButton(onClick = { onCancelJob(job.jobId) }) { Text("停止") }
                    } else {
                        FilledTonalButton(onClick = onOpenCenter, shape = CircleShape, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
                            Text("查看", style = typography.labelMedium)
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { job.overallProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * 离线漫画汉化装包状态卡片（对接 `MediaAiModelCoordinator` 的 CTD / MangaOCR / OPUS-MT 模型包）。
 */
@Composable
fun MangaTranslatePackInstallCard(
    modelStates: Map<String, MediaAiModelItemState>,
    githubProxyPrefix: String,
    onSelectGithubProxy: (String) -> Unit,
    onInstallMissingPack: () -> Unit,
    onCancelAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val check = remember(modelStates) { MediaAiModelCoordinator.checkMangaOfflineRequirement() }
    val anyBusy = check.requiredModels.any { modelStates[it.id]?.isBusy == true }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (check.isAllReady) colorScheme.primaryContainer.copy(alpha = 0.45f) else colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (check.isAllReady) "离线漫画汉化套件已就绪" else "离线汉化模型包待安装（${check.missingSizeSummary}）",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "包含气泡检测 (CTD) · 日漫 OCR · 本地翻译引擎",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                if (!check.isAllReady) {
                    if (anyBusy) {
                        OutlinedButton(onClick = onCancelAll, shape = CircleShape) { Text("取消") }
                    } else {
                        Button(onClick = onInstallMissingPack, shape = CircleShape) { Text("一键装包") }
                    }
                }
            }

            if (!check.isAllReady) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MediaAiModelCoordinator.githubMirrorPresets.forEach { (prefix, label) ->
                        FilterChip(
                            selected = githubProxyPrefix == prefix,
                            onClick = { onSelectGithubProxy(prefix) },
                            label = { Text(label, style = typography.labelSmall) },
                            shape = CircleShape
                        )
                    }
                }
            }

            check.requiredModels.forEach { model ->
                val itemState = modelStates[model.id]
                val statusLabel = when (itemState?.phase) {
                    MediaAiModelPhase.READY -> "已就绪"
                    MediaAiModelPhase.DOWNLOADING -> "下载 ${(itemState.progress * 100).toInt()}%"
                    MediaAiModelPhase.EXTRACTING -> "解压校验中…"
                    MediaAiModelPhase.FAILED -> "失败"
                    else -> "未安装 (${model.sizeLabel})"
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(model.displayName, style = typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(statusLabel, style = typography.labelSmall, color = if (itemState?.isReady == true) colorScheme.primary else colorScheme.onSurfaceVariant)
                }
                if (itemState?.isBusy == true) {
                    LinearProgressIndicator(progress = { itemState.progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * 漫画批量翻译中心弹窗（批量队列 + 装包 UI + 重试/取消 + 故障隔离）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMangaTranslateCenterDialog(
    onRetryJob: (MangaBatchTranslateJob) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("mediaai:translate_center", "漫画批量翻译中心")
    val jobs by PtiloMangaBatchTranslateStore.jobs.collectAsState()
    val modelStates by MediaAiModelCoordinator.modelStates.collectAsState()
    val proxyPrefix by MediaAiModelCoordinator.githubProxyPrefix.collectAsState()

    LaunchedEffect(Unit) { MediaAiModelCoordinator.refreshAll() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("漫画批量翻译中心", style = typography.titleLargeEmphasized) },
        text = {
            PtiloFeatureIsolator("mediaai:translate_center", "漫画批量翻译中心", trackAsActive = false) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 500.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MangaTranslatePackInstallCard(
                        modelStates = modelStates,
                        githubProxyPrefix = proxyPrefix,
                        onSelectGithubProxy = { MediaAiModelCoordinator.setGithubProxyPrefix(it) },
                        onInstallMissingPack = {
                            scope.launch {
                                val check = MediaAiModelCoordinator.checkMangaOfflineRequirement()
                                MediaAiModelCoordinator.downloadModelsSequentially(check.missingDownloadable)
                            }
                        },
                        onCancelAll = { MediaAiModelCoordinator.cancelAllDownloads() }
                    )

                    if (jobs.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("暂无批量翻译任务，在漫画详情或阅读器中发起批量汉化后会显示在此。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val keyedJobs = remember(jobs) { buildUniqueLazyKeys(jobs) { it.jobId } }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(jobs.size, key = { idx -> keyedJobs[idx] }) { idx ->
                                val job = jobs[idx]
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(job.title, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            Text("${job.completedCount}/${job.pages.size} 页", style = typography.labelMedium, color = colorScheme.primary)
                                        }
                                        LinearProgressIndicator(progress = { job.overallProgress }, modifier = Modifier.fillMaxWidth())
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (job.isRunning) {
                                                TextButton(onClick = { PtiloMangaBatchTranslateStore.cancelJob(job.jobId) }) { Text("取消任务") }
                                            }
                                            if (job.failedCount > 0 && !job.isRunning) {
                                                TextButton(onClick = { onRetryJob(job) }) { Text("重试失败 (${job.failedCount})") }
                                            }
                                            TextButton(onClick = { PtiloMangaBatchTranslateStore.removeJob(job.jobId) }) { Text("移除", color = colorScheme.error) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (jobs.any { !it.isRunning }) {
                TextButton(onClick = { PtiloMangaBatchTranslateStore.clearFinished() }) { Text("清理已完成") }
            }
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Preview(name = "漫画批量翻译浮动卡片 · 360dp", widthDp = 360, heightDp = 110)
@Composable
private fun PtiloMangaTranslateFloatingCardPreview() {
    TomatoTheme {
        Surface(Modifier.fillMaxSize().padding(12.dp)) {
            PtiloMangaTranslateFloatingCard(
                jobs = listOf(
                    MangaBatchTranslateJob(
                        jobId = "demo_1",
                        illustId = 1001L,
                        title = "春日四格漫",
                        pages = listOf(
                            MangaTranslatePageItem(0, "", MangaTranslatePageStatus.DONE, 1f, "已译 4 处气泡", 4),
                            MangaTranslatePageItem(1, "", MangaTranslatePageStatus.RUNNING, 0.6f, "OCR (2/4)")
                        )
                    )
                ),
                onOpenCenter = {},
                onCancelJob = {}
            )
        }
    }
}
