package org.ptilo.core.domain.reader

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ReaderDocumentTest {
    @Test
    fun searchAndBookmarksPreserveOffsetsAfterPixivMarkup() = runBlocking {
        val source = "[chapter:第一章]\r\n题[[rb:漢字>かんじ]]尾[newpage][jump:1]\n第二页正文"
        val document = ReaderParser.parse(source)
        val hit = ReaderSearch.find(document, "漢字尾", regex = false).hits.single()
        assertEquals(source.indexOf("漢字"), hit.start)
        assertEquals(source.indexOf("[newpage]"), hit.end)
        val boundary = source.indexOf("[newpage]") + "[newpage]".length
        assertEquals(boundary, document.jump(2))
        assertEquals(1, document.cloudPage(boundary - 1))
        assertEquals(2, document.cloudPage(boundary))
        assertEquals("第一章", document.outline.first().title)
        val anchor = ReaderAnchor.at(source, hit.start)
        assertEquals(hit.start + 4, anchor.resolve("前言：\n$source"))
    }

    @Test
    fun txtChaptersKeepLiteralMarkupAndSpeechLeavesEmojiIntact() {
        val source = "第一章 开篇\r\nA😀B[newpage]"
        val document = ReaderParser.parse(source, local = true)
        assertEquals(listOf("第一章 开篇"), document.outline.map { it.title })
        assertEquals(listOf(0), document.pageStarts)
        val chunks = document.speech(source.indexOf('A'), limit = 2)
        assertEquals("A😀B[newpage]", chunks.joinToString("") { it.text })
        assertTrue(chunks.none { it.text.last().isHighSurrogate() })
    }

    @Test
    fun regexReportsInvalidPatternsWithoutLosingLiteralSearch() = runBlocking {
        val document = ReaderParser.parse("a.a Axa", local = true)
        assertNotNull(ReaderSearch.find(document, "[", regex = true).error)
        assertEquals(1, ReaderSearch.find(document, "a.a", regex = false).hits.size)
        assertEquals(2, ReaderSearch.find(document, "a.a", regex = true).hits.size)
    }

    @Test
    fun imageMarkersCaptureOffsetsAndProgressFractions() {
        val source = "前文内容\n[pixivimage:12345]\n中段正文\n[pixivimage:12345-2]\n[uploadedimage:67890]\n结尾"
        val document = ReaderParser.parse(source)
        val markers = document.imageMarkers
        assertEquals(3, markers.size)
        assertEquals(listOf("pixivimage:12345", "pixivimage:12345-2", "uploadedimage:67890"), markers.map { it.target })
        assertEquals(listOf(0, 1, 2), markers.map { it.index })
        assertEquals(source.indexOf("[pixivimage:12345]"), markers[0].offset)
        assertEquals(source.indexOf("[pixivimage:12345-2]"), markers[1].offset)
        assertEquals(source.indexOf("[uploadedimage:67890]"), markers[2].offset)
        assertTrue(markers[0].fraction in 0f..1f)
        assertTrue(markers[0].fraction < markers[1].fraction && markers[1].fraction < markers[2].fraction)
    }
}
