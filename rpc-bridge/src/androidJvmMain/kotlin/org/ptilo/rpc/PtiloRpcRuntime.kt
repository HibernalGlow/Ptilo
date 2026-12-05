package org.ptilo.rpc

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.domain.currentTimeMillis
import java.util.concurrent.TimeUnit

@Serializable
data class PtiloRpcEvent(
    val type: String,
    val timestampMs: Long = currentTimeMillis(),
    val payload: JsonObject = buildJsonObject {}
)

class PtiloRpcEventBus {
    private val _events = MutableSharedFlow<PtiloRpcEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<PtiloRpcEvent> = _events.asSharedFlow()

    fun emit(type: String, payload: JsonObject = buildJsonObject {}) {
        _events.tryEmit(PtiloRpcEvent(type = type, payload = payload))
    }
}

data class ImageProxyResult(
    val contentType: String,
    val bytes: ByteArray
)

fun interface ImageProxyFetcher {
    fun fetch(url: String): ImageProxyResult?
}

class OkHttpPixivImageProxyFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) : ImageProxyFetcher {
    override fun fetch(url: String): ImageProxyResult? {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        val request = Request.Builder()
            .url(url)
            .header("Referer", "https://www.pixiv.net/")
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body.bytes()
            val contentType = response.header("Content-Type") ?: "image/jpeg"
            return ImageProxyResult(contentType = contentType, bytes = body)
        }
    }
}

class PtiloRpcRuntime(
    val auth: AuthUseCases,
    val pixiv: PixivUseCases,
    val download: DownloadAndTaskUseCases,
    val settings: SettingsUseCases,
    val eventBus: PtiloRpcEventBus = PtiloRpcEventBus(),
    val imageProxyFetcher: ImageProxyFetcher = OkHttpPixivImageProxyFetcher(),
    val platformLabel: String = "jvm"
)
