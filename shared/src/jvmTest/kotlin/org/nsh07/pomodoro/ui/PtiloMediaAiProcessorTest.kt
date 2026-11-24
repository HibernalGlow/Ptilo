package org.nsh07.pomodoro.ui

import kotlinx.coroutines.runBlocking
import org.ptilo.core.domain.PtiloSettings
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PtiloMediaAiProcessorTest {

    @Test
    fun testProcessSuperResolutionFallbackRunsCleanly() = runBlocking {
        val settings = PtiloSettings()
        val processor = PtiloMediaAiProcessor(settings)

        val src = BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB)
        val request = PtiloAiEnhanceRequest(
            type = PtiloAiEnhanceType.SUPER_RESOLUTION,
            sourceImage = src,
            scaleFactor = 2,
            srModel = PtiloSrModel.REAL_ESRGAN_ANIME
        )

        var lastPhase = ""
        var maxProgress = 0f
        val result = processor.process(request) { phase, progress ->
            lastPhase = phase
            if (progress > maxProgress) maxProgress = progress
        }

        assertNotNull(result)
        assertEquals(200, result.processedImage.width)
        assertEquals(200, result.processedImage.height)
        assertTrue(result.durationMs >= 0)
        assertTrue(result.summary.contains("超分") || result.summary.contains("超分辨率"))
        assertTrue(maxProgress >= 0.9f)
    }

    @Test
    fun testProcessSmartCutoutGeneratesAlphaChannel() = runBlocking {
        val settings = PtiloSettings()
        val processor = PtiloMediaAiProcessor(settings)

        val src = BufferedImage(80, 80, BufferedImage.TYPE_INT_RGB)
        val request = PtiloAiEnhanceRequest(
            type = PtiloAiEnhanceType.SMART_CUTOUT,
            sourceImage = src
        )

        val result = processor.process(request) { _, _ -> }
        assertNotNull(result)
        assertEquals(BufferedImage.TYPE_INT_ARGB, result.processedImage.type)
        assertEquals(80, result.processedImage.width)
        assertEquals(80, result.processedImage.height)
    }
}
