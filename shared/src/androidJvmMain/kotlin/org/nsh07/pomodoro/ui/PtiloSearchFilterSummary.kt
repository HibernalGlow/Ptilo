package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchOptionsResponse
import org.ptilo.core.domain.ShaftSortType

internal enum class FilterDimension(val title: String) {
    SORT("排序"),
    TARGET("匹配目标"),
    DURATION("投稿时间"),
    BOOKMARK_RANGE("收藏数"),
    USERS_IRI("users入り"),
    CONTENT_TYPE("作品类别"),
    AI_MODE("AI 作品"),
    R18_MODE("年龄分级"),
    RATIO("长宽比"),
    RESOLUTION("分辨率"),
    TOOL("绘画工具"),
    LANG("语种"),
    BOOKMARKED("已收藏作品"),
    POTENTIAL_VIOLATIONS("可能妨碍搜索的作品"),
}

private val searchDefaults = ShaftSearchFilterV3()

internal fun clearFilterDimension(filter: ShaftSearchFilterV3, dimension: FilterDimension): ShaftSearchFilterV3 = when (dimension) {
    FilterDimension.SORT -> filter.copy(sort = searchDefaults.sort)
    FilterDimension.TARGET -> filter.copy(searchTarget = searchDefaults.searchTarget)
    FilterDimension.BOOKMARK_RANGE -> filter.copy(bookmarkRange = searchDefaults.bookmarkRange)
    FilterDimension.USERS_IRI -> filter.copy(keywordUsersBucket = searchDefaults.keywordUsersBucket)
    FilterDimension.DURATION -> filter.copy(durationBucket = null, startDate = null, endDate = null)
    FilterDimension.CONTENT_TYPE -> filter.copy(contentType = searchDefaults.contentType)
    FilterDimension.AI_MODE -> filter.copy(aiMode = searchDefaults.aiMode)
    FilterDimension.R18_MODE -> filter.copy(r18Mode = searchDefaults.r18Mode)
    FilterDimension.RATIO -> filter.copy(ratioPattern = searchDefaults.ratioPattern)
    FilterDimension.RESOLUTION -> filter.copy(resolutionBucket = searchDefaults.resolutionBucket)
    FilterDimension.TOOL -> filter.copy(tool = searchDefaults.tool)
    FilterDimension.LANG -> filter.copy(lang = searchDefaults.lang)
    FilterDimension.BOOKMARKED -> filter.copy(bookmarkFilter = searchDefaults.bookmarkFilter)
    FilterDimension.POTENTIAL_VIOLATIONS -> filter.copy(includePotentialViolationWorks = searchDefaults.includePotentialViolationWorks)
}

internal fun filterDimensionActive(filter: ShaftSearchFilterV3, dimension: FilterDimension): Boolean =
    if (dimension == FilterDimension.SORT) ShaftSortType.sanitize(filter.sort) != searchDefaults.sort
    else clearFilterDimension(filter, dimension) != filter

internal fun searchSortLabel(sort: String, isPremium: Boolean): String =
    if (ShaftSortType.usesPopularPreview(sort, isPremium)) {
        when (ShaftSortType.sanitize(sort)) {
            ShaftSortType.POPULAR_MALE_DESC, ShaftSortType.POPULAR_FEMALE_DESC ->
                "${ShaftSortType.displayName(sort)}（热度预览）"
            else -> "热度预览"
        }
    } else ShaftSortType.displayName(sort)

internal fun filterDimensionSummary(
    filter: ShaftSearchFilterV3,
    dimension: FilterDimension,
    options: ShaftSearchOptionsResponse? = null,
    isPremium: Boolean = true,
): String = when (dimension) {
    FilterDimension.SORT -> searchSortLabel(filter.sort, isPremium)
    FilterDimension.TARGET -> filter.searchTarget.displayName
    FilterDimension.BOOKMARK_RANGE -> "收藏 ${filter.bookmarkRange?.displayLabel() ?: "不限"}"
    FilterDimension.USERS_IRI -> filter.keywordUsersBucket.displayLabel()
    FilterDimension.DURATION -> filter.durationBucket?.displayName ?: when {
        filter.startDate != null && filter.endDate != null -> "${filter.startDate} 至 ${filter.endDate}"
        filter.startDate != null -> "自 ${filter.startDate} 起"
        filter.endDate != null -> "截至 ${filter.endDate}"
        else -> "不限"
    }
    FilterDimension.CONTENT_TYPE -> "作品 · ${filter.contentType.displayName}"
    FilterDimension.AI_MODE -> filter.aiMode.displayName
    FilterDimension.R18_MODE -> filter.r18Mode.displayName
    FilterDimension.RATIO -> filter.ratioPattern?.displayName ?: "不限"
    FilterDimension.RESOLUTION -> filter.resolutionBucket?.displayName ?: "不限"
    FilterDimension.TOOL -> filter.tool?.let { "工具 · $it" } ?: "不限"
    FilterDimension.LANG -> filter.lang?.let { code ->
        "语种 · ${options?.illust?.lang?.options?.firstOrNull { it.code == code }?.name ?: code}"
    } ?: "不限"
    FilterDimension.BOOKMARKED -> "隐藏已收藏"
    FilterDimension.POTENTIAL_VIOLATIONS -> "屏蔽可疑作品"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveFilterChips(
    filter: ShaftSearchFilterV3,
    options: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    onSelect: (FilterDimension) -> Unit,
) {
    val active = FilterDimension.entries.filter { filterDimensionActive(filter, it) }
    if (active.isEmpty()) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        active.forEach { dimension ->
            FilterChip(
                selected = true,
                onClick = { onSelect(dimension) },
                label = { Text(filterDimensionSummary(filter, dimension, options, isPremium), style = typography.labelMedium) },
                shape = CircleShape,
            )
        }
    }
}
