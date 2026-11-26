package org.ptilo.core.domain

import org.ptilo.core.contracts.DiscoverRouteKind
import org.ptilo.core.contracts.RankingEndpointKind

/**
 * 发现页与排行榜共用的频道路由契约：明确区分官方 App-API 榜单、Shaft 自建统计榜单与独立功能页。
 */
sealed interface DiscoverChannelRoute {
    data class PixivIllustFeed(val mode: String, val periodName: String? = null) : DiscoverChannelRoute
    data class PixivNovelFeed(val mode: String) : DiscoverChannelRoute
    data class ShaftRankEndpoint(val path: String, val supportsWorkType: Boolean = true) : DiscoverChannelRoute
    data class DedicatedScreen(val routeKey: String) : DiscoverChannelRoute
    data class ExternalUnavailable(val reason: String, val fallbackUrl: String? = null) : DiscoverChannelRoute

    val routeKind: DiscoverRouteKind
        get() = when (this) {
            is PixivIllustFeed -> DiscoverRouteKind.PIXIV_ILLUST_FEED
            is PixivNovelFeed -> DiscoverRouteKind.PIXIV_NOVEL_FEED
            is ShaftRankEndpoint -> DiscoverRouteKind.SHAFT_RANK_ENDPOINT
            is DedicatedScreen -> DiscoverRouteKind.DEDICATED_SCREEN
            is ExternalUnavailable -> DiscoverRouteKind.EXTERNAL_UNAVAILABLE
        }
}

/**
 * 发现 / 排行榜规范条目，显式标注端点来源与通道能力。
 */
data class DiscoverRankingSpec(
    val key: String,
    val title: String,
    val endpointKind: RankingEndpointKind,
    val routeKind: DiscoverRouteKind,
    val route: DiscoverChannelRoute,
    val capability: ChannelCapability,
    val supportsWorkType: Boolean = true,
    val supportsDatePicker: Boolean = endpointKind == RankingEndpointKind.PIXIV_OFFICIAL,
    val isR18: Boolean = false
) {
    val isOfficialPixiv: Boolean
        get() = endpointKind == RankingEndpointKind.PIXIV_OFFICIAL

    val isShaftStatistics: Boolean
        get() = endpointKind == RankingEndpointKind.SHAFT_STATISTICS
}

object DiscoverRoutingCatalog {

    val officialIllustRankings: List<DiscoverRankingSpec> = listOf(
        officialIllust("day", "今日", "日榜"),
        officialIllust("week", "本周", "周榜"),
        officialIllust("month", "本月", "月榜"),
        officialIllust("day_ai", "AI 榜", "今日 AI"),
        officialIllust("day_male", "男性向", "今日男性向"),
        officialIllust("day_female", "女性向", "今日女性向"),
        officialIllust("week_original", "原创", "每周原创"),
        officialIllust("week_rookie", "新人", "每周新人"),
        officialIllust("day_manga", "漫画日榜", "漫画今日"),
        officialIllust("week_manga", "漫画周榜", "漫画本周"),
        officialIllust("month_manga", "漫画月榜", "漫画本月"),
        officialIllust("week_rookie_manga", "漫画新人", "漫画新人"),
        officialIllust("day_r18", "R-18 日榜", "R-18 今日", isR18 = true),
        officialIllust("week_r18", "R-18 周榜", "R-18 本周", isR18 = true),
        officialIllust("day_male_r18", "R-18 男性向", "R-18 男性向", isR18 = true),
        officialIllust("day_female_r18", "R-18 女性向", "R-18 女性向", isR18 = true),
        officialIllust("day_r18_ai", "R-18 AI", "R-18 AI", isR18 = true),
        officialIllust("day_r18_manga", "R-18 漫画", "R-18 漫画", isR18 = true),
        officialIllust("week_r18g", "R-18G 周榜", "R-18G 本周", isR18 = true),
    )

    val officialNovelRankings: List<DiscoverRankingSpec> = listOf(
        officialNovel("day", "小说日榜"),
        officialNovel("week", "小说周榜"),
        officialNovel("day_male", "小说男性向"),
        officialNovel("day_female", "小说女性向"),
        officialNovel("week_rookie", "小说新人"),
        officialNovel("day_r18", "小说 R-18", isR18 = true),
    )

