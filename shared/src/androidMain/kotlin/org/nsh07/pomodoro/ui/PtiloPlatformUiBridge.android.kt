package org.nsh07.pomodoro.ui

import android.graphics.BitmapFactory
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory

private var androidCachedSettings: PtiloImageNetworkSettings? = null
private var androidCachedClient: OkHttpClient? = null

actual suspend fun fetchPtiloImageBytes(
    url: String,
    settings: PtiloSettings,
    onProgress: ((Long, Long) -> Unit)?
): ByteArray? = withContext(Dispatchers.IO) {
    val networkSettings = settings.imageNetworkSettings()
    val client = synchronized(PtiloOAuthCallbackBus) {
        if (androidCachedClient == null || androidCachedSettings != networkSettings) {
            androidCachedClient = PixivNetworkFactory.createImageClient(settings)
            androidCachedSettings = networkSettings
        }
        androidCachedClient!!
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
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()

@Composable
actual fun rememberPtiloBrandBitmap(
    pxSize: Int,
    primaryRgb: Int?,
    tertiaryRgb: Int?,
    starRgb: Int?
): ImageBitmap? = null

actual val ptiloNeedsMacTrafficLightInset: Boolean = false

actual fun openPtiloLocalDirectory(path: String): Boolean {
    val context = org.ptilo.core.domain.AndroidPlatformPaths.appContext ?: return false
    val dir = java.io.File(path)
    if (!dir.exists()) dir.mkdirs()

    return runCatching {
        val relPath = when {
            path.contains("Pictures", ignoreCase = true) -> {
                val sub = path.substringAfter("Pictures", "").trimStart('/', '\\')
                "primary:Pictures" + if (sub.isNotEmpty()) "%2F$sub" else ""
            }
            path.contains("Download", ignoreCase = true) -> {
                val sub = path.substringAfter("Download", "").trimStart('/', '\\')
                "primary:Download" + if (sub.isNotEmpty()) "%2F$sub" else ""
            }
            else -> null
        }

        val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q && relPath != null) {
            android.net.Uri.parse("content://com.android.externalstorage.documents/document/$relPath")
        } else {
            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            if (uri == android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI) {
                setDataAndType(uri, "image/*")
            } else {
                setDataAndType(uri, "vnd.android.document/directory")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrElse {
        runCatching {
            val fallback = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "*/*")
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
            true
        }.getOrDefault(false)
    }
}

actual fun pickPtiloTextFile(
    title: String,
    extensionFilter: String?
): Pair<String, ByteArray>? {
    val backupDir = org.ptilo.core.domain.AndroidPlatformPaths.publicDownloadsDir?.let {
        java.io.File(it, "Backup")
    } ?: return null
    if (!backupDir.isDirectory) return null
    val target = backupDir.listFiles()
        ?.filter { f -> extensionFilter == null || f.name.endsWith(extensionFilter, ignoreCase = true) }
        ?.maxByOrNull { it.lastModified() } ?: return null
    return target.name to target.readBytes()
}

actual fun savePtiloTextFile(
    title: String,
    defaultFileName: String,
    content: String
): Result<String>? {
    val baseDir = org.ptilo.core.domain.AndroidPlatformPaths.publicDownloadsDir?.let {
        java.io.File(it, "Backup")
    } ?: org.ptilo.core.domain.AndroidPlatformPaths.appContext?.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)
    ?: return null

    return runCatching {
        baseDir.mkdirs()
        val target = java.io.File(baseDir, defaultFileName)
        target.writeText(content, Charsets.UTF_8)
        org.ptilo.core.domain.AndroidPlatformPaths.notifyMediaScan(target.absolutePath, "application/json")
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
    if (!LocalWorkspaceActive.current || !enabled) return

    if (predictiveEnabled) {
        PredictiveBackHandler(enabled = true) { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    val isEdgeLeft = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT
                    onProgress(backEvent.progress, isEdgeLeft)
                }
                onBack()
            } catch (e: CancellationException) {
                onCancel()
                throw e
            }
        }
    } else {
        BackHandler(enabled = true) {
            onBack()
        }
    }
}
