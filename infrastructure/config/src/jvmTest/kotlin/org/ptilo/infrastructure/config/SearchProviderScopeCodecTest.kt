package org.ptilo.infrastructure.config

import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchProviderVisibilityMode
import org.ptilo.core.domain.recordSearchHistory
import org.ptilo.core.domain.togglePinnedSearch
import org.ptilo.core.domain.withSearchEntryVisibility
import org.ptilo.core.domain.withSearchHistoryVisibility
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchProviderScopeCodecTest {

    @Test
    fun legacyJsonMigratesHistoryAndPinnedToPixiv() {
        val legacyJson = """
            {
              "ptiloExtensions": {
                "searchHistory": ["ptilopsis", "arknights"],
                "pinnedSearches": ["fuyunjian"]
              }
            }
        """.trimIndent()

        val imported = ShaftSettingsCompat.importFromJson(legacyJson).settings
        assertEquals(listOf("ptilopsis", "arknights"), imported.search.searchHistoryByProvider[SourceIds.PIXIV])
        assertEquals(listOf("fuyunjian"), imported.search.pinnedSearchesByProvider[SourceIds.PIXIV])
    }

    @Test
    fun roundTripsProviderScopedHistoryAndVisibilityModes() {
        val booruId = "booru.danbooru_donmai"
        val original = PtiloSettings(
            search = PtiloSettings().search
                .recordSearchHistory("miku", SourceIds.PIXIV)
                .recordSearchHistory("1girl", booruId)
                .togglePinnedSearch("hatsune_miku", booruId)
                .withSearchEntryVisibility(booruId, SearchProviderVisibilityMode.FORCE_SHOW)
                .withSearchHistoryVisibility(SourceIds.PIXIV, SearchProviderVisibilityMode.FORCE_HIDE)
        )

        val exported = ShaftSettingsCompat.exportToJson(original)
        val reimported = ShaftSettingsCompat.importFromJson(exported).settings

        assertEquals(listOf("miku"), reimported.search.searchHistoryByProvider[SourceIds.PIXIV])
        assertEquals(listOf("1girl"), reimported.search.searchHistoryByProvider[booruId])
        assertEquals(listOf("hatsune_miku"), reimported.search.pinnedSearchesByProvider[booruId])
        assertEquals(
            SearchProviderVisibilityMode.FORCE_SHOW,
            reimported.search.searchEntryVisibilityByProvider[booruId]
        )
        assertEquals(
            SearchProviderVisibilityMode.FORCE_HIDE,
            reimported.search.searchHistoryVisibilityByProvider[SourceIds.PIXIV]
        )
    }
}