    val shaftStatisticsRankings: List<DiscoverRankingSpec> = listOf(
        shaftStat("trending_works", "站长推荐", "api/v1/trending/works", supportsWorkType = true),
        shaftStat("recent_works", "当前最热", "api/v1/recent/works", supportsWorkType = true),
        shaftStat("artist_rank", "画师榜", "api/v1/discover/artists?sort=total", supportsWorkType = false),
        shaftStat("artist_avg_rank", "画师均分榜", "api/v1/discover/artists?sort=avg", supportsWorkType = false),
        shaftStat("view_rank", "浏览量榜", "api/v1/discover/most-viewed", supportsWorkType = true),
        shaftStat("bookmark_rank", "收藏榜", "api/v1/discover/most-bookmarked", supportsWorkType = true),
        shaftStat("ai_rank", "AI 榜 (统计)", "api/v1/discover/most-bookmarked?ai=only", supportsWorkType = false),
        shaftStat("sfw_rank", "全年龄榜", "api/v1/discover/most-bookmarked?restrict=sfw", supportsWorkType = true),
        shaftStat("year_rank", "年代榜", "api/v1/discover/years", supportsWorkType = true),
        shaftStat("month_rank", "新作榜", "api/v1/discover/months", supportsWorkType = true),
        shaftStat("tag_rank", "标签榜", "api/v1/discover/tags", supportsWorkType = true),
        shaftStat("wallpaper_rank", "壁纸榜", "api/v1/discover/wallpapers", supportsWorkType = false),
        shaftStat("series_rank", "系列榜", "api/v1/discover/series", supportsWorkType = true),
        shaftStat("trending_users", "人气画师", "api/v1/trending/users", supportsWorkType = false),
        shaftStat("daily_recommendations", "每日推荐", "api/v1/recommendations/daily", supportsWorkType = false),
    )

    val allRankings: List<DiscoverRankingSpec> =
        officialIllustRankings + officialNovelRankings + shaftStatisticsRankings

    fun findByKey(key: String): DiscoverRankingSpec? =
        allRankings.firstOrNull { it.key.equals(key, ignoreCase = true) }

    fun routeForOfficialIllustMode(mode: String, periodName: String? = null): DiscoverChannelRoute.PixivIllustFeed =
        DiscoverChannelRoute.PixivIllustFeed(mode = mode, periodName = periodName)

    fun routeForShaftRank(path: String, supportsWorkType: Boolean = true): DiscoverChannelRoute.ShaftRankEndpoint =
        DiscoverChannelRoute.ShaftRankEndpoint(path = path, supportsWorkType = supportsWorkType)

    private fun officialIllust(
        mode: String,
        title: String,
        periodName: String,
        isR18: Boolean = false
    ): DiscoverRankingSpec {
        val route = DiscoverChannelRoute.PixivIllustFeed(mode = mode, periodName = periodName)
        return DiscoverRankingSpec(
            key = "pixiv_illust_$mode",
            title = title,
            endpointKind = RankingEndpointKind.PIXIV_OFFICIAL,
            routeKind = route.routeKind,
            route = route,
            capability = ChannelCapability.OfficialPixiv,
            supportsWorkType = false,
            supportsDatePicker = true,
            isR18 = isR18
        )
    }

    private fun officialNovel(mode: String, title: String, isR18: Boolean = false): DiscoverRankingSpec {
        val route = DiscoverChannelRoute.PixivNovelFeed(mode = mode)
        return DiscoverRankingSpec(
            key = "pixiv_novel_$mode",
            title = title,
            endpointKind = RankingEndpointKind.PIXIV_OFFICIAL,
            routeKind = route.routeKind,
            route = route,
            capability = ChannelCapability.OfficialPixiv,
            supportsWorkType = false,
            supportsDatePicker = true,
            isR18 = isR18
        )
    }

    private fun shaftStat(
        key: String,
        title: String,
        path: String,
        supportsWorkType: Boolean
    ): DiscoverRankingSpec {
        val route = DiscoverChannelRoute.ShaftRankEndpoint(path = path, supportsWorkType = supportsWorkType)
        return DiscoverRankingSpec(
            key = key,
            title = title,
            endpointKind = RankingEndpointKind.SHAFT_STATISTICS,
            routeKind = route.routeKind,
            route = route,
            capability = ChannelCapability.ShaftBackend("shaft-api-v2"),
            supportsWorkType = supportsWorkType,
            supportsDatePicker = false,
            isR18 = false
        )
    }
}
