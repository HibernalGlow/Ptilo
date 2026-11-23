package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.pfp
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

    /** 网络原图的实时下载进度（0..1）；null 表示总长度未知，用于不确定进度动画。 */
    private val loadProgress = mutableStateMapOf<String, Float?>()

    fun progressOf(url: String): Float? = loadProgress[url]

    internal fun cacheFilePath(url: String): String {
        val fs = defaultPlatformFileSystem()
        val dir = fs.ensureDirectory(fs.joinPath(fs.defaultConfigDir(), "image_cache"))
        return fs.joinPath(dir, stableKey(url))
    }

    /** 同步读取内存缓存，命中时 Composable 首帧直接渲染，不经过 Loading 状态。 */
    fun peek(url: String): ImageBitmap? = if (url.isBlank()) null else memory[url]

    /** This path never falls through to the CDN. */
    suspend fun loadCached(url: String): ImageBitmap? {
        if (url.isBlank()) return null
        mapMutex.withLock { memory[url] }?.let { return it }
        val path = cacheFilePath(url)
        val fs = defaultPlatformFileSystem()
        val cached = if (fs.exists(path) && fs.fileSize(path) > 0L) {
            runCatching { decodePtiloImageBitmap(fs.readBytes(path)) }.getOrNull()
        } else null
        if (cached != null) putMemory(url, cached)
        return cached
    }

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
                        if (url.startsWith("file://")) {
                            val localPath = url.removePrefix("file://")
                            if (fs.exists(localPath) && fs.fileSize(localPath) > 0L) {
                                val bmp = runCatching { decodePtiloImageBitmap(fs.readBytes(localPath)) }.getOrNull()
                                if (bmp != null) {
                                    putMemory(url, bmp)
                                    return@async bmp
                                }
                            }
                            return@async null
                        }
                        val diskPath = cacheFilePath(url)
                        if (fs.exists(diskPath) && fs.fileSize(diskPath) > 0L) {
                            runCatching { decodePtiloImageBitmap(fs.readBytes(diskPath)) }
                                .getOrNull()
                                ?.also { putMemory(url, it); return@async it }
                        }
                        val bytes = fetchPtiloImageBytes(url, settings) { downloaded, total ->
                            loadProgress[url] = if (total > 0L) {
                                (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                        } ?: return@async null
                        // 下载完成即移除进度；解码阶段若仍未就绪，UI 会回落到不确定进度动画。
                        loadProgress.remove(url)
                        val bmp = decodePtiloImageBitmap(bytes) ?: return@async null
                        runCatching { fs.writeBytes(diskPath, bytes) }
                        putMemory(url, bmp)
                        bmp
                    } finally {
                        loadProgress.remove(url)
                        mapMutex.withLock { inFlight.remove(requestKey) }
                    }
                }
            }
        }
        return deferred.await()
    }

    internal suspend fun putMemory(url: String, bmp: ImageBitmap) {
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
    backgroundColor: Color? = null,
    showProgress: Boolean = false,
    onImageDisplayed: (@Composable () -> Unit)? = null
) {
    if (LocalInspectionMode.current) {
        val tones = listOf(colorScheme.primaryContainer, colorScheme.secondaryContainer, colorScheme.tertiaryContainer)
        Box(modifier.background(backgroundColor ?: tones[(url.hashCode() and Int.MAX_VALUE) % tones.size]))
        return
    }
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

    LaunchedEffect(placeholderUrl, networkSettings) {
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
                if (showProgress) {
                    PtiloImageLoadingProgress(url = url)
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
                onImageDisplayed?.invoke()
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
        org.nsh07.pomodoro.ui.quickreview.FollowingImageBadge(url, Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

/**
 * 原图加载浮层：有 Content-Length 时显示确定进度与百分比，否则显示不确定进度动画。
 * 仅在查看大图等需要明确原图加载状态的场景启用。
 */
@Composable
private fun PtiloImageLoadingProgress(url: String) {
    val progress = PtiloDesktopImageCache.progressOf(url)
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.58f),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (progress != null) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(44.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.28f),
                    strokeWidth = 4.dp
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = typography.labelMedium,
                    color = Color.White
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.28f),
                    strokeWidth = 4.dp
                )
            }
            Text(
                text = "加载原图中",
                style = typography.labelSmall,
                color = Color.White.copy(alpha = 0.86f)
            )
        }
    }
}

val LocalPtiloOpenArtist = staticCompositionLocalOf<((Long, String) -> Unit)?> { null }

/**
 * 精致的画师/用户头像组件（支持详情页与瀑布流卡片小头像）：
 * - 默认自动接入 `ExpressiveShapeProvider` 的 `AVATAR` 有机轮廓角色（花朵/四叶草/八叶草/九瓣曲奇/柔星爆），
 *   关闭 `shapeApplyAvatars` 时自动回退为 `CircleShape`；
 * - 命中 `PtiloDesktopImageCache` 时首帧直接展示，无闪烁；
 * - 无头像 URL 或加载失败时优雅回退为首字母徽标或默认头像图标，不渲染"重试"按钮。
 */
@Composable
fun PtiloAuthorAvatar(
    avatarUrl: String,
    authorName: String,
    settings: PtiloSettings = PtiloSettings(),
    size: Dp = 22.dp,
    shape: Shape? = null,
    borderColor: Color? = null,
    modifier: Modifier = Modifier,
    groupKey: String = "author_avatar",
    shapeIndex: Int? = null
) {
    val provider = LocalExpressiveShapeProvider.current
    val resolvedIndex = shapeIndex ?: ((authorName.hashCode() and 0x7FFFFFFF) % 32)
    val effectiveShape = shape ?: if (provider.settings.shapeApplyAvatars) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.AVATAR,
            groupKey = groupKey,
            index = resolvedIndex
        )
    } else {
        CircleShape
    }

    val networkSettings = settings.imageNetworkSettings()
    val initialCached = remember(avatarUrl) { PtiloDesktopImageCache.peek(avatarUrl) }
    var bitmap by remember(avatarUrl, networkSettings) { mutableStateOf(initialCached) }

    LaunchedEffect(avatarUrl, networkSettings) {
        if (bitmap == null && avatarUrl.isNotBlank()) {
            bitmap = PtiloDesktopImageCache.load(avatarUrl, settings)
        }
    }

    val effectiveBorderColor = borderColor ?: colorScheme.outlineVariant.copy(alpha = 0.45f)
    Surface(
        shape = effectiveShape,
        color = colorScheme.primaryContainer,
        border = BorderStroke(0.75.dp, effectiveBorderColor),
        modifier = modifier.size(size).clip(effectiveShape)
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = authorName.ifBlank { null },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val initial = authorName.trim().firstOrNull()?.uppercaseChar()
                if (initial != null) {
                    Text(
                        text = initial.toString(),
                        style = typography.labelSmall.copy(
                            fontSize = (size.value * 0.46f).coerceIn(9f, 15f).sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = (size.value * 0.55f).sp
                        ),
                        color = colorScheme.onPrimaryContainer,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.pfp),
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(size * 0.58f)
                    )
                }
            }
        }
    }
}
