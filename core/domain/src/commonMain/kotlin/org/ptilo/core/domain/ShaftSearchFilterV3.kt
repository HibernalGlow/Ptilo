package org.ptilo.core.domain

import ceui.pixiv.ui.search.SortType
import kotlinx.datetime.LocalDate

/**
 * Shaft 原生排序的显示文案和旧版枚举适配。
 */
object ShaftSortType {
    const val POPULAR_PREVIEW = SortType.POPULAR_PREVIEW
    const val DATE_DESC = SortType.DATE_DESC
    const val DATE_ASC = SortType.DATE_ASC
    const val POPULAR_DESC = SortType.POPULAR_DESC
    const val POPULAR_MALE_DESC = SortType.POPULAR_MALE_DESC
    const val POPULAR_FEMALE_DESC = SortType.POPULAR_FEMALE_DESC
    const val TRENDING_BUILTIN = SortType.TRENDING_BUILTIN

    fun sanitize(sort: String?): String? = SortType.sanitize(sort)

    fun usesPopularPreview(sort: String, isPremium: Boolean): Boolean =
        ceui.pixiv.ui.search.usePopularPreview(sanitize(sort) ?: POPULAR_DESC, isPremium)

    val illustOptions: List<Pair<String, String>> = listOf(
        POPULAR_DESC to "按热度",
        DATE_DESC to "按最新",
        DATE_ASC to "按最早",
        POPULAR_MALE_DESC to "男性向人气",
        POPULAR_FEMALE_DESC to "女性向人气",
        POPULAR_PREVIEW to "热门预览",
    )

    fun displayName(sort: String): String = when (sanitize(sort)) {
        POPULAR_DESC -> "按热度"
        DATE_DESC -> "按最新"
        DATE_ASC -> "按最早"
        POPULAR_MALE_DESC -> "男性向人气"
        POPULAR_FEMALE_DESC -> "女性向人气"
        POPULAR_PREVIEW -> "热门预览"
        else -> "按热度"
    }

    fun fromLegacy(sort: SearchSortType): String = when (sort) {
        SearchSortType.DATE_DESC -> DATE_DESC
        SearchSortType.DATE_ASC -> DATE_ASC
        SearchSortType.POPULAR_DESC, SearchSortType.BOOKMARK_DESC -> POPULAR_DESC
        SearchSortType.POPULAR_MALE_DESC -> POPULAR_MALE_DESC
        SearchSortType.POPULAR_FEMALE_DESC -> POPULAR_FEMALE_DESC
    }

    fun toLegacy(sort: String): SearchSortType = when (sanitize(sort)) {
        DATE_DESC -> SearchSortType.DATE_DESC
        DATE_ASC -> SearchSortType.DATE_ASC
        POPULAR_MALE_DESC -> SearchSortType.POPULAR_MALE_DESC
        POPULAR_FEMALE_DESC -> SearchSortType.POPULAR_FEMALE_DESC
        else -> SearchSortType.POPULAR_DESC
    }
}

typealias ShaftSearchFilterV3 = ceui.pixiv.ui.search.v3.SearchFilterV3
typealias ShaftSearchTarget = ceui.pixiv.ui.search.v3.SearchTarget
typealias ShaftAiMode = ceui.pixiv.ui.search.v3.AiMode
typealias ShaftR18Mode = ceui.pixiv.ui.search.v3.R18Mode
typealias BookmarkRangeSpec = ceui.pixiv.ui.search.v3.BookmarkRangeSpec
typealias KeywordUsersBucket = ceui.pixiv.ui.search.v3.KeywordUsersBucket
typealias DurationBucket = ceui.pixiv.ui.search.v3.DurationBucket
typealias RatioPattern = ceui.pixiv.ui.search.v3.RatioPattern
typealias ResolutionBucket = ceui.pixiv.ui.search.v3.ResolutionBucket
typealias IllustContentType = ceui.pixiv.ui.search.v3.IllustContentType
typealias FilterPersist = ceui.pixiv.ui.search.v3.FilterPersist
typealias ShaftSearchOptionsResponse = ceui.pixiv.ui.search.v3.SearchOptionsResponse
typealias ShaftLangOption = ceui.pixiv.ui.search.v3.LangOption

private val USERS_IRI_REGEX = Regex("(?<!\\S)(\\d+)users入り(?!\\S)")

fun keywordBucketFrom(query: String): KeywordUsersBucket? {
    val value = USERS_IRI_REGEX.find(query)?.groupValues?.get(1)?.toIntOrNull() ?: return null
    return KeywordUsersBucket.entries.firstOrNull { it.min == value }
}

fun shaftSearchKeyword(query: String): String = USERS_IRI_REGEX.replace(query) { match ->
    if (keywordBucketFrom(match.value) == null) match.value else ""
}.trim()

fun ShaftSearchFilterV3.withKeywordBucketFrom(query: String): ShaftSearchFilterV3 =
    keywordBucketFrom(query)?.let { copy(keywordUsersBucket = it) } ?: this

