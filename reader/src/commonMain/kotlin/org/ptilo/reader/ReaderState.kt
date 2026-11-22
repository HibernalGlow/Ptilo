package org.ptilo.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Shared visual defaults for a reader instance. Hosts may override per call. */
object ReaderDefaults {
    /** Gap inserted between adjacent images in [ReaderMode.Adaptive]. */
    val Gap: Dp = 12.dp

    /** Preferred minimum column width used to estimate the column count. */
    val TargetColumnWidth: Dp = 140.dp

    /** Upper bound so a very wide window never produces unreadable slivers. */
    const val MaxColumns: Int = 6

    /** Placeholder aspect ratio (portrait 1:1.2) used before a page is decoded. */
    const val PlaceholderAspectRatio: Float = 1f / 1.2f
}

/** Mutable state owned by a [PtiloReader] instance. */
@Stable
class ReaderState internal constructor(
    initialMode: ReaderMode = ReaderMode.Paged,
    initialFocusedPage: Int = 0,
    initialGap: Dp = ReaderDefaults.Gap,
) {
    var mode: ReaderMode by mutableStateOf(initialMode)
        internal set

    /** Index of the currently focused page (paged mode) or last opened page. */
    var focusedPage: Int by mutableStateOf(initialFocusedPage)
        internal set

    var gap: Dp by mutableStateOf(initialGap)
        internal set

    fun setMode(value: ReaderMode) {
        mode = value
    }

    fun focus(page: Int) {
        focusedPage = page.coerceAtLeast(0)
    }

    fun setGap(value: Dp) {
        gap = value.coerceAtLeast(0.dp)
    }
}

/** Remember a [ReaderState] across recompositions. */
@Composable
fun rememberReaderState(
    initialMode: ReaderMode = ReaderMode.Paged,
    initialFocusedPage: Int = 0,
    initialGap: Dp = ReaderDefaults.Gap,
): ReaderState = remember {
    ReaderState(initialMode, initialFocusedPage, initialGap)
}
