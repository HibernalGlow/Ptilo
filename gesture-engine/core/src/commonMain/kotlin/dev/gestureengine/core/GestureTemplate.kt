package dev.gestureengine.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Controls how much rotation freedom a gesture template permits during Protractor matching.
 */
@Serializable
sealed interface OrientationMode {
    /**
     * Orientation-sensitive mode (default for command gestures).
     * Allows natural human slant up to [maxAngleDegrees] without confusing `>`, `<`, `V`, `^`,
     * or `←` vs `→`.
     */
    @Serializable
    @SerialName("sensitive")
    data class Sensitive(val maxAngleDegrees: Float = 30f) : OrientationMode

    /**
     * Full 360-degree rotation-invariant mode (useful for orientation-free symbols such as stars).
     */
    @Serializable
    @SerialName("invariant")
    data object Invariant : OrientationMode
}

/**
 * Optional geometric constraint to prevent false positives between closed loops and open strokes.
 */
@Serializable
enum class ClosureRequirement {
    /** Any open or closed stroke is accepted. */
    @SerialName("any") Any,
    /** Stroke endpoints must be close relative to total path length (e.g. circles). */
    @SerialName("closed") ClosedOnly,
    /** Stroke endpoints must remain separated (e.g. lines, arrows, chevrons). */
    @SerialName("open") OpenOnly,
}

/**
 * A single named unistroke template stored in a gesture library.
 * Multiple templates may share the same [id] (e.g. user-recorded variations of the same gesture).
 */
@Serializable
data class GestureTemplate(
    val id: String,
    val displayName: String,
    val symbol: String = "",
    val stroke: GestureStroke,
    val orientationMode: OrientationMode = OrientationMode.Sensitive(),
    val closureRequirement: ClosureRequirement = ClosureRequirement.Any,
    /**
     * Optional exact direction-chain signature for crisp angular/straight gestures
     * (e.g. `[DownRight, DownLeft]` for `>`). Used for fast-path matching and live HUD preview.
     */
    val directionChain: List<StrokeDirection> = emptyList(),
    val isBuiltIn: Boolean = false,
)

/**
 * Serializable container for persisting or sharing gesture template libraries as JSON.
 */
@Serializable
data class GestureTemplateLibrary(
    val formatVersion: Int = 1,
    val templates: List<GestureTemplate>,
)
