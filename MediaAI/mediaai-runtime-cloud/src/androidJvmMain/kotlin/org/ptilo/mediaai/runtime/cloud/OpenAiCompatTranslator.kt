package org.ptilo.mediaai.runtime.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class OpenAiCompatTranslator(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun translateText(
        text: String,
        config: CloudTranslatorConfig,
        customPrompt: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext text
        val endpoint = "${config.baseUrl.trim().trimEnd('/')}/chat/completions"
        val prompt = customPrompt
            ?: "请将以下内容准确流畅地翻译为 ${config.targetLang}，保留原有排版和专有名词，仅输出翻译结果：\n\n$text"

        val body = buildJsonObject {
            put("model", config.model.ifBlank { "gpt-4o-mini" })
            put("temperature", 0.3)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", "你是一名专业翻译专家。")
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }.toString()

        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${config.apiKey.trim()}")
            .post(body.toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("OpenAI HTTP ${resp.code}: ${resp.body?.string()}")
            val raw = resp.body?.string() ?: throw IOException("Empty response")
            val root = json.parseToJsonElement(raw).jsonObject
            val choices = root["choices"]?.jsonArray
                ?: throw IOException("No choices returned in response")
            val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
            message?.get("content")?.jsonPrimitive?.content ?: ""
        }
    }
}
