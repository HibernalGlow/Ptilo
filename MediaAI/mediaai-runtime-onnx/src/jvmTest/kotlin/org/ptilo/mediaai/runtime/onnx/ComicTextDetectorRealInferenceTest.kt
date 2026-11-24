package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.mediaai.core.image.ColorRgb
import org.ptilo.mediaai.core.image.SimpleMediaImageBuffer
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File

class ComicTextDetectorRealInferenceTest {

    @Test
    fun testRealCtdModelInferenceOnImage() = runBlocking {
        val modelBaseDir = File(System.getProperty("user.home"), ".ptilo/models")
        if (!ModelDownloadManager.isModelReady(modelBaseDir, ComicTextDetectorModel.CTD_BASE)) {
            System.err.println("Skipping real CTD test: model not present in $modelBaseDir")
            return@runBlocking
        }

        val sessionManager = MangaModelSessionManager(modelBaseDir)
        try {
            val runner = sessionManager.ensureCtdLoaded(ComicTextDetectorModel.CTD_BASE)
            assertTrue(sessionManager.isCtdLoaded)

            // Create a test page with a white speech bubble and black text-like pattern
            val testImage = SimpleMediaImageBuffer(256, 256)
            for (y in 0 until 256) {
                for (x in 0 until 256) {
                    testImage.setPixel(x, y, ColorRgb(200, 200, 200, 255))
                }
            }
            // Draw a speech bubble area in center
            for (y in 50 until 200) {
                for (x in 50 until 200) {
                    testImage.setPixel(x, y, ColorRgb(255, 255, 255, 255))
                }
            }
            // Draw some dark text marks inside bubble
            for (y in 80 until 170 step 10) {
                for (x in 80 until 170) {
                    testImage.setPixel(x, y, ColorRgb(10, 10, 10, 255))
                }
            }

            val t0 = System.currentTimeMillis()
            val result = runner.detect(testImage, confThreshold = 0.2f)
            val elapsed = System.currentTimeMillis() - t0
            println("Real ONNX ComicTextDetector finished in ${elapsed}ms, detected boxes: ${result.boxes.size}")

            assertNotNull(result)
            assertNotNull(result.boxes)
        } finally {
            sessionManager.release()
            assertFalse(sessionManager.isCtdLoaded)
        }
    }

    @Test
    fun testRealMangaOcrModelInference() = runBlocking {
        val modelBaseDir = File(System.getProperty("user.home"), ".ptilo/models")
        if (!ModelDownloadManager.isModelReady(modelBaseDir, MangaOcrModel.MANGA_OCR_BASE)) {
            System.err.println("Skipping real Manga-OCR test: model not present in $modelBaseDir")
            return@runBlocking
        }

        val ocrDir = File(modelBaseDir, MangaOcrModel.MANGA_OCR_BASE.assetDir)
        val vocabFile = File(ocrDir, "vocab.json")
        assertTrue(vocabFile.exists())

        // Quick regex parse of json array
        val vocabText = vocabFile.readText()
        val vocabList = Regex("\"([^\"]*)\"").findAll(vocabText).map { it.groupValues[1] }.toList()
        assertTrue(vocabList.size > 1000)

        val sessionManager = MangaModelSessionManager(modelBaseDir)
        try {
            val runner = sessionManager.ensureOcrLoaded(MangaOcrModel.MANGA_OCR_BASE, vocabList)
            assertTrue(sessionManager.isOcrLoaded)

            val crop = SimpleMediaImageBuffer(64, 64)
            for (y in 0 until 64) {
                for (x in 0 until 64) {
                    crop.setPixel(x, y, ColorRgb(255, 255, 255, 255))
                }
            }

            val t0 = System.currentTimeMillis()
            val ocrResult = runner.recognize(crop)
            val elapsed = System.currentTimeMillis() - t0
            println("Real ONNX Manga-OCR recognition finished in ${elapsed}ms, text: '${ocrResult.text}'")

            assertNotNull(ocrResult)
            assertTrue(ocrResult.confidence >= 0f)
        } finally {
            sessionManager.release()
            assertFalse(sessionManager.isOcrLoaded)
        }
    }
}
