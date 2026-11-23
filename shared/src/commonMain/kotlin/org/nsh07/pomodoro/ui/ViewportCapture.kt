package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

/** Reads the live lazy state when a host is about to be replaced, without waiting for debounce. */
internal class FeedViewportCapture {
    var read: (() -> Pair<Int, Int>)? = null
}

internal val LocalFeedViewportCapture = staticCompositionLocalOf<FeedViewportCapture?> { null }

/**
 * Reports a lazy feed's scroll position, debounced so drags do not produce one write per frame.
 * Passed as lambdas because the three lazy state types share no common interface.
 */
@Composable
internal fun ViewportChangeEffect(
    firstVisibleIndex: () -> Int,
    scrollOffset: () -> Int,
    onViewportChange: ((Int, Int) -> Unit)?
) {
    if (onViewportChange == null) return
    val callback by rememberUpdatedState(onViewportChange)
    val indexReader by rememberUpdatedState(firstVisibleIndex)
    val offsetReader by rememberUpdatedState(scrollOffset)
    val capture = LocalFeedViewportCapture.current
    if (capture != null) {
        DisposableEffect(capture) {
            val read = { indexReader() to offsetReader() }
            capture.read = read
            onDispose { if (capture.read === read) capture.read = null }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { indexReader() to offsetReader() }
            .distinctUntilChanged()
            .debounce(300)
            .collect { (index, offset) -> callback(index, offset) }
    }
}
