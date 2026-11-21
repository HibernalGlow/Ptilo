package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import org.ptilo.core.contracts.IllustSummaryDto

class PtiloSocialFeedGroupingTest {
    private val single = IllustSummaryDto(
        id = 1, title = "Single", authorId = 2, authorName = "Artist", width = 800, height = 1200,
        pageCount = 1, totalBookmarks = 20, totalViews = 120, isBookmarked = false,
        isAi = false, isR18 = false, tags = emptyList(), previewUrl = "cover"
    )
    private val album = single.copy(id = 2, pageCount = 3)

    @Test
    fun pairsAcrossAlbumsAndOtherFullPostsWithoutDroppingOrDuplicatingItems() {
        val items = listOf(single, album, null, album, single, single, album, single, single)
        val rows = groupSocialFeedRows(items) { it }
        assertEquals(
            listOf(SocialFeedRow(0, 4), SocialFeedRow(1), SocialFeedRow(2), SocialFeedRow(3),
                SocialFeedRow(5, 7), SocialFeedRow(6), SocialFeedRow(8)),
            rows
        )
        assertEquals(items.indices.toList(), rows.flatMap { listOfNotNull(it.anchorIndex, it.partnerIndex) }.sorted())
    }

    @Test
    fun declaredOrDetectedAlbumsAndMissingImagesRemainSeparate() {
        val detectedAlbum = single.copy(pageUrls = listOf("one", "two"))
        val noPreview = single.copy(previewUrl = "")
        val rows = groupSocialFeedRows(listOf(single, album, detectedAlbum, noPreview, single)) { it }
        assertEquals(listOf(SocialFeedRow(0, 4), SocialFeedRow(1), SocialFeedRow(2), SocialFeedRow(3)), rows)
    }

    @Test
    fun appendingAPageOnlyPairsTheLeftoverWithoutChangingEarlierRowAnchors() {
        val initial = listOf(single, single, single, album)
        val oldRows = groupSocialFeedRows(initial) { it }
        val newRows = groupSocialFeedRows(initial + single) { it }
        assertEquals(oldRows.map { it.anchorIndex }, newRows.map { it.anchorIndex })
        assertEquals(listOf(SocialFeedRow(0, 1), SocialFeedRow(2, 4), SocialFeedRow(3)), newRows)
    }

    @Test
    fun emptyAndAllAlbumFeedsKeepTheirOriginalRows() {
        assertEquals(emptyList(), groupSocialFeedRows(emptyList<IllustSummaryDto>()) { it })
        assertEquals(listOf(SocialFeedRow(0), SocialFeedRow(1)), groupSocialFeedRows(listOf(album, album)) { it })
    }
}
