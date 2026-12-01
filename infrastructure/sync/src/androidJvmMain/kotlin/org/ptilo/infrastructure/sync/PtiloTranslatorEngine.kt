/*
 * Cross-platform Translation Engine for Ptilo CMP
 * - GoogleWebTranslator: directly ported from CeuiLiSA/Pixiv-Shaft (GoogleWebTranslator.kt, commit 81294d9, GPL-3.0)
 * - OpenAiCompatTranslator: supports OpenAI / DeepSeek / Gemini / Ollama for text, bilingual novel & multimodal manga page translation
 */
package org.ptilo.infrastructure.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TranslateEngineType
import org.ptilo.mediaai.comic.MangaPageTranslatePipeline
import org.ptilo.mediaai.comic.PageTranslationResult
import org.ptilo.mediaai.core.comic.MangaBubbleTranslation
import org.ptilo.mediaai.core.image.MediaImageBuffer
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.models.UpscaleModel
import org.ptilo.mediaai.runtime.onnx.ComicTextDetectorRunner
import org.ptilo.mediaai.runtime.onnx.MangaOcrRunner
import org.ptilo.mediaai.runtime.onnx.OpusMtSessionCache
import org.ptilo.mediaai.vision.MattingTask
import org.ptilo.mediaai.vision.RifeInterpolateTask
import org.ptilo.mediaai.vision.UpscaleTask
import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

typealias MangaBubbleTranslation = org.ptilo.mediaai.core.comic.MangaBubbleTranslation

/**
 * 跨平台统一翻译引擎：
 * 1. 默认提供免密钥 `GoogleWebTranslator`（直接复用 Shaft v4.9.9 的 POST 批处理与逐条回退逻辑），开箱即用。
 * 2. 支持 OpenAI 兼容接口（可配置自定义 BaseURL / Model / API Key），用于高质量小说全文双语翻译与多模态漫画页面直接识图翻译。
 */
