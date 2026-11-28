package org.nsh07.pomodoro.ui

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.ui.mediaai.MangaTranslatePageStatus
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelCategory
import org.nsh07.pomodoro.ui.mediaai.PtiloMangaBatchTranslateStore
import org.nsh07.pomodoro.ui.mediaai.categorizeMediaAiModel
import org.nsh07.pomodoro.ui.mirror.FollowingExportField
import org.nsh07.pomodoro.ui.mirror.FollowingExportFormat
import org.nsh07.pomodoro.ui.mirror.FollowingExportFormatter
import org.nsh07.pomodoro.ui.mirror.FollowingExportRow
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.models.TranslationModel
import org.ptilo.mediaai.models.UpscaleModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloMediaAndExportEnhancementsTest {

    @Test
    fun followingExportFormatterMatchesShaftTextCsvAndJson() {
        val rows = listOf(
            FollowingExportRow(1001L, "Alice\nArtist", "@alice_art"),
            FollowingExportRow(2002L, "", "")
        )
        val orderedFields = listOf(
            FollowingExportField.NAME,
            FollowingExportField.ID,
            FollowingExportField.ACCOUNT
        )
        val shaftText = FollowingExportFormatter.formatAll(rows, orderedFields, FollowingExportFormat.SHAFT_TEXT)
        assertEquals(
            "Alice Artist · 1001 · @alice_art\n— · 2002 · —",
            shaftText
        )

        val csv = FollowingExportFormatter.formatAll(
            listOf(FollowingExportRow(1001L, "Alice, Jr.", "alice")),
            listOf(FollowingExportField.ID, FollowingExportField.NAME),
            FollowingExportFormat.CSV
        )
        assertEquals("uid,name\n1001,\"Alice, Jr.\"", csv)

        val json = FollowingExportFormatter.formatAll(
            listOf(FollowingExportRow(1001L, "Alice", "@alice")),
            listOf(FollowingExportField.ID, FollowingExportField.ACCOUNT),
            FollowingExportFormat.JSON
        )
        assertTrue(json.contains("\"uid\": 1001"))
        assertTrue(json.contains("\"account\": \"alice\""))
    }

    @Test
    fun mangaBatchTranslateStoreIsolatesPageFailureAndRetries() = runBlocking {
        var failFirstAttempt = true
        val jobId = PtiloMangaBatchTranslateStore.enqueueAndStart(
            illustId = 9001L,
            title = "测试漫画",
            pageUrls = listOf("p0.jpg", "p1.jpg")
        ) { pageIndex, _, onProgress ->
            onProgress(0.5f, "OCR")
            if (pageIndex == 0 && failFirstAttempt) {
                failFirstAttempt = false
                Result.failure(IllegalStateException("OCR timeout"))
            } else {
                Result.success(3)
            }
        }

        repeat(40) {
            val current = PtiloMangaBatchTranslateStore.jobs.value.firstOrNull { it.jobId == jobId }
            if (current != null && !current.isRunning) return@repeat
            delay(25)
        }
        val afterFirstRun = PtiloMangaBatchTranslateStore.jobs.value.first { it.jobId == jobId }
        assertEquals(1, afterFirstRun.completedCount)
        assertEquals(1, afterFirstRun.failedCount)
        assertEquals(MangaTranslatePageStatus.FAILED, afterFirstRun.pages[0].status)
        assertEquals(MangaTranslatePageStatus.DONE, afterFirstRun.pages[1].status)

        PtiloMangaBatchTranslateStore.retryFailedPages(jobId) { _, _, onProgress ->
            onProgress(1f, "Done")
            Result.success(5)
        }
        repeat(40) {
            val current = PtiloMangaBatchTranslateStore.jobs.value.firstOrNull { it.jobId == jobId }
            if (current != null && !current.isRunning) return@repeat
            delay(25)
        }
        val afterRetry = PtiloMangaBatchTranslateStore.jobs.value.first { it.jobId == jobId }
        assertEquals(2, afterRetry.completedCount)
        assertEquals(0, afterRetry.failedCount)
        PtiloMangaBatchTranslateStore.removeJob(jobId)
    }

    @Test
    fun mediaAiModelCategorizationCoversAllFamilies() {
        assertEquals(MediaAiModelCategory.UPSCALE, categorizeMediaAiModel(UpscaleModel.REAL_ESRGAN))
        assertEquals(MediaAiModelCategory.REMBG, categorizeMediaAiModel(RembgModel.ISNET_ANIME))
        assertEquals(MediaAiModelCategory.MANGA, categorizeMediaAiModel(ComicTextDetectorModel.CTD_BASE))
        assertEquals(MediaAiModelCategory.MANGA, categorizeMediaAiModel(MangaOcrModel.MANGA_OCR_BASE))
        assertEquals(MediaAiModelCategory.MANGA, categorizeMediaAiModel(TranslationModel.OPUS_MT_JA_ZH))
        assertEquals(MediaAiModelCategory.INTERPOLATION, categorizeMediaAiModel(RifeModel.RIFE_V4_6))
    }
}
