package org.nsh07.pomodoro.ui

import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import java.util.UUID

internal fun mapBrowseHistoryToIllustSummaries(history: List<BrowseHistoryDto>): List<IllustSummaryDto> =
    history.filter { it.workType != "novel" }.map {
        IllustSummaryDto(
            id = it.workId,
            title = it.title,
            authorId = it.authorId,
            authorName = it.authorName,
            width = 0,
            height = 0,
            pageCount = 1,
            totalBookmarks = 0,
            totalViews = 0,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = emptyList(),
            previewUrl = it.coverUrl
        )
    }

internal fun buildNewSearchPreset(
    presetName: String,
    query: String,
    sort: SearchSortType,
    searchTarget: SearchTargetType,
    aiFilter: AiFilterMode,
    r18Filter: R18FilterMode,
    sizeFilter: SearchSizeFilter,
    minBookmarks: Int,
    dateRangeLabel: String?,
    startDate: String?,
    endDate: String?,
    currentItems: List<IllustSummaryDto>,
    autoCheck: Boolean
): SearchPreset = SearchPreset(
    id = UUID.randomUUID().toString(),
    name = presetName,
    query = query.trim(),
    sort = sort,
    searchTarget = searchTarget,
    aiFilter = aiFilter,
    r18Filter = r18Filter,
    sizeFilter = sizeFilter,
    minBookmarks = minBookmarks,
    dateRangeLabel = dateRangeLabel,
    startDate = startDate,
    endDate = endDate,
    lastKnownCount = currentItems.size,
    lastTopIllustId = currentItems.firstOrNull()?.id,
    lastCheckedAt = System.currentTimeMillis(),
    unreadNewCount = 0,
    countDelta = 0,
    autoCheckEnabled = autoCheck
)
