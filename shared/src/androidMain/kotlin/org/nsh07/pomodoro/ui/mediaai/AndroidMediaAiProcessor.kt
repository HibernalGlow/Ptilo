package org.nsh07.pomodoro.ui.mediaai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.nsh07.pomodoro.ui.PtiloAiEnhanceType
import org.nsh07.pomodoro.ui.PtiloCutoutModel
import org.nsh07.pomodoro.ui.PtiloMangaTargetLang
import org.nsh07.pomodoro.ui.PtiloSrModel
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.sync.PtiloTranslatorEngine
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore
import org.ptilo.mediaai.core.image.SimpleMediaImageBuffer
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.UpscaleModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import org.ptilo.mediaai.runtime.cli.BinaryResolver
import org.ptilo.mediaai.runtime.onnx.MangaModelSessionManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class AndroidMediaAiProcessOutput(
    val bitmap: Bitmap,
    val summary: String
)

/**
 * Android 端 MediaAI 真实处理器（无本地假兜底）：
 * - 超分辨率与智能抠图严格调度端侧 NCNN 原生算子与已下载权重。
 * - 漫画汉化支持云端多模态 VLM 与本地 ONNX（CTD + Manga-OCR + 文本擦除 + 排版）双通道。
 */
class AndroidMediaAiProcessor(
    private val context: Context,
    private val settings: PtiloSettings,
    private val translatorEngine: PtiloTranslatorEngine = PtiloTranslatorEngine()
) {
    private val credStore = createDefaultSyncCredentialStore()

    suspend fun process(
        type: PtiloAiEnhanceType,
        src: Bitmap,
        scaleFactor: Int,
        srModel: PtiloSrModel,
        denoiseLevel: Int,
        cutoutModel: PtiloCutoutModel,
        targetLang: PtiloMangaTargetLang,
        onProgress: (phase: String, progress: Float) -> Unit
    ): AndroidMediaAiProcessOutput = when (type) {
        PtiloAiEnhanceType.SUPER_RESOLUTION -> processSuperResolution(
            src = src,
            srModel = srModel,
            onProgress = onProgress
        )
        PtiloAiEnhanceType.SMART_CUTOUT -> processSmartCutout(
            src = src,
            cutoutModel = cutoutModel,
            onProgress = onProgress
        )
        PtiloAiEnhanceType.MANGA_TRANSLATION -> processMangaTranslation(
            src = src,
            targetLang = targetLang,
            onProgress = onProgress
        )
    }

    private suspend fun processSuperResolution(
        src: Bitmap,
        srModel: PtiloSrModel,
        onProgress: (String, Float) -> Unit
    ): AndroidMediaAiProcessOutput = withContext(Dispatchers.IO) {
        onProgress("正在检查移动端超分模型与 NCNN 引擎...", 0.12f)
        val binDir = resolvePlatformMediaAiBinDir()
        val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
        val model = when (srModel) {
            PtiloSrModel.REAL_ESRGAN_ANIME, PtiloSrModel.REAL_ESRGAN_GENERAL -> UpscaleModel.REAL_ESRGAN
            else -> UpscaleModel.REAL_CUGAN
        }
        if (!ModelDownloadManager.isModelReady(modelBaseDir, model)) {
            throw IllegalStateException("缺少 ${model.displayName} 模型文件，请先点击下载模型")
        }
        val toolName = if (model == UpscaleModel.REAL_ESRGAN) "realsr" else "realcugan"
        val executable = BinaryResolver.resolveNcnnExecutable(binDir, toolName)
            ?: throw IllegalStateException("当前安装包未包含 ${model.executableName} 原生推理引擎，无法执行端侧超分")

        if (!executable.canExecute()) {
            throw IllegalStateException("原生推理引擎 ${executable.name} 不可执行")
        }

        onProgress("调用 ${model.displayName} 执行移动端 Vulkan 超分...", 0.30f)
        val tempDir = File(context.cacheDir, "ptilo_mediaai").apply { mkdirs() }
        val tempIn = File(tempDir, "sr_in_${System.currentTimeMillis()}.png")
        val tempOut = File(tempDir, "sr_out_${System.currentTimeMillis()}.png")
        try {
            FileOutputStream(tempIn).use { fos -> src.compress(Bitmap.CompressFormat.PNG, 100, fos) }
            val res = translatorEngine.performUpscale(
                inputFile = tempIn,
                outputFile = tempOut,
                model = model,
                modelDir = modelBaseDir,
                binDir = binDir,
                onProgress = { p ->
                    onProgress("${p.stage} ${(p.percentage * 100).toInt()}%", 0.30f + 0.65f * p.percentage)
                }
            )
            res.getOrThrow()
            val decoded = BitmapFactory.decodeFile(tempOut.absolutePath)
                ?: throw IllegalStateException("${model.displayName} 未输出有效图像文件")
            onProgress("神经超分完成！", 1.0f)
            AndroidMediaAiProcessOutput(
                bitmap = decoded,
                summary = "${model.displayName} 端侧超分完成 (${decoded.width}x${decoded.height})"
            )
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    private suspend fun processSmartCutout(
        src: Bitmap,
        cutoutModel: PtiloCutoutModel,
        onProgress: (String, Float) -> Unit
    ): AndroidMediaAiProcessOutput = withContext(Dispatchers.IO) {
        onProgress("正在检查移动端抠图模型与 NCNN 引擎...", 0.15f)
        val binDir = resolvePlatformMediaAiBinDir()
        val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
        val rembgModel = when (cutoutModel) {
            PtiloCutoutModel.U2NETP -> RembgModel.U2NETP
            PtiloCutoutModel.ISNET_ANIME -> RembgModel.ISNET_ANIME
        }
        if (!ModelDownloadManager.isModelReady(modelBaseDir, rembgModel)) {
            throw IllegalStateException("缺少 ${rembgModel.displayName} 模型文件，请先点击下载模型")
        }
        val executable = BinaryResolver.resolveNcnnExecutable(binDir, "rembg")
            ?: throw IllegalStateException("当前安装包未包含 librembg_ncnn.so 原生推理引擎，无法执行端侧抠图")

        if (!executable.canExecute()) {
            throw IllegalStateException("原生推理引擎 ${executable.name} 不可执行")
        }

        onProgress("调用 ${rembgModel.displayName} 执行发丝级前景抠图...", 0.35f)
        val tempDir = File(context.cacheDir, "ptilo_mediaai").apply { mkdirs() }
        val tempIn = File(tempDir, "cutout_in_${System.currentTimeMillis()}.png")
        val tempOut = File(tempDir, "cutout_out_${System.currentTimeMillis()}.png")
        try {
            FileOutputStream(tempIn).use { fos -> src.compress(Bitmap.CompressFormat.PNG, 100, fos) }
            val res = translatorEngine.performMatting(
                inputFile = tempIn,
                outputFile = tempOut,
                model = rembgModel,
                modelDir = modelBaseDir,
                binDir = binDir,
                onProgress = { p ->
                    onProgress("${p.stage} ${(p.percentage * 100).toInt()}%", 0.35f + 0.60f * p.percentage)
                }
            )
            res.getOrThrow()
            val decoded = BitmapFactory.decodeFile(tempOut.absolutePath)
                ?: throw IllegalStateException("${rembgModel.displayName} 未输出有效透明前景图")
            onProgress("智能抠图完成！", 1.0f)
            AndroidMediaAiProcessOutput(
                bitmap = decoded,
                summary = "${rembgModel.displayName} 端侧前景提取完成"
            )
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    private suspend fun processMangaTranslation(
        src: Bitmap,
        targetLang: PtiloMangaTargetLang,
        onProgress: (String, Float) -> Unit
    ): AndroidMediaAiProcessOutput = withContext(Dispatchers.IO) {
        val apiKey = credStore.load().aiTranslateApiKey
        val targetLangCode = when (targetLang) {
            PtiloMangaTargetLang.ZH_CN -> "zh-CN"
            PtiloMangaTargetLang.ZH_TW -> "zh-TW"
            PtiloMangaTargetLang.EN -> "en"
        }
        val scopedSettings = settings.copy(
            translation = settings.translation.copy(translateTargetLang = targetLangCode)
        )

        // 通道 1：已配置云端多模态 API Key 时走 VLM 识图翻译
        if (apiKey.isNotBlank()) {
            onProgress("正在编码图像并调用多模态 VLM 翻译...", 0.30f)
            val imageBytes = ByteArrayOutputStream().use { baos ->
                src.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                baos.toByteArray()
            }
            val bubbles = translatorEngine.translateMangaImage(
                imageBytes = imageBytes,
                mimeType = "image/jpeg",
                settings = scopedSettings,
                apiKey = apiKey
            ).getOrThrow()

            if (bubbles.isEmpty()) {
                throw IllegalStateException("未在当前画面中识别到可翻译的漫画气泡文本")
            }

            onProgress("正在排版回填译文气泡...", 0.85f)
            val out = src.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(out)
            val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(238, 255, 255, 255)
                style = Paint.Style.FILL
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(24, 24, 24)
                textSize = (src.width * 0.036f).coerceIn(20f, 44f)
                isFakeBoldText = true
            }
            val bw = src.width * 0.42f
            val bh = src.height * 0.13f
            bubbles.take(4).forEachIndexed { idx, bubble ->
                val bx = src.width * (0.06f + (idx % 2) * 0.46f)
                val by = src.height * (0.10f + (idx / 2) * 0.34f)
                canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 20f, 20f, bubblePaint)
                val label = bubble.translated.ifBlank { bubble.original }.take(18)
                canvas.drawText(label, bx + 16f, by + bh * 0.58f, textPaint)
            }
            onProgress("漫画汉化完成！", 1.0f)
            return@withContext AndroidMediaAiProcessOutput(
                bitmap = out,
                summary = "云端多模态汉化完成（共 ${bubbles.size} 个气泡）"
            )
        }

        // 通道 2：离线端侧 ONNX 管线（CTD 气泡检测 + Manga-OCR 日文识别 + 擦除 + 译文嵌字）
        val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
        val ctdReady = ModelDownloadManager.isModelReady(modelBaseDir, ComicTextDetectorModel.CTD_BASE)
        val ocrReady = ModelDownloadManager.isModelReady(modelBaseDir, MangaOcrModel.MANGA_OCR_BASE)
        if (!ctdReady || !ocrReady) {
            throw IllegalStateException("缺少离线漫画模型（CTD / Manga-OCR），请先下载模型或配置多模态 API Key")
        }

        onProgress("正在加载端侧 ONNX 漫画检测与 OCR 模型...", 0.15f)
        val vocabFile = File(ModelDownloadManager.getModelDir(modelBaseDir, MangaOcrModel.MANGA_OCR_BASE), "vocab.json")
        val vocab = Json { ignoreUnknownKeys = true }.decodeFromString<List<String>>(vocabFile.readText())

        val w = src.width
        val h = src.height
        val argbPixels = IntArray(w * h)
        src.getPixels(argbPixels, 0, w, 0, 0, w, h)
        val imageBuffer = SimpleMediaImageBuffer(w, h, argbPixels)

        val sessionManager = MangaModelSessionManager(modelBaseDir)
        try {
            val ctdRunner = sessionManager.ensureCtdLoaded()
            val ocrRunner = sessionManager.ensureOcrLoaded(vocab = vocab)
            val pageResult = translatorEngine.translateMangaPageWithMediaAI(
                image = imageBuffer,
                ctdRunner = ctdRunner,
                ocrRunner = ocrRunner,
                settings = scopedSettings,
                apiKey = apiKey,
                modelBaseDir = modelBaseDir,
                onProgress = { tp ->
                    onProgress(tp.stage, 0.20f + 0.72f * tp.percentage)
                }
            ).getOrThrow()

            if (pageResult.regions.isEmpty()) {
                throw IllegalStateException("未在当前画面中检测到漫画对话气泡")
            }

            onProgress("正在渲染擦除与译文嵌字...", 0.94f)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(pageResult.processedImage.getArgbPixels(), 0, w, 0, 0, w, h)
            val canvas = Canvas(out)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isFakeBoldText = true
            }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                isFakeBoldText = true
            }

            for (block in pageResult.renderBlocks) {
                val fg = if (block.isDarkBackground) AndroidColor.WHITE else AndroidColor.rgb(20, 20, 20)
                val bg = if (block.isDarkBackground) AndroidColor.rgb(20, 20, 20) else AndroidColor.WHITE
                textPaint.color = fg
                textPaint.textSize = block.fontSize
                strokePaint.color = bg
                strokePaint.textSize = block.fontSize
                strokePaint.strokeWidth = block.strokeWidth

                var lineY = block.y + block.fontSize
                for (line in block.lines) {
                    canvas.drawText(line, block.x, lineY, strokePaint)
                    canvas.drawText(line, block.x, lineY, textPaint)
                    lineY += block.fontSize * 1.15f
                }
            }

            onProgress("端侧漫画汉化完成！", 1.0f)
            AndroidMediaAiProcessOutput(
                bitmap = out,
                summary = "端侧 ONNX 漫画汉化完成（已识别并嵌字 ${pageResult.regions.size} 处气泡）"
            )
        } finally {
            sessionManager.release()
        }
    }
}
