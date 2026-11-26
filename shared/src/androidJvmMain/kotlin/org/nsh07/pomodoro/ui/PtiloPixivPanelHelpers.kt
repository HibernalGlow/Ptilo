package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*
import java.util.UUID

internal fun defaultIllustSearchFilter(settings: PtiloSettings): ShaftSearchFilterV3 = ShaftSearchFilterV3(
    sort = ShaftSortType.sanitize(settings.searchDefaultSortType)?.ifBlank { ShaftSortType.POPULAR_DESC }
        ?: ShaftSortType.POPULAR_DESC,
    aiMode = ShaftAiMode.entries.find { it.name == settings.searchRememberedAiMode }
        ?: if (settings.deleteAIIllust) ShaftAiMode.ExcludeAi else ShaftAiMode.All,
    bookmarkFilter = settings.searchRememberedBookmarkFilter?.toBooleanStrictOrNull() ?: settings.searchFilterBookmarked,
    r18Mode = ShaftR18Mode.entries.find { it.name == settings.searchRememberedR18Mode } ?: ShaftR18Mode.All,
    includePotentialViolationWorks = settings.searchRememberedPotentialViolation?.toBooleanStrictOrNull() ?: true,
)

internal data class LegacySearchFilterState(
    val sort: SearchSortType,
    val searchTarget: SearchTargetType,
    val ai: AiFilterMode,
    val r18: R18FilterMode,
    val size: SearchSizeFilter,
    val minBookmarks: Int,
    val startDate: String?,
    val endDate: String?,
    val dateRangeLabel: String?
)

internal fun ShaftSearchFilterV3.toLegacySearchState(): LegacySearchFilterState = LegacySearchFilterState(
    sort = ShaftSortType.toLegacy(sort),
    searchTarget = when (searchTarget) {
        ShaftSearchTarget.ExactMatchForTags -> SearchTargetType.EXACT_MATCH_FOR_TAGS
        ShaftSearchTarget.TitleAndCaption -> SearchTargetType.TITLE_AND_CAPTION
        else -> SearchTargetType.PARTIAL_MATCH_FOR_TAGS
    },
    ai = when (aiMode) {
        ShaftAiMode.ExcludeAi -> AiFilterMode.HIDE_AI
        ShaftAiMode.OnlyAi -> AiFilterMode.SHOW_ONLY_AI
        else -> AiFilterMode.DO_NOT_FILTER
    },
    r18 = when (r18Mode) {
        ShaftR18Mode.SafeOnly -> R18FilterMode.SAFE_ONLY
        ShaftR18Mode.R18Only -> R18FilterMode.R18_ONLY
        else -> R18FilterMode.ALL
    },
    size = when {
        ratioPattern == RatioPattern.Landscape -> SearchSizeFilter.LANDSCAPE
        ratioPattern == RatioPattern.Portrait -> SearchSizeFilter.PORTRAIT
        resolutionBucket == ResolutionBucket.Above3000 -> SearchSizeFilter.LARGE_ONLY
        resolutionBucket == ResolutionBucket.Between1000And2999 -> SearchSizeFilter.MEDIUM_OR_ABOVE
        else -> SearchSizeFilter.ALL
    },
    minBookmarks = bookmarkRange?.min ?: 0,
    startDate = startDate,
    endDate = endDate,
    dateRangeLabel = durationBucket?.displayName
)

