package org.ptilo.reader.bindings

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import org.ptilo.core.inputbindings.OperationBindings
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputBindingsConfig
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.resolver.resolve

/** A resolved, direction-aware reader command handed to the reader UI. */
sealed interface ReaderCommand {
    data object NextPage : ReaderCommand
    data object PreviousPage : ReaderCommand
    data object FirstPage : ReaderCommand
    data object LastPage : ReaderCommand
    data object NextBook : ReaderCommand
    data object PreviousBook : ReaderCommand
    data object ZoomIn : ReaderCommand
    data object ZoomOut : ReaderCommand
    data object ResetView : ReaderCommand
    data object ToggleControls : ReaderCommand
    data object ToggleFullscreen : ReaderCommand
    data object ToggleReadingDirection : ReaderCommand
    data object OpenRadial : ReaderCommand
    data object ConfirmRadial : ReaderCommand
    data class Raw(val actionId: String) : ReaderCommand
}

/**
 * Turns raw input into a reader command via the operation-binding engine.
 *
 * Mirrors Rossi's `ReaderActionDispatcher` + `ReaderInputController`: spatial page actions are
 * interpreted with [resolvePageTurn] using the current reading direction, so the same physical
 * input maps to the correct "forward" in both LTR and RTL without duplicating direction logic.
 */
class ReaderActionDispatcher(
    private var config: InputBindingsConfig,
    var readingDirection: ReadingDirection = ReadingDirection.LeftToRight,
    var activeContexts: List<String> = listOf(ReaderContexts.READER),
) {
    /** Replace the active config (e.g. after importing a user binding package). */
    fun updateConfig(next: InputBindingsConfig) {
        OperationBindings.validate(next)
        config = next
    }

    /** Resolve an input event into the winning binding, or null if nothing matches. */
    fun resolveBinding(input: InputDescriptor): InputBinding? =
        resolve(config.bindings, input, config.contexts, activeContexts)

    /**
     * Dispatch one input event into an ordered list of commands (primary action + follow-ups).
     * Returns an empty list when no binding matches or an action is not recognized as a reader action.
     */
    fun dispatch(input: InputDescriptor): List<ReaderCommand> {
        val binding = resolveBinding(input) ?: return emptyList()
        return binding.actions().mapNotNull(::toCommand)
    }

    private fun toCommand(actionId: String): ReaderCommand? {
        resolvePageTurn(actionId, readingDirection)?.let { turn ->
            return when (turn) {
                PageTurn.Next -> ReaderCommand.NextPage
                PageTurn.Previous -> ReaderCommand.PreviousPage
            }
        }
        return when (actionId) {
            ReaderActions.FIRST_PAGE -> ReaderCommand.FirstPage
            ReaderActions.LAST_PAGE -> ReaderCommand.LastPage
            ReaderActions.NEXT_BOOK -> ReaderCommand.NextBook
            ReaderActions.PREVIOUS_BOOK -> ReaderCommand.PreviousBook
            ReaderActions.ZOOM_IN -> ReaderCommand.ZoomIn
            ReaderActions.ZOOM_OUT -> ReaderCommand.ZoomOut
            ReaderActions.RESET_VIEW, ReaderActions.FIT_WINDOW, ReaderActions.ACTUAL_SIZE -> ReaderCommand.ResetView
            ReaderActions.TOGGLE_CONTROLS -> ReaderCommand.ToggleControls
            ReaderActions.FULLSCREEN -> ReaderCommand.ToggleFullscreen
            ReaderActions.TOGGLE_READING_DIRECTION -> ReaderCommand.ToggleReadingDirection
            ReaderActions.OPEN_RADIAL_MENU -> ReaderCommand.OpenRadial
            ReaderActions.CONFIRM_RADIAL_MENU -> ReaderCommand.ConfirmRadial
            ReaderActions.TOGGLE_BOOK_MODE, ReaderActions.ROTATE_CLOCKWISE, ReaderActions.ROTATE_180,
            ReaderActions.TOGGLE_LIBRARY, ReaderActions.OPEN_SETTINGS -> ReaderCommand.Raw(actionId)
            else -> null
        }
    }
}

*/
