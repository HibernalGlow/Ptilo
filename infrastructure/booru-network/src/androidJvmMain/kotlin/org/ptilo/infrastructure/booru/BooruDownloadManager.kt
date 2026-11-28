package org.ptilo.infrastructure.booru

import java.io.File
import java.util.concurrent.ConcurrentHashMap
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.source.BooruSiteConfig

data class BooruDownloadTask(
    val key: MediaKey,
    val sourceDisplayName: String,
    val title: String,
    val mediaUrl: String,
    val destFilePath: String,
    val state: DownloadTaskState = DownloadTaskState.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Booru 批量下载队列管理器（对齐 BooruFlow 下载体系）：
 * - 按 `MediaKey` 严格去重，绝不重复入队同一作品；
 * - 入队即刻启动下载（支持并发限流信号量）；
 * - 按图源分目录归档保存（`<rootDir>/<sourceId>/<nativeId>.<ext>`）；
 * - 支持单项/批量入队、取消、失败重试与清理已完成记录。
 */
class BooruDownloadManager(
    private val rootDir: File,
    private val clientFactory: (BooruSiteConfig) -> OkHttpClient = { BooruHttpClientFactory.buildClient(it) },
    maxConcurrency: Int = 3,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val semaphore = Semaphore(maxConcurrency.coerceIn(1, 8))
    private val activeJobs = ConcurrentHashMap<MediaKey, Job>()
    private val siteCache = ConcurrentHashMap<MediaKey, BooruSiteConfig>()

    private val _tasks = MutableStateFlow<List<BooruDownloadTask>>(emptyList())
    val tasks: StateFlow<List<BooruDownloadTask>> = _tasks.asStateFlow()

    /**
     * 入队单个作品并立即开始下载；若相同 `MediaKey` 已在队列中且未取消/未失败，则直接跳过防重。
     */
    fun enqueue(artwork: UnifiedArtwork, site: BooruSiteConfig): Boolean {
        val url = artwork.originalUrl().ifBlank { artwork.sampleUrl() }
        if (url.isBlank()) return false
        val existing = _tasks.value.firstOrNull { it.key == artwork.key }
        if (existing != null && existing.state != DownloadTaskState.FAILED && existing.state != DownloadTaskState.CANCELLED) {
            return false
        }

        val destFile = resolveDestinationFile(artwork)
        val task = BooruDownloadTask(
            key = artwork.key,
            sourceDisplayName = site.displayName,
            title = artwork.displayTitle(),
            mediaUrl = url,
            destFilePath = destFile.absolutePath,
            state = DownloadTaskState.QUEUED
        )
        siteCache[artwork.key] = site
        _tasks.update { list ->
            listOf(task) + list.filterNot { it.key == artwork.key }
        }
        launchDownload(task, site)
        return true
    }

    fun enqueueBatch(artworks: List<UnifiedArtwork>, site: BooruSiteConfig): Int {
        var added = 0
        for (item in artworks) {
            if (enqueue(item, site)) added++
        }
        return added
    }

    fun retry(key: MediaKey): Boolean {
        val task = _tasks.value.firstOrNull { it.key == key } ?: return false
        val site = siteCache[key] ?: return false
        if (task.state == DownloadTaskState.RUNNING || task.state == DownloadTaskState.QUEUED) return false
        val reset = task.copy(
            state = DownloadTaskState.QUEUED,
            downloadedBytes = 0L,
            errorMessage = null
        )
        _tasks.update { list -> list.map { if (it.key == key) reset else it } }
        launchDownload(reset, site)
        return true
    }

    fun cancel(key: MediaKey) {
        activeJobs.remove(key)?.cancel()
        _tasks.update { list ->
            list.map {
                if (it.key == key && (it.state == DownloadTaskState.QUEUED || it.state == DownloadTaskState.RUNNING)) {
                    it.copy(state = DownloadTaskState.CANCELLED, errorMessage = "已取消")
                } else it
            }
        }
    }

    fun clearCompleted() {
        _tasks.update { list -> list.filterNot { it.state == DownloadTaskState.COMPLETED } }
    }

    fun resolveDestinationFile(artwork: UnifiedArtwork): File {
        val safeSource = artwork.key.sourceId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ext = guessExtension(artwork)
        val safeId = artwork.key.nativeId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val sourceDir = File(rootDir, safeSource)
        return File(sourceDir, "${safeId}.$ext")
    }

    private fun guessExtension(artwork: UnifiedArtwork): String {
        val fromMeta = artwork.extMetadata["ext"]?.trim()?.trimStart('.')?.lowercase().orEmpty()
        if (fromMeta.isNotEmpty() && fromMeta.length <= 5) return fromMeta
        val path = artwork.originalUrl().substringBefore('?').substringBefore('#')
        val candidate = path.substringAfterLast('.', "").lowercase()
        return if (candidate in setOf("jpg", "jpeg", "png", "webp", "gif", "webm", "mp4")) candidate else "jpg"
    }

    private fun launchDownload(task: BooruDownloadTask, site: BooruSiteConfig) {
        activeJobs[task.key]?.cancel()
        val job = scope.launch {
            semaphore.withPermit {
                updateTask(task.key) { it.copy(state = DownloadTaskState.RUNNING, errorMessage = null) }
                try {
                    val client = clientFactory(site)
                    val req = Request.Builder()
                        .url(task.mediaUrl)
                        .get()
                        .header("User-Agent", site.effectiveUserAgent())
                        .header("Referer", "${site.normalizedBaseUrl()}/")
                        .build()
                    val destFile = File(task.destFilePath)
                    destFile.parentFile?.mkdirs()
                    val tempFile = File(destFile.parentFile, "${destFile.name}.part")
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            throw BooruHttpException(site.id, resp.code, "下载失败（HTTP ${resp.code}）")
                        }
                        val body = resp.body
                        val total = body.contentLength().coerceAtLeast(0L)
                        updateTask(task.key) { it.copy(totalBytes = total) }
                        var downloaded = 0L
                        val buffer = ByteArray(16 * 1024)
                        body.byteStream().use { input ->
                            tempFile.outputStream().use { output ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    updateTask(task.key) { it.copy(downloadedBytes = downloaded, totalBytes = total) }
                                }
                            }
                        }
                    }
                    if (destFile.exists()) destFile.delete()
                    tempFile.renameTo(destFile)
                    updateTask(task.key) {
                        it.copy(
                            state = DownloadTaskState.COMPLETED,
                            downloadedBytes = destFile.length(),
                            totalBytes = destFile.length()
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    updateTask(task.key) {
                        it.copy(
                            state = DownloadTaskState.FAILED,
                            errorMessage = t.message ?: "下载异常"
                        )
                    }
                } finally {
                    activeJobs.remove(task.key)
                }
            }
        }
        activeJobs[task.key] = job
    }

    private fun updateTask(key: MediaKey, transform: (BooruDownloadTask) -> BooruDownloadTask) {
        _tasks.update { list -> list.map { if (it.key == key) transform(it) else it } }
    }
}
