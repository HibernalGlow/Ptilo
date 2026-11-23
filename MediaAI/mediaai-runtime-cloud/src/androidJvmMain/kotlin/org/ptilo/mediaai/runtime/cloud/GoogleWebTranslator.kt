package org.ptilo.mediaai.runtime.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class GoogleWebTranslator(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val endpoint = "https://translate.googleapis.com/translate_a/single"

    suspend fun translateSingle(text: String, targetLang: String = "zh-CN"): String = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext text
        val form = FormBody.Builder()
            .add("client", "gtx")
            .add("sl", "auto")
            .add("tl", targetLang)
            .add("dt", "t")
            .add("q", text)
            .build()

        val req = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            .post(form)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Google translate HTTP ${resp.code}")
            val raw = resp.body?.string() ?: throw IOException("Empty body")
            val root = json.parseToJsonElement(raw).jsonArray
            val sentences = root[0].jsonArray
            buildString {
                for (s in sentences) {
                    val part = s.jsonArray[0].jsonPrimitive.content
                    append(part)
                }
            }
        }
    }

    suspend fun translateBatch(
        paragraphs: List<String>,
        targetLang: String = "zh-CN",
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ): List<String> = withContext(Dispatchers.IO) {
        if (paragraphs.isEmpty()) return@withContext emptyList()
        val results = MutableList(paragraphs.size) { "" }

        var idx = 0
        while (idx < paragraphs.size) {
            coroutineContext.ensureActive()
            val batch = mutableListOf<Pair<Int, String>>()
            var chars = 0
            while (idx < paragraphs.size && batch.size < 10 && (chars + paragraphs[idx].length <= 2500 || batch.isEmpty())) {
                val t = paragraphs[idx]
                if (t.isNotBlank()) {
                    batch.add(idx to t)
                    chars += t.length
                }
                idx++
            }
            if (batch.isNotEmpty()) {
                val joined = batch.joinToString("\n") { it.second.replace('\n', ' ') }
                val translated = runCatching { translateSingle(joined, targetLang) }.getOrNull()
                val lines = translated?.split("\n")?.map { it.trim() }
                if (lines != null && lines.size == batch.size) {
                    batch.forEachIndexed { j, (origIdx, _) -> results[origIdx] = lines[j] }
                } else {
                    for ((origIdx, origText) in batch) {
                        coroutineContext.ensureActive()
                        results[origIdx] = runCatching { translateSingle(origText, targetLang) }.getOrDefault(origText)
                    }
                }
            }
            onProgress?.invoke(idx, paragraphs.size)
        }
        results
    }
}
