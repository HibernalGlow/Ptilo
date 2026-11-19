package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory
import java.io.File
import java.security.MessageDigest
import java.util.Collections

object PtiloDesktopImageCache {
    private const val MAX_MEM = 160
    private val memory: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_MEM, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > MAX_MEM
        }
    )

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

    suspend fun load(url: String, settings: PtiloSettings): ImageBitmap? {
        if (url.isBlank()) return null
        memory[url]?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(diskDir, sha256(url))
            if (file.exists() && file.length() > 0L) {
                runCatching {
                    SkiaImage.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
                }.getOrNull()?.also {
                    memory[url] = it
                    return@withContext it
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
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}

private sealed interface ImgState {
    data object Loading : ImgState
    data class Ready(val bitmap: ImageBitmap) : ImgState
    data object Failed : ImgState
}

@Composable
fun PtiloAsyncImage(
    url: String,
    settings: PtiloSettings,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    var retry by remember { mutableIntStateOf(0) }
    var state by remember(url, retry) { mutableStateOf<ImgState>(ImgState.Loading) }

    LaunchedEffect(url, retry) {
        if (url.isBlank()) {
            state = ImgState.Failed
            return@LaunchedEffect
        }
        state = ImgState.Loading
        val bmp = PtiloDesktopImageCache.load(url, settings)
        state = if (bmp != null) ImgState.Ready(bmp) else ImgState.Failed
    }

    val alpha by animateFloatAsState(
        targetValue = if (state is ImgState.Ready) 1f else 0f,
        animationSpec = motionScheme.defaultEffectsSpec()
    )

    Box(
        modifier = modifier.background(colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        when (val s = state) {
            is ImgState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            is ImgState.Ready -> Image(
                bitmap = s.bitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }
            )
            is ImgState.Failed -> TextButton(onClick = { retry++ }) {
                Text("重试", style = typography.labelSmall)
            }
        }
    }
}
