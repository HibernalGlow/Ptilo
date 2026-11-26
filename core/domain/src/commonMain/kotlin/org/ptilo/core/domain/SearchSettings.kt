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
    val searchPresets: List<SearchPreset> = emptyList(),
    val lastLocalRankingPresetId: String? = null,
    val collectionConditions: PresetCollectionConditions = PresetCollectionConditions(),
    val hideSearchObstruction: Boolean = false,
)
