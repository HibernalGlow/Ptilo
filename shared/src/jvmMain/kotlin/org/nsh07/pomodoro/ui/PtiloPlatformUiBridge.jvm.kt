package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength
import org.jetbrains.skia.svg.SVGLengthUnit
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory

private var jvmCachedSettings: PtiloImageNetworkSettings? = null
private var jvmCachedClient: OkHttpClient? = null

actual suspend fun fetchPtiloImageBytes(
    url: String,
    settings: PtiloSettings,
    onProgress: ((Long, Long) -> Unit)?
): ByteArray? = withContext(Dispatchers.IO) {
    val networkSettings = settings.imageNetworkSettings()
    val client = synchronized(JvmPtiloSvgRenderer) {
        if (jvmCachedClient == null || jvmCachedSettings != networkSettings) {
            jvmCachedClient = PixivNetworkFactory.createImageClient(settings)
            jvmCachedSettings = networkSettings
        }
        jvmCachedClient!!
    }

    runCatching {
        val reqBuilder = Request.Builder().url(url).get()
        org.nsh07.pomodoro.ui.source.resolveMediaHeadersForUrl(url, settings).forEach { (k, v) ->
            reqBuilder.header(k, v)
        }
        val req = reqBuilder.build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body ?: return@use null
            val total = body.contentLength()
            body.byteStream().use { input ->
                val output = java.io.ByteArrayOutputStream(
                    if (total in 1L..(8L * 1024 * 1024)) total.toInt() else 32 * 1024
                )
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    onProgress?.invoke(downloaded, total)
                }
                output.toByteArray().takeIf { it.isNotEmpty() }
            }
        }
    }.getOrNull()
}

actual fun decodePtiloImageBitmap(bytes: ByteArray): ImageBitmap? = runCatching {
    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
}.getOrNull()

private object JvmPtiloSvgRenderer {
    private val rawSvg: String by lazy {
        JvmPtiloSvgRenderer::class.java.classLoader
            ?.getResourceAsStream("ptilo_icon.svg")
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
    }

    private fun Int.toHexRgb(): String = "#%06X".format(this and 0x00FFFFFF)

    fun render(pxSize: Int, primaryRgb: Int?, tertiaryRgb: Int?, starRgb: Int?): ImageBitmap? {
        if (rawSvg.isBlank()) return null
        val size = pxSize.coerceIn(32, 1024)
        var content = rawSvg
        if (primaryRgb != null) content = content.replace("#6B5CE7", primaryRgb.toHexRgb())
        if (tertiaryRgb != null) content = content.replace("#9A8CFF", tertiaryRgb.toHexRgb())
        if (starRgb != null) content = content.replace("#C8F0FF", starRgb.toHexRgb())

        return runCatching {
            val dom = SVGDOM(Data.makeFromBytes(content.toByteArray(Charsets.UTF_8)))
            dom.root?.apply {
                width = SVGLength(size.toFloat(), SVGLengthUnit.PX)
                height = SVGLength(size.toFloat(), SVGLengthUnit.PX)
            }
            val surface = Surface.makeRasterN32Premul(size, size)
            dom.render(surface.canvas)
            surface.makeImageSnapshot().toComposeImageBitmap()
        }.getOrNull()
    }
}

@Composable
actual fun rememberPtiloBrandBitmap(
    pxSize: Int,
    primaryRgb: Int?,
    tertiaryRgb: Int?,
    starRgb: Int?
): ImageBitmap? = remember(pxSize, primaryRgb, tertiaryRgb, starRgb) {
    JvmPtiloSvgRenderer.render(pxSize, primaryRgb, tertiaryRgb, starRgb)
}

@Composable
fun rememberPtiloWindowIconPainter(): Painter? {
    val bmp = remember { JvmPtiloSvgRenderer.render(pxSize = 256, primaryRgb = null, tertiaryRgb = null, starRgb = null) }
    return remember(bmp) { bmp?.let { BitmapPainter(it) } }
}

actual val ptiloNeedsMacTrafficLightInset: Boolean =
    System.getProperty("os.name").orEmpty().lowercase().contains("mac")

actual fun openPtiloLocalDirectory(path: String): Boolean = runCatching {
    val dir = java.io.File(path).also { it.mkdirs() }
    if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) {
        java.awt.Desktop.getDesktop().open(dir)
        true
    } else {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val command = when {
            os.contains("mac") -> arrayOf("open", dir.absolutePath)
            os.contains("win") -> arrayOf("explorer.exe", dir.absolutePath)
            else -> arrayOf("xdg-open", dir.absolutePath)
        }
        Runtime.getRuntime().exec(command)
        true
    }
}.getOrDefault(false)

actual fun pickPtiloTextFile(
    title: String,
    extensionFilter: String?
): Pair<String, ByteArray>? = runCatching {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.LOAD).apply {
        if (!extensionFilter.isNullOrBlank()) {
            setFilenameFilter { _, name -> name.lowercase().endsWith(extensionFilter.lowercase()) }
        }
        isVisible = true
    }
    val dir = dialog.directory
    val file = dialog.file
    if (dir != null && file != null) {
        val target = java.io.File(dir, file)
        target.name to target.readBytes()
    } else null
}.getOrNull()

actual fun savePtiloTextFile(
    title: String,
    defaultFileName: String,
    content: String
): Result<String>? {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, title, java.awt.FileDialog.SAVE).apply {
        file = defaultFileName
        isVisible = true
    }
    val dir = dialog.directory ?: return null
    val fileName = dialog.file ?: return null
    val target = java.io.File(dir, fileName)
    return runCatching {
        target.writeText(content, Charsets.UTF_8)
        target.absolutePath
    }
}

@Composable
actual fun PtiloPlatformBackHandler(
    enabled: Boolean,
    predictiveEnabled: Boolean,
    onProgress: (progress: Float, isEdgeLeft: Boolean) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    // Desktop has no system back gesture; navigation is handled by UI buttons and window events.
}
