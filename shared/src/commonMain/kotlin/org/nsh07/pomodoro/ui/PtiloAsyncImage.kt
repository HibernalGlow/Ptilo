package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem

/**
 * 跨平台高性能图片加载与缓存引擎（Android & Desktop 共用）：
 * - 网络请求严格走独立的 Shaft 图片 CDN 通道（`fetchPtiloImageBytes` -> `PixivNetworkFactory.createImageClient`）；
 * - 图片解码由平台原生完成（Android 保留 `BitmapFactory`，Desktop 使用 Skia）；
 * - 360 张内存 LRU + 磁盘缓存 + In-flight 请求去重 + `prefetch()` 批量预热。
 */
object PtiloDesktopImageCache {
    private const val MAX_MEM = 360
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mapMutex = Mutex()
    private val memory = LinkedHashMap<String, ImageBitmap>(MAX_MEM, 0.75f, true)
    private val inFlight = mutableMapOf<Pair<String, PtiloImageNetworkSettings>, Deferred<ImageBitmap?>>()

    private fun cacheFilePath(url: String): String {
        val fs = defaultPlatformFileSystem()
        val dir = fs.ensureDirectory(fs.joinPath(fs.defaultConfigDir(), "image_cache"))
        return fs.joinPath(dir, stableKey(url))
    }

    /** 同步读取内存缓存，命中时 Composable 首帧直接渲染，不经过 Loading 状态。 */
    fun peek(url: String): ImageBitmap? = if (url.isBlank()) null else memory[url]

    /** 后台并行预加载首屏缩略图，加快榜单与分页首屏呈现。 */
    fun prefetch(urls: List<String>, settings: PtiloSettings, maxCount: Int = 16) {
        urls.asSequence()
            .filter { it.isNotBlank() && memory[it] == null }
            .distinct()
            .take(maxCount)
            .forEach { url ->
                scope.launch { load(url, settings) }
            }
    }

    suspend fun load(url: String, settings: PtiloSettings): ImageBitmap? {
        if (url.isBlank()) return null
        mapMutex.withLock { memory[url] }?.let { return it }

        val requestKey = url to settings.imageNetworkSettings()
        val deferred = mapMutex.withLock {
            inFlight.getOrPut(requestKey) {
                scope.async {
                    try {
                        val fs = defaultPlatformFileSystem()
                        val diskPath = cacheFilePath(url)
                        if (fs.exists(diskPath) && fs.fileSize(diskPath) > 0L) {
                            runCatching { decodePtiloImageBitmap(fs.readBytes(diskPath)) }
                                .getOrNull()
                                ?.also { putMemory(url, it); return@async it }
                        }
                        val bytes = fetchPtiloImageBytes(url, settings) ?: return@async null
                        val bmp = decodePtiloImageBitmap(bytes) ?: return@async null
                        runCatching { fs.writeBytes(diskPath, bytes) }
                        putMemory(url, bmp)
                        bmp
                    } finally {
                        mapMutex.withLock { inFlight.remove(requestKey) }
                    }
                }
            }
        }
        return deferred.await()
    }

    private suspend fun putMemory(url: String, bmp: ImageBitmap) {
        mapMutex.withLock {
            memory[url] = bmp
            if (memory.size > MAX_MEM) {
                val eldest = memory.keys.firstOrNull()
                if (eldest != null) memory.remove(eldest)
            }
        }
    }

    private fun stableKey(url: String): String {
        var h1 = 0x811c9dc5L
        var h2 = 0x1000193L
        for (ch in url) {
            h1 = (h1 xor ch.code.toLong()) * 0x01000193L
            h2 = (h2 * 31L) + ch.code.toLong()
        }
        return "${h1.toULong().toString(16)}_${h2.toULong().toString(16)}.img"
    }
}

private sealed interface ImgState {
    data object Loading : ImgState
    data class Ready(val bitmap: ImageBitmap, val fromCache: Boolean) : ImgState
    data object Failed : ImgState
}

@Composable
fun PtiloAsyncImage(
    url: String,
    settings: PtiloSettings = PtiloSettings(),
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderUrl: String? = null,
    backgroundColor: Color? = null
) {
    var retry by remember { mutableIntStateOf(0) }
    val networkSettings = settings.imageNetworkSettings()
    val initialCached = remember(url) { PtiloDesktopImageCache.peek(url) }
    var state by remember(url, retry, networkSettings) {
        mutableStateOf<ImgState>(
            if (initialCached != null && retry == 0) ImgState.Ready(initialCached, fromCache = true)
            else ImgState.Loading
        )
    }

    // 缩略图占位：大图解码完成前始终保留网格里的低清缩略图，避免出现灰块空窗。
    var placeholder by remember(placeholderUrl) {
        mutableStateOf(placeholderUrl?.let { PtiloDesktopImageCache.peek(it) })
    }

    LaunchedEffect(placeholderUrl) {
        if (placeholder == null && !placeholderUrl.isNullOrBlank()) {
            placeholder = PtiloDesktopImageCache.load(placeholderUrl, settings)
        }
    }

    LaunchedEffect(url, retry, networkSettings) {
        if (state is ImgState.Ready) return@LaunchedEffect
        if (url.isBlank()) {
            state = ImgState.Failed
            return@LaunchedEffect
        }
        val bmp = PtiloDesktopImageCache.load(url, settings)
        state = if (bmp != null) ImgState.Ready(bmp, fromCache = false) else ImgState.Failed
    }

    val ready = state as? ImgState.Ready
    val alpha by animateFloatAsState(
        targetValue = if (ready != null) 1f else 0f,
        animationSpec = motionScheme.fastEffectsSpec()
    )

    Box(
        modifier = modifier.background(backgroundColor ?: colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        when (val s = state) {
            is ImgState.Loading -> {
                placeholder?.let {
                    Image(
                        bitmap = it,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            is ImgState.Ready -> {
                // 大图就绪后交叉淡入，缩略图同步淡出，视觉上无缝衔接。
                if (!s.fromCache && alpha < 1f) {
                    placeholder?.let {
                        Image(
                            bitmap = it,
                            contentDescription = null,
                            contentScale = contentScale,
                            modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = 1f - alpha }
                        )
                    }
                }
                Image(
                    bitmap = s.bitmap,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        this.alpha = if (s.fromCache) 1f else alpha
                    }
                )
            }
            is ImgState.Failed -> {
                placeholder?.let {
                    Image(
                        bitmap = it,
                        contentDescription = contentDescription,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                TextButton(onClick = { retry++ }) {
                    Text("重试", style = typography.labelSmall)
                }
            }
        }
    }
}
