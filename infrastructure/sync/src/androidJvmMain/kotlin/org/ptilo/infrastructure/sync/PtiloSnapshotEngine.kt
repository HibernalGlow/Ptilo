/*
 * Offline Snapshot Engine for Ptilo CMP
 * Architecture inspired by CeuiLiSA/Pixiv-Shaft v4.9.9 (ceui/pixiv/snapshot, GPL-3.0)
 */
package org.ptilo.infrastructure.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.contracts.IllustSummaryDto
import java.io.File
import java.util.concurrent.TimeUnit

@Serializable
data class OfflineSnapshotRecord(
    val illustId: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val pageCount: Int,
    val isUgoira: Boolean = false,
    val tags: List<String> = emptyList(),
    val localCoverPath: String = "",
    val localPagePaths: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class SnapshotBatchProgress(
    val running: Boolean = false,
    val paused: Boolean = false,
    val total: Int = 0,
    val completed: Int = 0,
    val failed: Int = 0,
    val currentTitle: String = ""
)

/**
 * 跨平台离线快照引擎（参考 Pixiv-Shaft v4.9.9）：
 * - 支持插画、多页漫画与动图（Ugoira）元数据的本地持久化快照
 * - 维护内存快速索引 `snapshotIds: StateFlow<Set<Long>>`，瀑布流卡片与浏览记录 O(1) 展示「离线快照」角标
 * - 支持从收藏夹批量生成离线快照，并支持随时暂停、继续与取消
 */
object PtiloSnapshotStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val rootDir: File by lazy {
        val dataRoot = if (System.getProperty("os.name").startsWith("Mac", ignoreCase = true)) {
            File(org.ptilo.core.domain.defaultPlatformFileSystem().defaultConfigDir())
        } else {
            File(System.getProperty("user.home"), ".ptilo")
        }
        dataRoot.resolve("snapshots").also { it.mkdirs() }
    }

    private val _snapshotIds = MutableStateFlow<Set<Long>>(emptySet())
    val snapshotIds: StateFlow<Set<Long>> = _snapshotIds.asStateFlow()

    private val _records = MutableStateFlow<List<OfflineSnapshotRecord>>(emptyList())
    val records: StateFlow<List<OfflineSnapshotRecord>> = _records.asStateFlow()

    private val _batchProgress = MutableStateFlow(SnapshotBatchProgress())
    val batchProgress: StateFlow<SnapshotBatchProgress> = _batchProgress.asStateFlow()

    @Volatile
    private var pausedFlag = false
    private var batchJob: Job? = null

    init {
        reloadIndex()
    }

    fun reloadIndex() {
        val list = rootDir.listFiles()?.mapNotNull { dir ->
            val manifest = File(dir, "manifest.json")
            if (dir.isDirectory && manifest.exists()) {
                runCatching { json.decodeFromString(OfflineSnapshotRecord.serializer(), manifest.readText()) }.getOrNull()
            } else null
        }?.sortedByDescending { it.createdAt }.orEmpty()
        _records.value = list
        _snapshotIds.value = list.mapTo(HashSet()) { it.illustId }
    }

    fun hasSnapshot(illustId: Long): Boolean = illustId in _snapshotIds.value

    suspend fun createSnapshot(
        illust: IllustSummaryDto,
        pageUrls: List<String> = emptyList()
    ): Result<OfflineSnapshotRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(rootDir, illust.id.toString()).also { it.mkdirs() }
            val urls = pageUrls.ifEmpty { listOfNotNull(illust.previewUrl.takeIf { it.isNotBlank() }) }
            val savedPaths = mutableListOf<String>()
            urls.take(20).forEachIndexed { idx, url ->
                val ext = url.substringAfterLast('.', "jpg").substringBefore('?').take(5).ifBlank { "jpg" }
                val dest = File(dir, "page_$idx.$ext")
                if (!dest.exists()) {
                    val req = Request.Builder()
                        .url(url)
                        .header("Referer", "https://app-api.pixiv.net/")
                        .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.byteStream()?.use { input ->
                                dest.outputStream().buffered().use { input.copyTo(it) }
                            }
                        }
                    }
                }
                if (dest.exists()) savedPaths.add(dest.absolutePath)
            }
            val record = OfflineSnapshotRecord(
                illustId = illust.id,
                title = illust.title,
                authorId = illust.authorId,
                authorName = illust.authorName,
                pageCount = illust.pageCount,
                isUgoira = illust.isUgoira,
                tags = illust.tags,
                localCoverPath = savedPaths.firstOrNull().orEmpty(),
                localPagePaths = savedPaths,
                createdAt = System.currentTimeMillis()
            )
            File(dir, "manifest.json").writeText(json.encodeToString(OfflineSnapshotRecord.serializer(), record))
            reloadIndex()
            record
        }
    }

    fun deleteSnapshot(illustId: Long) {
        runCatching { File(rootDir, illustId.toString()).deleteRecursively() }
        reloadIndex()
    }

    fun startBatchFromBookmarks(items: List<IllustSummaryDto>) {
        batchJob?.cancel()
        pausedFlag = false
        val pending = items.filterNot { hasSnapshot(it.id) }
        if (pending.isEmpty()) {
            _batchProgress.value = SnapshotBatchProgress(running = false, total = items.size, completed = items.size)
            return
        }
        _batchProgress.value = SnapshotBatchProgress(running = true, paused = false, total = pending.size, completed = 0, failed = 0)
        batchJob = scope.launch {
            var completed = 0
            var failed = 0
            for (item in pending) {
                while (pausedFlag && isActive) {
                    delay(250L)
                }
                if (!isActive) break
                _batchProgress.value = _batchProgress.value.copy(currentTitle = item.title)
                val res = createSnapshot(item)
                if (res.isSuccess) completed++ else failed++
                _batchProgress.value = _batchProgress.value.copy(
                    completed = completed,
                    failed = failed
                )
            }
            _batchProgress.value = _batchProgress.value.copy(running = false, paused = false, currentTitle = "")
        }
    }

    fun pauseBatch() {
        pausedFlag = true
        _batchProgress.value = _batchProgress.value.copy(paused = true)
    }

    fun resumeBatch() {
        pausedFlag = false
        _batchProgress.value = _batchProgress.value.copy(paused = false)
    }

    fun cancelBatch() {
        pausedFlag = false
        batchJob?.cancel()
        batchJob = null
        _batchProgress.value = SnapshotBatchProgress()
    }
}