internal fun legacySearchFilterV3(
    sort: SearchSortType,
    searchTarget: SearchTargetType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    size: SearchSizeFilter,
    minBookmarks: Int,
    usersIri: Int?,
    startDate: String?,
    endDate: String?
): ShaftSearchFilterV3 = ShaftSearchFilterV3(
    sort = ShaftSortType.fromLegacy(sort),
    searchTarget = when (searchTarget) {
        SearchTargetType.EXACT_MATCH_FOR_TAGS -> ShaftSearchTarget.ExactMatchForTags
        SearchTargetType.TITLE_AND_CAPTION -> ShaftSearchTarget.TitleAndCaption
        else -> ShaftSearchTarget.PartialMatchForTags
    },
    bookmarkRange = minBookmarks.takeIf { it > 0 }?.let { BookmarkRangeSpec(it, null) },
    keywordUsersBucket = KeywordUsersBucket.entries.firstOrNull { it.min == usersIri } ?: KeywordUsersBucket.None,
    startDate = startDate,
    endDate = endDate,
    aiMode = when (ai) {
        AiFilterMode.HIDE_AI -> ShaftAiMode.ExcludeAi
        AiFilterMode.SHOW_ONLY_AI -> ShaftAiMode.OnlyAi
        else -> ShaftAiMode.All
    },
    r18Mode = when (r18) {
        R18FilterMode.SAFE_ONLY -> ShaftR18Mode.SafeOnly
        R18FilterMode.R18_ONLY -> ShaftR18Mode.R18Only
        else -> ShaftR18Mode.All
    },
    ratioPattern = when (size) {
        SearchSizeFilter.LANDSCAPE -> RatioPattern.Landscape
        SearchSizeFilter.PORTRAIT -> RatioPattern.Portrait
        else -> null
    },
    resolutionBucket = when (size) {
        SearchSizeFilter.LARGE_ONLY -> ResolutionBucket.Above3000
        SearchSizeFilter.MEDIUM_OR_ABOVE -> ResolutionBucket.Between1000And2999
        else -> null
    }
)

internal fun mapBrowseHistoryToIllustSummaries(history: List<BrowseHistoryDto>): List<IllustSummaryDto> =
    history.filter { it.workType != "novel" }.map {
        IllustSummaryDto(
            id = it.workId,
            title = it.title,
            authorId = it.authorId,
            authorName = it.authorName,
            width = 0,
            height = 0,
            pageCount = it.pageCount,
            totalBookmarks = 0,
            totalViews = 0,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = emptyList(),
            previewUrl = it.coverUrl,
            pageUrls = it.pageUrls
        )
    }

/** 兼容仍使用旧版分散搜索状态的调用点：映射为 Shaft V3 筛选器后复用同一构建逻辑。 */
internal fun buildNewSearchPreset(
    presetName: String,
    query: String,
    sort: SearchSortType,
    searchTarget: SearchTargetType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    sizeFilter: SearchSizeFilter,
    minBookmarks: Int,
    dateRangeLabel: String?,
    startDate: String?,
    endDate: String?,
    currentItems: List<IllustSummaryDto>,
    autoCheck: Boolean
): SearchPreset = buildNewSearchPreset(
    presetName = presetName,
    query = query,
    filter = legacySearchFilterV3(
        sort = sort,
        searchTarget = searchTarget,
        ai = ai,
        r18 = r18,
        size = sizeFilter,
        minBookmarks = minBookmarks,
        usersIri = keywordBucketFrom(query)?.min,
        startDate = startDate,
        endDate = endDate
    ),
    currentItems = currentItems,
    autoCheck = autoCheck,
).copy(dateRangeLabel = dateRangeLabel)

