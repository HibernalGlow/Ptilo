package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.ptilo.core.application.pixivPublicationDay
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.*

class SearchCommand : CliktCommand(name = "search") {
    override fun help(context: Context) = "搜索插画、小说或画师"
    override fun run() = Unit
}

class SearchIllustrationsCommand : CliktCommand(name = "illustrations") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "搜索关键词")
    private val sort by option("--sort", help = "排序 (POPULAR_DESC/DATE_DESC/DATE_ASC/POPULAR_MALE_DESC/POPULAR_FEMALE_DESC/POPULAR_PREVIEW)")
    private val contentType by option("--type", "--content-type", help = "作品类别 (all/illust_and_ugoira/illust/ugoira/manga)")
    private val searchTarget by option("--target", "--search-target", help = "匹配方式 (partial/exact/title)")
    private val ai by option("--ai", help = "AI 过滤 (ALL/EXCLUDE_AI/ONLY_AI，兼容 HIDE_AI/SHOW_ONLY_AI)")
    private val r18 by option("--r18", help = "R-18 过滤 (ALL/SAFE_ONLY/R18_ONLY)")
    private val size by option("--size", help = "旧版尺寸过滤 (ALL/MEDIUM_OR_ABOVE/LARGE_ONLY/LANDSCAPE/PORTRAIT)")
    private val ratio by option("--ratio", help = "画幅 (landscape/portrait/square)")
    private val resolution by option("--resolution", help = "清晰度 (above_3000/1000_2999/below_1000)")
    private val minBookmarks by option("--min-bookmarks", help = "最小收藏数").int()
    private val maxBookmarks by option("--max-bookmarks", help = "最大收藏数").int()
    private val usersIri by option("--users-iri", help = "users入り 热度门槛 (500/1000/2000/5000/7500/10000/20000/50000/100000)").int()
    private val duration by option("--duration", help = "投稿时间预设 (24h/week/month/half_year/year)")
    private val startDate by option("--start-date", help = "起始日期 (YYYY-MM-DD)")
    private val endDate by option("--end-date", help = "结束日期 (YYYY-MM-DD)")
    private val tool by option("--tool", help = "绘画工具")
    private val lang by option("--lang", help = "语种代码 (ja/zh/en/...)")
    private val hideBookmarked by option("--hide-bookmarked", help = "过滤已收藏作品").flag(default = false)
    private val hideViolations by option("--hide-violations", help = "屏蔽疑似违规作品").flag(default = false)
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val settings = rt.pixiv.settingsRepository.load()
        val legacySize = size?.let { v -> SearchSizeFilter.entries.find { it.name.equals(v, true) } }
        val resolvedSort = sort?.let(::parseCliSort) ?: ShaftSortType.fromLegacy(settings.searchSortType)
        val resolvedAi = ai?.let(::parseCliAiMode) ?: when (settings.aiFilter) {
            AiFilterMode.DO_NOT_FILTER -> ShaftAiMode.All
            AiFilterMode.HIDE_AI -> ShaftAiMode.ExcludeAi
            AiFilterMode.SHOW_ONLY_AI -> ShaftAiMode.OnlyAi
        }
        val resolvedR18 = r18?.let(::parseCliR18Mode) ?: when (settings.r18Filter) {
            R18FilterMode.ALL -> ShaftR18Mode.All
            R18FilterMode.SAFE_ONLY -> ShaftR18Mode.SafeOnly
            R18FilterMode.R18_ONLY -> ShaftR18Mode.R18Only
        }
        val resolvedRatio = ratio?.let(::parseCliRatioPattern) ?: when (legacySize) {
            SearchSizeFilter.LANDSCAPE -> RatioPattern.Landscape
            SearchSizeFilter.PORTRAIT -> RatioPattern.Portrait
            else -> null
        }
        val resolvedResolution = resolution?.let(::parseCliResolutionBucket) ?: when (legacySize) {
            SearchSizeFilter.LARGE_ONLY -> ResolutionBucket.Above3000
            SearchSizeFilter.MEDIUM_OR_ABOVE -> ResolutionBucket.Between1000And2999
            else -> null
        }
        val effectiveMinBookmarks = minBookmarks ?: settings.starIllustMinimum.takeIf { it > 0 }
        val bookmarkRange = if (effectiveMinBookmarks != null || maxBookmarks != null) {
            BookmarkRangeSpec(effectiveMinBookmarks, maxBookmarks)
        } else null
        val usersBucket = usersIri?.let { n -> KeywordUsersBucket.entries.firstOrNull { it.min == n } }
            ?: keywordBucketFrom(keyword)
            ?: KeywordUsersBucket.None

        val filter = ShaftSearchFilterV3(
            sort = resolvedSort,
            searchTarget = searchTarget?.let(::parseCliSearchTarget) ?: ShaftSearchTarget.PartialMatchForTags,
            bookmarkRange = bookmarkRange,
            keywordUsersBucket = usersBucket,
            tool = tool?.takeIf { it.isNotBlank() },
            lang = lang?.takeIf { it.isNotBlank() },
            durationBucket = duration?.let(::parseCliDurationBucket),
            startDate = startDate?.takeIf { it.isNotBlank() },
            endDate = endDate?.takeIf { it.isNotBlank() },
            aiMode = resolvedAi,
            bookmarkFilter = hideBookmarked || settings.hideBookmarkedInFeeds,
            r18Mode = resolvedR18,
            includePotentialViolationWorks = !(hideViolations || settings.hideSearchObstruction),
            ratioPattern = resolvedRatio,
            resolutionBucket = resolvedResolution,
            contentType = contentType?.let(::parseCliContentType) ?: IllustContentType.IllustAndMangaAndUgoira
        )

        val todayIso = pixivPublicationDay(currentTimeMillis()).toString()
        val resp = rt.pixiv.searchIllustrationsV3(
            query = keyword,
            filter = filter,
            todayIso = todayIso,
            limit = limit,
            offset = offset,
            cursor = cursor
        )
        rt.emit(resp, PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { item ->
                val typeTag = when {
                    item.type.equals("ugoira", ignoreCase = true) -> " [动图]"
                    item.type.equals("manga", ignoreCase = true) -> " [漫画]"
                    else -> ""
                }
                "#${item.id}$typeTag | ${item.title} | by ${item.authorName} | ♥${item.totalBookmarks} | ${item.pageCount}P"
            }
        }
    }
}

