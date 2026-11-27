package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.BrowsingSettings
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.MuteFilterSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloMuteFilterContextTest {

    private fun sampleIllust(
        id: Long,
        authorId: Long = 10L,
        tags: List<String> = emptyList(),
        tagDetails: List<WorkTagDto> = emptyList()
    ) = IllustSummaryDto(
        id = id,
        title = "Work $id",
        authorId = authorId,
        authorName = "Author $authorId",
        previewUrl = "",
        width = 800,
        height = 1000,
        pageCount = 1,
        totalBookmarks = 100,
        totalViews = 500,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = tags,
        tagDetails = tagDetails
    )

    private fun sampleNovel(
        id: Long,
        authorId: Long = 10L,
        tags: List<String> = emptyList()
    ) = NovelSummaryDto(
        id = id,
        title = "Novel $id",
        authorId = authorId,
        authorName = "Author $authorId",
        textLength = 1200,
        totalBookmarks = 50,
        isBookmarked = false,
        tags = tags
    )

    @Test
    fun filtersMutedTagTranslatedTagUserAndWorkInQuickReviewAndSearch() {
        val settings = PtiloSettings()
        val works = listOf(
            sampleIllust(1L, tags = listOf("Gay", "R-18")),
            sampleIllust(2L, tags = listOf("風景")),
            sampleIllust(3L, tags = listOf("腐"), tagDetails = listOf(WorkTagDto("男同志", "Gay"))),
            sampleIllust(4L, authorId = 999L, tags = listOf("原创")),
            sampleIllust(5L, tags = listOf("原创"))
        )
        val mutedTags = listOf(MutedTag("gay"))
        val mutedUsers = listOf(MutedUser(999L, "Blocked"))
        val mutedWorks = listOf(MutedWork(5L, "Blocked Work"))

        val quickReviewVisible = filterMutedIllusts(
            items = works,
            settings = settings,
            context = MuteFilterContext.QUICK_REVIEW,
            mutedTags = mutedTags,
            mutedUsers = mutedUsers,
            mutedWorks = mutedWorks
        )
        val searchVisible = filterMutedIllusts(
            items = works,
            settings = settings,
            context = MuteFilterContext.SEARCH,
            mutedTags = mutedTags,
            mutedUsers = mutedUsers,
            mutedWorks = mutedWorks
        )

        assertEquals(listOf(2L), quickReviewVisible.map { it.id })
        assertEquals(listOf(2L), searchVisible.map { it.id })
    }

    @Test
    fun respectsPerContextAndMasterToggles() {
        val works = listOf(
            sampleIllust(1L, tags = listOf("Gay")),
            sampleIllust(2L, tags = listOf("风景"))
        )
        val mutedTags = listOf(MutedTag("Gay"))

        val searchDisabled = PtiloSettings(
            browsing = BrowsingSettings(
                muteFilter = MuteFilterSettings(enabled = true, search = false, quickReview = true)
            )
        )
        assertEquals(
            listOf(1L, 2L),
            filterMutedIllusts(works, searchDisabled, MuteFilterContext.SEARCH, mutedTags, emptyList(), emptyList()).map { it.id }
        )
        assertEquals(
            listOf(2L),
            filterMutedIllusts(works, searchDisabled, MuteFilterContext.QUICK_REVIEW, mutedTags, emptyList(), emptyList()).map { it.id }
        )

        val masterDisabled = PtiloSettings(
            browsing = BrowsingSettings(
                muteFilter = MuteFilterSettings(enabled = false, search = true, quickReview = true)
            )
        )
        assertEquals(
            listOf(1L, 2L),
            filterMutedIllusts(works, masterDisabled, MuteFilterContext.QUICK_REVIEW, mutedTags, emptyList(), emptyList()).map { it.id }
        )
    }

    @Test
    fun filtersMutedNovelsByTagAndAuthor() {
        val settings = PtiloSettings()
        val novels = listOf(
            sampleNovel(10L, tags = listOf("BL")),
            sampleNovel(11L, tags = listOf("日常"))
        )
        val filtered = filterMutedNovels(
            items = novels,
            settings = settings,
            context = MuteFilterContext.QUICK_REVIEW,
            mutedTags = listOf(MutedTag("bl")),
            mutedUsers = emptyList(),
            mutedWorks = emptyList()
        )
        assertEquals(listOf(11L), filtered.map { it.id })
    }

    @Test
    fun muteFilterSettingsRoundTripThroughShaftSettingsCompat() {
        val original = PtiloSettings(
            browsing = BrowsingSettings(
                muteFilter = MuteFilterSettings(
                    enabled = true,
                    discover = true,
                    following = false,
                    search = true,
                    localRanking = false,
                    quickReview = true,
                    related = true,
                    artistWorks = true,
                    library = true
                )
            )
        )
        val json = ShaftSettingsCompat.exportToJson(original)
        val imported = ShaftSettingsCompat.importFromJson(json).settings.browsing.muteFilter
        assertEquals(original.browsing.muteFilter, imported)
        assertTrue(imported.isEnabledFor(MuteFilterContext.QUICK_REVIEW))
        assertFalse(imported.isEnabledFor(MuteFilterContext.FOLLOWING))
        assertTrue(imported.isEnabledFor(MuteFilterContext.ARTIST_WORKS))
    }
}
