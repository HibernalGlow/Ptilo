package org.nsh07.pomodoro.ui

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem

/**
 * 原图加载任务优先级：
 * - CRITICAL: 当前正在查看的页面或详情页焦点图（最高优先级，允许抢占低优先级后台预加载）；
 * - HIGH: 查看器相邻下一张图片（高优先级预加载）；
 * - LOW: 后续第 2、3 张图片（后台低优先级预加载）；
 * - IDLE: 处于等待队列或超出当前预加载窗口。
 */
enum class ImageTaskPriority(val rank: Int) {
    CRITICAL(100),
    HIGH(75),
    LOW(25),
    IDLE(0)
}

/**
 * 单页原图资源状态
 */
sealed interface PageOriginalImageStatus {
    data object Idle : PageOriginalImageStatus
    data class Loading(val progress: Float?) : PageOriginalImageStatus
    data class Success(val bitmap: ImageBitmap, val fromCache: Boolean) : PageOriginalImageStatus
    data class Failed(val error: String?) : PageOriginalImageStatus
}

/**
 * 单页完整图片资源，统一维护 imageId、缩略图与原图状态
 */
data class ArtworkPageResource(
    val illustId: Long,
    val pageIndex: Int,
    val imageId: String = "${illustId}_p$pageIndex",
    val thumbnailUrl: String,
    val originalUrl: String? = null,
    val originalStatus: PageOriginalImageStatus = PageOriginalImageStatus.Idle
)

/**
 * 作品完整图片序列，确保总页数与顺序稳定不丢失
 */
data class ArtworkImageSequence(
    val illustId: Long,
    val pageCount: Int,
    val pages: List<ArtworkPageResource>,
    val detailLoaded: Boolean = false
)

/**
 * 作品图片资源与下载调度中枢（详情页与查看器统一下载、预加载与缓存治理）：
 * 1. 序列稳定：以作品声明的实际 pageCount 构建固定长度列表，不因原图未下载而丢失后续图片；
 * 2. 状态统一：以稳定的 imageId ("${illustId}_p$pageIndex") 跟踪每页缩略图与原图升级状态；
 * 3. 任务共享：详情页与查看器共享同一 imageId 的下载任务，不重复请求或重复解码；
 * 4. 优先级预加载：当前图片 CRITICAL，下一张 HIGH，后续两张 LOW，支持动态提级与抢占调度；
 * 5. 安全释放：关闭查看器仅释放查看器相关租约，不误杀详情页仍在使用的主图下载。
 */
object PtiloArtworkImageManager {
    private const val MAX_CONCURRENT_DOWNLOADS = 2
    private const val MAX_CACHED_SEQUENCES = 20

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    // illustId -> StateFlow
    private val sequences = LinkedHashMap<Long, MutableStateFlow<ArtworkImageSequence>>(MAX_CACHED_SEQUENCES, 0.75f, true)

    // illustId -> detail Job
    private val detailJobs = mutableMapOf<Long, Job>()

    // imageId -> (subscriberId -> priority)
    private val taskSubscriptions = mutableMapOf<String, MutableMap<String, ImageTaskPriority>>()

    // imageId -> running download Job
    private val activeDownloadJobs = mutableMapOf<String, Job>()

    // imageId -> target Priority
    private val waitingQueue = mutableMapOf<String, ImageTaskPriority>()

    // imageId -> Settings used for download
    private val taskSettings = mutableMapOf<String, PtiloSettings>()

    private var runningDownloads = 0

