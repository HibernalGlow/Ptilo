package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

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
    LaunchedEffect(Unit) {
        snapshotFlow { firstVisibleIndex() to scrollOffset() }
            .distinctUntilChanged()
            .debounce(300)
            .collect { (index, offset) -> callback(index, offset) }
    }
}
