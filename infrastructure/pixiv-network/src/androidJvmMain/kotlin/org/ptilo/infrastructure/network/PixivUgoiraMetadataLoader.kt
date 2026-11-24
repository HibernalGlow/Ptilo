package org.ptilo.infrastructure.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.UgoiraMetadata
import java.io.IOException

/**
 * Pixiv 动图（Ugoira）双通道元数据解析器：
 * 1. 优先通道：Pixiv App API (v1/ugoira/metadata)，带 Bearer Token 与自动刷新。
 * 2. 容灾通道：Pixiv Web Ajax API (/ajax/illust/{id}/ugoira_meta)，免 OAuth 鉴权，支持未登录与直连降级。
 */
object PixivUgoiraMetadataLoader {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetch(
        settings: PtiloSettings,
        illustId: Long,
        getAppJson: (suspend (String) -> JsonObject)? = null
    ): UgoiraMetadata = withContext(Dispatchers.IO) {
        // 1. 优先走 App API
        val appResult = runCatching {
            val root = if (getAppJson != null) {
                getAppJson("https://app-api.pixiv.net/v1/ugoira/metadata?illust_id=$illustId")
            } else {
                fetchAppApiRaw(settings, illustId)
            }
            parseAppApiMetadata(root)
        }.getOrNull()

        if (appResult != null && appResult.frames.isNotEmpty() && appResult.zipUrl.isNotBlank()) {
            return@withContext appResult
        }

        // 2. 容灾回退走 Web Ajax
        fetchWebAjaxMetadata(settings, illustId)
    }

    private fun parseAppApiMetadata(root: JsonObject): UgoiraMetadata {
        val meta = root["ugoira_metadata"]?.jsonObject
            ?: throw IOException("Ugoira metadata node not found")
        val zipUrls = meta["zip_urls"]?.jsonObject
        val zipUrl = zipUrls?.get("medium")?.jsonPrimitive?.content
            ?: zipUrls?.get("original")?.jsonPrimitive?.content
            ?: throw IOException("No ugoira zip url found")

        val framesArray = meta["frames"]?.jsonArray ?: JsonArray(emptyList())
        val frames = framesArray.mapNotNull { el ->
            val f = el.jsonObject
            val file = f["file"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val delay = f["delay"]?.jsonPrimitive?.intOrNull ?: 60
            UgoiraFrame(file = file, delay = delay)
        }
        if (frames.isEmpty()) throw IOException("Ugoira frames empty")
        return UgoiraMetadata(zipUrl = zipUrl, frames = frames)
    }

    private fun fetchAppApiRaw(settings: PtiloSettings, illustId: Long): JsonObject {
        val apiClient = PixivNetworkFactory.createApiClient(settings)
        val req = Request.Builder()
            .url("https://app-api.pixiv.net/v1/ugoira/metadata?illust_id=$illustId")
            .build()
        apiClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("App API HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun fetchWebAjaxMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata {
        val webClient = PixivNetworkFactory.createWebClient(settings)
        val req = Request.Builder()
            .url("https://www.pixiv.net/ajax/illust/$illustId/ugoira_meta")
            .header("Referer", "https://www.pixiv.net/artworks/$illustId")
            .build()

        webClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Web Ajax HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val data = root["body"]?.jsonObject ?: throw IOException("Web ugoira_meta body missing")

            val zipUrl = data["src"]?.jsonPrimitive?.content
                ?: data["originalSrc"]?.jsonPrimitive?.content
                ?: throw IOException("Web ugoira_meta zip url missing")

            val frames = (data["frames"]?.jsonArray ?: JsonArray(emptyList())).mapNotNull { el ->
                val f = el.jsonObject
                val file = f["file"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val delay = f["delay"]?.jsonPrimitive?.intOrNull ?: 60
                UgoiraFrame(file = file, delay = delay)
            }
            if (frames.isEmpty()) throw IOException("Web ugoira frames empty")
            return UgoiraMetadata(zipUrl = zipUrl, frames = frames)
        }
    }
}
