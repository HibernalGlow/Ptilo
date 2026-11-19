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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory
import java.io.File
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * 桌面端高性能图片加载与缓存引擎：
 * 1. 360 张内存 LRU + 磁盘缓存，提供 `peek()` 同步直出（切换 Tab 零闪烁、零等待）
 * 2. In-flight 请求去重（`ConcurrentHashMap<String, Deferred>`），避免滚动重组重复下载
 * 3. `prefetch()` 批量预热，列表拉回后立即并行预载首屏缩略图
 */
object PtiloDesktopImageCache {
    private const val MAX_MEM = 360
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val memory: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_MEM, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > MAX_MEM
        }
    )

    private val inFlight = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()

    private val diskDir: File by lazy {
        File(System.getProperty("user.home"), ".ptilo/image_cache").also { it.mkdirs() }
    }

    @Volatile
    private var cachedSig = ""

    @Volatile
    private var cachedClient: OkHttpClient? = null

    private fun clientFor(settings: PtiloSettings): OkHttpClient {
        val sig = "${settings.directConnect}|${settings.useSecureDns}|${settings.imageHostMode}|" +
            "${settings.customImageHost}|${settings.desktopProxyType}|${settings.desktopProxyHost}|" +
            "${settings.desktopProxyPort}|${settings.allowInsecureNoSniImageTls}"
        if (cachedClient == null || cachedSig != sig) {
            synchronized(this) {
                if (cachedClient == null || cachedSig != sig) {
                    cachedClient = PixivNetworkFactory.createImageClient(settings)
                    cachedSig = sig
                }
            }
        }
        return cachedClient!!
    }

    /** 同步读取内存缓存，命中时 Composable 首帧直接渲染，不经过 Loading 状态。 */
    fun peek(url: String): ImageBitmap? = if (url.isBlank()) null else memory[url]

    /** 后台并行预加载首屏缩略图，显著加快榜单与分页首屏呈现。 */
    fun prefetch(urls: List<String>, settings: PtiloSettings, maxCount: Int = 16) {
        urls.asSequence()
            .filter { it.isNotBlank() && memory[it] == null }
            .distinct()
            .take(maxCount)
            .forEach { url ->
                ioScope.launch { load(url, settings) }
            }
    }

    suspend fun load(url: String, settings: PtiloSettings): ImageBitmap? {
        if (url.isBlank()) return null
        memory[url]?.let { return it }

        val deferred = inFlight.computeIfAbsent(url) {
            ioScope.async {
                try {
                    val file = File(diskDir, sha256(url))
                    if (file.exists() && file.length() > 0L) {
                        runCatching {
                            SkiaImage.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
                        }.getOrNull()?.also {
                            memory[url] = it
                            return@async it
                        }
                    }
                    val req = Request.Builder().url(url).get().build()
                    runCatching {
                        clientFor(settings).newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use null
                            val bytes = resp.body?.bytes() ?: return@use null
                            if (bytes.isEmpty()) return@use null
                            val bmp = SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                            runCatching { file.writeBytes(bytes) }
                            memory[url] = bmp
                            bmp
                        }
                    }.getOrNull()
                } finally {
                    inFlight.remove(url)
                }
            }
        }
        return deferred.await()
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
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
    contentScale: ContentScale = ContentScale.Crop
) {
    var retry by remember { mutableIntStateOf(0) }
    val initialCached = remember(url) { PtiloDesktopImageCache.peek(url) }
    var state by remember(url, retry) {
        mutableStateOf<ImgState>(
            if (initialCached != null && retry == 0) ImgState.Ready(initialCached, fromCache = true)
            else ImgState.Loading
        )
    }

    LaunchedEffect(url, retry) {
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
        modifier = modifier.background(colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        when (val s = state) {
            is ImgState.Loading -> Unit
            is ImgState.Ready -> Image(
                bitmap = s.bitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    this.alpha = if (s.fromCache) 1f else alpha
                }
            )
            is ImgState.Failed -> TextButton(onClick = { retry++ }) {
                Text("重试", style = typography.labelSmall)
            }
        }
    }
}
