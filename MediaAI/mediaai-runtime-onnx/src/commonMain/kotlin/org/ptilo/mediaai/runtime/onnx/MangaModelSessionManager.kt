package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File

class MangaModelSessionManager(
    private val modelBaseDir: File,
    private val engine: OnnxEngine = OnnxEngineProvider.getEngine()
) {
    private val mutex = Mutex()
    private var ctdSession: OnnxSessionHandle? = null
    private var encoderSession: OnnxSessionHandle? = null
    private var decoderSession: OnnxSessionHandle? = null

    private var ctdRunner: ComicTextDetectorRunner? = null
    private var ocrRunner: MangaOcrRunner? = null

    val isCtdLoaded: Boolean get() = ctdSession != null
    val isOcrLoaded: Boolean get() = encoderSession != null && decoderSession != null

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

        val runner = MangaOcrRunner(encSession, decSession, vocab)
        ocrRunner = runner
        runner
    }

    fun release() {
        ctdSession?.close()
        encoderSession?.close()
        decoderSession?.close()
        ctdSession = null
        encoderSession = null
        decoderSession = null
        ctdRunner = null
        ocrRunner = null
    }
}
