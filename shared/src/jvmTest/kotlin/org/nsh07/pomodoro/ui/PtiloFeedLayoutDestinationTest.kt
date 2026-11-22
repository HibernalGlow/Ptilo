package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.FeedLayoutMode.MASONRY
import org.ptilo.core.domain.FeedLayoutMode.SOCIAL
import org.ptilo.core.domain.FeedPresentationSettings
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class PtiloFeedLayoutDestinationTest {
    @Test
    fun eachQuickSwitchUpdatesOnlyItsOwnDestination() {
        val initial = PtiloSettings(feedPresentation = FeedPresentationSettings(mergeSingleImagePosts = true))
        FeedLayoutDestination.entries.forEach { destination ->
            val switched = destination.update(initial, destination.mode(initial).otherLayout())
            FeedLayoutDestination.entries.forEach { other ->
                assertEquals(if (other == destination) SOCIAL else MASONRY, other.mode(switched), other.label)
            }
            assertEquals(initial, destination.update(switched, destination.mode(switched).otherLayout()))
        }
    }

    @Test
    fun togglingFollowingPreservesExistingPreferencesOnOtherScreens() {
        val settings = PtiloSettings(
            feedPresentation = FeedPresentationSettings(
                discoverFeedLayout = SOCIAL,
                historyFeedLayout = SOCIAL,
                mergeSingleImagePosts = true,
            ),
        )
        assertEquals(settings.copy(feedPresentation = settings.feedPresentation.copy(followingFeedLayout = SOCIAL)), FeedLayoutDestination.FOLLOWING.update(settings, SOCIAL))
    }
}
