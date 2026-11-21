package org.nsh07.pomodoro.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.domain.BookmarkRangeSpec
import org.ptilo.core.domain.DurationBucket
import org.ptilo.core.domain.IllustContentType
import org.ptilo.core.domain.KeywordUsersBucket
import org.ptilo.core.domain.RatioPattern
import org.ptilo.core.domain.ResolutionBucket
import org.ptilo.core.domain.ShaftAiMode
import org.ptilo.core.domain.ShaftR18Mode
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchTarget
import org.ptilo.core.domain.ShaftSortType

class PtiloSearchFilterSummaryTest {
    @Test
    fun everyEnabledFilterHasAnIndependentSummaryAndReset() {
        val filter = ShaftSearchFilterV3(
            sort = ShaftSortType.DATE_ASC,
            searchTarget = ShaftSearchTarget.TitleAndCaption,
            durationBucket = DurationBucket.LastWeek,
            bookmarkRange = BookmarkRangeSpec(null, 999),
            keywordUsersBucket = KeywordUsersBucket.B500,
            contentType = IllustContentType.Ugoira,
            aiMode = ShaftAiMode.OnlyAi,
            r18Mode = ShaftR18Mode.SafeOnly,
            ratioPattern = RatioPattern.Portrait,
            resolutionBucket = ResolutionBucket.Above3000,
            tool = "CLIP STUDIO PAINT",
            lang = "ja",
            bookmarkFilter = true,
            includePotentialViolationWorks = false,
        )
        assertEquals(filter.activeCount(isNovel = false), FilterDimension.entries.size)
        for (dimension in FilterDimension.entries) {
            assertTrue(dimension.name, filterDimensionActive(filter, dimension))
            assertTrue(filterDimensionSummary(filter, dimension).isNotBlank())
            val changed = clearFilterDimension(filter, dimension)
            assertFalse(dimension.name, filterDimensionActive(changed, dimension))
            assertEquals(FilterDimension.entries.toSet() - dimension,
                FilterDimension.entries.filter { filterDimensionActive(changed, it) }.toSet())
        }
    }

    @Test
    fun nativeDefaultHasNoChipsAndLegacySortIsNormalized() {
        val filter = ShaftSearchFilterV3(sort = ShaftSortType.TRENDING_BUILTIN)
        assertTrue(FilterDimension.entries.none { filterDimensionActive(filter, it) })
        assertEquals("热度预览", searchSortLabel(filter.sort, isPremium = false))
    }
}
