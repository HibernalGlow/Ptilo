package org.ptilo.core.domain

import kotlinx.serialization.Serializable

@Serializable
data class SearchFilterPersistDefaults(
    val aiModePersist: FilterPersist = FilterPersist.Global,
    val r18ModePersist: FilterPersist = FilterPersist.Global,
    val sortPersist: FilterPersist = FilterPersist.Global,
    val targetPersist: FilterPersist = FilterPersist.Global,
    val rememberedSort: String? = null,
    val rememberedTarget: String? = null,
    val rememberedNovelGenre: Int? = null,
    val rememberedNovelOriginalOnly: Boolean? = null,
    val rememberedNovelReplaceableOnly: Boolean? = null,
    val rememberedNovelGroupBySeries: Boolean? = null,
)

data class SearchSettings(
    val searchDefaultSortType: String = "",
    val searchExitConfirm: Boolean = false,
    val searchRememberedAiMode: String? = null,
    val searchRememberedBookmarkFilter: String? = null,
    val searchRememberedR18Mode: String? = null,
    val searchRememberedPotentialViolation: String? = null,
    val searchFilterV3Defaults: SearchFilterPersistDefaults = SearchFilterPersistDefaults(),
    val searchSortType: SearchSortType = SearchSortType.DATE_DESC,
    val aiFilter: AiFilterMode = AiFilterMode.DO_NOT_FILTER,
    val r18Filter: R18FilterMode = R18FilterMode.ALL,
    val searchSizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    val starIllustMinimum: Int = 0,
    val searchHistory: List<String> = emptyList(),
    val pinnedSearches: List<String> = emptyList(),
    val searchHistoryByProvider: Map<String, List<String>> = emptyMap(),
    val pinnedSearchesByProvider: Map<String, List<String>> = emptyMap(),
    val searchEntryVisibilityByProvider: Map<String, SearchProviderVisibilityMode> = emptyMap(),
    val searchHistoryVisibilityByProvider: Map<String, SearchProviderVisibilityMode> = emptyMap(),
    val searchPresets: List<SearchPreset> = emptyList(),
    val lastLocalRankingPresetId: String? = null,
    val collectionConditions: PresetCollectionConditions = PresetCollectionConditions(),
    val hideSearchObstruction: Boolean = false,
)

@Serializable
enum class SearchProviderVisibilityMode(val displayName: String) {
    FOLLOW_WORKSPACE("跟随工作空间"),
    FORCE_SHOW("强制显示"),
    FORCE_HIDE("强制隐藏")
}

fun resolveProviderSearchVisibility(
    instanceId: String,
    inWorkspace: Boolean,
    overrides: Map<String, SearchProviderVisibilityMode>
): Boolean = when (overrides[instanceId] ?: SearchProviderVisibilityMode.FOLLOW_WORKSPACE) {
    SearchProviderVisibilityMode.FOLLOW_WORKSPACE -> inWorkspace
    SearchProviderVisibilityMode.FORCE_SHOW -> true
    SearchProviderVisibilityMode.FORCE_HIDE -> false
}

fun isProviderInWorkspace(
    workspace: org.ptilo.core.domain.workspace.WorkspaceDefinition,
    instanceId: String
): Boolean {
    val boundIds = workspace.enabledInstanceIds().toSet()
    if (instanceId == org.ptilo.core.contracts.SourceIds.PIXIV) {
        return boundIds.isEmpty() || org.ptilo.core.contracts.SourceIds.PIXIV in boundIds
    }
    val includeAllEnabledBooru =
        workspace.id == org.ptilo.core.domain.workspace.WorkspacePresets.ID_BOORUFLOW ||
            workspace.id == org.ptilo.core.domain.workspace.WorkspacePresets.ID_UNIFIED
    return includeAllEnabledBooru || boundIds.isEmpty() || instanceId in boundIds
}

fun SearchSettings.resolvedSearchHistoryByProvider(): Map<String, List<String>> {
    val pixivId = org.ptilo.core.contracts.SourceIds.PIXIV
    if (pixivId in searchHistoryByProvider || searchHistory.isEmpty()) {
        return searchHistoryByProvider
    }
    return searchHistoryByProvider + (pixivId to searchHistory)
}

