package org.ptilo.core.inputbindings.radial

import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt

/** Ported from Rossi `radial/layout.rs`. Geometry and hit-testing share these numbers. */

data class RadialSlotLayout(
    val menuId: String,
    val level: Int,
    val index: Int,
    val itemId: String,
    val label: String,
    val legacyAction: String?,
    val moveToMenuId: String?,
    val disabled: Boolean,
    val selectable: Boolean,
    val innerRadius: Float,
    val outerRadius: Float,
    val startDeg: Float,
    val endDeg: Float,
    val midDeg: Float,
)

data class RadialSlotHit(
    val menuId: String,
    val level: Int,
    val index: Int,
    val itemId: String?,
    val legacyAction: String?,
    val moveToMenuId: String?,
)

/** Empty slots are implied by geometry; a level always has 8..64 slots. */
fun layerSlotCount(items: List<RadialMenuItem>): Int =
    maxOf(items.maxOfOrNull { it.slotIndex + 1 } ?: 0, MIN_RADIAL_SLOTS).coerceAtMost(MAX_RADIAL_SLOTS)

/** All slots of every visible level, in reading order. Consumed by the Compose renderer. */
fun slotLayout(config: RadialConfig, menu: RadialMenuDefinition): List<RadialSlotLayout> {
    val result = mutableListOf<RadialSlotLayout>()
    for (level in 1..config.layers()) {
        val items = menu.layer(level)
        val slots = layerSlotCount(items)
        val step = kotlin.math.abs(config.sweepAngle) / slots
        val (inner, outer) = config.band(level)
        for (index in 0 until slots) {
            val item = items.firstOrNull { it.slotIndex == index }
            val mid = config.startAngle + index * step
            result += RadialSlotLayout(
                menuId = menu.id,
                level = level,
                index = index,
                itemId = item?.id.orEmpty(),
                label = item?.label.orEmpty(),
                legacyAction = item?.action,
                moveToMenuId = item?.moveToMenuId,
                disabled = item?.disabled ?: false,
                selectable = item != null && !item.disabled,
                innerRadius = inner,
                outerRadius = outer,
                startDeg = mid - step / 2f,
                endDeg = mid + step / 2f,
                midDeg = mid,
            )
        }
    }
    return result
}

/** Pick the slot under (dx, dy) relative to the menu center; null for empty/gap/outside-sweep. */
fun slotAt(config: RadialConfig, menu: RadialMenuDefinition, dx: Float, dy: Float): RadialSlotHit? {
    val distance = sqrt(dx * dx + dy * dy)
    var level = 0
    for (candidate in 1..config.layers()) {
        val (inner, outer) = config.band(candidate)
        if (distance >= inner && distance <= outer) {
            level = candidate
            break
        }
    }
    if (level == 0) return null

    val angle = atan2(dy, dx) * 180f / kotlin.math.PI.toFloat()
    val sweep = kotlin.math.abs(config.sweepAngle)
    val offset = angleOffset(config.startAngle, angle)
    if (offset > sweep) return null

    val items = menu.layer(level)
    val slots = layerSlotCount(items)
    val index = floor(offset / (sweep / slots)).toInt().coerceIn(0, slots - 1)
    val entry = items.firstOrNull { it.slotIndex == index } ?: return null
    if (entry.disabled) return null
    return RadialSlotHit(
        menuId = menu.id,
        level = level,
        index = index,
        itemId = entry.id,
        legacyAction = entry.action,
        moveToMenuId = entry.moveToMenuId,
    )
}
