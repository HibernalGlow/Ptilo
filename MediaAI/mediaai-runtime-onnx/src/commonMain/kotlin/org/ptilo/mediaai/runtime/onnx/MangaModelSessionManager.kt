package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.TranslationModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File

class MangaModelSessionManager(
    private val modelBaseDir: File,
    private val engine: OnnxEngine = OnnxEngineProvider.getEngine()
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private var ctdSession: OnnxSessionHandle? = null
    private var encoderSession: OnnxSessionHandle? = null
    private var decoderSession: OnnxSessionHandle? = null
    private var opusEncoderSession: OnnxSessionHandle? = null
    private var opusDecoderSession: OnnxSessionHandle? = null

    private var ctdRunner: ComicTextDetectorRunner? = null
    private var ocrRunner: MangaOcrRunner? = null
    private var opusMtRunner: OpusMtRunner? = null

    val isCtdLoaded: Boolean get() = ctdSession != null
    val isOcrLoaded: Boolean get() = encoderSession != null && decoderSession != null
    val isOpusMtLoaded: Boolean get() = opusEncoderSession != null && opusDecoderSession != null

    suspend fun ensureCtdLoaded(model: ComicTextDetectorModel = ComicTextDetectorModel.CTD_BASE): ComicTextDetectorRunner = mutex.withLock {
        ctdRunner?.let { return@withLock it }
        val dir = ModelDownloadManager.getModelDir(modelBaseDir, model)
        val modelFile = File(dir, model.modelFiles.first())
        val session = engine.loadSession(modelFile)
        ctdSession = session
        val runner = ComicTextDetectorRunner(session)
        ctdRunner = runner
        runner
    }

    suspend fun ensureOcrLoaded(
        model: MangaOcrModel = MangaOcrModel.MANGA_OCR_BASE,
        vocab: List<String>
    ): MangaOcrRunner = mutex.withLock {
        ocrRunner?.let { return@withLock it }
        val dir = ModelDownloadManager.getModelDir(modelBaseDir, model)
        val encFile = File(dir, "encoder_model_quantized.onnx")
        val decFile = File(dir, "decoder_model_quantized.onnx")

        val encSession = engine.loadSession(encFile)
        val decSession = engine.loadSession(decFile)
        encoderSession = encSession
        decoderSession = decSession

        val cfgFile = File(dir, "config.json")
        val cfgObj = if (cfgFile.exists()) {
            runCatching { json.parseToJsonElement(cfgFile.readText()) as? JsonObject }.getOrNull()
        } else null

        val imageSize = cfgObj?.get("image_size")?.jsonPrimitive?.intOrNull ?: 224
        val imageMean = (cfgObj?.get("image_mean") as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.floatOrNull }
            ?.takeIf { it.size == 3 }
            ?.toFloatArray()
            ?: floatArrayOf(0.5f, 0.5f, 0.5f)
        val imageStd = (cfgObj?.get("image_std") as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.floatOrNull }
            ?.takeIf { it.size == 3 }
            ?.toFloatArray()
            ?: floatArrayOf(0.5f, 0.5f, 0.5f)
        val bosTokenId = cfgObj?.get("bos_token_id")?.jsonPrimitive?.intOrNull ?: 2
        val eosTokenId = cfgObj?.get("eos_token_id")?.jsonPrimitive?.intOrNull ?: 3
        val padTokenId = cfgObj?.get("pad_token_id")?.jsonPrimitive?.intOrNull ?: 0
        val maxTokens = cfgObj?.get("max_length")?.jsonPrimitive?.intOrNull ?: 300

        val runner = MangaOcrRunner(
            encoderSession = encSession,
            decoderSession = decSession,
            vocab = vocab,
            imageSize = imageSize,
            imageMean = imageMean,
            imageStd = imageStd,
            bosTokenId = bosTokenId,
            eosTokenId = eosTokenId,
            padTokenId = padTokenId,
            maxTokens = maxTokens
        )
        ocrRunner = runner
        runner
    }

    suspend fun ensureOpusMtLoaded(
        model: TranslationModel = TranslationModel.OPUS_MT_JA_ZH
    ): OpusMtRunner = mutex.withLock {
        opusMtRunner?.let { return@withLock it }
        val dir = ModelDownloadManager.getModelDir(modelBaseDir, model)
        val config = OpusMtRunner.parseConfig(File(dir, "model_config.json"))
        val sourceMap = OpusMtRunner.parseTokenToIdMap(File(dir, "source_vocab.json"))
        val targetList = OpusMtRunner.parseIdToTokenList(File(dir, "target_vocab.json"))
        val encSession = engine.loadSession(File(dir, "encoder_model_quantized.onnx"))
        val decSession = engine.loadSession(File(dir, "decoder_model_quantized.onnx"))
        opusEncoderSession = encSession
        opusDecoderSession = decSession
        val runner = OpusMtRunner(encSession, decSession, sourceMap, targetList, config)
        opusMtRunner = runner
        runner
    }

    fun release() {
        ctdSession?.close()
        encoderSession?.close()
        decoderSession?.close()
        opusEncoderSession?.close()
        opusDecoderSession?.close()
        ctdSession = null
        encoderSession = null
        decoderSession = null
        opusEncoderSession = null
        opusDecoderSession = null
        ctdRunner = null
        ocrRunner = null
        opusMtRunner = null
    }
}