internal fun parseCliSort(raw: String): String = when (raw.trim().lowercase()) {
    "popular_desc", "popular", "bookmark_desc" -> ShaftSortType.POPULAR_DESC
    "date_desc", "latest" -> ShaftSortType.DATE_DESC
    "date_asc", "oldest" -> ShaftSortType.DATE_ASC
    "popular_male_desc", "male" -> ShaftSortType.POPULAR_MALE_DESC
    "popular_female_desc", "female" -> ShaftSortType.POPULAR_FEMALE_DESC
    "popular_preview", "preview" -> ShaftSortType.POPULAR_PREVIEW
    else -> ShaftSortType.sanitize(raw) ?: ShaftSortType.POPULAR_DESC
}

internal fun parseCliContentType(raw: String): IllustContentType = when (raw.trim().lowercase()) {
    "all", "illust_and_manga_and_ugoira" -> IllustContentType.IllustAndMangaAndUgoira
    "illust_and_ugoira", "illust+ugoira" -> IllustContentType.IllustAndUgoira
    "illust", "static" -> IllustContentType.Illust
    "ugoira", "gif" -> IllustContentType.Ugoira
    "manga" -> IllustContentType.Manga
    else -> IllustContentType.entries.firstOrNull {
        it.name.equals(raw.trim(), ignoreCase = true) || it.apiValue.equals(raw.trim(), ignoreCase = true)
    } ?: IllustContentType.IllustAndMangaAndUgoira
}

