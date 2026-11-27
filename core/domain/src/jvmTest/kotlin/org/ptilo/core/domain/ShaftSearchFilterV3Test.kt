package org.ptilo.core.domain

import org.junit.Assert.*
import org.junit.Test
import kotlinx.datetime.LocalDate

class ShaftSearchFilterV3Test {

    @Test
    fun testActiveCountAndDefaults() {
        val defaultFilter = ShaftSearchFilterV3()
        assertEquals(0, defaultFilter.activeCount(isNovel = false))

        val customized = defaultFilter.copy(
            sort = ShaftSortType.DATE_DESC,
            searchTarget = ShaftSearchTarget.ExactMatchForTags,
            bookmarkRange = BookmarkRangeSpec(1000, null),
            keywordUsersBucket = KeywordUsersBucket.B5000,
            durationBucket = DurationBucket.LastMonth,
            aiMode = ShaftAiMode.ExcludeAi,
            r18Mode = ShaftR18Mode.SafeOnly,
            ratioPattern = RatioPattern.Landscape,
            resolutionBucket = ResolutionBucket.Above3000,
            contentType = IllustContentType.Illust,
            bookmarkFilter = true,
            includePotentialViolationWorks = false,
            tool = "CLIP STUDIO PAINT",
            lang = "ja",
        )
        assertEquals(14, customized.activeCount(isNovel = false))
    }

    @Test
    fun testEffectiveWordAppendsAndReplacesUsersIri() {
        val f = ShaftSearchFilterV3(keywordUsersBucket = KeywordUsersBucket.B1000)
        assertEquals("初音ミク 1000users入り", f.effectiveWord("初音ミク"))
        assertEquals("初音ミク 1000users入り", f.effectiveWord("初音ミク 500users入り"))

        val cleared = ShaftSearchFilterV3(keywordUsersBucket = KeywordUsersBucket.None)
        assertEquals("初音ミク", cleared.effectiveWord("初音ミク 1000users入り"))
    }

    @Test
    fun testDurationBucketDateRangeAndMutualExclusion() {
        val today = "2026-03-01"
        val date = LocalDate.parse(today)
        assertEquals("2026-02-28" to today, DurationBucket.Last24Hours.toDateRange(date))
        assertEquals("2026-02-22" to today, DurationBucket.LastWeek.toDateRange(date))
        assertEquals("2026-02-01" to today, DurationBucket.LastMonth.toDateRange(date))
        assertEquals("2025-09-01" to today, DurationBucket.LastHalfYear.toDateRange(date))
        assertEquals("2025-03-01" to today, DurationBucket.LastYear.toDateRange(date))

        val withBucket = ShaftSearchFilterV3(
            durationBucket = DurationBucket.LastWeek,
            startDate = "2020-01-01",
            endDate = "2020-12-31"
        )
        assertEquals("2026-02-22" to today, withBucket.resolvedDateRange(today))

        val customOnly = ShaftSearchFilterV3(startDate = "2026-01-01", endDate = "2026-02-01")
        assertEquals("2026-01-01" to "2026-02-01", customOnly.resolvedDateRange(today))
    }

    @Test
    fun testSearchTargetQueryValueAndAiR18Modes() {
        assertNull(ShaftSearchTarget.toQueryValue(ShaftSearchTarget.PartialMatchForTags.apiValue))
        assertEquals("exact_match_for_tags", ShaftSearchTarget.toQueryValue(ShaftSearchTarget.ExactMatchForTags.apiValue))

        assertEquals(0, ShaftAiMode.All.searchAiType())
        assertEquals(1, ShaftAiMode.ExcludeAi.searchAiType())
        assertEquals(0, ShaftAiMode.OnlyAi.searchAiType())
        assertFalse(ShaftAiMode.ExcludeAi.accepts(2))
        assertTrue(ShaftAiMode.OnlyAi.accepts(2))

        assertTrue(ShaftR18Mode.SafeOnly.accepts(0))
        assertFalse(ShaftR18Mode.SafeOnly.accepts(1))
        assertTrue(ShaftR18Mode.R18Only.accepts(2))
    }

    @Test
    fun testClientSideContentTypeRatioResolutionAndDateFallback() {
        assertTrue(IllustContentType.IllustAndMangaAndUgoira.accepts("ugoira"))
        assertTrue(IllustContentType.Ugoira.accepts("ugoira"))
        assertFalse(IllustContentType.Ugoira.accepts("illust"))
        assertFalse(IllustContentType.Ugoira.accepts("manga"))
        assertTrue(IllustContentType.IllustAndUgoira.accepts("ugoira"))
        assertTrue(IllustContentType.IllustAndUgoira.accepts("illust"))
        assertFalse(IllustContentType.IllustAndUgoira.accepts("manga"))
        assertTrue(IllustContentType.Manga.accepts("manga"))

        assertTrue(RatioPattern.Landscape.accepts(1920, 1080))
        assertFalse(RatioPattern.Landscape.accepts(1080, 1920))
        assertTrue(RatioPattern.Portrait.accepts(1080, 1920))
        assertTrue(RatioPattern.Square.accepts(1000, 1000))
        assertTrue(RatioPattern.Landscape.accepts(0, 0))

        assertTrue(ResolutionBucket.Above3000.accepts(3840, 2160))
        assertFalse(ResolutionBucket.Above3000.accepts(1920, 1080))
        assertTrue(ResolutionBucket.Between1000And2999.accepts(1920, 1080))
        assertFalse(ResolutionBucket.Between1000And2999.accepts(800, 600))
        assertTrue(ResolutionBucket.Below1000.accepts(800, 600))
        assertFalse(ResolutionBucket.Below1000.accepts(1200, 800))

        val filter = ShaftSearchFilterV3(durationBucket = DurationBucket.LastWeek)
        assertTrue(filter.acceptsDateRange("2026-02-25T12:00:00+09:00", "2026-03-01"))
        assertFalse(filter.acceptsDateRange("2026-02-10T12:00:00+09:00", "2026-03-01"))
        assertTrue(filter.acceptsDateRange("", "2026-03-01"))
    }

    @Test
    fun testLocalRankingSecondaryFilterMatchesWithoutMutatingPreset() {
        val ugoiraWork = CollectedPresetWork(
            id = 1L,
            title = "明日方舟 动图演示",
            authorId = 10L,
            author = "DrGlow",
            thumb = "",
            tags = listOf("明日方舟", "祀"),
            restriction = 0,
            aiType = 1,
            publishedAt = 1000L,
            publishedDay = "2026-11-26",
            bookmarks = 1200L,
            views = 9000L,
            width = 1920,
            height = 1080,
            isBookmarked = false,
            type = "ugoira"
        )
        val staticWork = ugoiraWork.copy(id = 2L, title = "静态立绘", type = "illust", width = 800, height = 1200, bookmarks = 300L)

        val filter = LocalRankingSecondaryFilter(
            keyword = "祀",
            contentType = IllustContentType.Ugoira,
            ratioPattern = RatioPattern.Landscape,
            resolutionBucket = ResolutionBucket.Between1000And2999,
            minBookmarks = 500
        )
        assertTrue(filter.isActive)
        assertEquals(5, filter.activeCount)
        assertTrue(filter.matches(ugoiraWork))
        assertFalse(filter.matches(staticWork))
    }
}
