package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloSearchTypeTest {

    @Test
    fun parsePixivIllustUrls() {
        assertEquals(PixivUrlTarget.Illust(12345678L), parsePixivUrl("https://www.pixiv.net/artworks/12345678"))
        assertEquals(PixivUrlTarget.Illust(98765432L), parsePixivUrl("https://www.pixiv.net/en/artworks/98765432"))
        assertEquals(PixivUrlTarget.Illust(11223344L), parsePixivUrl("https://www.pixiv.net/i/11223344"))
        assertEquals(PixivUrlTarget.Illust(55667788L), parsePixivUrl("https://www.pixiv.net/member_illust.php?mode=medium&illust_id=55667788"))
        assertEquals(PixivUrlTarget.Illust(99887766L), parsePixivUrl("https://i.pximg.net/img-original/img/2023/01/01/00/00/00/99887766_p0.jpg"))
        assertEquals(PixivUrlTarget.Illust(77889900L), parsePixivUrl("pixiv://illusts/77889900"))
        assertEquals(PixivUrlTarget.Illust(66554433L), parsePixivUrl("shaftintent://illusts/66554433"))
    }

    @Test
    fun parsePixivUserUrls() {
        assertEquals(PixivUrlTarget.Artist(334455L), parsePixivUrl("https://www.pixiv.net/users/334455"))
        assertEquals(PixivUrlTarget.Artist(556677L), parsePixivUrl("https://www.pixiv.net/en/users/556677"))
        assertEquals(PixivUrlTarget.Artist(667788L), parsePixivUrl("https://www.pixiv.net/u/667788"))
        assertEquals(PixivUrlTarget.Artist(998811L), parsePixivUrl("https://www.pixiv.net/member.php?id=998811"))
        assertEquals(PixivUrlTarget.Artist(12345L), parsePixivUrl("pixiv://users/12345"))
    }

    @Test
    fun parsePixivNovelUrls() {
        assertEquals(PixivUrlTarget.Novel(445566L), parsePixivUrl("https://www.pixiv.net/novel/show.php?id=445566"))
        assertEquals(PixivUrlTarget.Novel(778899L), parsePixivUrl("https://www.pixiv.net/novel/778899"))
        assertEquals(PixivUrlTarget.Novel(112233L), parsePixivUrl("https://www.pixiv.net/n/112233"))
        assertEquals(PixivUrlTarget.Novel(889900L), parsePixivUrl("pixiv://novels/889900"))
    }

    @Test
    fun parseGenericWebUrls() {
        val target = parsePixivUrl("https://github.com/nsh07/ptilo")
        assertIs<PixivUrlTarget.ExternalWeb>(target)
        assertEquals("https://github.com/nsh07/ptilo", target.url)
    }

    @Test
    fun nonUrlReturnsNull() {
        assertNull(parsePixivUrl("风景"))
        assertNull(parsePixivUrl("12345678"))
        assertNull(parsePixivUrl("#12345678"))
        assertNull(parsePixivUrl(""))
    }

    @Test
    fun extractNumericIdValues() {
        assertEquals(12345678L, extractNumericId("12345678"))
        assertEquals(87654321L, extractNumericId("#87654321"))
        assertEquals(12345678L, extractNumericId("id:12345678"))
        assertEquals(998877L, extractNumericId("作品 998877"))
        assertNull(extractNumericId("初音未来"))
        assertNull(extractNumericId("12")) // 长度不足 4 位
    }

    @Test
    fun detectSuggestSearchTypeMatchesShaft() {
        assertEquals(PtiloSearchType.URL_JUMP, detectSuggestSearchType("https://www.pixiv.net/artworks/12345678"))
        assertEquals(PtiloSearchType.ILLUST_ID, detectSuggestSearchType("12345678")) // > 10,000,000
        assertEquals(PtiloSearchType.ARTIST_ID, detectSuggestSearchType("654321"))  // <= 10,000,000
        assertEquals(PtiloSearchType.KEYWORD, detectSuggestSearchType("风景 治愈"))
        assertEquals(PtiloSearchType.SMART, detectSuggestSearchType(""))
    }

    @Test
    fun smartSuggestionsFromUrlInput() {
        val suggestions = resolveSmartSuggestions("https://www.pixiv.net/artworks/12345678", null)
        assertEquals(1, suggestions.size)
        val first = suggestions.first()
        assertIs<SearchSmartSuggestion.JumpIllust>(first)
        assertEquals(12345678L, first.illustId)
    }

    @Test
    fun smartSuggestionsFromNumericIdInput() {
        val suggestions = resolveSmartSuggestions("12345678", null)
        assertEquals(4, suggestions.size)
        assertIs<SearchSmartSuggestion.JumpIllust>(suggestions[0])
        assertIs<SearchSmartSuggestion.JumpArtist>(suggestions[1])
        assertIs<SearchSmartSuggestion.JumpNovel>(suggestions[2])
        assertIs<SearchSmartSuggestion.SearchKeyword>(suggestions[3])
    }

    @Test
    fun smartSuggestionsFromClipboardWhenInputEmpty() {
        val suggestions = resolveSmartSuggestions("", "https://www.pixiv.net/users/998877")
        assertEquals(1, suggestions.size)
        val first = suggestions.first()
        assertIs<SearchSmartSuggestion.JumpArtist>(first)
        assertEquals(998877L, first.artistId)
        assertTrue(first.isClipboard)
    }

    @Test
    fun smartSuggestionsEmptyWhenBothEmpty() {
        val suggestions = resolveSmartSuggestions("", "")
        assertTrue(suggestions.isEmpty())
    }

    @Test
    fun upstreamExtractPixivIdAndExtendedUrlTargets() {
        val upstream = ceui.pixiv.utils.extractPixivId("pixiv://illusts/12345678")
        assertEquals("illusts", upstream.type)
        assertEquals("12345678", upstream.value)

        assertEquals(PixivUrlTarget.NovelSeries(246810L), parsePixivUrl("https://www.pixiv.net/novel/series/246810"))
        val pv = parsePixivUrl("https://www.pixivision.net/zh/a/9876")
        assertIs<PixivUrlTarget.Pixivision>(pv)
        assertEquals(9876L, pv.articleId)
        assertEquals(PixivUrlTarget.TagSearch("风景"), parsePixivUrl("https://www.pixiv.net/tags/%E9%A3%8E%E6%99%AF/artworks"))
        assertEquals(PixivUrlTarget.Illust(123456L), parsePixivUrl("shaftintent://search?illust_id=123456"))
        assertEquals(PixivUrlTarget.Artist(654321L), parsePixivUrl("shaftintent://search?key=654321&type=user"))
        assertEquals(PixivUrlTarget.Novel(112233L), parsePixivUrl("shaftintent://search?key=112233&type=novel"))
        assertEquals(PixivUrlTarget.TagSearch("miku"), parsePixivUrl("shaftintent://search?keyword=miku"))
        assertEquals(PixivUrlTarget.Illust(12345678L), parsePixivUrl("www.pixiv.net/artworks/12345678"))
        assertEquals(PixivUrlTarget.Artist(334455L), parsePixivUrl("pixiv.net/users/334455"))
    }
}