internal fun buildNewSearchPreset(
    presetName: String,
    query: String,
    filter: ShaftSearchFilterV3,
    currentItems: List<IllustSummaryDto>?,
    autoCheck: Boolean
): SearchPreset = SearchPreset(
    id = UUID.randomUUID().toString(),
    name = presetName,
    query = query.trim(),
    sort = ShaftSortType.toLegacy(filter.sort),
    searchTarget = when (filter.searchTarget) {
        ShaftSearchTarget.ExactMatchForTags -> SearchTargetType.EXACT_MATCH_FOR_TAGS
        ShaftSearchTarget.TitleAndCaption -> SearchTargetType.TITLE_AND_CAPTION
        else -> SearchTargetType.PARTIAL_MATCH_FOR_TAGS
    },
    aiFilter = when (filter.aiMode) {
        ShaftAiMode.All -> AiFilterMode.DO_NOT_FILTER
        ShaftAiMode.ExcludeAi -> AiFilterMode.HIDE_AI
        ShaftAiMode.OnlyAi -> AiFilterMode.SHOW_ONLY_AI
    },
    r18Filter = when (filter.r18Mode) {
        ShaftR18Mode.All -> R18FilterMode.ALL
        ShaftR18Mode.SafeOnly -> R18FilterMode.SAFE_ONLY
        ShaftR18Mode.R18Only -> R18FilterMode.R18_ONLY
    },
    sizeFilter = when {
        filter.ratioPattern == RatioPattern.Landscape -> SearchSizeFilter.LANDSCAPE
        filter.ratioPattern == RatioPattern.Portrait -> SearchSizeFilter.PORTRAIT
        filter.resolutionBucket == ResolutionBucket.Above3000 -> SearchSizeFilter.LARGE_ONLY
        filter.resolutionBucket == ResolutionBucket.Between1000And2999 -> SearchSizeFilter.MEDIUM_OR_ABOVE
        else -> SearchSizeFilter.ALL
    },
    minBookmarks = filter.bookmarkRange?.min ?: 0,
    dateRangeLabel = filter.durationBucket?.displayName,
    startDate = filter.startDate,
    endDate = filter.endDate,
    lastKnownCount = currentItems?.size ?: 0,
    lastTopIllustId = currentItems?.firstOrNull()?.id,
    lastWorkIds = currentItems?.presetPageIds(),
    lastCheckedAt = if (currentItems != null) System.currentTimeMillis() else 0L,
    unreadNewCount = 0,
    countDelta = 0,
    autoCheckEnabled = autoCheck,
    filterV3 = filter,
)

/**
 * 更新已有搜索预设：保留 `id` 与本地采集配置 `collectionConfig`。
 * 若仅修改名称或自动检查开关，保留已有首屏快照与未读数；若检索词或筛选条件发生变化，
 * 则优先用匹配的当前首屏结果重新建立基线，否则重置基线等待下次检查。
 */
internal fun updateSearchPreset(
    existing: SearchPreset,
    name: String,
    query: String,
    filter: ShaftSearchFilterV3,
    autoCheck: Boolean,
    currentItems: List<IllustSummaryDto>? = null
): SearchPreset {
    val trimmedQuery = query.trim()
    val finalName = name.trim().ifBlank { trimmedQuery.ifBlank { existing.name } }
    val normalizedFilter = filter.withKeywordBucketFrom(trimmedQuery)
    val criteriaChanged = shaftSearchKeyword(existing.query) != shaftSearchKeyword(trimmedQuery) ||
        filterFromSearchPreset(existing) != normalizedFilter
    val legacy = normalizedFilter.toLegacySearchState()
    return existing.copy(
        name = finalName,
        query = trimmedQuery,
        sort = legacy.sort,
        searchTarget = legacy.searchTarget,
        aiFilter = legacy.ai,
        r18Filter = legacy.r18,
        sizeFilter = legacy.size,
        minBookmarks = legacy.minBookmarks,
        dateRangeLabel = legacy.dateRangeLabel,
        startDate = legacy.startDate,
        endDate = legacy.endDate,
        autoCheckEnabled = autoCheck,
        filterV3 = normalizedFilter,
        lastKnownCount = when {
            !criteriaChanged -> existing.lastKnownCount
            currentItems != null -> currentItems.size
            else -> 0
        },
        lastTopIllustId = when {
            !criteriaChanged -> existing.lastTopIllustId
            currentItems != null -> currentItems.firstOrNull()?.id
            else -> null
        },
        lastWorkIds = when {
            !criteriaChanged -> existing.lastWorkIds
            currentItems != null -> currentItems.presetPageIds()
            else -> null
        },
        lastCheckedAt = when {
            !criteriaChanged -> existing.lastCheckedAt
            currentItems != null -> System.currentTimeMillis()
            else -> 0L
        },
        unreadNewCount = if (criteriaChanged) 0 else existing.unreadNewCount,
        countDelta = if (criteriaChanged) 0 else existing.countDelta,
    )
}

/**
 * 解析当前已确认展示的本地热度榜预设：
 * 仅解析用户显式选中的预设（仍在预设列表中时返回）；未选或已删除时返回 null，
 * 进入本地榜时等待用户先选好预设，不再自动落回首个预设并触发进度恢复。
 */
