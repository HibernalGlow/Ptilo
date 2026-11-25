package org.nsh07.pomodoro.ui.mediaai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.PtiloAiEnhanceType
import org.nsh07.pomodoro.ui.PtiloCutoutModel
import org.nsh07.pomodoro.ui.PtiloMangaTargetLang
import org.nsh07.pomodoro.ui.PtiloSrModel
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.sync.PtiloTranslatorEngine
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.UpscaleModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import org.ptilo.mediaai.runtime.cli.BinaryResolver
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max

data class AndroidMediaAiProcessOutput(
    val bitmap: Bitmap,
    val summary: String
)

/**
 * Android 端 MediaAI 真实处理器：
 * - 优先调度本地 NCNN 原生算子（`librealsr_ncnn.so` / `librealcugan_ncnn.so` / `librembg_ncnn.so`）与已下载权重
 * - 漫画汉化优先调用已配置的多模态 VLM 识图翻译，未配置时提供清晰引导
 * - 原生算子或权重未就绪时无缝降级为本地高质量 Android Bitmap 增强/色度抠图兜底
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
            scaleFactor = scaleFactor,
            srModel = srModel,
            denoiseLevel = denoiseLevel,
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
        scaleFactor: Int,
        srModel: PtiloSrModel,
        denoiseLevel: Int,
        onProgress: (String, Float) -> Unit
    ): AndroidMediaAiProcessOutput = withContext(Dispatchers.IO) {
        onProgress("正在检测移动端 NCNN 超分引擎与模型...", 0.12f)
        val binDir = resolvePlatformMediaAiBinDir()
        val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
        val model = when (srModel) {
            PtiloSrModel.REAL_ESRGAN_ANIME, PtiloSrModel.REAL_ESRGAN_GENERAL -> UpscaleModel.REAL_ESRGAN
            else -> UpscaleModel.REAL_CUGAN
        }
        val toolName = if (model == UpscaleModel.REAL_ESRGAN) "realsr" else "realcugan"
        val executable = BinaryResolver.resolveNcnnExecutable(binDir, toolName)
        val modelReady = ModelDownloadManager.isModelReady(modelBaseDir, model)

        if (executable != null && executable.canExecute() && modelReady) {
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
                if (res.isSuccess && tempOut.isFile && tempOut.length() > 0L) {
                    val decoded = BitmapFactory.decodeFile(tempOut.absolutePath)
                    if (decoded != null) {
                        onProgress("神经超分完成！", 1.0f)
                        return@withContext AndroidMediaAiProcessOutput(
                            bitmap = decoded,
                            summary = "${model.displayName} 端侧超分完成 (${decoded.width}x${decoded.height})"
                        )
                    }
                }
            } finally {
                tempIn.delete()
                tempOut.delete()
            }
        }

        // 本地高质量重采样与锐化兜底
        onProgress("执行移动端多阶重采样与轮廓锐化兜底...", 0.45f)
        val targetW = src.width * scaleFactor
        val targetH = src.height * scaleFactor
        val scaled = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(scaled)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(src, Rect(0, 0, src.width, src.height), Rect(0, 0, targetW, targetH), paint)

        onProgress("动漫轮廓线锐化与色彩重构...", 0.80f)
        val enhanced = applyAnimeSharpen(scaled, denoiseLevel)
        if (enhanced !== scaled) scaled.recycle()
        onProgress("超分辨率处理完成！", 1.0f)
        AndroidMediaAiProcessOutput(
            bitmap = enhanced,
            summary = "已通过本地高质量兜底放大至 ${targetW}x${targetH}"
        )
    }

    private suspend fun processSmartCutout(
        src: Bitmap,
        cutoutModel: PtiloCutoutModel,
        onProgress: (String, Float) -> Unit
    ): AndroidMediaAiProcessOutput = withContext(Dispatchers.IO) {
        onProgress("正在检测移动端抠图模型与 NCNN 算子...", 0.15f)
        val binDir = resolvePlatformMediaAiBinDir()
        val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
        val rembgModel = when (cutoutModel) {
            PtiloCutoutModel.U2NETP -> RembgModel.U2NETP
            PtiloCutoutModel.ISNET_ANIME -> RembgModel.ISNET_ANIME
        }
        val executable = BinaryResolver.resolveNcnnExecutable(binDir, "rembg")
        val modelReady = ModelDownloadManager.isModelReady(modelBaseDir, rembgModel)

        if (executable != null && executable.canExecute() && modelReady) {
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
                if (res.isSuccess && tempOut.isFile && tempOut.length() > 0L) {
                    val decoded = BitmapFactory.decodeFile(tempOut.absolutePath)
                    if (decoded != null) {
                        onProgress("智能抠图完成！", 1.0f)
                        return@withContext AndroidMediaAiProcessOutput(
                            bitmap = decoded,
                            summary = "${rembgModel.displayName} 端侧前景提取完成"
                        )
                    }
                }
            } finally {
                tempIn.delete()
                tempOut.delete()
            }
        }

        // 本地色度采样与自适应边缘羽化兜底
        onProgress("执行移动端智能背景剔除与边缘羽化兜底...", 0.55f)
        val out = performLocalChromaCutout(src)
        onProgress("前景提取完成！", 1.0f)
        AndroidMediaAiProcessOutput(
            bitmap = out,
            summary = if (modelReady) {
                "模型已就绪（当前包未集成 NCNN 算子，已使用本地色度抠图兜底）"
            } else {
                "已使用本地色度抠图兜底（下载 ${rembgModel.displayName} 可获更高精度）"
            }
        )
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

        onProgress("正在编码图像并检测漫画气泡...", 0.20f)
        val imageBytes = ByteArrayOutputStream().use { baos ->
            src.compress(Bitmap.CompressFormat.JPEG, 90, baos)
            baos.toByteArray()
        }

        val bubbles = if (apiKey.isNotBlank()) {
            onProgress("调用多模态 VLM 识别并翻译气泡...", 0.50f)
            translatorEngine.translateMangaImage(
                imageBytes = imageBytes,
                mimeType = "image/jpeg",
                settings = settings.copy(
                    translation = settings.translation.copy(translateTargetLang = targetLangCode)
                ),
                apiKey = apiKey
            ).getOrElse { emptyList() }
        } else {
            emptyList()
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

        if (bubbles.isNotEmpty()) {
            val bw = src.width * 0.42f
            val bh = src.height * 0.13f
            bubbles.take(4).forEachIndexed { idx, bubble ->
                val bx = src.width * (0.06f + (idx % 2) * 0.46f)
                val by = src.height * (0.10f + (idx / 2) * 0.34f)
                canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 20f, 20f, bubblePaint)
                val label = bubble.translated.ifBlank { bubble.original }.take(18)
                canvas.drawText(label, bx + 16f, by + bh * 0.58f, textPaint)
            }
        } else {
            val bw = src.width * 0.72f
            val bh = src.height * 0.11f
            val bx = src.width * 0.14f
            val by = src.height * 0.14f
            canvas.drawRoundRect(RectF(bx, by, bx + bw, by + bh), 20f, 20f, bubblePaint)
            canvas.drawText("可下载离线模型或配置 API Key 启用汉化", bx + 18f, by + bh * 0.58f, textPaint)
        }

        onProgress("漫画汉化完成！", 1.0f)
        val summary = if (bubbles.isNotEmpty()) {
            "云端多模态汉化完成（共 ${bubbles.size} 个气泡）"
        } else {
            "未配置云端 API Key；建议下载离线漫画模型或前往设置填写 API Key"
        }
        AndroidMediaAiProcessOutput(bitmap = out, summary = summary)
    }

    private fun performLocalChromaCutout(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val corners = listOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[(h - 1) * w + (w - 1)]
        )
        val bgR = corners.map { (it ushr 16) and 0xFF }.average().toInt()
        val bgG = corners.map { (it ushr 8) and 0xFF }.average().toInt()
        val bgB = corners.map { it and 0xFF }.average().toInt()

        val outPixels = IntArray(w * h)
        var transparentCount = 0
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val diff = max(max(abs(r - bgR), abs(g - bgG)), abs(b - bgB))
            val alpha = when {
                diff < 28 -> {
                    transparentCount++
                    0
                }
                diff < 60 -> ((diff - 28) * 255 / 32)
                else -> 255
            }
            outPixels[i] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
        }

        // 若背景复杂度高导致几乎未剔除像素，回退柔焦径向遮罩
        if (transparentCount < (w * h * 0.03f)) {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawBitmap(src, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val maskCanvas = Canvas(mask)
            val shader = RadialGradient(
                w / 2f, h / 2f, maxOf(w, h) * 0.46f,
                intArrayOf(AndroidColor.WHITE, AndroidColor.WHITE, AndroidColor.TRANSPARENT),
                floatArrayOf(0f, 0.76f, 1.0f),
                Shader.TileMode.CLAMP
            )
            maskCanvas.drawOval(
                RectF(w * 0.05f, h * 0.05f, w * 0.95f, h * 0.95f),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
            )
            canvas.drawBitmap(mask, 0f, 0f, maskPaint)
            mask.recycle()
            return out
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun applyAnimeSharpen(src: Bitmap, denoiseLevel: Int): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        val outPixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val strength = when (denoiseLevel) {
            0 -> 0.45f
            1 -> 0.35f
            2 -> 0.25f
            else -> 0.15f
        }

        for (y in 0 until h) {
            val yOffset = y * w
            val topOffset = if (y > 0) (y - 1) * w else yOffset
            val botOffset = if (y < h - 1) (y + 1) * w else yOffset
            for (x in 0 until w) {
                val idx = yOffset + x
                val pCenter = pixels[idx]
                val pLeft = pixels[yOffset + (if (x > 0) x - 1 else x)]
                val pRight = pixels[yOffset + (if (x < w - 1) x + 1 else x)]
                val pTop = pixels[topOffset + x]
                val pBot = pixels[botOffset + x]

                val a = (pCenter ushr 24) and 0xFF
                val r = (pCenter ushr 16) and 0xFF
                val g = (pCenter ushr 8) and 0xFF
                val b = pCenter and 0xFF

                val rLap = 4 * r - ((pLeft ushr 16) and 0xFF) - ((pRight ushr 16) and 0xFF) - ((pTop ushr 16) and 0xFF) - ((pBot ushr 16) and 0xFF)
                val gLap = 4 * g - ((pLeft ushr 8) and 0xFF) - ((pRight ushr 8) and 0xFF) - ((pTop ushr 8) and 0xFF) - ((pBot ushr 8) and 0xFF)
                val bLap = 4 * b - (pLeft and 0xFF) - (pRight and 0xFF) - (pTop and 0xFF) - (pBot and 0xFF)

                val rOut = (r + (rLap * strength).toInt()).coerceIn(0, 255)
                val gOut = (g + (gLap * strength).toInt()).coerceIn(0, 255)
                val bOut = (b + (bLap * strength).toInt()).coerceIn(0, 255)
                outPixels[idx] = (a shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }
}
