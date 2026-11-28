package org.ptilo.infrastructure.config

import kotlin.test.Test
import kotlin.test.assertEquals
import org.ptilo.core.domain.FeedLayoutMode.MASONRY
import org.ptilo.core.domain.FeedLayoutMode.SOCIAL
import org.ptilo.core.domain.MultiImageLayoutMode.GRID
import org.ptilo.core.domain.MultiImageLayoutMode.TILED
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.FeedPresentationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode.DOUBLE
import org.ptilo.core.domain.SocialPostColumnMode.SINGLE
import org.ptilo.core.domain.StackReviewSettings

class FeedPresentationSettingsCompatTest {
    @Test
    fun everyEntryAndMediaOptionCanPersistIndependently() {
        val allSocial = PtiloSettings(
            feedPresentation = FeedPresentationSettings(
                discoverFeedLayout = SOCIAL,
                followingFeedLayout = SOCIAL,
                searchFeedLayout = SOCIAL,
                rankingFeedLayout = SOCIAL,
                recommendationsFeedLayout = SOCIAL,
                libraryFeedLayout = SOCIAL,
                watchLaterFeedLayout = SOCIAL,
                historyFeedLayout = SOCIAL,
                recommendationHistoryFeedLayout = SOCIAL,
                r18FeedLayout = SOCIAL,
                artistFeedLayout = SOCIAL,
                multiImageLayoutMode = TILED,
                masonryMultiImageCarousel = false,
                masonrySwipeStepScroll = true,
                socialSwipeStepScroll = true,
                feedSwipeStepThresholdDp = 96,
                socialPostColumnMode = DOUBLE,
                mergeSingleImagePosts = true,
                socialFeedMinWidthDp = 360,
                socialMultiColumnThresholdDp = 420,
            ),
            ptiloExtensions = PtiloExtensionSettings(
                recommendedArtistsFeedLayout = SOCIAL,
                recommendedArtistPreviewCount = 9,
                refreshRecommendedArtistsOnFollowingEnter = true,
                quickReviewUseStackMode = true,
                stackReview = StackReviewSettings(
                    switchThresholdFraction = 0.22f,
                    expandThresholdFraction = 0.72f,
                    peekDistanceDp = 16f,
                    enableRotation = false
                ),
                openSocialImageAtPage = false,
                completeBatchAdvances = false
            ),
        )
        val mixed = allSocial.copy(
            feedPresentation = allSocial.feedPresentation.copy(
                discoverFeedLayout = MASONRY,
                searchFeedLayout = MASONRY,
                libraryFeedLayout = MASONRY,
                historyFeedLayout = MASONRY,
                r18FeedLayout = MASONRY,
                artistFeedLayout = MASONRY,
                masonryMultiImageCarousel = true,
                masonrySwipeStepScroll = false,
                socialSwipeStepScroll = true,
                feedSwipeStepThresholdDp = 54,
                mergeSingleImagePosts = false,
                socialFeedMinWidthDp = 620,
                socialMultiColumnThresholdDp = 880,
            ),
            ptiloExtensions = allSocial.ptiloExtensions.copy(
                recommendedArtistsFeedLayout = MASONRY,
                recommendedArtistPreviewCount = 3,
                refreshRecommendedArtistsOnFollowingEnter = false,
                quickReviewUseStackMode = false,
                stackReview = StackReviewSettings(),
                openSocialImageAtPage = true,
                completeBatchAdvances = true
            ),
        )
        for (settings in listOf(allSocial, mixed)) {
            val restored = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(settings)).settings
            assertEquals(settings.discoverFeedLayout, restored.discoverFeedLayout)
            assertEquals(settings.followingFeedLayout, restored.followingFeedLayout)
            assertEquals(settings.searchFeedLayout, restored.searchFeedLayout)
            assertEquals(settings.rankingFeedLayout, restored.rankingFeedLayout)
            assertEquals(settings.recommendationsFeedLayout, restored.recommendationsFeedLayout)
            assertEquals(settings.libraryFeedLayout, restored.libraryFeedLayout)
            assertEquals(settings.watchLaterFeedLayout, restored.watchLaterFeedLayout)
            assertEquals(settings.historyFeedLayout, restored.historyFeedLayout)
            assertEquals(settings.recommendationHistoryFeedLayout, restored.recommendationHistoryFeedLayout)
            assertEquals(settings.r18FeedLayout, restored.r18FeedLayout)
            assertEquals(settings.artistFeedLayout, restored.artistFeedLayout)
            assertEquals(settings.multiImageLayoutMode, restored.multiImageLayoutMode)
            assertEquals(settings.feedPresentation.masonryMultiImageCarousel, restored.feedPresentation.masonryMultiImageCarousel)
            assertEquals(settings.feedPresentation.masonrySwipeStepScroll, restored.feedPresentation.masonrySwipeStepScroll)
            assertEquals(settings.feedPresentation.socialSwipeStepScroll, restored.feedPresentation.socialSwipeStepScroll)
            assertEquals(settings.feedPresentation.feedSwipeStepThresholdDp, restored.feedPresentation.feedSwipeStepThresholdDp)
            assertEquals(settings.socialPostColumnMode, restored.socialPostColumnMode)
            assertEquals(settings.mergeSingleImagePosts, restored.mergeSingleImagePosts)
            assertEquals(settings.socialFeedMinWidthDp, restored.socialFeedMinWidthDp)
            assertEquals(settings.socialMultiColumnThresholdDp, restored.socialMultiColumnThresholdDp)
            assertEquals(settings.ptiloExtensions.recommendedArtistsFeedLayout, restored.ptiloExtensions.recommendedArtistsFeedLayout)
            assertEquals(settings.ptiloExtensions.recommendedArtistPreviewCount, restored.ptiloExtensions.recommendedArtistPreviewCount)
            assertEquals(
                settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter,
                restored.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter
            )
            assertEquals(settings.ptiloExtensions.quickReviewUseStackMode, restored.ptiloExtensions.quickReviewUseStackMode)
            assertEquals(settings.ptiloExtensions.stackReview, restored.ptiloExtensions.stackReview)
            assertEquals(settings.ptiloExtensions.openSocialImageAtPage, restored.ptiloExtensions.openSocialImageAtPage)
            assertEquals(settings.ptiloExtensions.completeBatchAdvances, restored.ptiloExtensions.completeBatchAdvances)
        }
    }

    @Test
    fun olderAndUnknownSettingsUseDefaults() {
        val restored = ShaftSettingsCompat.importFromJson(
            """{"ptiloDesktop":{"discoverFeedLayout":"future","followingFeedLayout":{},"artistFeedLayout":"future","socialFeedMinWidthDp":9999,"multiImageLayoutMode":null,"mergeSingleImagePosts":{},"recommendedArtistsFeedLayout":"future","recommendedArtistPreviewCount":99}}"""
        ).settings
        assertEquals(MASONRY, restored.discoverFeedLayout)
        assertEquals(MASONRY, restored.followingFeedLayout)
        assertEquals(MASONRY, restored.artistFeedLayout)
        assertEquals(760, restored.socialFeedMinWidthDp)
        assertEquals(600, restored.socialMultiColumnThresholdDp)
        assertEquals(GRID, restored.multiImageLayoutMode)
        assertEquals(true, restored.feedPresentation.masonryMultiImageCarousel)
        assertEquals(false, restored.feedPresentation.masonrySwipeStepScroll)
        assertEquals(false, restored.feedPresentation.socialSwipeStepScroll)
        assertEquals(72, restored.feedPresentation.feedSwipeStepThresholdDp)
        assertEquals(SINGLE, restored.socialPostColumnMode)
        assertEquals(false, restored.mergeSingleImagePosts)
        assertEquals(MASONRY, restored.ptiloExtensions.recommendedArtistsFeedLayout)
        assertEquals(12, restored.ptiloExtensions.recommendedArtistPreviewCount)
        assertEquals(false, restored.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter)
        assertEquals(false, restored.ptiloExtensions.quickReviewUseStackMode)
        assertEquals(StackReviewSettings(), restored.ptiloExtensions.stackReview)
        assertEquals(true, restored.ptiloExtensions.openSocialImageAtPage)
        assertEquals(false, restored.ptiloExtensions.completeBatchAdvances)
    }

    @Test
    fun shaftTimelinePreferenceAppliesOnlyToFollowingWhenNotOverridden() {
        val shaft = ShaftSettingsCompat.importFromJson("""{"useStaggeredLayout":false}""").settings
        assertEquals(SOCIAL, shaft.followingFeedLayout)
        assertEquals(MASONRY, shaft.discoverFeedLayout)
        val explicit = ShaftSettingsCompat.importFromJson(
            """{"useStaggeredLayout":false,"ptiloExtensions":{"followingFeedLayout":"MASONRY"}}"""
        ).settings
        assertEquals(MASONRY, explicit.followingFeedLayout)
    }
}