/** 将 `keywordUsersBucket` 作为关键字后缀拼到 query 中（对齐 Shaft `SearchIllustRepo`）。 */
fun ShaftSearchFilterV3.effectiveWord(rawKeyword: String): String {
    return listOf(shaftSearchKeyword(rawKeyword), keywordUsersBucket.keywordSuffix())
        .filter(String::isNotEmpty)
        .joinToString(" ")
}

/**
 * 投稿期间 3 选 1（互斥，对齐 Shaft `SearchViewModel.buildSearchConfig`）：
 *   1) durationBucket 非空：当场用 today − N 算 start_date / end_date
 *   2) 否则用 startDate / endDate（指定期间自定义）
 *   3) 都空：返回 null to null（不限）
 */
fun ShaftSearchFilterV3.resolvedDateRange(todayIso: String): Pair<String?, String?> {
    return durationBucket?.toDateRange(LocalDate.parse(todayIso)) ?: (startDate to endDate)
}

/** 客户端按 Pixiv 原生 `type` 字段判定作品类别（兼容 popular-preview 等忽略服务端参数的端点）。 */
fun IllustContentType.accepts(workType: String): Boolean = when (this) {
    IllustContentType.IllustAndMangaAndUgoira -> true
    IllustContentType.IllustAndUgoira ->
        workType.equals("illust", ignoreCase = true) || workType.equals("ugoira", ignoreCase = true)
    IllustContentType.Illust -> workType.equals("illust", ignoreCase = true)
    IllustContentType.Ugoira -> workType.equals("ugoira", ignoreCase = true)
    IllustContentType.Manga -> workType.equals("manga", ignoreCase = true)
}

/** 客户端按实际宽高判定长宽比；缺少尺寸元数据时保守放行。 */
fun RatioPattern.accepts(width: Int, height: Int): Boolean {
    if (width <= 0 || height <= 0) return true
    return when (this) {
        RatioPattern.Landscape -> width > height
        RatioPattern.Portrait -> height > width
        RatioPattern.Square -> width == height
    }
}

/** 客户端按长边像素判定分辨率档位；缺少尺寸元数据时保守放行。 */
fun ResolutionBucket.accepts(width: Int, height: Int): Boolean {
    if (width <= 0 || height <= 0) return true
    val longEdge = maxOf(width, height)
    val minBound = widthMin ?: heightMin
    val maxBound = widthMax ?: heightMax
    if (minBound != null && longEdge < minBound) return false
    if (maxBound != null && longEdge > maxBound) return false
    return true
}

/** 客户端按投稿日期前缀（YYYY-MM-DD）校验时间区间；缺少日期或格式不可解析时保守放行。 */
fun ShaftSearchFilterV3.acceptsDateRange(createDateIso: String, todayIso: String): Boolean {
    val (start, end) = resolvedDateRange(todayIso)
    if (start == null && end == null) return true
    val day = createDateIso.trim().take(10)
    if (day.length < 10 || runCatching { LocalDate.parse(day) }.isFailure) return true
    if (start != null && day < start) return false
    if (end != null && day > end) return false
    return true
}

/** 兼容旧版 [SearchPreset] 还原为 Shaft V3 筛选器。 */
fun filterFromSearchPreset(preset: SearchPreset): ShaftSearchFilterV3 {
    preset.filterV3?.let { return it }
    return ShaftSearchFilterV3(
        sort = ShaftSortType.fromLegacy(preset.sort),
        searchTarget = when (preset.searchTarget) {
            SearchTargetType.PARTIAL_MATCH_FOR_TAGS -> ShaftSearchTarget.PartialMatchForTags
            SearchTargetType.EXACT_MATCH_FOR_TAGS -> ShaftSearchTarget.ExactMatchForTags
            SearchTargetType.TITLE_AND_CAPTION -> ShaftSearchTarget.TitleAndCaption
        },
        bookmarkRange = preset.minBookmarks.takeIf { it > 0 }?.let { BookmarkRangeSpec(it, null) },
        keywordUsersBucket = keywordBucketFrom(preset.query) ?: KeywordUsersBucket.None,
        startDate = preset.startDate,
        endDate = preset.endDate,
        aiMode = when (preset.aiFilter) {
            AiFilterMode.DO_NOT_FILTER -> ShaftAiMode.All
            AiFilterMode.HIDE_AI -> ShaftAiMode.ExcludeAi
            AiFilterMode.SHOW_ONLY_AI -> ShaftAiMode.OnlyAi
        },
        r18Mode = when (preset.r18Filter) {
            R18FilterMode.ALL -> ShaftR18Mode.All
            R18FilterMode.SAFE_ONLY -> ShaftR18Mode.SafeOnly
            R18FilterMode.R18_ONLY -> ShaftR18Mode.R18Only
        },
        ratioPattern = when (preset.sizeFilter) {
            SearchSizeFilter.LANDSCAPE -> RatioPattern.Landscape
            SearchSizeFilter.PORTRAIT -> RatioPattern.Portrait
            else -> null
        },
        resolutionBucket = when (preset.sizeFilter) {
            SearchSizeFilter.LARGE_ONLY -> ResolutionBucket.Above3000
            SearchSizeFilter.MEDIUM_OR_ABOVE -> ResolutionBucket.Between1000And2999
            else -> null
        },
    )
}
