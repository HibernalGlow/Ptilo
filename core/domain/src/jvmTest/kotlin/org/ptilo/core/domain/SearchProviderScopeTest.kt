package org.ptilo.core.domain

import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.workspace.WorkspacePresets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchProviderScopeTest {

    @Test
    fun legacyHistoryAndPinnedDefaultsToPixiv() {
        val settings = SearchSettings(
            searchHistory = listOf("miku", "ptilopsis"),
            pinnedSearches = listOf("arknights")
        )

        val historyMap = settings.resolvedSearchHistoryByProvider()
        val pinnedMap = settings.resolvedPinnedSearchesByProvider()

        assertEquals(listOf("miku", "ptilopsis"), historyMap[SourceIds.PIXIV])
        assertEquals(listOf("arknights"), pinnedMap[SourceIds.PIXIV])
    }

    @Test
    fun visibilityFollowsWorkspaceByDefaultAndRespectsIndependentOverrides() {
        val ptiloWs = WorkspacePresets.ptiloWorkspace()
        val booruSiteId = BooruPresetSites.defaults().first().id

        // 默认跟随工作空间：Ptilo 空间只显示 Pixiv，不显示 Booru
        assertTrue(isProviderInWorkspace(ptiloWs, SourceIds.PIXIV))
        assertFalse(isProviderInWorkspace(ptiloWs, booruSiteId))

        var settings = SearchSettings()
        assertTrue(resolveProviderSearchVisibility(SourceIds.PIXIV, true, settings.searchEntryVisibilityByProvider))
        assertFalse(resolveProviderSearchVisibility(booruSiteId, false, settings.searchEntryVisibilityByProvider))
        assertTrue(resolveProviderSearchVisibility(SourceIds.PIXIV, true, settings.searchHistoryVisibilityByProvider))
        assertFalse(resolveProviderSearchVisibility(booruSiteId, false, settings.searchHistoryVisibilityByProvider))

        // 强制显示 Booru 搜索入口，同时强制隐藏 Pixiv 搜索历史；互不影响
        settings = settings
            .withSearchEntryVisibility(booruSiteId, SearchProviderVisibilityMode.FORCE_SHOW)
            .withSearchHistoryVisibility(SourceIds.PIXIV, SearchProviderVisibilityMode.FORCE_HIDE)

        assertTrue(resolveProviderSearchVisibility(booruSiteId, false, settings.searchEntryVisibilityByProvider))
        assertFalse(resolveProviderSearchVisibility(booruSiteId, false, settings.searchHistoryVisibilityByProvider))
        assertTrue(resolveProviderSearchVisibility(SourceIds.PIXIV, true, settings.searchEntryVisibilityByProvider))
        assertFalse(resolveProviderSearchVisibility(SourceIds.PIXIV, true, settings.searchHistoryVisibilityByProvider))

        // 重置为 FOLLOW_WORKSPACE 时移除覆盖项
        settings = settings
            .withSearchEntryVisibility(booruSiteId, SearchProviderVisibilityMode.FOLLOW_WORKSPACE)
            .withSearchHistoryVisibility(SourceIds.PIXIV, SearchProviderVisibilityMode.FOLLOW_WORKSPACE)
        assertTrue(settings.searchEntryVisibilityByProvider.isEmpty())
        assertTrue(settings.searchHistoryVisibilityByProvider.isEmpty())
    }

    @Test
    fun recordPinRemoveAndClearAreScopedByProvider() {
        val booruId = "booru.danbooru_donmai"
        var settings = SearchSettings(
            searchHistory = listOf("old_pixiv"),
            pinnedSearches = listOf("old_pin")
        )

        settings = settings
            .recordSearchHistory("new_booru", booruId)
            .togglePinnedSearch("booru_pin", booruId)

        assertEquals(listOf("old_pixiv"), settings.resolvedSearchHistoryByProvider()[SourceIds.PIXIV])
        assertEquals(listOf("new_booru"), settings.resolvedSearchHistoryByProvider()[booruId])
        assertEquals(listOf("old_pin"), settings.resolvedPinnedSearchesByProvider()[SourceIds.PIXIV])
        assertEquals(listOf("booru_pin"), settings.resolvedPinnedSearchesByProvider()[booruId])

        // 仅清空 booruId 的历史不影响 Pixiv
        settings = settings.clearSearchHistory(setOf(booruId))
        assertEquals(emptyList(), settings.resolvedSearchHistoryByProvider()[booruId])
        assertEquals(listOf("old_pixiv"), settings.resolvedSearchHistoryByProvider()[SourceIds.PIXIV])

        // 删除 Pixiv 历史同时同步旧字段，避免重新复活
        settings = settings.removeSearchHistoryItem("old_pixiv", SourceIds.PIXIV)
        assertEquals(emptyList(), settings.searchHistory)
        assertEquals(emptyList(), settings.resolvedSearchHistoryByProvider()[SourceIds.PIXIV])
    }
}
