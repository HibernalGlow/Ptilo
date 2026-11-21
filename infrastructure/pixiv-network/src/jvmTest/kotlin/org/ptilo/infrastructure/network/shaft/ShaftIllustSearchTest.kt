package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.ptilo.core.domain.BookmarkRangeSpec
import org.ptilo.core.domain.DurationBucket
import org.ptilo.core.domain.IllustContentType
import org.ptilo.core.domain.KeywordUsersBucket
import org.ptilo.core.domain.RatioPattern
import org.ptilo.core.domain.ResolutionBucket
import org.ptilo.core.domain.ShaftAiMode
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchTarget
import org.ptilo.core.domain.ShaftSortType

class ShaftIllustSearchTest {
    @Test
    fun defaultPopularityForFreeAccountUsesNativePreviewWithRelativeDates() = runBlocking {
        val api = RecordingApi()
        val filter = ShaftSearchFilterV3(
            keywordUsersBucket = KeywordUsersBucket.B1000,
            bookmarkRange = BookmarkRangeSpec(1000, 1999),
            durationBucket = DurationBucket.LastMonth,
            startDate = "2020-01-01",
            endDate = "2020-12-31",
        )
        api.search(filter, isPremium = false).let { url ->
            assertEquals("/v1/search/popular-preview/illust", url.encodedPath)
            assertEquals("初音ミク 1000users入り", url.queryParameter("word"))
            assertEquals("2026-02-01", url.queryParameter("start_date"))
            assertEquals("2026-03-01", url.queryParameter("end_date"))
            assertEquals("1000", url.queryParameter("bookmark_num_min"))
            assertEquals("1999", url.queryParameter("bookmark_num_max"))
            assertEquals("for_android", url.queryParameter("filter"))
            assertEquals("true", url.queryParameter("merge_plain_keyword_results"))
            assertEquals("true", url.queryParameter("include_translated_tag_results"))
            assertNull(url.queryParameter("sort"))
            assertNull(url.queryParameter("search_target"))
            assertNull(url.queryParameter("include_potential_violation_works"))
        }
    }

    @Test
    fun officialSearchKeepsSortAndCustomFilters() = runBlocking {
        val filter = ShaftSearchFilterV3(
            sort = ShaftSortType.POPULAR_FEMALE_DESC,
            searchTarget = ShaftSearchTarget.ExactMatchForTags,
            startDate = "2025-11-01",
            endDate = "2026-01-15",
            tool = "CLIP STUDIO PAINT",
            lang = "ja",
            ratioPattern = RatioPattern.Portrait,
            resolutionBucket = ResolutionBucket.Between1000And2999,
            contentType = IllustContentType.Illust,
            aiMode = ShaftAiMode.ExcludeAi,
            includePotentialViolationWorks = false,
        )
        val api = RecordingApi()
        val url = api.search(filter, isPremium = true)
        assertEquals("/v1/search/illust", url.encodedPath)
        assertEquals("popular_female_desc", url.queryParameter("sort"))
        assertEquals("exact_match_for_tags", url.queryParameter("search_target"))
        assertEquals("2025-11-01", url.queryParameter("start_date"))
        assertEquals("2026-01-15", url.queryParameter("end_date"))
        assertEquals("CLIP STUDIO PAINT", url.queryParameter("tool"))
        assertEquals("ja", url.queryParameter("lang"))
        assertEquals("portrait", url.queryParameter("ratio_pattern"))
        assertEquals("illust", url.queryParameter("content_type"))
        assertEquals("1000", url.queryParameter("width_min"))
        assertEquals("2999", url.queryParameter("height_max"))
        assertEquals("1", url.queryParameter("search_ai_type"))
        assertEquals("false", url.queryParameter("include_potential_violation_works"))
        assertEquals("/v1/search/popular-preview/illust", api.search(filter, isPremium = false).encodedPath)
    }

    @Test
    fun previewIsExplicitAndDateSortStaysOfficialForFreeAccounts() = runBlocking {
        val api = RecordingApi()
        val default = ShaftSearchFilterV3()
        assertEquals("/v1/search/popular-preview/illust",
            api.search(default.copy(sort = ShaftSortType.POPULAR_PREVIEW), isPremium = true).encodedPath)
        val dated = api.search(default.copy(sort = ShaftSortType.DATE_ASC, bookmarkRange = BookmarkRangeSpec(100, null)),
            isPremium = false)
        assertEquals("/v1/search/illust", dated.encodedPath)
        assertEquals("date_asc", dated.queryParameter("sort"))
        assertEquals("100", dated.queryParameter("bookmark_num_min"))
    }

    @Test
    fun optionsUseUpstreamRequestDefaults() = runBlocking {
        val client = RecordingApi()
        client.api.searchOptions("pixiv").close()
        assertEquals("/v1/search/options", client.url.encodedPath)
        assertEquals("partial_match_for_tags", client.url.queryParameter("search_target"))
        assertEquals("0", client.url.queryParameter("search_ai_type"))
    }

    private class RecordingApi {
        lateinit var url: HttpUrl
        private val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            url = req.url
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("{}".toResponseBody()).build()
        }.build()
        val api = shaftIllustSearchApi("https://app-api.pixiv.net", client)

        suspend fun search(filter: ShaftSearchFilterV3, isPremium: Boolean): HttpUrl {
            api.search("初音ミク", filter, "2026-03-01", isPremium).close()
            return url
        }
    }
}
