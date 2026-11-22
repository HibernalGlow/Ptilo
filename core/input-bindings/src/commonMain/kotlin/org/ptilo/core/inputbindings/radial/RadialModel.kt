package org.ptilo.core.inputbindings.radial

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputDescriptor

/** Ported from Rossi `local_core/src/operation_binding/radial.rs` (Apache-2.0 lineage). */

const val MAX_RADIAL_MENUS = 16
const val MIN_RADIAL_LAYERS = 1
const val MAX_RADIAL_LAYERS = 3
const val MIN_RADIAL_SLOTS = 8
const val MAX_RADIAL_SLOTS = 64
const val SUBMENU_RADIUS_STEP = 60f
const val MIN_RADIAL_RADIUS = 60f
const val MAX_RADIAL_RADIUS = 300f
const val DEFAULT_RADIAL_RADIUS = 120f
const val MIN_RADIAL_INNER_RADIUS = 0f
const val MAX_RADIAL_INNER_RADIUS = 100f
const val DEFAULT_RADIAL_INNER_RADIUS = 40f
const val MIN_RADIAL_START_ANGLE = -180f
const val MAX_RADIAL_START_ANGLE = 180f
const val DEFAULT_RADIAL_START_ANGLE = -90f
const val MIN_RADIAL_SWEEP_ANGLE = 90f
const val MAX_RADIAL_SWEEP_ANGLE = 360f
const val DEFAULT_RADIAL_SWEEP_ANGLE = 360f
const val DEFAULT_RADIAL_MENU_ID = "default"
const val RADIAL_PRESET_ID_PREFIX = "preset-radial-"

@Serializable
enum class RadialMenuVariant {
    @SerialName("slice") Slice,
    @SerialName("bubble") Bubble;
}

fun RadialMenuVariant.asString(): String = when (this) {
    RadialMenuVariant.Slice -> "slice"
    RadialMenuVariant.Bubble -> "bubble"
}

@Serializable
data class RadialMenuItem(
    val id: String = "",
    val label: String = "",
    val iconId: String? = null,
    val slotIndex: Int = 0,
    val action: String? = null,
    val moveToMenuId: String? = null,
    val disabled: Boolean = false,
) {
    fun isMoveTo(): Boolean = !moveToMenuId.isNullOrEmpty()
}

@Serializable
data class RadialMenuDefinition(
    val id: String = "",
    val name: String = "",
    /** index 0 = innermost ring. */
    val layers: List<List<RadialMenuItem>> = listOf(emptyList(), emptyList(), emptyList()),
) {
    fun layer(level: Int): List<RadialMenuItem> = layers.getOrNull(level - 1).orEmpty()
    fun itemAt(level: Int, index: Int): RadialMenuItem? = layer(level).firstOrNull { it.slotIndex == index }
    fun item(itemId: String): RadialMenuItem? = layers.flatten().firstOrNull { it.id == itemId }

    fun duplicatedItemIds(): List<String> {
        val seen = LinkedHashSet<String>()
        val dup = LinkedHashSet<String>()
        layers.flatten().forEach { entry ->
            if (!seen.add(entry.id)) dup += entry.id
        }
        return dup.toList()
    }
}

@Serializable
data class RadialConfig(
    val enabled: Boolean = true,
    val layerCount: Int = MAX_RADIAL_LAYERS,
    val activeMenuId: String = DEFAULT_RADIAL_MENU_ID,
    val menus: List<RadialMenuDefinition> = emptyList(),
    val radius: Float = DEFAULT_RADIAL_RADIUS,
    val innerRadius: Float = DEFAULT_RADIAL_INNER_RADIUS,
    val variant: RadialMenuVariant = RadialMenuVariant.Slice,
    val startAngle: Float = DEFAULT_RADIAL_START_ANGLE,
    val sweepAngle: Float = DEFAULT_RADIAL_SWEEP_ANGLE,
) {
    fun menu(id: String): RadialMenuDefinition? = menus.firstOrNull { it.id == id }
    fun activeMenu(): RadialMenuDefinition? = menu(activeMenuId) ?: menus.firstOrNull()
    fun layers(): Int = layerCount.coerceIn(MIN_RADIAL_LAYERS, MAX_RADIAL_LAYERS)

    /** (inner, outer) radius of a 1-based level. */
    fun band(level: Int): Pair<Float, Float> = when {
        level <= 1 -> innerRadius to radius
        level == 2 -> radius to (radius + SUBMENU_RADIUS_STEP)
        else -> (radius + (level - 2) * SUBMENU_RADIUS_STEP) to (radius + (level - 1) * SUBMENU_RADIUS_STEP)
    }

    fun outerRadius(): Float = band(layers()).second
}

/** Lenient Json for the radial document, mirroring [org.ptilo.core.inputbindings.OperationBindings.json]. */
val RadialJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    explicitNulls = false
    classDiscriminator = "type"
}

fun isRadialItemIdShape(raw: String): Boolean {
    if (raw.isEmpty() || raw.length > 80) return false
    val first = raw[0]
    if (!first.isAsciiLetterOrDigit()) return false
    return raw.drop(1).all { it.isAsciiLetterOrDigit() || it == '.' || it == '_' || it == '-' }
}

private fun Char.isAsciiLetterOrDigit(): Boolean =
    this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

fun newRadialItemId(count: Int): String = "item-${count + 1}"
fun newRadialMenuId(count: Int): String = "menu-${count + 1}"

fun radialInput(menuId: String, itemId: String): InputDescriptor = InputDescriptor.Radial(menuId, itemId)

/** Normalize an angle offset to [0, 360) — Kotlin `%` keeps negatives, unlike Rust rem_euclid. */
internal fun angleOffset(startAngle: Float, angle: Float): Float {
    val raw = (angle - startAngle) % 360f
    return if (raw < 0f) raw + 360f else raw
}