internal fun resolveRankingPreset(
    presets: List<SearchPreset>,
    selectedId: String?
): SearchPreset? = selectedId?.let { id -> presets.firstOrNull { it.id == id } }

internal fun withLastLocalRankingPreset(settings: PtiloSettings, presetId: String?): PtiloSettings? =
    if (presetId != null && settings.search.lastLocalRankingPresetId != presetId) {
        settings.copy(search = settings.search.copy(lastLocalRankingPresetId = presetId))
    } else {
        null
    }

/** Only a successful matching first page is a valid baseline (never appended or stale results). */
internal data class SearchPresetFirstPage(
    val accountId: Long?,
    val query: String,
    val filter: ShaftSearchFilterV3,
    val items: List<IllustSummaryDto>
) {
    fun matches(query: String, filter: ShaftSearchFilterV3): Boolean =
        shaftSearchKeyword(query) == this.query && filter == this.filter

    fun itemsFor(accountId: Long?, query: String, filter: ShaftSearchFilterV3): List<IllustSummaryDto>? =
        items.takeIf { accountId == this.accountId && matches(query, filter) }
}

internal fun syncPresetOnSearchSuccess(
    settings: PtiloSettings,
    presetId: String,
    firstPage: SearchPresetFirstPage
): PtiloSettings {
    val preset = settings.searchPresets.firstOrNull { it.id == presetId } ?: return settings
    if (!firstPage.matches(preset.query, filterFromSearchPreset(preset))) return settings
    val incoming = firstPage.items
    val acknowledged = preset.copy(
        lastKnownCount = incoming.size,
        lastTopIllustId = incoming.firstOrNull()?.id,
        lastWorkIds = incoming.presetPageIds(),
        lastCheckedAt = System.currentTimeMillis(),
        unreadNewCount = 0,
        countDelta = 0
    )
    return settings.copy(search = settings.search.copy(searchPresets = settings.searchPresets.map {
        if (it.id == presetId) acknowledged else it
    }))
}

internal fun addSearchPresetToSettings(
    settings: PtiloSettings,
    presetName: String,
    query: String,
    filter: ShaftSearchFilterV3,
    currentItems: List<IllustSummaryDto>?,
    autoCheck: Boolean
): Pair<PtiloSettings, SearchPreset> {
    val savedFilter = filter.withKeywordBucketFrom(query)
    val newPreset = buildNewSearchPreset(presetName, query, savedFilter, currentItems, autoCheck)
    val updated = settings.copy(
        search = settings.search.copy(searchPresets = listOf(newPreset) + settings.searchPresets.take(29))
    )
    return updated to newPreset
}

internal fun updateSearchPresetInSettings(
    settings: PtiloSettings,
    presetId: String,
    name: String,
    query: String,
    filter: ShaftSearchFilterV3,
    autoCheck: Boolean,
    currentItems: List<IllustSummaryDto>?
): Pair<PtiloSettings, SearchPreset>? {
    val existing = settings.searchPresets.firstOrNull { it.id == presetId } ?: return null
    val updatedPreset = updateSearchPreset(existing, name, query, filter, autoCheck, currentItems)
    val updated = settings.copy(
        search = settings.search.copy(
            searchPresets = settings.searchPresets.map { if (it.id == presetId) updatedPreset else it }
        )
    )
    return updated to updatedPreset
}

internal fun deleteSearchPresetFromSettings(settings: PtiloSettings, presetId: String): PtiloSettings =
    settings.copy(
        search = settings.search.copy(
            searchPresets = settings.searchPresets.filterNot { it.id == presetId },
            lastLocalRankingPresetId = settings.search.lastLocalRankingPresetId.takeUnless { it == presetId }
        )
    )

internal fun toggleSearchPresetAutoCheckInSettings(settings: PtiloSettings, presetId: String): PtiloSettings =
    settings.copy(
        search = settings.search.copy(
            searchPresets = settings.searchPresets.map { p ->
                if (p.id == presetId) p.copy(autoCheckEnabled = !p.autoCheckEnabled) else p
            }
        )
    )
