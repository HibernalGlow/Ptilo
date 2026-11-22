package org.ptilo.infrastructure.config

import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.FeedPresentationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.cardInformation
import org.ptilo.core.domain.withCardInformation
import kotlin.test.Test
import kotlin.test.assertEquals

class CardInformationPreferencesCompatTest {
    @Test
    fun differentProfilesRoundTripWithoutOverwritingEachOther() {
        val masonry = CardInformationPreferences(style = CardInfoStyle.BELOW, titleMaxLines = 3, showTags = true)
        val social = CardInformationPreferences(
            style = CardInfoStyle.OVERLAY, overlayOpacity = 0.84f, titleMaxLines = 2, showTags = true,
            showAuthorAvatar = false, showQuickDownload = true
        )
        val settings = PtiloSettings(feedPresentation = FeedPresentationSettings(mergeSingleImagePosts = true))
            .withCardInformation(FeedLayoutMode.MASONRY, masonry)
            .withCardInformation(FeedLayoutMode.SOCIAL, social)
        val decoded = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(settings)).settings
        assertEquals(masonry, decoded.cardInformation(FeedLayoutMode.MASONRY))
        assertEquals(social, decoded.cardInformation(FeedLayoutMode.SOCIAL))
        assertEquals(true, decoded.mergeSingleImagePosts)
    }

    @Test
    fun oldSettingsCarryForwardVisibilityWithoutChangingTheSocialPlacement() {
        val settings = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"cardInfoStyle":"OVERLAY","cardShowTitle":false,"cardShowAuthorAvatar":false,"cardShowQuickDownload":true}}"""
        ).settings
        assertEquals(CardInfoStyle.OVERLAY, settings.cardInfoStyle)
        assertEquals(
            CardInformationPreferences(showTitle = false, showAuthorAvatar = false, showQuickDownload = true),
            settings.socialCardInformation
        )
    }

    @Test
    fun malformedAndFutureValuesDoNotBreakImport() {
        val settings = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"cardShowTags":{},"socialCardInformation":{"style":"FUTURE","overlayOpacity":4,"titleMaxLines":8,"showTags":true}}}"""
        ).settings
        assertEquals(false, settings.cardShowTags)
        assertEquals(CardInformationPreferences(overlayOpacity = 0.95f, titleMaxLines = 3, showTags = true), settings.socialCardInformation)
    }
}
