package org.ptilo.reader.bindings

/**
 * Reader action IDs, ported from Rossi `local_core/src/operation_binding/vocabulary.rs`.
 * Action IDs are host identifiers decoupled from any concrete input — a binding maps an input
 * to one of these, and the reader never needs to know whether it came from a keyboard or a tap.
 */
object ReaderActions {
    // navigation (semantic)
    const val NEXT_PAGE = "reader.next-page"
    const val PREVIOUS_PAGE = "reader.previous-page"
    const val FIRST_PAGE = "reader.first-page"
    const val LAST_PAGE = "reader.last-page"
    // navigation (spatial — direction resolved at dispatch time)
    const val PAGE_LEFT = "reader.page-left"
    const val PAGE_RIGHT = "reader.page-right"
    const val NEXT_BOOK = "reader.next-book"
    const val PREVIOUS_BOOK = "reader.previous-book"

    // zoom
    const val ZOOM_IN = "reader.zoom-in"
    const val ZOOM_OUT = "reader.zoom-out"
    const val FIT_WINDOW = "reader.fit-window"
    const val ACTUAL_SIZE = "reader.actual-size"
    const val RESET_VIEW = "reader.reset-view"

    // view
    const val FULLSCREEN = "reader.fullscreen"
    const val TOGGLE_READING_DIRECTION = "reader.toggle-reading-direction"
    const val TOGGLE_BOOK_MODE = "reader.toggle-book-mode"
    const val ROTATE_CLOCKWISE = "reader.rotate-clockwise"
    const val ROTATE_180 = "reader.rotate-180"
    const val TOGGLE_CONTROLS = "reader.toggle-controls"

    // session / radial
    const val OPEN_SETTINGS = "reader.open-settings"
    const val OPEN_RADIAL_MENU = "radial.open-default"
    const val CONFIRM_RADIAL_MENU = "radial.confirm"
    const val TOGGLE_LIBRARY = "reader.toggle-library"

    /** All reader-facing action IDs consumed by [ReaderActionDispatcher]. */
    val all: Set<String> = setOf(
        NEXT_PAGE, PREVIOUS_PAGE, FIRST_PAGE, LAST_PAGE, PAGE_LEFT, PAGE_RIGHT,
        NEXT_BOOK, PREVIOUS_BOOK, ZOOM_IN, ZOOM_OUT, FIT_WINDOW, ACTUAL_SIZE,
        RESET_VIEW, FULLSCREEN, TOGGLE_READING_DIRECTION, TOGGLE_BOOK_MODE,
        ROTATE_CLOCKWISE, ROTATE_180, TOGGLE_CONTROLS, OPEN_SETTINGS,
        OPEN_RADIAL_MENU, CONFIRM_RADIAL_MENU, TOGGLE_LIBRARY,
    )
}

enum class ReadingDirection {
    LeftToRight, RightToLeft;

    fun toggled(): ReadingDirection = when (this) {
        LeftToRight -> RightToLeft
        RightToLeft -> LeftToRight
    }

    companion object {
        /** Webtoon (0) and right-open (1) default to LTR; left-open (2) is RTL. */
        fun fromReadMode(readMode: Int): ReadingDirection =
            if (readMode == 2) RightToLeft else LeftToRight
    }
}

enum class PageTurn { Next, Previous }

/**
 * Spatial actions (page-left/page-right) only mean something once the reading direction is known.
 * Semantic actions map directly. Ported from Rossi `resolve.rs::resolve_page_turn`.
 */
fun resolvePageTurn(actionId: String, direction: ReadingDirection): PageTurn? = when (actionId) {
    ReaderActions.NEXT_PAGE -> PageTurn.Next
    ReaderActions.PREVIOUS_PAGE -> PageTurn.Previous
    ReaderActions.PAGE_LEFT -> when (direction) {
        ReadingDirection.RightToLeft -> PageTurn.Next
        ReadingDirection.LeftToRight -> PageTurn.Previous
    }
    ReaderActions.PAGE_RIGHT -> when (direction) {
        ReadingDirection.RightToLeft -> PageTurn.Previous
        ReadingDirection.LeftToRight -> PageTurn.Next
    }
    else -> null
}
