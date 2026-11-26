package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import org.ptilo.core.contracts.IllustSummaryDto

class PtiloMultiImageLayoutTest {
    private val legacy = """
        {"id":1,"title":"Sketches","authorId":2,"authorName":"Artist","width":900,"height":700,
        "pageCount":6,"totalBookmarks":34,"totalViews":443,"isBookmarked":false,"isAi":false,
        "isR18":false,"tags":[],"previewUrl":"cover"}
    """.trimIndent()
    private val work = Json.decodeFromString<IllustSummaryDto>(legacy)

    @Test
    fun olderSnapshotsWithoutPageUrlsUseTheCoverAndKeepFullWidth() {
        assertEquals(emptyList(), work.pageUrls)
        assertEquals(listOf("cover"), resolveIllustMediaUrls(work))
        assertEquals(2, socialPostSpan(work, maxLineSpan = 2))
    }

    @Test
    fun albumsKeepPageOrderAndAllUniqueNonblankImages() {
        val expected = listOf("p0", "p1", "p2", "p3", "p4", "p5")
        val actual = resolveIllustMediaUrls(work.copy(pageUrls = listOf("p0", " ", "p1", "p0") + expected.drop(2)))
        assertEquals(expected, actual)
    }

    @Test
    fun singlePagePostsPreferTheCoverAndCanShareARow() {
        val single = work.copy(pageCount = 1, pageUrls = listOf("original"))
        assertEquals(listOf("cover"), resolveIllustMediaUrls(single))
        assertEquals(1, socialPostSpan(single, maxLineSpan = 2))
        assertEquals(emptyList(), resolveIllustMediaUrls(single.copy(pageUrls = emptyList(), previewUrl = "")))
    }

    @Test
    fun albumSpansBothColumnsEvenIfItsPageCountIsMissing() {
        assertEquals(2, socialPostSpan(work.copy(pageCount = 1, pageUrls = listOf("p0", "p1")), 2))
    }

    @Test
    fun socialGridCellMinWidthCapsToAtLeastTwoColumnsWhenThresholdAllows() {
        val capped = resolveSocialGridCellMinWidth(
            maxWidth = 400.dp,
            spacing = 8.dp,
            socialMinWidth = 460.dp
        )
        assertEquals(196.dp, capped)

        val uncapped = resolveSocialGridCellMinWidth(
            maxWidth = 1000.dp,
            spacing = 12.dp,
            socialMinWidth = 360.dp
        )
        assertEquals(360.dp, uncapped)
    }
}
