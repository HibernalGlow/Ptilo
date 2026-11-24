package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import org.nsh07.pomodoro.ui.novelfeed.NOVEL_SEARCH_MODE
import org.nsh07.pomodoro.ui.workspace.WorkspaceWindowMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TagBubbleWindowMode

/**
 * 标签检索路由配置，供详情页、标签菜单及卡片标签等子树消费。
 */
data class TagSearchRouter(
    val onTagClick: (String) -> Unit,
    val onMenuSearchTag: (String) -> Unit
)

val LocalTagSearchRouter = staticCompositionLocalOf<TagSearchRouter?> { null }

/**
 * 判断当前设置与可见 Tab 组合下，是否应将搜索界面以特殊气泡打开。
 *
 * 遵循「非 Dock 态搜索以特殊气泡打开」规则：
 * 1. 特殊界面气泡主开关开启 (settings.navigation.specialPanelBubblesEnabled)
 * 2. 搜索气泡分开关开启 (settings.navigation.searchInBubble)
 * 3. 搜索未配置在 Dock/TabBar 的可见项中 (PtiloTab.SEARCH !in visibleTabs)
 */
fun shouldOpenSearchInBubble(settings: PtiloSettings, visibleTabs: List<PtiloTab>): Boolean {
    return settings.navigation.specialPanelBubblesEnabled &&
        settings.navigation.searchInBubble &&
        PtiloTab.SEARCH !in visibleTabs
}

/**
 * 判断当前设置下，直接点击标签是否应以气泡挂起打开搜索。
 */
fun shouldOpenTagSearchInBubble(settings: PtiloSettings, visibleTabs: List<PtiloTab>): Boolean {
    return settings.navigation.specialPanelBubblesEnabled && settings.navigation.tagSearchInBubble
}

/**
 * 解析当前设置中直接点击标签时的默认气泡窗口呈现形态（悬浮台 vs 全屏沉浸）。
 */
fun resolveTagBubbleWindowMode(settings: PtiloSettings): WorkspaceWindowMode {
    return when (settings.navigation.tagBubbleWindowMode) {
        TagBubbleWindowMode.FLOATING -> WorkspaceWindowMode.FLOATING
        TagBubbleWindowMode.FULLSCREEN -> WorkspaceWindowMode.FULLSCREEN
    }
}

/**
 * 统一执行标签检索跳转：
 * - 当 [fromMenu] 为 true 时（从标签「更多」菜单触发）：通常以悬浮台形态 ([WorkspaceWindowMode.FLOATING]) 挂起气泡打开。
 * - 当 [fromMenu] 为 false 时（直接点击标签）：遵循用户设置 [settings.navigation.tagSearchInBubble] 与 [settings.navigation.tagBubbleWindowMode]。
 */
fun launchTagSearch(
    tag: String,
    targetMode: Int,
    fromMenu: Boolean,
    settings: PtiloSettings,
    visibleTabs: List<PtiloTab>,
    navigateToSearch: (targetMode: Int?, query: String?, forceBubble: Boolean, forceTab: Boolean, preferredWindowMode: WorkspaceWindowMode?) -> Unit,
    onDismissDetail: () -> Unit
) {
    val inBubble = if (fromMenu) {
        settings.navigation.specialPanelBubblesEnabled
    } else {
        shouldOpenTagSearchInBubble(settings, visibleTabs)
    }
    val windowMode = if (fromMenu) {
        WorkspaceWindowMode.FLOATING
    } else if (inBubble) {
        resolveTagBubbleWindowMode(settings)
    } else null

    if (!inBubble) {
        onDismissDetail()
    }
    navigateToSearch(
        targetMode,
        tag,
        inBubble,
        !inBubble,
        windowMode
    )
}

/**
 * 判断当前设置与可见 Tab 组合下，是否应将设置界面以特殊气泡打开。
 *
 * 遵循「非 Dock 态设置以特殊气泡打开」规则：
 * 1. 特殊界面气泡主开关开启 (settings.navigation.specialPanelBubblesEnabled)
 * 2. 设置气泡分开关开启 (settings.navigation.settingsInBubble)
 * 3. 设置未配置在 Dock/TabBar 的可见项中 (PtiloTab.SETTINGS !in visibleTabs)
 */
fun shouldOpenSettingsInBubble(settings: PtiloSettings, visibleTabs: List<PtiloTab>): Boolean {
    return settings.navigation.specialPanelBubblesEnabled &&
        settings.navigation.settingsInBubble &&
        PtiloTab.SETTINGS !in visibleTabs
}

/**
 * 在 Compose 上下文中缓存并生成插画与小说维度的 [TagSearchRouter]。
 */
@Composable
fun rememberTagSearchRouters(
    settings: PtiloSettings,
    visibleTabs: List<PtiloTab>,
    navigateToSearch: (targetMode: Int?, query: String?, forceBubble: Boolean, forceTab: Boolean, preferredWindowMode: WorkspaceWindowMode?) -> Unit,
    onDismissDetail: () -> Unit
): Pair<TagSearchRouter, TagSearchRouter> {
    val onTagSearch = { tag: String ->
        launchTagSearch(tag, 0, false, settings, visibleTabs, navigateToSearch, onDismissDetail)
    }
    val onNovelTagSearch = { tag: String ->
        launchTagSearch(tag, NOVEL_SEARCH_MODE, false, settings, visibleTabs, navigateToSearch, onDismissDetail)
    }
    val illustTagRouter = remember(settings, visibleTabs) {
        TagSearchRouter(
            onTagClick = onTagSearch,
            onMenuSearchTag = { tag ->
                launchTagSearch(tag, 0, true, settings, visibleTabs, navigateToSearch, onDismissDetail)
            }
        )
    }
    val novelTagRouter = remember(settings, visibleTabs) {
        TagSearchRouter(
            onTagClick = onNovelTagSearch,
            onMenuSearchTag = { tag ->
                launchTagSearch(tag, NOVEL_SEARCH_MODE, true, settings, visibleTabs, navigateToSearch, onDismissDetail)
            }
        )
    }
    return illustTagRouter to novelTagRouter
}
