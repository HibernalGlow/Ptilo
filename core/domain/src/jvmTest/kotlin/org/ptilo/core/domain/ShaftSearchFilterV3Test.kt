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
}
