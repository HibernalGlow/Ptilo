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

internal val defaultDockOrder = listOf("DISCOVER", "SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS")
internal val lockedDockTabs = setOf("DISCOVER", "SETTINGS")

internal fun resolveDockTabOrder(settings: PtiloSettings): List<String> {
    val valid = settings.dockTabOrder.filter { it in defaultDockOrder }.distinct()
    return valid + defaultDockOrder.filterNot { it in valid }
}

internal fun dockTabDisplayName(key: String, s: PtiloStrings): String = when (key) {
    "DISCOVER" -> s.tabDiscover
    "SEARCH" -> s.tabSearch
    "LIBRARY" -> s.tabLibrary
    "NOVELS" -> s.tabNovels
    "DOWNLOADS" -> s.tabDownloads
    "SETTINGS" -> s.tabSettings
    else -> key
}
