package org.nsh07.pomodoro.ui.booru

import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.openPtiloLocalDirectory
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.infrastructure.booru.BooruDownloadManager
import org.ptilo.infrastructure.booru.BooruDownloadTask
import org.ptilo.infrastructure.booru.BooruGlobalDownloadHub
import org.ptilo.infrastructure.booru.BooruHttpClientFactory
import org.ptilo.infrastructure.booru.GlobalProxyFallback

@Composable
private fun rememberSharedBooruDownloadManager(settings: PtiloSettings): BooruDownloadManager {
    val globalProxy = remember(settings.desktopProxyType, settings.desktopProxyHost, settings.desktopProxyPort) {
        GlobalProxyFallback(
            type = settings.desktopProxyType,
            host = settings.desktopProxyHost,
            port = settings.desktopProxyPort
        )
    }
    val persistence: BooruDownloadTaskRepository? = remember {
        runCatching {
            org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<BooruDownloadTaskRepository>()
        }.getOrNull()
    }
    return remember(settings.desktopDownloadDir, globalProxy, persistence) {
        val baseDir = settings.desktopDownloadDir.takeIf { it.isNotBlank() }
            ?: defaultPlatformFileSystem().defaultDownloadsDir()
        BooruGlobalDownloadHub.getOrCreate(
            rootDir = File(baseDir, "Booru"),
            persistence = persistence,
            clientFactory = { targetSite ->
                if (targetSite != null) BooruHttpClientFactory.buildClient(targetSite, globalProxy)
                else okhttp3.OkHttpClient()
            }
        )
    }
}

internal fun enqueueBooruArtworkDownload(
    site: org.ptilo.core.domain.source.BooruSiteConfig,
    artwork: org.ptilo.core.contracts.UnifiedArtwork,
    settings: PtiloSettings
): Boolean {
    val globalProxy = GlobalProxyFallback(
        type = settings.desktopProxyType,
        host = settings.desktopProxyHost,
        port = settings.desktopProxyPort
    )
    val persistence = runCatching {
        org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<BooruDownloadTaskRepository>()
    }.getOrNull()
    val baseDir = settings.desktopDownloadDir.takeIf { it.isNotBlank() }
        ?: defaultPlatformFileSystem().defaultDownloadsDir()
    val manager = BooruGlobalDownloadHub.getOrCreate(
        rootDir = File(baseDir, "Booru"),
        persistence = persistence,
        clientFactory = { targetSite ->
            if (targetSite != null) BooruHttpClientFactory.buildClient(targetSite, globalProxy)
            else okhttp3.OkHttpClient()
        }
    )
    return manager.enqueue(artwork = artwork, site = site)
}

