package org.nsh07.pomodoro.ui

import android.graphics.BitmapFactory
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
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

@Volatile
private var androidCachedSig = ""

@Volatile
private var androidCachedClient: OkHttpClient? = null

actual suspend fun fetchPtiloImageBytes(url: String, settings: PtiloSettings): ByteArray? = withContext(Dispatchers.IO) {
    val sig = "${settings.directConnect}|${settings.useSecureDns}|${settings.imageHostMode}|" +
        "${settings.customImageHost}|${settings.desktopProxyType}|${settings.desktopProxyHost}|" +
        "${settings.desktopProxyPort}|${settings.allowInsecureNoSniImageTls}"
    val client = if (androidCachedClient == null || androidCachedSig != sig) {
        synchronized(PtiloOAuthCallbackBus) {
            if (androidCachedClient == null || androidCachedSig != sig) {
                androidCachedClient = PixivNetworkFactory.createImageClient(settings)
                androidCachedSig = sig
            }
            androidCachedClient!!
        }
    } else androidCachedClient!!

    runCatching {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()?.takeIf { it.isNotEmpty() }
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

actual fun openPtiloLocalDirectory(path: String): Boolean = false

actual fun pickPtiloTextFile(
    title: String,
    extensionFilter: String?
): Pair<String, ByteArray>? = null

actual fun savePtiloTextFile(
    title: String,
    defaultFileName: String,
    content: String
): Result<String>? = null

@Composable
actual fun PtiloPlatformBackHandler(
    enabled: Boolean,
    predictiveEnabled: Boolean,
    onProgress: (progress: Float, isEdgeLeft: Boolean) -> Unit,
    onCancel: () -> Unit,
    onBack: () -> Unit
) {
    if (!enabled) return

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
