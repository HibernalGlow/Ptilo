package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings

enum class DiscoverShelfModule(
    val title: String,
    val subtitle: String
) {
    HERO_ENTRY("漫画与小说", "漫画推荐与精选小说直达入口"),
    PIXIVISION("特辑 pixivision", "官方精选专题企划与画师画集"),
    PRIME_TAGS("热度标签", "精选热门主题与策展标签"),
    LATEST("最新作品", "全站最新投稿插画作品"),
    RECENT_HOT("当前最热", "正在被实时收藏的人气作品"),
    SITE_RECOMMEND("本月收藏", "站长推荐 · 月度高质量精选"),
    CATEGORIES("更多分类", "漫步、算法发现与专题频道"),
    SHAFT_RANKS("Shaft 榜单", "画师、收藏、壁纸等 12 个维度"),
    PLAZA("动态广场", "同好交流与漫步探索入口");

    companion object {
        val defaultOrder: List<DiscoverShelfModule> = entries.toList()
        val defaultOrderKeys: List<String> = entries.map { it.name }

        fun fromKey(key: String): DiscoverShelfModule? = entries.firstOrNull { it.name == key }
    }
}

fun resolveDiscoverModuleOrder(settings: PtiloSettings): List<DiscoverShelfModule> =
    resolveTabOrder(settings, PtiloTabGroups.DISCOVER_SHELF_MODULE)
        .mapNotNull(DiscoverShelfModule::fromKey)
        .ifEmpty { DiscoverShelfModule.defaultOrder }

fun moveDiscoverModule(
    order: List<DiscoverShelfModule>,
    fromIndex: Int,
    toIndex: Int
): List<DiscoverShelfModule> {
    if (fromIndex !in order.indices || toIndex !in order.indices || fromIndex == toIndex) return order
    return order.toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }
}

fun pinDiscoverModuleToTop(
    order: List<DiscoverShelfModule>,
    index: Int
): List<DiscoverShelfModule> = moveDiscoverModule(order, fromIndex = index, toIndex = 0)

internal val discoverCategoryEntries: List<Pair<ShaftDiscoverSubChannel, String>> = listOf(
    ShaftDiscoverSubChannel.WALKTHROUGH to "漫步",
    ShaftDiscoverSubChannel.ARTLISTS to "连载/画单",
    ShaftDiscoverSubChannel.FOLLOWING_NOVELS to "关注小说",
    ShaftDiscoverSubChannel.DISCOVERY_FEED to "算法发现",
    ShaftDiscoverSubChannel.WEB_DISCOVERY to "网页发现",
    ShaftDiscoverSubChannel.NICE_FRIENDS to "好P友作品",
    ShaftDiscoverSubChannel.CORPUS_LIBRARY to "热门搜索",
    ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK to "长篇小说榜",
    ShaftDiscoverSubChannel.TRENDING_ARTISTS to "人气画师",
    ShaftDiscoverSubChannel.DAILY_RECOMMENDATIONS to "每日推荐",
    ShaftDiscoverSubChannel.WEB_HOME to "Web 首页",
    ShaftDiscoverSubChannel.FANBOX to "Pixiv FANBOX"
)

internal val discoverRankEntries: List<Pair<ShaftDiscoverSubChannel, String>> = listOf(
    ShaftDiscoverSubChannel.ARTIST_RANK to "画师榜",
    ShaftDiscoverSubChannel.ARTIST_AVG_RANK to "均赞榜",
    ShaftDiscoverSubChannel.VIEW_RANK to "浏览榜",
    ShaftDiscoverSubChannel.BOOKMARK_RANK to "收藏榜",
    ShaftDiscoverSubChannel.AI_RANK to "AI 榜",
    ShaftDiscoverSubChannel.YEAR_RANK to "年代榜",
    ShaftDiscoverSubChannel.TAG_RANK to "标签榜",
    ShaftDiscoverSubChannel.WALLPAPER_RANK to "壁纸榜",
    ShaftDiscoverSubChannel.SERIES_RANK to "系列榜",
    ShaftDiscoverSubChannel.MONTH_RANK to "新作榜",
    ShaftDiscoverSubChannel.SFW_RANK to "全年龄榜",
    ShaftDiscoverSubChannel.UGOIRA_RANK to "动图榜"
)

enum class ShaftDiscoverSubChannel(
    val title: String,
    val subtitle: String = "",
    val isArticle: Boolean = false,
    val isUser: Boolean = false
) {
    // 货架查看全部
    PIVISION("Pixivision 特辑", "官方精选专题企划与画师画集", isArticle = true),
    PRIME_TAGS("热度标签", "精选热门主题与策展标签"),
    LATEST("最新作品", "全站最新投稿插画作品"),
    RECENT_HOT("当前最热", "当前正在被人实时收藏的作品"),
    SITE_RECOMMEND("本月收藏", "站长推荐 · 历史高质量月度精选"),

    // 重点模块
    RECOMMENDED_MANGA("推荐漫画", "Pixiv 官方精选漫画连载"),
    RECOMMENDED_NOVELS("推荐小说", "精选热门与高分连载小说"),

    // 更多分类
    WALKTHROUGH("漫步", "大家都在看 · 漫步探索随机精选"),
    ARTLISTS("画单与连载", "画师连载合集与专属画单"),
    FOLLOWING_NOVELS("关注小说", "关注画师与作者的最新小说动态"),
    DISCOVERY_FEED("算法发现", "基于个性化画像的算法流"),
    WEB_DISCOVERY("网页发现", "Pixiv 官网算法发现作品"),
    NICE_FRIENDS("好P友作品", "好P友最新动态与插画"),
    CORPUS_LIBRARY("热门搜索", "大家搜过的历史热门词条作品库"),
    NOVEL_LENGTH_RANK("长篇小说榜", "万字以上高赞长篇小说排行"),
    TRENDING_ARTISTS("人气画师", "近期最受关注的高人气画师", isUser = true),
    DAILY_RECOMMENDATIONS("每日推荐", "Shaft 每日精选插画推荐"),
    WEB_HOME("Web 首页", "Pixiv 官网网页版主页"),
    FANBOX("Pixiv FANBOX", "画师赞助与创作者社区"),

    // Shaft 榜单
    ARTIST_RANK("画师总榜", "按画师全部作品总收藏数排名", isUser = true),
    ARTIST_AVG_RANK("画师均赞榜", "按画师单作平均收藏数排名", isUser = true),
    VIEW_RANK("浏览量榜", "Pixiv 全站历史总浏览量排名前列"),
    BOOKMARK_RANK("全站收藏榜", "全站单作收藏量最高的神作"),
    AI_RANK("AI 作品榜", "高收藏 AI 生成艺术精选榜单"),
    YEAR_RANK("年代精选榜", "往年经典插画作品回溯"),
    TAG_RANK("标签榜", "高热度分类标签榜单"),
    WALLPAPER_RANK("壁纸榜", "适合桌面与手机的高清壁纸精选"),
    SERIES_RANK("系列榜", "高人气连载系列合集排行"),
    MONTH_RANK("新作榜 (月榜)", "本月最新发布高收藏作品"),
    SFW_RANK("全年龄榜", "过滤全年龄健康向高质量精选"),
    UGOIRA_RANK("动图榜", "Pixiv 优质动图 Ugoira 作品榜")
}