@Composable
internal actual fun rememberBooruDownloadSummary(settings: PtiloSettings): BooruDownloadSummary {
    if (!settings.ptiloExtensions.booru.enabled) return BooruDownloadSummary()
    val manager = rememberSharedBooruDownloadManager(settings)
    val tasks by manager.tasks.collectAsState()
    return remember(tasks) {
        BooruDownloadSummary(
            total = tasks.size,
            running = tasks.count {
                it.state == DownloadTaskState.QUEUED ||
                    it.state == DownloadTaskState.RUNNING ||
                    it.state == DownloadTaskState.PAUSED
            },
            completed = tasks.count { it.state == DownloadTaskState.COMPLETED },
            failed = tasks.count { it.state == DownloadTaskState.FAILED || it.state == DownloadTaskState.CANCELLED }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal actual fun PtiloBooruDownloadsPanel(
    settings: PtiloSettings,
    filterIndex: Int,
    bottomPadding: Dp,
    modifier: Modifier
) {
    val manager = rememberSharedBooruDownloadManager(settings)
    val allTasks by manager.tasks.collectAsState()
    val filtered = remember(allTasks, filterIndex) {
        when (filterIndex) {
            1 -> allTasks.filter {
                it.state == DownloadTaskState.QUEUED ||
                    it.state == DownloadTaskState.RUNNING ||
                    it.state == DownloadTaskState.PAUSED
            }
            2 -> allTasks.filter { it.state == DownloadTaskState.COMPLETED }
            3 -> allTasks.filter { it.state == DownloadTaskState.FAILED || it.state == DownloadTaskState.CANCELLED }
            else -> allTasks
        }
    }

    if (filtered.isEmpty()) {
        val baseDir = settings.desktopDownloadDir.takeIf { it.isNotBlank() }
            ?: defaultPlatformFileSystem().defaultDownloadsDir()
        ExpressiveEmptyCard(
            title = if (allTasks.isEmpty()) "暂无 Booru 下载任务" else "当前筛选下无 Booru 任务",
            subtitle = "在 Booru 瀑布流批量选择或作品详情点击「下载原图」，任务会持久化到 Room 并支持 HTTP Range 暂停续传。",
            actionLabel = "打开 Booru 下载目录",
            onAction = {
                val target = File(baseDir, "Booru").apply { mkdirs() }
                openPtiloLocalDirectory(target.absolutePath)
            },
            modifier = modifier
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize()
    ) {
        val hasPaused = allTasks.any { it.state == DownloadTaskState.PAUSED }
        val hasCompleted = allTasks.any { it.state == DownloadTaskState.COMPLETED }
        if (hasPaused || hasCompleted) {
            item(key = "booru-dl-toolbar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (hasPaused) {
                        FilledTonalButton(
                            onClick = {
                                allTasks.filter { it.state == DownloadTaskState.PAUSED }.forEach { task ->
                                    val siteConfig = settings.ptiloExtensions.booru.findSite(task.key.sourceId)
                                    manager.resume(task.key, siteOverride = siteConfig)
                                }
                            },
                            shape = CircleShape
                        ) { Text("全部断点续传") }
                    }
                    if (hasCompleted) {
                        TextButton(onClick = { manager.clearCompleted() }) { Text("清理已完成记录") }
                    }
                }
            }
        }
        items(filtered, key = { it.key.toCanonicalString() }) { task ->
            val siteConfig = settings.ptiloExtensions.booru.findSite(task.key.sourceId)
            BooruUnifiedDownloadCard(
                task = task,
                onPause = { manager.pause(task.key) },
                onResume = { manager.resume(task.key, siteOverride = siteConfig) },
                onRetry = { manager.retry(task.key, siteOverride = siteConfig) },
                onCancel = { manager.cancel(task.key) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BooruUnifiedDownloadCard(
    task: BooruDownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        shape = shapes.largeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = task.sourceDisplayName,
                            style = typography.labelSmall,
                            color = colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = task.title,
                        style = typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = when (task.state) {
                        DownloadTaskState.COMPLETED -> colorScheme.secondaryContainer
                        DownloadTaskState.FAILED -> colorScheme.errorContainer
                        DownloadTaskState.PAUSED -> colorScheme.tertiaryContainer
                        else -> colorScheme.primaryContainer
                    }
                ) {
                    Text(
                        text = when (task.state) {
                            DownloadTaskState.QUEUED -> "排队中"
                            DownloadTaskState.RUNNING -> "下载中"
                            DownloadTaskState.PAUSED -> "已暂停 · Range"
                            DownloadTaskState.COMPLETED -> "已完成"
                            DownloadTaskState.FAILED -> "失败"
                            DownloadTaskState.CANCELLED -> "已取消"
                        },
                        style = typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = "${task.key.toCanonicalString()} · ${formatBooruBytes(task.downloadedBytes)} / ${formatBooruBytes(task.totalBytes.coerceAtLeast(task.downloadedBytes))}",
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = task.destFilePath,
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis
            )

            if (task.state == DownloadTaskState.RUNNING) {
                LinearWavyProgressIndicator(
                    progress = { task.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            task.errorMessage?.takeIf { it.isNotBlank() && task.state == DownloadTaskState.FAILED }?.let { err ->
                Text(err, style = typography.labelSmall, color = colorScheme.error, maxLines = 2)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                if (task.state == DownloadTaskState.COMPLETED) {
                    val parent = File(task.destFilePath).parent
                    if (!parent.isNullOrBlank()) {
                        TextButton(
                            onClick = { openPtiloLocalDirectory(parent) },
                            modifier = Modifier.height(32.dp)
                        ) { Text("打开目录") }
                    }
                }
                when (task.state) {
                    DownloadTaskState.RUNNING, DownloadTaskState.QUEUED -> {
                        OutlinedButton(onClick = onPause, shape = CircleShape, modifier = Modifier.height(32.dp)) {
                            Text("暂停", style = typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = onCancel,
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            ),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("取消", style = typography.labelMedium)
                        }
                    }
                    DownloadTaskState.PAUSED -> {
                        FilledTonalButton(onClick = onResume, shape = CircleShape, modifier = Modifier.height(32.dp)) {
                            Text("断点续传", style = typography.labelMedium)
                        }
                        TextButton(onClick = onCancel, modifier = Modifier.height(32.dp)) { Text("取消") }
                    }
                    DownloadTaskState.FAILED, DownloadTaskState.CANCELLED -> {
                        FilledTonalButton(onClick = onRetry, shape = CircleShape, modifier = Modifier.height(32.dp)) {
                            Text("重试", style = typography.labelMedium)
                        }
                    }
                    DownloadTaskState.COMPLETED -> Unit
                }
            }
        }
    }
}

private fun formatBooruBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> {
        val mbTenths = (bytes * 10L) / (1024L * 1024L)
        "${mbTenths / 10}.${mbTenths % 10} MB"
    }
    else -> "${bytes / 1024L} KB"
}
