package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings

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
