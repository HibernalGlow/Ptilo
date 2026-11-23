package org.ptilo.mediaai.comic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.ptilo.mediaai.core.comic.OcrTextRegion
import org.ptilo.mediaai.core.image.MediaImageBuffer
import org.ptilo.mediaai.core.image.SimpleMediaImageBuffer
import org.ptilo.mediaai.core.task.TaskProgress
import org.ptilo.mediaai.runtime.onnx.ComicTextDetectorRunner
import org.ptilo.mediaai.runtime.onnx.MangaOcrRunner
import kotlin.coroutines.coroutineContext

data class PageTranslationResult(
    val processedImage: MediaImageBuffer,
    val regions: List<OcrTextRegion>,
    val translations: Map<Int, String>,
    val renderBlocks: List<TextRenderBlock>
)

object MangaPageTranslatePipeline {

    suspend fun translatePage(
        image: MediaImageBuffer,
        ctdRunner: ComicTextDetectorRunner,
        ocrRunner: MangaOcrRunner? = null,
        translateBatch: suspend (List<String>) -> List<String>,
        onProgress: (TaskProgress) -> Unit = {}
    ): Result<PageTranslationResult> = withContext(Dispatchers.Default) {
        runCatching {
            coroutineContext.ensureActive()
            onProgress(TaskProgress(0.1f, 1f, "Detecting bubbles..."))

            val detection = ctdRunner.detect(image)
            val regions = BubbleAreaFinder.matchBoxesToBubbles(detection.boxes)
            if (regions.isEmpty()) {
                onProgress(TaskProgress(1f, 1f, "No text regions detected"))
                return@runCatching PageTranslationResult(image, emptyList(), emptyMap(), emptyList())
            }

            coroutineContext.ensureActive()
            onProgress(TaskProgress(0.3f, 1f, "Recognizing text in ${regions.size} bubbles..."))

            val ocrResults = mutableListOf<OcrTextRegion>()
            val originalTexts = mutableListOf<String>()

            for ((i, region) in regions.withIndex()) {
                coroutineContext.ensureActive()
                val cropX = (region.cx - region.width / 2f).toInt().coerceIn(0, image.width - 1)
                val cropY = (region.cy - region.height / 2f).toInt().coerceIn(0, image.height - 1)
                val cropW = region.width.toInt().coerceIn(1, image.width - cropX)
                val cropH = region.height.toInt().coerceIn(1, image.height - cropY)

                val crop = (image as? SimpleMediaImageBuffer)?.crop(cropX, cropY, cropW, cropH)
                    ?: image

                val recognized = if (ocrRunner != null) {
                    ocrRunner.recognize(crop).text
                } else {
                    "..."
                }

                ocrResults.add(region.copy(text = recognized))
                originalTexts.add(recognized)

                val p = 0.3f + 0.3f * ((i + 1).toFloat() / regions.size)
                onProgress(TaskProgress(p, 1f, "OCR ($i / ${regions.size})"))
            }

            coroutineContext.ensureActive()
            onProgress(TaskProgress(0.65f, 1f, "Translating text..."))
            val translatedTexts = translateBatch(originalTexts)

            val translationMap = mutableMapOf<Int, String>()
            for (i in translatedTexts.indices) {
                translationMap[i] = translatedTexts[i]
            }

            coroutineContext.ensureActive()
            onProgress(TaskProgress(0.85f, 1f, "Erasing original text..."))
            val outputBuffer = image.copy()
            TextEraser.eraseText(outputBuffer, ocrResults, detection.mask)

            onProgress(TaskProgress(0.95f, 1f, "Typesetting translated text..."))
            val blocks = TextRenderer.layoutTranslations(ocrResults, translationMap)

            onProgress(TaskProgress(1f, 1f, "Completed"))
            PageTranslationResult(
                processedImage = outputBuffer,
                regions = ocrResults,
                translations = translationMap,
                renderBlocks = blocks
            )
        }
    }
}
