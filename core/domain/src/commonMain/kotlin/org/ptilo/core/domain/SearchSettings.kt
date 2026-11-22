package org.ptilo.core.domain

data class SearchSettings(
    val searchDefaultSortType: String = "",
    val searchExitConfirm: Boolean = false,
    val searchRememberedAiMode: String? = null,
    val searchRememberedBookmarkFilter: String? = null,
    val searchRememberedR18Mode: String? = null,
    val searchRememberedPotentialViolation: String? = null,
    val searchSortType: SearchSortType = SearchSortType.DATE_DESC,
    val aiFilter: AiFilterMode = AiFilterMode.DO_NOT_FILTER,
    val r18Filter: R18FilterMode = R18FilterMode.ALL,
    val searchSizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    val starIllustMinimum: Int = 0,
    val searchHistory: List<String> = emptyList(),
    val pinnedSearches: List<String> = emptyList(),
    val searchPresets: List<SearchPreset> = emptyList(),
    val collectionConditions: PresetCollectionConditions = PresetCollectionConditions(),
    val hideSearchObstruction: Boolean = false,
)
