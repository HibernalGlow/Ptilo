package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PtiloSettings

/**
 * Material 3 三档响应式窗口断点（手机 / 平板 / 桌面）：
 * - PHONE (< 600.dp): 移动端单栏布局、强制底部悬浮/通栏 Dock、作品详情底部弹出抽屉、设置与小说单栏返回导航
 * - TABLET (600.dp ..< 1024.dp): 平板中屏布局、支持左侧窄轨或底部 Dock、作品详情右侧悬浮覆盖不常驻挤压、设置/小说紧凑双栏
 * - DESKTOP (>= 1024.dp): 桌面宽屏布局、完整悬浮 Dock 或侧栏、作品详情右侧常驻分栏、设置/小说宽敞双栏
 */
enum class PtiloWindowTier(val label: String) {
    PHONE("手机"),
    TABLET("平板"),
    DESKTOP("桌面");

    companion object {
        fun fromWidth(width: Dp): PtiloWindowTier = when {
            width < 600.dp -> PHONE
            width < 1024.dp -> TABLET
            else -> DESKTOP
        }
    }
}

val defaultDockOrder = listOf(
    "RECOMMEND",
    "DISCOVER",
    "FOLLOWING",
    "ME",
    "RANKING",
    "SEARCH",
    "LIBRARY",
    "DOWNLOADS",
    "STATS",
    "SETTINGS"
)
val lockedDockTabs = setOf("RECOMMEND", "ME")

/**
 * 合并已保存的 Dock 顺序与默认顺序：
 * 已保存的项保持用户排序；新加入的项（如 later 新增的「推荐」）按默认位置插入，
 * 而不是统统追加到末尾，避免新 Tab 落在「设置」后面看起来像没显示。
 */
fun resolveDockTabOrder(settings: PtiloSettings): List<String> {
    val saved = settings.dockTabOrder.filter { it in defaultDockOrder }.distinct()
    val result = saved.toMutableList()
    defaultDockOrder.forEachIndexed { defaultIndex, key ->
        if (key in result) return@forEachIndexed
        val anchor = defaultDockOrder.subList(0, defaultIndex).lastOrNull { it in result }
        result.add(if (anchor != null) result.indexOf(anchor) + 1 else 0, key)
    }
    return result
}

fun dockTabDisplayName(key: String, s: PtiloStrings): String = when (key) {
    "RECOMMEND" -> s.tabRecommend
    "DISCOVER" -> s.tabDiscover
    "RANKING" -> s.tabRanking
    "FOLLOWING" -> s.tabFollowing
    "ME" -> s.tabMe
    "SEARCH" -> s.tabSearch
    "LIBRARY" -> s.tabLibrary
    "DOWNLOADS" -> s.tabDownloads
    "STATS" -> s.tabStats
    "SETTINGS" -> s.tabSettings
    else -> key
}

object PtiloTabGroups {
    const val DISCOVER_CHANNEL = "discover_channels"
    const val RANKING_PERIOD = "ranking_periods"
    const val SEARCH_MODE = "search_modes"
    const val LIBRARY_SUB = "library_tabs"
    const val DOWNLOAD_FILTER = "download_filters"
    const val SETTINGS_SECTION = "settings_sections"
    const val MUTE_CATEGORY = "mute_tabs"
    const val ARTIST_TAB = "artist_tabs"

    val defaultOrders: Map<String, List<String>> = mapOf(
        DISCOVER_CHANNEL to listOf("RANKING", "RECOMMENDED", "FOLLOWING", "NEW_ILLUSTS", "MYPIXIV"),
        RANKING_PERIOD to listOf("DAY", "WEEK", "MONTH", "ORIGINAL", "ROOKIE"),
        SEARCH_MODE to listOf("ILLUST", "NOVEL", "USER"),
        LIBRARY_SUB to listOf("BOOKMARKS", "WATCH_LATER", "HISTORY", "RECOMMENDATION_HISTORY"),
        DOWNLOAD_FILTER to listOf("ALL", "RUNNING", "COMPLETED", "FAILED"),
        SETTINGS_SECTION to listOf("NETWORK", "THEME", "APPEARANCE", "AI_TRANSLATE", "MUTE", "PLUGINS", "BACKUP", "DOWNLOAD", "ABOUT"),
        MUTE_CATEGORY to listOf("TAGS", "ARTISTS", "WORKS"),
        ARTIST_TAB to listOf("WORKS", "NOVELS", "BOOKMARKS")
    )

