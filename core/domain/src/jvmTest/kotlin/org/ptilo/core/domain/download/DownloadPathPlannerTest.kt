package org.ptilo.core.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.domain.DateGroupingMode
import org.ptilo.core.domain.DateGroupingSource
import org.ptilo.core.domain.DownloadSettings
import java.time.ZoneId
import java.time.ZonedDateTime

class DownloadPathPlannerTest {

    private fun epoch(year: Int, month: Int, day: Int): Long =
        ZonedDateTime.of(year, month, day, 12, 0, 0, 0, ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun authorFirstPresetResolvesDateAuthorAiR18AndFileName() {
        val settings = DownloadSettings(
            directoryTemplate = DirectoryTemplatePreset.RECOMMENDED_AUTHOR_FIRST.template,
            fileNameTemplate = "{title}_{id}/p{page}.{ext}",
            downloadPageIndexFrom1 = false,
        )
        val context = DownloadPathContext(
            id = 1001L,
            title = "作品标题",
            authorId = 123L,
            authorName = "作者 A",
            page = 0,
            totalPages = 2,
            isR18 = true,
            isAi = true,
            downloadedAtMillis = epoch(2026, 11, 22),
        )

        val preview = DownloadPathPlanner.preview(settings, context, "jpg")
        assertEquals("2026/11/作者 A_123/AI/R-18/作品标题_1001", preview.relativeDirectory)
        assertEquals("p0.jpg", preview.fileName)
        assertEquals("2026/11/作者 A_123/AI/R-18/作品标题_1001/p0.jpg", preview.relativePath)
    }

    @Test
    fun quickTogglesSynthesizeAuthorFirstDirectoryWithDateSource() {
        val settings = DownloadSettings(
            dateGroupingMode = DateGroupingMode.YEAR_MONTH_DAY,
            dateGroupingSource = DateGroupingSource.CREATED,
            saveForSeparateAuthorStatus = 1,
            AIDivideSave = true,
            r18DivideSave = true,
            fileNameTemplate = "{id}_p{page}",
        )
        val context = DownloadPathContext(
            id = 55L,
            title = "Normal",
            authorId = 99L,
            authorName = "Creator",
            page = 0,
            isR18 = false,
            isAi = false,
            createdAtMillis = epoch(2025, 3, 9),
            downloadedAtMillis = epoch(2026, 11, 22),
        )

        val dir = DownloadPathPlanner.resolveDirectory(settings, context)
        assertEquals("2025/03/09/Creator_99", dir)
        val full = DownloadPathPlanner.plan(settings, context, "png")
        assertEquals("2025/03/09/Creator_99/55_p1.png", full.relativePath)
    }

    @Test
    fun conditionResolutionSupportsR18gAndOriginalAndAnimated() {
        val context = DownloadPathContext(
            id = 77L,
            title = "R18GWork",
            authorId = 8L,
            authorName = "Auth",
            isR18 = true,
            isR18G = true,
            isOriginal = true,
            isAnimated = false,
            tags = listOf("R-18G", "オリジナル"),
        )

        assertTrue(DownloadPathPlanner.resolveCondition("R18G", context))
        assertTrue(DownloadPathPlanner.resolveCondition("Original", context))
        assertFalse(DownloadPathPlanner.resolveCondition("Animated", context))
        assertFalse(DownloadPathPlanner.resolveCondition("!R18G", context))

        val settings = DownloadSettings(
            directoryTemplate = "{author}_{author_id}/[?R18G:R-18G/][?Original:Original/]",
            fileNameTemplate = "{id}_{tags}",
        )
        val planned = DownloadPathPlanner.plan(settings, context, "jpg")
        assertEquals("Auth_8/R-18G/Original/77_R-18G_オリジナル.jpg", planned.relativePath)
    }
}