internal fun parseCliSearchTarget(raw: String): ShaftSearchTarget = when (raw.trim().lowercase()) {
    "partial", "partial_match_for_tags" -> ShaftSearchTarget.PartialMatchForTags
    "exact", "exact_match_for_tags", "s_tag_full" -> ShaftSearchTarget.ExactMatchForTags
    "title", "title_and_caption" -> ShaftSearchTarget.TitleAndCaption
    else -> ShaftSearchTarget.forIllust().firstOrNull {
        it.name.equals(raw.trim(), ignoreCase = true) || it.apiValue.equals(raw.trim(), ignoreCase = true)
    } ?: ShaftSearchTarget.PartialMatchForTags
}

internal fun parseCliAiMode(raw: String): ShaftAiMode = when (raw.trim().lowercase()) {
    "all", "do_not_filter" -> ShaftAiMode.All
    "exclude_ai", "hide_ai", "no_ai" -> ShaftAiMode.ExcludeAi
    "only_ai", "show_only_ai" -> ShaftAiMode.OnlyAi
    else -> ShaftAiMode.All
}

internal fun parseCliR18Mode(raw: String): ShaftR18Mode = when (raw.trim().lowercase()) {
    "all" -> ShaftR18Mode.All
    "safe", "safe_only" -> ShaftR18Mode.SafeOnly
    "r18", "r18_only" -> ShaftR18Mode.R18Only
    else -> ShaftR18Mode.All
}

internal fun parseCliRatioPattern(raw: String): RatioPattern? = when (raw.trim().lowercase()) {
    "landscape", "wide" -> RatioPattern.Landscape
    "portrait", "tall" -> RatioPattern.Portrait
    "square" -> RatioPattern.Square
    else -> null
}

internal fun parseCliResolutionBucket(raw: String): ResolutionBucket? = when (raw.trim().lowercase()) {
    "above_3000", "3000+", "high", "large" -> ResolutionBucket.Above3000
    "between_1000_and_2999", "1000_2999", "1k_3k", "medium" -> ResolutionBucket.Between1000And2999
    "below_1000", "999-", "small" -> ResolutionBucket.Below1000
    else -> null
}

internal fun parseCliDurationBucket(raw: String): DurationBucket? = when (raw.trim().lowercase()) {
    "24h", "day", "last_24_hours", "last24hours" -> DurationBucket.Last24Hours
    "week", "7d", "last_week", "lastweek" -> DurationBucket.LastWeek
    "month", "30d", "last_month", "lastmonth" -> DurationBucket.LastMonth
    "half_year", "6m", "last_half_year", "lasthalfyear" -> DurationBucket.LastHalfYear
    "year", "1y", "last_year", "lastyear" -> DurationBucket.LastYear
    else -> null
}

class SearchNovelsCommand : CliktCommand(name = "novels") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "搜索关键词")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val resp = rt.pixiv.searchNovels(keyword, limit = limit, offset = offset, cursor = cursor)
        rt.emit(resp, PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字" }
        }
    }
}

class SearchUsersCommand : CliktCommand(name = "users") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "画师关键词")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)

    override fun run() = runBlocking {
        val resp = rt.pixiv.searchUsers(keyword, limit, offset)
        rt.emit(resp, PagedResult.serializer(UserSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "UID ${it.id} | ${it.name} (@${it.account})" }
        }
    }
}

class SearchTrendingCommand : CliktCommand(name = "trending") {
    override fun help(context: Context) = "获取 Pixiv 热门标签趋势"
    private val rt by requireObject<CliRuntime>()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getTrendingTags(), ListSerializer(TrendingTagDto.serializer())) { list ->
            list.joinToString("\n") { t -> t.translatedName?.let { "${t.tag} ($it)" } ?: t.tag }
        }
    }
}
