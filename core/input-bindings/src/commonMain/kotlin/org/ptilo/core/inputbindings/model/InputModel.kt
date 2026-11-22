package org.ptilo.core.inputbindings.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Ported from Rossi `operation_binding_core/src/model.rs`. Wire format is JSON v2. */
const val MAX_ACTION_SEQUENCE_LENGTH = 8

@Serializable
enum class KeyTrigger {
    @SerialName("down") Down,
    @SerialName("hold") Hold;
}

@Serializable
enum class PointerAction {
    @SerialName("click") Click,
    @SerialName("double-click") DoubleClick,
    @SerialName("press") Press,
    @SerialName("hold") Hold;
}

@Serializable
enum class WheelDirection {
    @SerialName("up") Up,
    @SerialName("down") Down;
}

@Serializable
enum class TouchGesture {
    @SerialName("swipe-left") SwipeLeft,
    @SerialName("swipe-right") SwipeRight,
    @SerialName("swipe-up") SwipeUp,
    @SerialName("swipe-down") SwipeDown,
    @SerialName("tap") Tap,
    @SerialName("double-tap") DoubleTap,
    @SerialName("long-press") LongPress;
}

@Serializable
enum class GestureDirection {
    @SerialName("left") Left,
    @SerialName("right") Right,
    @SerialName("up") Up,
    @SerialName("down") Down;
}

@Serializable
enum class GestureTrigger {
    @SerialName("instant") Instant,
    @SerialName("hold") Hold;
}

/**
 * Internally tagged on `device`, camelCase fields — identical to the Rust serde representation.
 * Area/context/action identifiers belong to the host; this type never guesses a source from
 * coordinates and never falls a touch back to a mouse event.
 */
@Serializable
sealed interface InputDescriptor {
    @Serializable
    @SerialName("keyboard")
    data class Keyboard(
        val code: String,
        val trigger: KeyTrigger = KeyTrigger.Down,
        val ctrl: Boolean = false,
        val alt: Boolean = false,
        val shift: Boolean = false,
        val meta: Boolean = false,
    ) : InputDescriptor

    @Serializable
    @SerialName("mouse")
    data class Mouse(
        val area: String? = null,
        val button: Int,
        val action: PointerAction,
    ) : InputDescriptor

    @Serializable
    @SerialName("mouse-gesture")
    data class MouseGesture(
        val button: Int,
        val directions: List<GestureDirection>,
        val trigger: GestureTrigger,
    ) : InputDescriptor

    @Serializable
    @SerialName("wheel")
    data class Wheel(
        val direction: WheelDirection,
        val ctrl: Boolean = false,
        val alt: Boolean = false,
        val shift: Boolean = false,
        val meta: Boolean = false,
    ) : InputDescriptor

    @Serializable
    @SerialName("touch")
    data class Touch(
        val area: String? = null,
        val gesture: TouchGesture,
        val fingers: Int,
    ) : InputDescriptor

    @Serializable
    @SerialName("gamepad")
    data class Gamepad(val button: Int) : InputDescriptor

    @Serializable
    @SerialName("radial")
    data class Radial(val menuId: String, val itemId: String) : InputDescriptor

    @Serializable
    @SerialName("command")
    data class Command(val command: String) : InputDescriptor
}

@Serializable
data class InputBinding(
    val id: String,
    /** Primary action id. */
    val action: String,
    /** Additional actions executed in order; empty == absent. */
    val followUpActions: List<String> = emptyList(),
    val context: String,
    val enabled: Boolean,
    /** Ignore hold-repeat (fire once while held). */
    val ignoreRepeat: Boolean = false,
    val input: InputDescriptor,
) {
    /** Action sequence this binding executes, primary first. */
    fun actions(): List<String> = listOf(action) + followUpActions
}

@Serializable
data class InputBindingsConfig(
    val format: String,
    @SerialName("format_version") val formatVersion: Int,
    val contexts: List<org.ptilo.core.inputbindings.context.ContextDefinition> = emptyList(),
    val bindings: List<InputBinding>,
)
