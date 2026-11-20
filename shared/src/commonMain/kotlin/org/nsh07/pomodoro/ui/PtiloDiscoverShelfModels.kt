package org.nsh07.pomodoro.ui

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
