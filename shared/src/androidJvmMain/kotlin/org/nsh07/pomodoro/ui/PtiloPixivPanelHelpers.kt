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