fun SearchSettings.resolvedPinnedSearchesByProvider(): Map<String, List<String>> {
    val pixivId = org.ptilo.core.contracts.SourceIds.PIXIV
    if (pixivId in pinnedSearchesByProvider || pinnedSearches.isEmpty()) {
        return pinnedSearchesByProvider
    }
    return pinnedSearchesByProvider + (pixivId to pinnedSearches)
}

fun SearchSettings.recordSearchHistory(
    term: String,
    providerId: String,
    maxPerProvider: Int = 20
): SearchSettings {
    val clean = term.trim()
    if (clean.isEmpty()) return this
    val targetProvider = providerId.ifBlank { org.ptilo.core.contracts.SourceIds.PIXIV }
    val currentMap = resolvedSearchHistoryByProvider().toMutableMap()
    val existing = currentMap[targetProvider].orEmpty()
    val updated = (listOf(clean) + existing.filterNot { it == clean }).take(maxPerProvider)
    if (updated == existing && targetProvider in searchHistoryByProvider) return this
    currentMap[targetProvider] = updated
    val pixivHistory = currentMap[org.ptilo.core.contracts.SourceIds.PIXIV].orEmpty()
    return copy(
        searchHistory = pixivHistory,
        searchHistoryByProvider = currentMap
    )
}

fun SearchSettings.togglePinnedSearch(
    term: String,
    providerId: String,
    maxPerProvider: Int = 16
): SearchSettings {
    val clean = term.trim()
    if (clean.isEmpty()) return this
    val targetProvider = providerId.ifBlank { org.ptilo.core.contracts.SourceIds.PIXIV }
    val currentMap = resolvedPinnedSearchesByProvider().toMutableMap()
    val existing = currentMap[targetProvider].orEmpty()
    val updated = if (clean in existing) {
        existing - clean
    } else {
        (listOf(clean) + existing).take(maxPerProvider)
    }
    currentMap[targetProvider] = updated
    val pixivPinned = currentMap[org.ptilo.core.contracts.SourceIds.PIXIV].orEmpty()
    return copy(
        pinnedSearches = pixivPinned,
        pinnedSearchesByProvider = currentMap
    )
}

fun SearchSettings.removeSearchHistoryItem(
    term: String,
    providerId: String
): SearchSettings {
    val targetProvider = providerId.ifBlank { org.ptilo.core.contracts.SourceIds.PIXIV }
    val currentMap = resolvedSearchHistoryByProvider().toMutableMap()
    val existing = currentMap[targetProvider].orEmpty()
    val updated = existing.filterNot { it == term }
    currentMap[targetProvider] = updated
    val pixivHistory = currentMap[org.ptilo.core.contracts.SourceIds.PIXIV].orEmpty()
    return copy(
        searchHistory = pixivHistory,
        searchHistoryByProvider = currentMap
    )
}

fun SearchSettings.clearSearchHistory(
    providerIds: Set<String>? = null
): SearchSettings {
    val currentMap = resolvedSearchHistoryByProvider().toMutableMap()
    if (providerIds == null) {
        currentMap.keys.forEach { currentMap[it] = emptyList() }
    } else {
        providerIds.forEach { id -> currentMap[id] = emptyList() }
    }
    val pixivHistory = currentMap[org.ptilo.core.contracts.SourceIds.PIXIV].orEmpty()
    return copy(
        searchHistory = pixivHistory,
        searchHistoryByProvider = currentMap
    )
}

fun SearchSettings.withSearchEntryVisibility(
    providerId: String,
    mode: SearchProviderVisibilityMode
): SearchSettings {
    val next = if (mode == SearchProviderVisibilityMode.FOLLOW_WORKSPACE) {
        searchEntryVisibilityByProvider - providerId
    } else {
        searchEntryVisibilityByProvider + (providerId to mode)
    }
    return copy(searchEntryVisibilityByProvider = next)
}

fun SearchSettings.withSearchHistoryVisibility(
    providerId: String,
    mode: SearchProviderVisibilityMode
): SearchSettings {
    val next = if (mode == SearchProviderVisibilityMode.FOLLOW_WORKSPACE) {
        searchHistoryVisibilityByProvider - providerId
    } else {
        searchHistoryVisibilityByProvider + (providerId to mode)
    }
    return copy(searchHistoryVisibilityByProvider = next)
}