    val allGroupTitles: List<Pair<String, String>> = listOf(
        DISCOVER_CHANNEL to "发现页一级频道",
        RANKING_PERIOD to "发现页排行榜周期",
        SEARCH_MODE to "搜索页模式切换",
        LIBRARY_SUB to "收藏库子标签",
        DOWNLOAD_FILTER to "下载中心状态筛选",
        SETTINGS_SECTION to "设置页左侧分区",
        MUTE_CATEGORY to "屏蔽管理分类",
        ARTIST_TAB to "画师主页标签"
    )
}

fun resolveTabOrder(settings: PtiloSettings, groupKey: String): List<String> {
    val defaults = PtiloTabGroups.defaultOrders[groupKey].orEmpty()
    val saved = settings.tabOrders[groupKey].orEmpty()
    val valid = saved.filter { it in defaults }.distinct()
    return valid + defaults.filterNot { it in valid }
}

internal fun updateTabOrder(settings: PtiloSettings, groupKey: String, newOrder: List<String>): PtiloSettings {
    return settings.copy(tabOrders = settings.tabOrders + (groupKey to newOrder))
}

internal fun tabItemDisplayName(groupKey: String, itemKey: String, s: PtiloStrings): String = when (groupKey) {
    PtiloTabGroups.DISCOVER_CHANNEL -> when (itemKey) {
        "RANKING" -> "排行榜"
        "RECOMMENDED" -> "为你推荐"
        "FOLLOWING" -> "关注动态"
        "NEW_ILLUSTS" -> "最新作品"
        "MYPIXIV" -> "好P友"
        else -> itemKey
    }
    PtiloTabGroups.RANKING_PERIOD -> when (itemKey) {
        "DAY" -> "今日榜"
        "WEEK" -> "本周榜"
        "MONTH" -> "本月榜"
        "ORIGINAL" -> "原创榜"
        "ROOKIE" -> "新人榜"
        else -> itemKey
    }
    PtiloTabGroups.SEARCH_MODE -> when (itemKey) {
        "ILLUST" -> "插画"
        "NOVEL" -> "小说"
        "USER" -> "画师"
        else -> itemKey
    }
    PtiloTabGroups.LIBRARY_SUB -> when (itemKey) {
        "BOOKMARKS" -> "我的收藏"
        "WATCH_LATER" -> "稍后再看"
        "HISTORY" -> "浏览历史"
        "RECOMMENDATION_HISTORY" -> "推荐历史"
        else -> itemKey
    }
    PtiloTabGroups.DOWNLOAD_FILTER -> when (itemKey) {
        "ALL" -> "全部"
        "RUNNING" -> "进行中"
        "COMPLETED" -> "已完成"
        "FAILED" -> "失败"
        else -> itemKey
    }
    PtiloTabGroups.SETTINGS_SECTION -> when (itemKey) {
        "NETWORK" -> s.catNetworkTitle
        "THEME" -> s.catThemeTitle
        "APPEARANCE" -> s.catAppearanceTitle
        "AI_TRANSLATE" -> "翻译与 AI"
        "MUTE" -> s.catMuteTitle
        "PLUGINS" -> s.catPluginsTitle
        "BACKUP" -> s.catBackupTitle
        "DOWNLOAD" -> s.catDownloadTitle
        "ABOUT" -> s.catAboutTitle
        else -> itemKey
    }
    PtiloTabGroups.MUTE_CATEGORY -> when (itemKey) {
        "TAGS" -> "标签屏蔽"
        "ARTISTS" -> "画师屏蔽"
        "NOVELS" -> "小说"
        "WORKS" -> "作品屏蔽"
        else -> itemKey
    }
    PtiloTabGroups.ARTIST_TAB -> when (itemKey) {
        "NOVELS" -> "小说"
        "WORKS" -> "画师作品"
        "BOOKMARKS" -> "画师收藏"
        else -> itemKey
    }
    else -> itemKey
}
