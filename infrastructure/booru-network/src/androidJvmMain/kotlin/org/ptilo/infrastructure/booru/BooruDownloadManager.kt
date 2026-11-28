package org.ptilo.infrastructure.booru

import java.io.File
import java.io.FileOutputStream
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
import org.ptilo.core.domain.source.BooruDownloadTaskRepository
import org.ptilo.core.domain.source.BooruPersistedDownloadTask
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

    fun toPersisted(): BooruPersistedDownloadTask = BooruPersistedDownloadTask(
        key = key,
        sourceDisplayName = sourceDisplayName,
        title = title,
        mediaUrl = mediaUrl,
        destFilePath = destFilePath,
        state = state,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        errorMessage = errorMessage,
        createdAt = createdAt
    )

    companion object {
        fun fromPersisted(p: BooruPersistedDownloadTask): BooruDownloadTask {
            val restoredState = if (p.state == DownloadTaskState.RUNNING || p.state == DownloadTaskState.QUEUED) {
                DownloadTaskState.PAUSED
            } else p.state
            return BooruDownloadTask(
                key = p.key,
                sourceDisplayName = p.sourceDisplayName,
                title = p.title,
                mediaUrl = p.mediaUrl,
                destFilePath = p.destFilePath,
                state = restoredState,
                downloadedBytes = p.downloadedBytes,
                totalBytes = p.totalBytes,
                errorMessage = p.errorMessage,
                createdAt = p.createdAt
            )
        }
    }
}

/**
 * Booru 批量下载队列管理器（Room 持久化 + HTTP Range 断点续传 + 防重入队 + 按源分目录归档）。
 */
