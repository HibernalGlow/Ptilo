package org.ptilo.infrastructure.config

import org.ptilo.core.domain.FloatingStageStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TagBubbleWindowMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpecialPanelSettingsCompatTest {

    @Test
    fun specialPanelBubbleSettingsDefaultToTrueWhenMissingInJson() {
        val imported = ShaftSettingsCompat.importFromJson("{}").settings
        assertTrue(imported.navigation.specialPanelBubblesEnabled)
        assertTrue(imported.navigation.recommendedArtistsInBubble)
        assertTrue(imported.navigation.quickReviewInBubble)
        assertTrue(imported.navigation.searchInBubble)
        assertTrue(imported.navigation.settingsInBubble)
        assertTrue(imported.navigation.specialBubbleSingleInstance)
        assertTrue(imported.navigation.tagSearchInBubble)
        assertEquals(TagBubbleWindowMode.FLOATING, imported.navigation.tagBubbleWindowMode)
        assertEquals(FloatingStageStyle.FLOATING, imported.navigation.floatingStageStyle)
    }

    @Test
    fun specialPanelBubbleSettingsImportExplicitFalse() {
        val json = """
            {
              "ptiloExtensions": {
                "specialPanelBubblesEnabled": false,
                "recommendedArtistsInBubble": false,
                "quickReviewInBubble": false,
                "searchInBubble": false,
                "settingsInBubble": false,
                "specialBubbleSingleInstance": false,
                "tagSearchInBubble": false,
                "tagBubbleWindowMode": "FULLSCREEN",
                "floatingStageStyle": "FUSED"
              }
            }
        """.trimIndent()
        val imported = ShaftSettingsCompat.importFromJson(json).settings
        assertFalse(imported.navigation.specialPanelBubblesEnabled)
        assertFalse(imported.navigation.recommendedArtistsInBubble)
        assertFalse(imported.navigation.quickReviewInBubble)
        assertFalse(imported.navigation.searchInBubble)
        assertFalse(imported.navigation.settingsInBubble)
        assertFalse(imported.navigation.specialBubbleSingleInstance)
        assertFalse(imported.navigation.tagSearchInBubble)
        assertEquals(TagBubbleWindowMode.FULLSCREEN, imported.navigation.tagBubbleWindowMode)
        assertEquals(FloatingStageStyle.FUSED, imported.navigation.floatingStageStyle)
    }

    @Test
    fun specialPanelBubbleSettingsExportAndImportRoundTrip() {
        val custom = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                recommendedArtistsInBubble = true,
                quickReviewInBubble = false,
                searchInBubble = false,
                settingsInBubble = true,
                specialBubbleSingleInstance = false,
                tagSearchInBubble = false,
                tagBubbleWindowMode = TagBubbleWindowMode.FULLSCREEN,
                floatingStageStyle = FloatingStageStyle.FUSED
            )
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        assertTrue(exported.contains("\"searchInBubble\": false"))
        assertTrue(exported.contains("\"settingsInBubble\": true"))
        assertTrue(exported.contains("\"tagSearchInBubble\": false"))
        assertTrue(exported.contains("\"tagBubbleWindowMode\": \"FULLSCREEN\""))
        assertTrue(exported.contains("\"floatingStageStyle\": \"FUSED\""))

        val imported = ShaftSettingsCompat.importFromJson(exported).settings
        assertTrue(imported.navigation.specialPanelBubblesEnabled)
        assertTrue(imported.navigation.recommendedArtistsInBubble)
        assertFalse(imported.navigation.quickReviewInBubble)
        assertFalse(imported.navigation.searchInBubble)
        assertTrue(imported.navigation.settingsInBubble)
        assertFalse(imported.navigation.specialBubbleSingleInstance)
        assertFalse(imported.navigation.tagSearchInBubble)
        assertEquals(TagBubbleWindowMode.FULLSCREEN, imported.navigation.tagBubbleWindowMode)
        assertEquals(FloatingStageStyle.FUSED, imported.navigation.floatingStageStyle)
    }

    @Test
    fun searchAndSettingsInBubbleRoundTripBothDisabled() {
        val custom = PtiloSettings(
            navigation = NavigationSettings(
                searchInBubble = false,
                settingsInBubble = false
            )
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings
        assertFalse(imported.navigation.searchInBubble)
        assertFalse(imported.navigation.settingsInBubble)
    }

    @Test
    fun searchAndSettingsInBubbleRoundTripBothEnabled() {
        val custom = PtiloSettings(
            navigation = NavigationSettings(
                searchInBubble = true,
                settingsInBubble = true
            )
        )
        val exported = ShaftSettingsCompat.exportToJson(custom)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings
        assertTrue(imported.navigation.searchInBubble)
        assertTrue(imported.navigation.settingsInBubble)
    }
}
