package org.ptilo.mediaai.runtime.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.ptilo.mediaai.core.comic.MangaBubbleTranslation
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

class VlmPageTranslator(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun translateMangaPage(
        imageBytes: ByteArray,
        config: CloudTranslatorConfig,
        mimeType: String = "image/jpeg"
    ): Result<List<MangaBubbleTranslation>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.apiKey.isNotBlank()) { "API key is required for multimodal translation" }
            val b64 = Base64.getEncoder().encodeToString(imageBytes)
            val dataUrl = "data:$mimeType;base64,$b64"
            val endpoint = "${config.baseUrl.trim().trimEnd('/')}/chat/completions"

            val body = buildJsonObject {
                put("model", config.model.ifBlank { "gpt-4o-mini" })
                put("temperature", 0.2)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", "text")
                                put(
                                    "text",
                                    "按漫画阅读顺序识别图中气泡与对白，并翻译为 ${config.targetLang}。严格按「原文 ||| 译文」格式每行一条输出，不要输出其他文字。"
                                )
                            })
                            add(buildJsonObject {
                                put("type", "image_url")
                                put("image_url", buildJsonObject { put("url", dataUrl) })
                            })
                        })
                    })
                })
            }.toString()

            val req = Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer ${config.apiKey.trim()}")
                .post(body.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("VLM request failed HTTP ${resp.code}")
                val raw = resp.body?.string() ?: throw IOException("Empty response")
                val root = json.parseToJsonElement(raw).jsonObject
                val text = root["choices"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.content ?: ""

                val list = mutableListOf<MangaBubbleTranslation>()
                text.lines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.isNotBlank() && trimmed.contains("|||")) {
                        val parts = trimmed.split("|||", limit = 2)
                        list.add(
                            MangaBubbleTranslation(
                                index = idx,
                                original = parts[0].trim(),
                                translated = parts.getOrNull(1)?.trim() ?: ""
                            )
                        )
                    }
                }
                list
            }
        }
    }
}