class BooruDownloadManager(
    private val rootDir: File,
    private val clientFactory: (BooruSiteConfig?) -> OkHttpClient = { site ->
        if (site != null) BooruHttpClientFactory.buildClient(site) else OkHttpClient()
    },
    private val persistence: BooruDownloadTaskRepository? = null,
    maxConcurrency: Int = 3,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val semaphore = Semaphore(maxConcurrency.coerceIn(1, 8))
    private val activeJobs = ConcurrentHashMap<MediaKey, Job>()
    private val siteCache = ConcurrentHashMap<MediaKey, BooruSiteConfig>()

    private val _tasks = MutableStateFlow(
        persistence?.listAll()?.map { BooruDownloadTask.fromPersisted(it) }.orEmpty()
    )
    val tasks: StateFlow<List<BooruDownloadTask>> = _tasks.asStateFlow()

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
        _tasks.update { list -> listOf(task) + list.filterNot { it.key == artwork.key } }
        persistTask(task)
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

    /** 暂停正在进行的下载并保留 `.part` 临时文件，后续可通过 [resume] 发送 HTTP Range 续传。 */
    fun pause(key: MediaKey): Boolean {
        val task = _tasks.value.firstOrNull { it.key == key } ?: return false
        if (task.state != DownloadTaskState.RUNNING && task.state != DownloadTaskState.QUEUED) return false
        activeJobs.remove(key)?.cancel()
        val partSize = partFileFor(task.destFilePath).takeIf { it.exists() }?.length() ?: task.downloadedBytes
        updateTask(key, persist = true) {
            it.copy(state = DownloadTaskState.PAUSED, downloadedBytes = partSize, errorMessage = null)
        }
        return true
    }

    /** 恢复已暂停/失败/取消的任务；若磁盘存在 `.part` 文件则自动发起 `Range: bytes=<offset>-` 续传。 */
    fun resume(key: MediaKey, siteOverride: BooruSiteConfig? = null): Boolean {
        val task = _tasks.value.firstOrNull { it.key == key } ?: return false
        if (task.state == DownloadTaskState.RUNNING || task.state == DownloadTaskState.QUEUED || task.state == DownloadTaskState.COMPLETED) {
            return false
        }
        val site = siteOverride ?: siteCache[key]
        if (site != null) siteCache[key] = site
        val partSize = partFileFor(task.destFilePath).takeIf { it.exists() }?.length() ?: 0L
        val reset = task.copy(
            state = DownloadTaskState.QUEUED,
            downloadedBytes = partSize,
            errorMessage = null
        )
        _tasks.update { list -> list.map { if (it.key == key) reset else it } }
        persistTask(reset)
        launchDownload(reset, site)
        return true
    }

    fun retry(key: MediaKey, siteOverride: BooruSiteConfig? = null): Boolean = resume(key, siteOverride)

    fun cancel(key: MediaKey) {
        activeJobs.remove(key)?.cancel()
        val task = _tasks.value.firstOrNull { it.key == key }
        if (task != null) {
            runCatching { partFileFor(task.destFilePath).delete() }
        }
        updateTask(key, persist = true) {
            if (it.state == DownloadTaskState.QUEUED || it.state == DownloadTaskState.RUNNING || it.state == DownloadTaskState.PAUSED) {
                it.copy(state = DownloadTaskState.CANCELLED, errorMessage = "已取消")
            } else it
        }
    }

    fun clearCompleted() {
        _tasks.update { list -> list.filterNot { it.state == DownloadTaskState.COMPLETED } }
        runCatching { persistence?.clearCompleted() }
    }

    fun resolveDestinationFile(artwork: UnifiedArtwork): File {
        val safeSource = artwork.key.sourceId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val ext = guessExtension(artwork)
        val safeId = artwork.key.nativeId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return File(File(rootDir, safeSource), "$safeId.$ext")
    }

    private fun partFileFor(destFilePath: String): File {
        val dest = File(destFilePath)
        return File(dest.parentFile, "${dest.name}.part")
    }

    private fun guessExtension(artwork: UnifiedArtwork): String {
        val fromMeta = artwork.extMetadata["ext"]?.trim()?.trimStart('.')?.lowercase().orEmpty()
        if (fromMeta.isNotEmpty() && fromMeta.length <= 5) return fromMeta
        val path = artwork.originalUrl().substringBefore('?').substringBefore('#')
        val candidate = path.substringAfterLast('.', "").lowercase()
        return if (candidate in setOf("jpg", "jpeg", "png", "webp", "gif", "webm", "mp4")) candidate else "jpg"
    }

    private fun launchDownload(task: BooruDownloadTask, site: BooruSiteConfig?) {
        activeJobs[task.key]?.cancel()
        val job = scope.launch {
            semaphore.withPermit {
                updateTask(task.key, persist = true) { it.copy(state = DownloadTaskState.RUNNING, errorMessage = null) }
                try {
                    val destFile = File(task.destFilePath)
                    destFile.parentFile?.mkdirs()
                    val tempFile = partFileFor(task.destFilePath)
                    val existingBytes = if (tempFile.exists()) tempFile.length().coerceAtLeast(0L) else 0L

                    val reqBuilder = Request.Builder()
                        .url(task.mediaUrl)
                        .get()
                        .header("User-Agent", site?.effectiveUserAgent() ?: BooruSiteConfig.DEFAULT_BOORU_USER_AGENT)
                    if (site != null) {
                        reqBuilder.header("Referer", "${site.normalizedBaseUrl()}/")
                        if (site.cookieHeader.isNotBlank()) {
                            reqBuilder.header("Cookie", site.cookieHeader.trim())
                        }
                    }
                    if (existingBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingBytes-")
                    }

                    val client = clientFactory(site)
                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.code == 416 && existingBytes > 0L) {
                            // 远端返回 Range Not Satisfiable，说明临时文件已完整或需重下，直接完成校验
                            if (destFile.exists()) destFile.delete()
                            tempFile.renameTo(destFile)
                            updateTask(task.key, persist = true) {
                                it.copy(
                                    state = DownloadTaskState.COMPLETED,
                                    downloadedBytes = destFile.length(),
                                    totalBytes = destFile.length()
                                )
                            }
                            return@withPermit
                        }
                        if (!resp.isSuccessful) {
                            throw BooruHttpException(task.key.sourceId, resp.code, "下载失败（HTTP ${resp.code}）")
                        }
                        val isPartial = resp.code == 206 && existingBytes > 0L
                        val body = resp.body
                        val bodyLen = body.contentLength().coerceAtLeast(0L)
                        val startOffset = if (isPartial) existingBytes else 0L
                        val total = if (bodyLen > 0L) startOffset + bodyLen else 0L
                        updateTask(task.key, persist = false) { it.copy(downloadedBytes = startOffset, totalBytes = total) }

                        var downloaded = startOffset
                        var lastPersistBytes = startOffset
                        val buffer = ByteArray(16 * 1024)
                        body.byteStream().use { input ->
                            FileOutputStream(tempFile, isPartial).use { output ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    val shouldPersist = downloaded - lastPersistBytes >= 256 * 1024
                                    if (shouldPersist) lastPersistBytes = downloaded
                                    updateTask(task.key, persist = shouldPersist) {
                                        it.copy(downloadedBytes = downloaded, totalBytes = total)
                                    }
                                }
                            }
                        }
                    }
                    if (destFile.exists()) destFile.delete()
                    tempFile.renameTo(destFile)
                    updateTask(task.key, persist = true) {
                        it.copy(
                            state = DownloadTaskState.COMPLETED,
                            downloadedBytes = destFile.length(),
                            totalBytes = destFile.length()
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    updateTask(task.key, persist = true) {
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

    private fun updateTask(
        key: MediaKey,
        persist: Boolean,
        transform: (BooruDownloadTask) -> BooruDownloadTask
    ) {
        var updatedItem: BooruDownloadTask? = null
        _tasks.update { list ->
            list.map { item ->
                if (item.key == key) transform(item).also { updatedItem = it } else item
            }
        }
        if (persist) {
            updatedItem?.let(::persistTask)
        }
    }

    private fun persistTask(task: BooruDownloadTask) {
        runCatching { persistence?.upsert(task.toPersisted()) }
    }
}

/**
 * 全局跨页面 Booru 下载队列中枢：供 Booru 浏览页与 Ptilo 主「下载中心」共享同一持久化队列实例。
 */
object BooruGlobalDownloadHub {
    @Volatile
    private var manager: BooruDownloadManager? = null

    fun getOrCreate(
        rootDir: File,
        persistence: BooruDownloadTaskRepository? = null,
        clientFactory: (BooruSiteConfig?) -> OkHttpClient = { site ->
            if (site != null) BooruHttpClientFactory.buildClient(site) else OkHttpClient()
        }
    ): BooruDownloadManager {
        return manager ?: synchronized(this) {
            manager ?: BooruDownloadManager(
                rootDir = rootDir,
                clientFactory = clientFactory,
                persistence = persistence
            ).also { manager = it }
        }
    }

    fun currentOrNull(): BooruDownloadManager? = manager
}
