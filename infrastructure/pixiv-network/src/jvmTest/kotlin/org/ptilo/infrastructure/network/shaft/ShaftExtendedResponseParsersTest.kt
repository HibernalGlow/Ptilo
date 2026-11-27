package org.ptilo.infrastructure.network.shaft

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaftExtendedResponseParsersTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseUserWorkTagsExtractsTranslationsAndCounts() {
        val raw = """
            {"error":false,"body":[
              {"tag":"original","tag_translation":"原创","tag_yomigana":"orijinaru","cnt":42},
              {"tag":"landscape","cnt":7}
            ]}
        """.trimIndent()
        val tags = ShaftExtendedResponseParsers.parseUserWorkTags(json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, tags.size)
        assertEquals("原创", tags[0].displayName)
        assertEquals(42, tags[0].count)
        assertEquals("landscape", tags[1].displayName)
    }

    @Test
    fun parseWebUserIllustsByTagComputesPaginationCursor() {
        val raw = """
            {"error":false,"body":{"total":100,"works":[
              {"id":"12345","title":"Sky","illustType":0,"userId":"99","userName":"Alice","width":800,"height":600,"pageCount":2,"bookmarkCount":15,"tags":["sky"],"url":"https://example.test/1.jpg"}
            ]}}
        """.trimIndent()
        val page = ShaftExtendedResponseParsers.parseWebUserIllustsByTag(json.parseToJsonElement(raw).jsonObject, offset = 0, limit = 48)
        assertEquals(1, page.items.size)
        assertEquals(12345L, page.items.first().id)
        assertEquals("1", page.nextCursor)
    }

    @Test
    fun parsePixivisionArticleHtmlExtractsTitleAndWorks() {
        val doc = "property=\"og:title\" content=\"春日特辑 - pixivision\" " +
            "property=\"og:description\" content=\"精选春季插画\" " +
            "datetime=\"2026-04-01\" " +
            "artworks/1001 artworks/1001 artworks/2002"
        val detail = ShaftExtendedResponseParsers.parsePixivisionArticleHtml(88L, doc, "https://example.test/a/88")
        assertEquals("春日特辑", detail.pureTitle)
        assertEquals("2026-04-01", detail.publishDate)
        assertEquals(listOf(1001L, 2002L), detail.works.map { it.workId })
    }

    @Test
    fun parseCommentPageV3BuildsReplyBranchesAndStamps() {
        val raw = """
            {"comments":[
              {"id":10,"comment":"","date":"2026-11-26","user":{"id":7,"name":"Bob","profile_image_urls":{"medium":"https://example.test/a"}},"has_replies":true,"reply_count":3,"stamp":{"stamp_id":301,"stamp_url":"https://example.test/301.png"}}
            ],"next_url":"https://example.test/next"}
        """.trimIndent()
        val page = ShaftExtendedResponseParsers.parseCommentPageV3(json.parseToJsonElement(raw).jsonObject)
        assertEquals(1, page.comments.size)
        assertEquals(301L, page.comments.first().stampId)
        assertEquals(1, page.replyBranches.size)
        assertEquals(10L, page.replyBranches.first().parentCommentId)
        assertFalse(page.replyBranches.first().loaded)
    }

    @Test
    fun parseRequestPlansAndNovelsGroupedBySeries() {
        val planRaw = """
            {"user":{"id":55,"name":"Artist","account":"art"},"request_plans":[
              {"id":900,"plan_standard_price":5000,"plan_title":{"original":"Icon","translation":"头像"},"plan_accept_request_types":{"illust":true}}
            ]}
        """.trimIndent()
        val plans = ShaftExtendedResponseParsers.parseRequestPlans(json.parseToJsonElement(planRaw).jsonObject, 55L)
        assertEquals(1, plans.size)
        assertEquals("头像", plans.first().plan.displayTitle)
        assertTrue(plans.first().plan.acceptIllust)

        val seriesRaw = """
            {"body":{"novel":{"lastPage":1,"data":[
              {"id":"777","seriesId":"333","seriesTitle":"Chronicles","title":"Ch1","userId":"55","userName":"Artist","textCount":4000,"seriesContentCount":5,"bookmarkCount":20,"tags":["fantasy"]}
            ]}}}
        """.trimIndent()
        val seriesPage = ShaftExtendedResponseParsers.parseNovelsGroupedBySeries(json.parseToJsonElement(seriesRaw).jsonObject, currentPage = 1)
        assertEquals(1, seriesPage.items.size)
        assertEquals(333L, seriesPage.items.first().id)
        assertEquals(5, seriesPage.items.first().total)
        assertNull(seriesPage.nextCursor)
    }
}