    fun getOrCreateSequenceFlow(
        illust: IllustSummaryDto,
        initialUrls: List<String> = emptyList()
    ): StateFlow<ArtworkImageSequence> {
        val totalCount = maxOf(illust.pageCount, illust.pageUrls.size, initialUrls.size, 1)
        synchronized(sequences) {
            val existing = sequences[illust.id]
            if (existing != null) {
                val curr = existing.value
                if (curr.pageCount < totalCount || (initialUrls.isNotEmpty() && !curr.detailLoaded)) {
                    val mergedPages = (0 until totalCount).map { i ->
                        val old = curr.pages.getOrNull(i)
                        val orig = initialUrls.getOrNull(i)?.takeIf { isOriginalUrl(it) } ?: old?.originalUrl
                        val thumb = initialUrls.getOrNull(i)?.takeIf { !isOriginalUrl(it) }
                            ?: old?.thumbnailUrl
                            ?: illust.pageUrls.getOrNull(i)
                            ?: illust.previewUrl
                        ArtworkPageResource(
                            illustId = illust.id,
                            pageIndex = i,
                            imageId = "${illust.id}_p$i",
                            thumbnailUrl = thumb,
                            originalUrl = orig,
                            originalStatus = old?.originalStatus ?: PageOriginalImageStatus.Idle
                        )
                    }
                    existing.value = curr.copy(
                        pageCount = totalCount,
                        pages = mergedPages,
                        detailLoaded = curr.detailLoaded || initialUrls.any { isOriginalUrl(it) }
                    )
                }
                return existing.asStateFlow()
            }

            val pages = (0 until totalCount).map { i ->
                val orig = initialUrls.getOrNull(i)?.takeIf { isOriginalUrl(it) }
                    ?: illust.pageUrls.getOrNull(i)?.takeIf { isOriginalUrl(it) }
                val thumb = initialUrls.getOrNull(i)?.takeIf { !isOriginalUrl(it) }
                    ?: illust.pageUrls.getOrNull(i)?.takeIf { !isOriginalUrl(it) }
                    ?: illust.previewUrl
                val status = if (orig != null) {
                    val cached = PtiloDesktopImageCache.peek(orig)
                    if (cached != null) PageOriginalImageStatus.Success(cached, fromCache = true)
                    else PageOriginalImageStatus.Idle
                } else {
                    PageOriginalImageStatus.Idle
                }
                ArtworkPageResource(
                    illustId = illust.id,
                    pageIndex = i,
                    imageId = "${illust.id}_p$i",
                    thumbnailUrl = thumb,
                    originalUrl = orig,
                    originalStatus = status
                )
            }

            val flow = MutableStateFlow(
                ArtworkImageSequence(
                    illustId = illust.id,
                    pageCount = totalCount,
                    pages = pages,
                    detailLoaded = initialUrls.any { isOriginalUrl(it) }
                )
            )
            sequences[illust.id] = flow
            if (sequences.size > MAX_CACHED_SEQUENCES) {
                val eldest = sequences.keys.firstOrNull()
                if (eldest != null) sequences.remove(eldest)
            }
            return flow.asStateFlow()
        }
    }

