package org.ptilo.core.inputbindings.radial

import kotlinx.serialization.encodeToString
import org.ptilo.core.inputbindings.model.InputBinding

/** Ported from Rossi `radial.rs` defaults. Action-id strings must stay equal to `ReaderActions`. */

private fun item(id: String, label: String, slot: Int) = RadialMenuItem(id = id, label = label, slotIndex = slot)

fun defaultRadialMenu(): RadialMenuDefinition = RadialMenuDefinition(
    id = DEFAULT_RADIAL_MENU_ID,
    name = "默认轮盘",
    layers = listOf(
        listOf(
            item("radial-next-page", "下一页", 0),
            item("radial-previous-page", "上一页", 2),
            item("radial-toggle-controls", "唤出/收起上下栏", 4),
            item("radial-fullscreen", "全屏", 6),
        ),
        listOf(
            item("radial-first-page", "第一页", 0),
            item("radial-page-right", "向右翻页", 2),
            item("radial-last-page", "最后一页", 4),
            item("radial-page-left", "向左翻页", 6),
        ),
        listOf(
            item("radial-book-mode", "书籍模式", 0),
            item("radial-toggle-direction", "阅读方向切换", 2),
            item("radial-reset-view", "重置视图", 4),
            item("radial-open-settings", "打开设置", 6),
        ),
    ),
)

fun newRadialMenu(count: Int): RadialMenuDefinition = RadialMenuDefinition(
    id = newRadialMenuId(count),
    name = "轮盘 ${count + 1}",
    layers = listOf(emptyList(), emptyList(), emptyList()),
)

fun defaultRadialConfig(): RadialConfig = RadialConfig(menus = listOf(defaultRadialMenu()))

/** (itemId, actionId) pairs — 12 default radial slots, identical to Rossi `preset_bindings`. */
val RADIAL_PRESET_PAIRS: List<Pair<String, String>> = listOf(
    "radial-next-page" to "reader.next-page",
    "radial-previous-page" to "reader.previous-page",
    "radial-toggle-controls" to "reader.toggle-controls",
    "radial-fullscreen" to "reader.fullscreen",
    "radial-first-page" to "reader.first-page",
    "radial-page-right" to "reader.page-right",
    "radial-last-page" to "reader.last-page",
    "radial-page-left" to "reader.page-left",
    "radial-book-mode" to "reader.toggle-book-mode",
    "radial-toggle-direction" to "reader.toggle-reading-direction",
    "radial-reset-view" to "reader.reset-view",
    "radial-open-settings" to "reader.open-settings",
)

/** Preset bindings only for the default menu (new menus start empty). */
fun radialPresetBindings(menuId: String = DEFAULT_RADIAL_MENU_ID): List<InputBinding> {
    if (menuId != DEFAULT_RADIAL_MENU_ID) return emptyList()
    return RADIAL_PRESET_PAIRS.map { (itemId, actionId) ->
        InputBinding(
            id = "$RADIAL_PRESET_ID_PREFIX$DEFAULT_RADIAL_MENU_ID-$itemId",
            action = actionId,
            context = "reader",
            enabled = true,
            input = radialInput(DEFAULT_RADIAL_MENU_ID, itemId),
        )
    }
}

fun decodeRadialConfig(raw: String): RadialConfig = RadialJson.decodeFromString(raw)
fun encodeRadialConfig(config: RadialConfig): String = RadialJson.encodeToString(config)
