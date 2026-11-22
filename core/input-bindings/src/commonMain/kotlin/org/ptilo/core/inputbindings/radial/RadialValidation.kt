package org.ptilo.core.inputbindings.radial

import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputDescriptor

/** Ported from Rossi `radial/validation.rs` — messages are human-readable, shown in settings. */

fun validateRadial(config: RadialConfig): List<String> {
    val problems = mutableListOf<String>()
    if (config.menus.isEmpty()) problems += "至少需要一个轮盘"
    if (config.menus.size > MAX_RADIAL_MENUS) {
        problems += "轮盘数量 ${config.menus.size} 超过上限 $MAX_RADIAL_MENUS"
    }
    val ids = config.menus.map { it.id }.sorted()
    if (ids.size != ids.distinct().size) problems += "轮盘 id 有重复（绑定会指错轮盘）"
    if (config.activeMenuId.isNotEmpty() && config.menu(config.activeMenuId) == null) {
        problems += "生效轮盘 ${config.activeMenuId} 不存在"
    }
    if (config.layerCount !in MIN_RADIAL_LAYERS..MAX_RADIAL_LAYERS) {
        problems += "层数 ${config.layerCount} 不在 $MIN_RADIAL_LAYERS..=$MAX_RADIAL_LAYERS"
    }
    if (config.radius !in MIN_RADIAL_RADIUS..MAX_RADIAL_RADIUS) {
        problems += "半径 ${config.radius} 不在 $MIN_RADIAL_RADIUS..=$MAX_RADIAL_RADIUS"
    }
    if (config.innerRadius !in MIN_RADIAL_INNER_RADIUS..MAX_RADIAL_INNER_RADIUS || config.innerRadius >= config.radius) {
        problems += "内半径 ${config.innerRadius} 不合法（0..=$MAX_RADIAL_INNER_RADIUS 且要小于半径）"
    }
    if (config.startAngle !in MIN_RADIAL_START_ANGLE..MAX_RADIAL_START_ANGLE) {
        problems += "起始角 ${config.startAngle} 不合法"
    }
    val sweep = kotlin.math.abs(config.sweepAngle)
    if (sweep !in MIN_RADIAL_SWEEP_ANGLE..MAX_RADIAL_SWEEP_ANGLE) {
        problems += "扫过角 ${config.sweepAngle} 不合法"
    }
    for (menu in config.menus) {
        if (menu.id.isEmpty()) problems += "有轮盘的 id 是空的"
        if (menu.layers.size > MAX_RADIAL_LAYERS) {
            problems += "轮盘『${menu.name}』有 ${menu.layers.size} 层条目，超过 $MAX_RADIAL_LAYERS"
        }
        for (dup in menu.duplicatedItemIds()) {
            problems += "轮盘『${menu.name}』里条目 id $dup 重复"
        }
        menu.layers.forEachIndexed { index, items ->
            if (items.size > MAX_RADIAL_SLOTS) {
                problems += "轮盘『${menu.name}』第 ${index + 1} 层有 ${items.size} 个条目，超过 $MAX_RADIAL_SLOTS"
            }
            for (entry in items) {
                if (!isRadialItemIdShape(entry.id)) {
                    problems += "轮盘『${menu.name}』的条目 id「${entry.id}」形状不合法"
                }
                if (entry.slotIndex >= MAX_RADIAL_SLOTS) {
                    problems += "轮盘『${menu.name}』第 ${index + 1} 层的条目 ${entry.id} 槽位 ${entry.slotIndex} 越界"
                }
                val target = entry.moveToMenuId
                if (!target.isNullOrEmpty() && config.menu(target) == null) {
                    problems += "轮盘『${menu.name}』的条目 ${entry.id} 指向不存在的轮盘 $target"
                }
            }
        }
    }
    return problems
}

fun isRadialConfigValid(config: RadialConfig): Boolean = validateRadial(config).isEmpty()

/** Drop radial bindings whose (menuId, itemId) no longer exists; keep all non-radial bindings. */
fun pruneRadialBindings(config: RadialConfig, bindings: List<InputBinding>): List<InputBinding> =
    bindings.filter { binding ->
        when (val input = binding.input) {
            is InputDescriptor.Radial ->
                config.menu(input.menuId)?.item(input.itemId) != null
            else -> true
        }
    }
