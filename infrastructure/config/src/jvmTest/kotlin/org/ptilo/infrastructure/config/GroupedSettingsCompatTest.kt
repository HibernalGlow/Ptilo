package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.SearchSettings
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class GroupedSettingsCompatTest {
    @Test
    fun oldKeysPopulateFeatureGroupsAndExportWithoutGroupWrappers() {
        val legacy = """
            {
              "autoFuckChina": true,
              "imageReadTimeout": 42,
              "privateStar": true,
              "saveViewHistory": false,
              "aiTranslateEnabled": true,
              "autoPlayUgoira": false,
              "ptiloDesktop": {
                "appTheme": "dark",
                "downloadConcurrentTasks": 4,
                "novelFontSize": 22,
                "discoverFeedLayout": "SOCIAL",
                "cardShowAuthor": false
              }
            }
        """.trimIndent()
        val settings = ShaftSettingsCompat.importFromJson(legacy).settings
        assertEquals(true, settings.network.directConnect)
        assertEquals(42, settings.network.imageReadTimeout)
        assertEquals(true, settings.bookmarks.privateStar)
        assertEquals(false, settings.history.saveViewHistory)
        assertEquals(true, settings.translation.aiTranslateEnabled)
        assertEquals(false, settings.shaftNative.autoPlayUgoira)
        assertEquals("dark", settings.appearance.appTheme)
        assertEquals(4, settings.download.downloadConcurrentTasks)
        assertEquals(22, settings.novelReader.novelFontSize)
        assertEquals(FeedLayoutMode.SOCIAL, settings.feedPresentation.discoverFeedLayout)
        assertEquals(false, settings.cards.cardShowAuthor)

        val exported = ShaftSettingsCompat.exportToJson(settings)
        val root = Json.parseToJsonElement(exported).jsonObject
        val extensions = root.getValue("ptiloExtensions").jsonObject
        assertEquals("true", root.getValue("autoFuckChina").toString())
        assertEquals("\"dark\"", extensions.getValue("appTheme").toString())
        for (key in listOf("network", "appearance", "cards", "feedPresentation", "shaftNative")) {
            assertFalse(key in root || key in extensions, "Unexpected in-memory settings group: $key")
        }
        val restored = ShaftSettingsCompat.importFromJson(exported).settings
        assertEquals(settings.appearance, restored.appearance)
        assertEquals(settings.cards, restored.cards)
        assertEquals(settings.feedPresentation, restored.feedPresentation)
        assertEquals(settings.novelReader.novelFontSize, restored.novelReader.novelFontSize)
    }

    @Test
    fun lastLocalRankingPresetIdRoundTripsThroughShaftCompat() {
        val base = ShaftSettingsCompat.importFromJson("{}").settings
        val withLastPreset = base.copy(
            search = SearchSettings(lastLocalRankingPresetId = "preset_3")
        )
        val exported = ShaftSettingsCompat.exportToJson(withLastPreset)
        val restored = ShaftSettingsCompat.importFromJson(exported).settings
        assertEquals("preset_3", restored.search.lastLocalRankingPresetId)
    }
}
