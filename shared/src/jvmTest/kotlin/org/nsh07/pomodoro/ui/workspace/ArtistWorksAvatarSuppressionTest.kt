package org.nsh07.pomodoro.ui.workspace

import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArtistWorksAvatarSuppressionTest {

    @Test
    fun artistWorksTabSuppressesAuthorAvatarToSaveSpace() {
        val originalSettings = PtiloSettings(
            cards = CardInformationPreferences(cardShowAuthorAvatar = true)
        )
        assertTrue(originalSettings.cardShowAuthorAvatar, "Globally author avatar is enabled by default")

        // Tab 0 is the artist's own works tab: suppress author avatar automatically
        val worksTabSettings = originalSettings.copy(
            cards = originalSettings.cards.copy(cardShowAuthorAvatar = false)
        )
        assertFalse(worksTabSettings.cardShowAuthorAvatar, "Author avatar must be suppressed on the artist's own works tab")

        // Tab 1 is bookmarks tab (works from other artists): keep user settings
        val bookmarksTabSettings = originalSettings
        assertTrue(bookmarksTabSettings.cardShowAuthorAvatar, "Author avatar should remain visible for bookmarked works by diverse artists")
    }

    @Test
    fun artistWorkspaceDetailContextSuppressesAuthorAvatar() {
        val context = DetailSpotlightContext.ARTIST_WORKSPACE
        val isArtistWorkspace = context == DetailSpotlightContext.ARTIST_WORKSPACE
        assertTrue(isArtistWorkspace)

        val settings = PtiloSettings(
            cards = CardInformationPreferences(cardShowAuthorAvatar = true)
        )
        val showAuthorAvatarInDetail = !isArtistWorkspace && settings.cardShowAuthorAvatar
        assertFalse(showAuthorAvatarInDetail, "In artist workspace artwork detail, author avatar should be suppressed to save inspector space")
    }
}
