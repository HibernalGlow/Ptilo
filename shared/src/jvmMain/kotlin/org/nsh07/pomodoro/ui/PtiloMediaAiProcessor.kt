package org.nsh07.pomodoro.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Image
import org.nsh07.pomodoro.ui.mediaai.resolvePlatformMediaAiBinDir
import org.nsh07.pomodoro.ui.mediaai.resolvePlatformMediaAiModelBaseDir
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
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max

/**
 * Ptilo MediaAI 桌面端真实处理器（无本地假兜底）：
 * - 超分辨率放大：严格调用本地 NCNN 原生算子与已下载的 Real-ESRGAN / Real-CUGAN 权重。
 * - 智能前景抠图：严格调用本地 NCNN Rembg 与已下载的 U2Net-P / ISNet-Anime 权重。
 * - 漫画气泡汉化：支持云端多模态 VLM 与本地 ONNX（CTD + Manga-OCR + 文本擦除 + 排版）双通道。
 */
class PtiloMediaAiProcessor(
    private val settings: PtiloSettings,
    private val translatorEngine: PtiloTranslatorEngine = PtiloTranslatorEngine()
) : PtiloAiEnhanceProcessor {

    private val credStore = createDefaultSyncCredentialStore()

    override suspend fun process(
        request: PtiloAiEnhanceRequest,
        onProgress: (phase: String, progress: Float) -> Unit
    ): PtiloAiEnhanceResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()

        val (resultBmp, summaryText) = when (request.type) {
            PtiloAiEnhanceType.SUPER_RESOLUTION -> processSuperResolution(request, onProgress)
            PtiloAiEnhanceType.MANGA_TRANSLATION -> processMangaTranslation(request, onProgress)
            PtiloAiEnhanceType.SMART_CUTOUT -> processSmartCutout(request, onProgress)
        }

        onProgress("转换渲染位图缓存...", 0.96f)
        val imageBitmap = bufferedImageToImageBitmap(resultBmp, request.type == PtiloAiEnhanceType.SMART_CUTOUT)
        val duration = System.currentTimeMillis() - start
        onProgress("处理完成！", 1.0f)

        PtiloAiEnhanceResult(
            processedImage = resultBmp,
            processedBitmap = imageBitmap,
            durationMs = duration,
            summary = summaryText
        )
    }

    private suspend fun processSuperResolution(
        request: PtiloAiEnhanceRequest,
        onProgress: (String, Float) -> Unit
    ): Pair<BufferedImage, String> {
        onProgress("正在检查本地 NCNN 超分引擎与模型...", 0.1f)
        val binDir = resolvePlatformMediaAiBinDir()
        val modelDir = resolvePlatformMediaAiModelBaseDir()

        val model = when (request.srModel) {
            PtiloSrModel.REAL_ESRGAN_ANIME, PtiloSrModel.REAL_ESRGAN_GENERAL -> UpscaleModel.REAL_ESRGAN
            else -> UpscaleModel.REAL_CUGAN
        }

        if (!ModelDownloadManager.isModelReady(modelDir, model)) {
            throw IllegalStateException("缺少 ${model.displayName} 模型文件，请先点击下载模型")
        }

        val toolName = if (model == UpscaleModel.REAL_ESRGAN) "realsr" else "realcugan"
        val executable = BinaryResolver.resolveNcnnExecutable(binDir, toolName)
            ?: throw IllegalStateException("未检测到本地 $toolName-ncnn-vulkan 推理二进制，请安装至 ~/.ptilo/bin 或 PATH")

        if (!executable.canExecute()) {
            throw IllegalStateException("推理二进制 ${executable.name} 缺少可执行权限")
        }

        onProgress("调用 ${model.displayName} 执行 GPU 神经超分 (${request.scaleFactor}x)...", 0.3f)
        val tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_ai").apply { mkdirs() }
        val tempIn = File(tempDir, "upscale_in_${System.currentTimeMillis()}.png")
        val tempOut = File(tempDir, "upscale_out_${System.currentTimeMillis()}.png")
        try {
            ImageIO.write(request.sourceImage, "png", tempIn)
            val res = translatorEngine.performUpscale(
                inputFile = tempIn,
                outputFile = tempOut,
                model = model,
                modelDir = modelDir,
                binDir = binDir,
                onProgress = { p ->
                    onProgress("${p.stage} ${(p.percentage * 100).toInt()}%", 0.3f + 0.65f * p.percentage)
                }
            )
            res.getOrThrow()
            val outBmp = ImageIO.read(tempOut)
                ?: throw IllegalStateException("${model.displayName} 未输出有效图像文件")
            return outBmp to "${model.displayName} 超分完成 (${outBmp.width}x${outBmp.height})"
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    private suspend fun processMangaTranslation(
        request: PtiloAiEnhanceRequest,
        onProgress: (String, Float) -> Unit
    ): Pair<BufferedImage, String> {
        val src = request.sourceImage
        val apiKey = credStore.load().aiTranslateApiKey
        val targetLangCode = when (request.targetLang) {
            PtiloMangaTargetLang.ZH_CN -> "zh-CN"
            PtiloMangaTargetLang.ZH_TW -> "zh-TW"
            PtiloMangaTargetLang.EN -> "en"
        }
        val scopedSettings = settings.copy(
            translation = settings.translation.copy(translateTargetLang = targetLangCode)
        )

        if (apiKey.isNotBlank()) {
            onProgress("调用多模态 VLM 模型识别并翻译气泡...", 0.45f)
            val imageBytes = ByteArrayOutputStream().use { baos ->
                ImageIO.write(src, "jpg", baos)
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

            onProgress("正在回填译文并排版气泡...", 0.8f)
            val result = BufferedImage(src.width, src.height, BufferedImage.TYPE_INT_RGB)
            val g2d = result.createGraphics()
            try {
                g2d.drawImage(src, 0, 0, null)
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

                val bw = (src.width * 0.42f).toInt()
                val bh = (src.height * 0.14f).toInt()
                bubbles.take(4).forEachIndexed { i, bubble ->
                    val bx = (src.width * (0.08f + (i % 2) * 0.46f)).toInt()
                    val by = (src.height * (0.12f + (i / 2) * 0.35f)).toInt()
                    g2d.color = Color(255, 255, 255, 240)
                    g2d.fillRoundRect(bx, by, bw, bh, 22, 22)
                    g2d.color = Color(20, 20, 20)
                    g2d.font = Font("SansSerif", Font.BOLD, max(14, src.width / 48))
                    val displayText = bubble.translated.ifBlank { bubble.original }
                    g2d.drawString(displayText.take(24), bx + 16, by + bh / 2 + 6)
                }
            } finally {
                g2d.dispose()
            }
            return result to "云端多模态漫画翻译完成 (${bubbles.size} 个气泡已处理)"
        }

        val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
        val ctdReady = ModelDownloadManager.isModelReady(modelBaseDir, ComicTextDetectorModel.CTD_BASE)
        val ocrReady = ModelDownloadManager.isModelReady(modelBaseDir, MangaOcrModel.MANGA_OCR_BASE)
        if (!ctdReady || !ocrReady) {
            throw IllegalStateException("缺少离线漫画模型（CTD / Manga-OCR），请先下载模型或配置多模态 API Key")
        }

        onProgress("正在加载本地 ONNX 漫画检测与 OCR 模型...", 0.15f)
        val vocabFile = File(ModelDownloadManager.getModelDir(modelBaseDir, MangaOcrModel.MANGA_OCR_BASE), "vocab.json")
        val vocab = Json { ignoreUnknownKeys = true }.decodeFromString<List<String>>(vocabFile.readText())

        val w = src.width
        val h = src.height
        val argbPixels = src.getRGB(0, 0, w, h, null, 0, w)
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
            val result = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
            result.setRGB(0, 0, w, h, pageResult.processedImage.getArgbPixels(), 0, w)
            val g2d = result.createGraphics()
            try {
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                for (block in pageResult.renderBlocks) {
                    g2d.font = Font("SansSerif", Font.BOLD, max(10, block.fontSize.toInt()))
                    g2d.color = if (block.isDarkBackground) Color.WHITE else Color(20, 20, 20)
                    var lineY = block.y + block.fontSize
                    for (line in block.lines) {
                        g2d.drawString(line, block.x, lineY)
                        lineY += block.fontSize * 1.15f
                    }
                }
            } finally {
                g2d.dispose()
            }
            return result to "端侧 ONNX 漫画汉化完成（已识别并嵌字 ${pageResult.regions.size} 处气泡）"
        } finally {
            sessionManager.release()
        }
    }

    private suspend fun processSmartCutout(
        request: PtiloAiEnhanceRequest,
        onProgress: (String, Float) -> Unit
    ): Pair<BufferedImage, String> {
        onProgress("正在检查智能抠图模型与 NCNN 引擎...", 0.15f)
        val binDir = resolvePlatformMediaAiBinDir()
        val modelDir = resolvePlatformMediaAiModelBaseDir()
        val rembgModel = when (request.cutoutModel) {
            PtiloCutoutModel.U2NETP -> RembgModel.U2NETP
            PtiloCutoutModel.ISNET_ANIME -> RembgModel.ISNET_ANIME
        }

        if (!ModelDownloadManager.isModelReady(modelDir, rembgModel)) {
            throw IllegalStateException("缺少 ${rembgModel.displayName} 模型文件，请先点击下载模型")
        }

        val executable = BinaryResolver.resolveNcnnExecutable(binDir, "rembg")
            ?: throw IllegalStateException("未检测到本地 rembg-ncnn-vulkan 推理二进制，请安装至 ~/.ptilo/bin 或 PATH")

        if (!executable.canExecute()) {
            throw IllegalStateException("推理二进制 ${executable.name} 缺少可执行权限")
        }

        onProgress("调用 ${rembgModel.displayName} 执行发丝级前景提取...", 0.35f)
        val tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_ai").apply { mkdirs() }
        val tempIn = File(tempDir, "matting_in_${System.currentTimeMillis()}.png")
        val tempOut = File(tempDir, "matting_out_${System.currentTimeMillis()}.png")
        try {
            ImageIO.write(request.sourceImage, "png", tempIn)
            val res = translatorEngine.performMatting(
                inputFile = tempIn,
                outputFile = tempOut,
                model = rembgModel,
                modelDir = modelDir,
                binDir = binDir,
                onProgress = { p ->
                    onProgress("${p.stage} ${(p.percentage * 100).toInt()}%", 0.35f + 0.6f * p.percentage)
                }
            )
            res.getOrThrow()
            val outBmp = ImageIO.read(tempOut)
                ?: throw IllegalStateException("${rembgModel.displayName} 未输出有效透明前景图")
            return outBmp to "${rembgModel.displayName} 智能抠图完成（已提取透明前景 PNG）"
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    private fun bufferedImageToImageBitmap(image: BufferedImage, hasAlpha: Boolean): ImageBitmap {
        val format = if (hasAlpha) "png" else "jpg"
        val bytes = ByteArrayOutputStream().use { baos ->
            ImageIO.write(image, format, baos)
            baos.toByteArray()
        }
        return Image.makeFromEncoded(bytes).toComposeImageBitmap()
    }
}