    private fun isOriginalUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return url.contains("img-original", ignoreCase = true) ||
            (url.contains("_p") && url.endsWith(".png", ignoreCase = true)) ||
            url.contains("original", ignoreCase = true)
    }

    fun updateDetail(
        illustId: Long,
        originalUrls: List<String>,
        previewUrls: List<String> = emptyList()
    ) {
        val flow = synchronized(sequences) { sequences[illustId] } ?: return
        val current = flow.value
        val totalCount = maxOf(current.pageCount, originalUrls.size, previewUrls.size, 1)

        val updatedPages = (0 until totalCount).map { i ->
            val existing = current.pages.getOrNull(i)
            val origUrl = originalUrls.getOrNull(i)?.takeIf(String::isNotBlank)
                ?: existing?.originalUrl
            val thumbUrl = previewUrls.getOrNull(i)?.takeIf(String::isNotBlank)
                ?: existing?.thumbnailUrl?.takeIf(String::isNotBlank)
                ?: current.pages.firstOrNull()?.thumbnailUrl
                ?: ""

            val status = when {
                existing?.originalStatus is PageOriginalImageStatus.Success -> existing.originalStatus
                origUrl != null -> {
                    val peeked = PtiloDesktopImageCache.peek(origUrl)
                    if (peeked != null) PageOriginalImageStatus.Success(peeked, fromCache = true)
                    else existing?.originalStatus ?: PageOriginalImageStatus.Idle
                }
                else -> existing?.originalStatus ?: PageOriginalImageStatus.Idle
            }

            ArtworkPageResource(
                illustId = illustId,
                pageIndex = i,
                imageId = "${illustId}_p$i",
                thumbnailUrl = thumbUrl,
                originalUrl = origUrl,
                originalStatus = status
            )
        }

        flow.value = ArtworkImageSequence(
            illustId = illustId,
            pageCount = totalCount,
            pages = updatedPages,
            detailLoaded = true
        )

        scope.launch {
            mutex.withLock {
                for (page in updatedPages) {
                    val subs = taskSubscriptions[page.imageId]
                    if (!subs.isNullOrEmpty() && page.originalStatus !is PageOriginalImageStatus.Success) {
                        val maxPriority = subs.values.maxByOrNull { it.rank } ?: ImageTaskPriority.IDLE
                        if (maxPriority != ImageTaskPriority.IDLE && page.originalUrl != null) {
                            waitingQueue[page.imageId] = maxPriority
                        }
                    }
                }
                dispatchLocked()
            }
        }
    }

    fun ensureDetailLoaded(illustId: Long, pixivUseCases: PixivUseCases, parentScope: CoroutineScope? = null) {
        val flow = synchronized(sequences) { sequences[illustId] }
        if (flow?.value?.detailLoaded == true) return

        synchronized(detailJobs) {
            if (detailJobs[illustId]?.isActive == true) return
            val job = (parentScope ?: scope).launch {
                try {
                    val res = pixivUseCases.getIllustrationDetail(illustId)
                    if (res.ok && res.data != null) {
                        val detail = res.data!!
                        updateDetail(illustId, detail.pageUrls, detail.summary.pageUrls)
                    }
                } catch (_: Exception) {
                } finally {
                    synchronized(detailJobs) { detailJobs.remove(illustId) }
                }
            }
            detailJobs[illustId] = job
        }
    }

    fun updateViewerFocus(illustId: Long, currentPage: Int, settings: PtiloSettings) {
        scope.launch {
            mutex.withLock {
                val flow = synchronized(sequences) { sequences[illustId] } ?: return@withLock
                val seq = flow.value
                val pageCount = seq.pageCount

                val window = buildMap {
                    put(currentPage, ImageTaskPriority.CRITICAL)
                    if (currentPage + 1 < pageCount) put(currentPage + 1, ImageTaskPriority.HIGH)
                    if (currentPage + 2 < pageCount) put(currentPage + 2, ImageTaskPriority.LOW)
                    if (currentPage + 3 < pageCount) put(currentPage + 3, ImageTaskPriority.LOW)
                }

                for (p in 0 until pageCount) {
                    val imageId = "${illustId}_p$p"
                    val subs = taskSubscriptions[imageId] ?: continue
                    if (p !in window) {
                        subs.remove("viewer_$illustId")
                        if (subs.isEmpty()) {
                            taskSubscriptions.remove(imageId)
                            waitingQueue.remove(imageId)
                            val activeJob = activeDownloadJobs[imageId]
                            if (activeJob?.isActive == true && seq.pages.getOrNull(p)?.originalStatus !is PageOriginalImageStatus.Success) {
                                activeJob.cancel()
                                activeDownloadJobs.remove(imageId)
                                runningDownloads = (runningDownloads - 1).coerceAtLeast(0)
                                updatePageStatus(illustId, p, PageOriginalImageStatus.Idle)
                            }
                        }
                    }
                }

                for ((p, priority) in window) {
                    val imageId = "${illustId}_p$p"
                    val subs = taskSubscriptions.getOrPut(imageId) { mutableMapOf() }
                    subs["viewer_$illustId"] = priority
                    taskSettings[imageId] = settings

                    val pageRes = seq.pages.getOrNull(p)
                    if (pageRes != null && pageRes.originalStatus !is PageOriginalImageStatus.Success) {
                        if (pageRes.originalUrl != null) {
                            val mem = PtiloDesktopImageCache.peek(pageRes.originalUrl)
                            if (mem != null) {
                                updatePageStatus(illustId, p, PageOriginalImageStatus.Success(mem, fromCache = true))
                            } else {
                                waitingQueue[imageId] = priority
                            }
                        }
                    }
                }

                dispatchLocked()
            }
        }
    }

    fun attachDetail(illustId: Long, pageIndex: Int, settings: PtiloSettings) {
        scope.launch {
            mutex.withLock {
                val imageId = "${illustId}_p$pageIndex"
                val subs = taskSubscriptions.getOrPut(imageId) { mutableMapOf() }
                subs["detail_$illustId"] = ImageTaskPriority.HIGH
                taskSettings[imageId] = settings

                val seq = synchronized(sequences) { sequences[illustId]?.value }
                val pageRes = seq?.pages?.getOrNull(pageIndex)
                if (pageRes != null && pageRes.originalStatus !is PageOriginalImageStatus.Success && pageRes.originalUrl != null) {
                    val mem = PtiloDesktopImageCache.peek(pageRes.originalUrl)
                    if (mem != null) {
                        updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Success(mem, fromCache = true))
                    } else {
                        waitingQueue[imageId] = ImageTaskPriority.HIGH
                        dispatchLocked()
                    }
                }
            }
        }
    }

    fun detachDetail(illustId: Long) {
        scope.launch {
            mutex.withLock {
                val toRemove = mutableListOf<String>()
                for ((imageId, subs) in taskSubscriptions) {
                    if (imageId.startsWith("${illustId}_")) {
                        subs.remove("detail_$illustId")
                        if (subs.isEmpty()) toRemove.add(imageId)
                    }
                }
                for (id in toRemove) {
                    taskSubscriptions.remove(id)
                    waitingQueue.remove(id)
                }
                dispatchLocked()
            }
        }
    }

    fun detachViewer(illustId: Long) {
        scope.launch {
            mutex.withLock {
                val toRemove = mutableListOf<String>()
                for ((imageId, subs) in taskSubscriptions) {
                    if (imageId.startsWith("${illustId}_")) {
                        subs.remove("viewer_$illustId")
                        if (subs.isEmpty()) toRemove.add(imageId)
                    }
                }
                for (id in toRemove) {
                    taskSubscriptions.remove(id)
                    waitingQueue.remove(id)
                    val active = activeDownloadJobs.remove(id)
                    if (active?.isActive == true) {
                        active.cancel()
                        runningDownloads = (runningDownloads - 1).coerceAtLeast(0)
                    }
                }
                dispatchLocked()
            }
        }
    }

    fun retryOriginal(illustId: Long, pageIndex: Int, settings: PtiloSettings) {
        scope.launch {
            mutex.withLock {
                val imageId = "${illustId}_p$pageIndex"
                val pageRes = synchronized(sequences) { sequences[illustId]?.value?.pages?.getOrNull(pageIndex) } ?: return@withLock
                if (pageRes.originalUrl == null) return@withLock

                val subs = taskSubscriptions.getOrPut(imageId) { mutableMapOf() }
                subs["retry_$illustId"] = ImageTaskPriority.CRITICAL
                taskSettings[imageId] = settings
                waitingQueue[imageId] = ImageTaskPriority.CRITICAL
                dispatchLocked()
            }
        }
    }

    private fun dispatchLocked() {
        val highestWaiting = waitingQueue.entries.maxByOrNull { it.value.rank }
        if (highestWaiting != null && highestWaiting.value == ImageTaskPriority.CRITICAL && runningDownloads >= MAX_CONCURRENT_DOWNLOADS) {
            val preemptCandidate = activeDownloadJobs.entries.firstOrNull { (id, _) ->
                val priority = taskSubscriptions[id]?.values?.maxByOrNull { it.rank } ?: ImageTaskPriority.IDLE
                priority == ImageTaskPriority.LOW || priority == ImageTaskPriority.IDLE
            }
            if (preemptCandidate != null) {
                preemptCandidate.value.cancel()
                activeDownloadJobs.remove(preemptCandidate.key)
                runningDownloads = (runningDownloads - 1).coerceAtLeast(0)
                waitingQueue[preemptCandidate.key] = ImageTaskPriority.LOW
            }
        }

        while (runningDownloads < MAX_CONCURRENT_DOWNLOADS && waitingQueue.isNotEmpty()) {
            val nextEntry = waitingQueue.entries.maxByOrNull { it.value.rank } ?: break
            val imageId = nextEntry.key
            waitingQueue.remove(imageId)

            val parsed = parseImageId(imageId) ?: continue
            val illustId = parsed.first
            val pageIndex = parsed.second
            val seq = synchronized(sequences) { sequences[illustId]?.value } ?: continue
            val page = seq.pages.getOrNull(pageIndex) ?: continue
            val url = page.originalUrl ?: continue
            val settings = taskSettings[imageId] ?: PtiloSettings()

            startDownloadTask(illustId, pageIndex, imageId, url, settings)
        }
    }

    private fun parseImageId(imageId: String): Pair<Long, Int>? {
        val parts = imageId.split("_p")
        if (parts.size != 2) return null
        val id = parts[0].toLongOrNull() ?: return null
        val page = parts[1].toIntOrNull() ?: return null
        return id to page
    }

    private fun startDownloadTask(
        illustId: Long,
        pageIndex: Int,
        imageId: String,
        url: String,
        settings: PtiloSettings
    ) {
        runningDownloads++
        val job = scope.launch {
            try {
                updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Loading(null))
                val diskCached = PtiloDesktopImageCache.loadCached(url)
                if (diskCached != null) {
                    updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Success(diskCached, fromCache = true))
                    return@launch
                }

                val bytes = fetchPtiloImageBytes(url, settings) { downloaded, total ->
                    val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
                    updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Loading(progress))
                }

                if (bytes == null || bytes.isEmpty()) {
                    updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Failed("下载原图失败"))
                    return@launch
                }

                val bmp = decodePtiloImageBitmap(bytes)
                if (bmp == null) {
                    updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Failed("原图解码失败"))
                    return@launch
                }

                runCatching {
                    val fs = defaultPlatformFileSystem()
                    val diskPath = PtiloDesktopImageCache.cacheFilePath(url)
                    fs.writeBytes(diskPath, bytes)
                }
                PtiloDesktopImageCache.putMemory(url, bmp)

                updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Success(bmp, fromCache = false))
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                updatePageStatus(illustId, pageIndex, PageOriginalImageStatus.Failed(e.message ?: "加载原图失败"))
            } finally {
                mutex.withLock {
                    activeDownloadJobs.remove(imageId)
                    runningDownloads = (runningDownloads - 1).coerceAtLeast(0)
                    dispatchLocked()
                }
            }
        }
        activeDownloadJobs[imageId] = job
    }

    private fun updatePageStatus(illustId: Long, pageIndex: Int, status: PageOriginalImageStatus) {
        val flow = synchronized(sequences) { sequences[illustId] } ?: return
        val current = flow.value
        val pages = current.pages.toMutableList()
        val existing = pages.getOrNull(pageIndex) ?: return
        if (existing.originalStatus == status) return
        pages[pageIndex] = existing.copy(originalStatus = status)
        flow.value = current.copy(pages = pages)
    }

    // For testing verification
    internal fun getSequenceSnapshot(illustId: Long): ArtworkImageSequence? =
        synchronized(sequences) { sequences[illustId]?.value }

    internal fun getActiveSubscriptionCount(imageId: String): Int =
        taskSubscriptions[imageId]?.size ?: 0
}