class PtiloTranslatorEngine(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val googleEndpoint = "https://translate.googleapis.com/translate_a/single"

    suspend fun translateText(
        text: String,
        settings: PtiloSettings,
        apiKey: String = "",
        modelBaseDir: File? = null
    ): Result<String> = runCatching {
        if (text.isBlank()) return@runCatching text
        val targetLang = settings.translateTargetLang.ifBlank { "zh-CN" }
        when (settings.translateEngine) {
            TranslateEngineType.LOCAL_OPUS_MT -> {
                val baseDir = modelBaseDir ?: throw IllegalStateException("未配置端侧模型目录，无法加载 Opus-MT")
                withContext(Dispatchers.Default) {
                    OpusMtSessionCache.getOrLoad(baseDir).translate(text)
                }
            }
            TranslateEngineType.LOCAL_INDEX_TRANSLATE -> {
                callLocalIndexTranslateText(
                    baseUrl = resolveLocalIndexBaseUrl(settings.aiTranslateBaseUrl),
                    model = resolveLocalIndexModel(settings.aiTranslateModel),
                    apiKey = apiKey,
                    prompt = "请将以下文本翻译为${targetLangLabel(targetLang)}，直接输出翻译结果，不要进行任何解释。\n\n$text"
                )
            }
            TranslateEngineType.OPENAI_COMPAT -> {
                if (apiKey.isNotBlank()) {
                    callOpenAiText(
                        baseUrl = settings.aiTranslateBaseUrl,
                        model = settings.aiTranslateModel,
                        apiKey = apiKey,
                        prompt = "请将以下日文/外文内容准确自然地翻译为 $targetLang，保留原有分段与语气，仅输出译文：\n\n$text"
                    )
                } else {
                    callGoogleWebSingle(text, targetLang)
                }
            }
            TranslateEngineType.GOOGLE_WEB -> callGoogleWebSingle(text, targetLang)
        }
    }

    /**
     * 批量翻译（用于详情页、弹幕、小说段落双语对照与漫画气泡批量翻译）。
     */
    suspend fun translateParagraphs(
        paragraphs: List<String>,
        settings: PtiloSettings,
        apiKey: String = "",
        modelBaseDir: File? = null,
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            if (paragraphs.isEmpty()) return@runCatching emptyList()
            val results = MutableList(paragraphs.size) { "" }
            val targetLang = settings.translateTargetLang.ifBlank { "zh-CN" }

            if (settings.translateEngine == TranslateEngineType.LOCAL_OPUS_MT) {
                val baseDir = modelBaseDir ?: throw IllegalStateException("未配置端侧模型目录，无法加载 Opus-MT")
                val runner = withContext(Dispatchers.Default) { OpusMtSessionCache.getOrLoad(baseDir) }
                paragraphs.forEachIndexed { idx, text ->
                    coroutineContext.ensureActive()
                    results[idx] = if (text.isBlank()) "" else withContext(Dispatchers.Default) { runner.translate(text) }
                    onProgress?.invoke(idx + 1, paragraphs.size)
                }
                return@runCatching results
            }

            var idx = 0
            while (idx < paragraphs.size) {
                coroutineContext.ensureActive()
                val batch = mutableListOf<Pair<Int, String>>()
                var chars = 0
                while (idx < paragraphs.size && batch.size < 12 && (chars + paragraphs[idx].length <= 2800 || batch.isEmpty())) {
                    val text = paragraphs[idx]
                    if (text.isNotBlank()) {
                        batch.add(idx to text)
                        chars += text.length
                    }
                    idx++
                }
                if (batch.isNotEmpty()) {
                    val joined = batch.joinToString("\n") { it.second.replace('\n', ' ') }
                    val translatedBatch = when (settings.translateEngine) {
                        TranslateEngineType.LOCAL_INDEX_TRANSLATE -> callLocalIndexTranslateText(
                            baseUrl = resolveLocalIndexBaseUrl(settings.aiTranslateBaseUrl),
                            model = resolveLocalIndexModel(settings.aiTranslateModel),
                            apiKey = apiKey,
                            prompt = "请逐行将以下 ${batch.size} 段文本翻译为${targetLangLabel(targetLang)}，严格保持恰好 ${batch.size} 行一一对应，直接输出翻译结果，不要添加编号或任何解释：\n\n$joined"
                        )
                        TranslateEngineType.OPENAI_COMPAT -> runCatching {
                            if (apiKey.isNotBlank()) {
                                callOpenAiText(
                                    baseUrl = settings.aiTranslateBaseUrl,
                                    model = settings.aiTranslateModel,
                                    apiKey = apiKey,
                                    prompt = "请逐行将以下 ${batch.size} 段小说文本翻译为 $targetLang，严格保持恰好 ${batch.size} 行一一对应，不要添加编号或额外说明：\n\n$joined"
                                )
                            } else {
                                callGoogleWebSingle(joined, targetLang)
                            }
                        }.getOrNull()
                        TranslateEngineType.GOOGLE_WEB -> runCatching { callGoogleWebSingle(joined, targetLang) }.getOrNull()
                        TranslateEngineType.LOCAL_OPUS_MT -> null
                    }

                    val lines = translatedBatch?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() }
                    if (lines != null && lines.size == batch.size) {
                        batch.forEachIndexed { j, (origIdx, _) -> results[origIdx] = lines[j] }
                    } else if (settings.translateEngine == TranslateEngineType.LOCAL_INDEX_TRANSLATE) {
                        val localUrl = resolveLocalIndexBaseUrl(settings.aiTranslateBaseUrl)
                        val localModel = resolveLocalIndexModel(settings.aiTranslateModel)
                        for ((origIdx, origText) in batch) {
                            coroutineContext.ensureActive()
                            results[origIdx] = callLocalIndexTranslateText(
                                baseUrl = localUrl,
                                model = localModel,
                                apiKey = apiKey,
                                prompt = "请将以下文本翻译为${targetLangLabel(targetLang)}，直接输出翻译结果，不要进行任何解释。\n\n$origText"
                            )
                        }
                    } else {
                        for ((origIdx, origText) in batch) {
                            coroutineContext.ensureActive()
                            results[origIdx] = runCatching { callGoogleWebSingle(origText, targetLang) }.getOrDefault(origText)
                        }
                    }
                }
                onProgress?.invoke(idx, paragraphs.size)
            }
            results
        }
    }

    /**
     * 漫画页面翻译（跨平台 CMP 方案）：
     * - 当配置了 OpenAI 兼容多模态 API Key（如 GPT-4o / Gemini / Qwen-VL）时，直接上传漫画图片字节，
     *   一次性完成气泡 OCR 识别与翻译，返回结构化气泡对照列表，无需 Android 端 ONNX 模型。
     * - 未配置 AI Key 时，降级返回提示并允许用户手动输入/粘贴气泡日文走免密钥 Google Web 翻译。
     */
    suspend fun translateMangaImage(
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        settings: PtiloSettings,
        apiKey: String
    ): Result<List<MangaBubbleTranslation>> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) {
                "漫画识图翻译需要配置 OpenAI 兼容多模态 API Key（如 GPT-4o-mini / Gemini / Qwen-VL），可在「设置 → 翻译与 AI」中填写"
            }
            val targetLang = settings.translateTargetLang.ifBlank { "zh-CN" }
            val b64 = Base64.getEncoder().encodeToString(imageBytes)
            val dataUrl = "data:$mimeType;base64,$b64"
            val endpoint = "${settings.aiTranslateBaseUrl.trim().trimEnd('/')}/chat/completions"

            val bodyObj = buildJsonObject {
                put("model", settings.aiTranslateModel.ifBlank { "gpt-4o-mini" })
                put("temperature", 0.2)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", "text")
                                put(
                                    "text",
                                    "请按漫画阅读顺序（从右到左、从上到下）识别图片中的所有日文/外文对话气泡与拟声词，并翻译为 $targetLang。严格按每行一条「原文 ||| 译文」的格式输出，不要输出其他解释。"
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
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .post(bodyObj.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("漫画翻译 API HTTP ${resp.code}: ${raw.take(160)}")
                val root = json.parseToJsonElement(raw).jsonObject
                val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content.orEmpty()

                content.lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, line ->
                        val parts = line.split("|||", limit = 2)
                        if (parts.size == 2) {
                            MangaBubbleTranslation(idx + 1, parts[0].trim(), parts[1].trim())
                        } else {
                            MangaBubbleTranslation(idx + 1, "", line)
                        }
                    }
            }
        }
    }

    private suspend fun callGoogleWebSingle(text: String, targetLang: String): String = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("client", "gtx")
            .add("sl", "auto")
            .add("tl", targetLang)
            .add("dt", "t")
            .add("q", text)
            .build()
        val req = Request.Builder()
            .url(googleEndpoint)
            .header("User-Agent", "Mozilla/5.0")
            .post(form)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("Google 翻译返回 HTTP ${resp.code}")
            val root = json.parseToJsonElement(body).jsonArray
            val sentences = root.firstOrNull() as? JsonArray ?: return@use text
            buildString {
                for (el in sentences) {
                    val seg = (el as? JsonArray)?.firstOrNull()?.jsonPrimitive?.content
                    if (seg != null) append(seg)
                }
            }.ifBlank { text }
        }
    }

    private suspend fun callOpenAiText(
        baseUrl: String,
        model: String,
        apiKey: String,
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        val endpoint = "${baseUrl.trim().trimEnd('/')}/chat/completions"
        val payload = buildJsonObject {
            put("model", model.ifBlank { "gpt-4o-mini" })
            put("temperature", 0.3)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }.toString()
        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("AI 翻译返回 HTTP ${resp.code}: ${raw.take(160)}")
            val root = json.parseToJsonElement(raw).jsonObject
            root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content?.trim()
                ?: throw IOException("AI 翻译未返回有效文本")
        }
    }

    /**
     * 调用 MediaAI 视觉引擎执行动漫超分（Real-ESRGAN / Real-CUGAN）
     */
    suspend fun performUpscale(
        inputFile: File,
        outputFile: File,
        model: UpscaleModel = UpscaleModel.REAL_ESRGAN,
        modelDir: File,
        binDir: File? = null,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<File> {
        val task = UpscaleTask(
            id = "upscale_${System.currentTimeMillis()}",
            inputFile = inputFile,
            outputFile = outputFile,
            model = model,
            modelDir = modelDir,
            binDir = binDir
        )
        return task.execute(onProgress)
    }

    /**
     * 调用 MediaAI 视觉引擎执行发丝级背景去除（U2NetP / ISNet-Anime）
     */
    suspend fun performMatting(
        inputFile: File,
        outputFile: File,
        model: RembgModel = RembgModel.U2NETP,
        modelDir: File,
        binDir: File? = null,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<File> {
        val task = MattingTask(
            id = "matting_${System.currentTimeMillis()}",
            inputFile = inputFile,
            outputFile = outputFile,
            model = model,
            modelDir = modelDir,
            binDir = binDir
        )
        return task.execute(onProgress)
    }

    /**
     * 调用 MediaAI 视觉引擎执行 Ugoira 动图补帧（RIFE v4.6）
     */
    suspend fun performRife(
        framesDir: File,
        outputFramesDir: File,
        multiplier: Int = 2,
        model: RifeModel = RifeModel.RIFE_V4_6,
        modelDir: File,
        binDir: File? = null,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<File> {
        val task = RifeInterpolateTask(
            id = "rife_${System.currentTimeMillis()}",
            framesDir = framesDir,
            outputFramesDir = outputFramesDir,
            multiplier = multiplier,
            model = model,
            modelDir = modelDir,
            binDir = binDir
        )
        return task.execute(onProgress)
    }

    /**
     * 调用 MediaAI 漫画流水线执行全自动离线/云端翻译与排版嵌字
     */
    private suspend fun callLocalIndexTranslateText(
        baseUrl: String,
        model: String,
        apiKey: String,
        prompt: String
    ): String = withContext(Dispatchers.IO) {
        val endpoint = "${baseUrl.trim().trimEnd('/')}/chat/completions"
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.0)
            put("chat_template_kwargs", buildJsonObject { put("enable_thinking", false) })
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }.toString()
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody(jsonMediaType))
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${apiKey.trim()}")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("本地 Index-Translate 服务返回 HTTP ${resp.code}: ${raw.take(160)}")
            val root = json.parseToJsonElement(raw).jsonObject
            val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content?.trim()
                ?: throw IOException("本地 Index-Translate 服务未返回有效文本")
            content.replace(Regex("<think>[\\s\\S]*?</think>"), "").trim()
        }
    }

    suspend fun translateMangaPageWithMediaAI(
        image: MediaImageBuffer,
        ctdRunner: ComicTextDetectorRunner,
        ocrRunner: MangaOcrRunner? = null,
        settings: PtiloSettings,
        apiKey: String = "",
        modelBaseDir: File? = null,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<PageTranslationResult> {
        return MangaPageTranslatePipeline.translatePage(
            image = image,
            ctdRunner = ctdRunner,
            ocrRunner = ocrRunner,
            translateBatch = { texts ->
                translateParagraphs(texts, settings, apiKey, modelBaseDir).getOrThrow()
            },
            onProgress = onProgress
        )
    }

    companion object {
        const val DEFAULT_LOCAL_INDEX_BASE_URL = "http://localhost:8080/v1"
        const val DEFAULT_LOCAL_INDEX_MODEL = "Index-Translate-2B"

        fun resolveLocalIndexBaseUrl(configured: String): String {
            val trimmed = configured.trim()
            return if (trimmed.isBlank() || trimmed.contains("api.openai.com")) {
                DEFAULT_LOCAL_INDEX_BASE_URL
            } else {
                trimmed
            }
        }

        fun resolveLocalIndexModel(configured: String): String {
            val trimmed = configured.trim()
            return if (trimmed.isBlank() || trimmed == "gpt-4o-mini") {
                DEFAULT_LOCAL_INDEX_MODEL
            } else {
                trimmed
            }
        }

        private fun targetLangLabel(code: String): String = when (code.lowercase()) {
            "zh-cn", "zh", "zh-hans" -> "简体中文"
            "zh-tw", "zh-hk", "zh-hant" -> "繁体中文"
            "en", "en-us", "en-gb" -> "英语"
            "ja", "jp" -> "日语"
            "ko" -> "韩语"
            else -> code
        }
    }
}

