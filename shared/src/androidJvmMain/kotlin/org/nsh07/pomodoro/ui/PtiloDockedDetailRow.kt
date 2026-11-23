package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.DetailPresentationStyle

/** A detail in a sidebar must claim a finite width, even when its body fills both axes. */
internal fun Modifier.ptiloDetailPaneSize(style: DetailPresentationStyle, sidebarWidth: Dp): Modifier =
    if (style == DetailPresentationStyle.SIDE_PANEL) width(sidebarWidth).fillMaxHeight() else fillMaxSize()

/** Docked details take their own width without measuring away the results pane on narrow windows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PtiloDockedDetailRow(
    layout: PtiloDetailLayout?,
    motion: MotionScheme,
    detailEnabled: Boolean = true,
    detail: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxSidebarWidth = (maxWidth - 160.dp).coerceAtLeast(0.dp)

        @Composable
        fun Sidebar(placement: PtiloDetailLayout, direction: Int) {
            if (!detailEnabled || (layout?.isDocked == true && layout != placement)) return
            AnimatedVisibility(
                visible = layout == placement,
                enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { direction * it },
                exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { direction * it },
            ) {
                Box(Modifier.widthIn(max = maxSidebarWidth).fillMaxHeight()) { detail() }
            }
        }

        Row(Modifier.fillMaxSize()) {
            Sidebar(PtiloDetailLayout.DOCKED_LEFT, -1)
            content(Modifier.weight(1f).fillMaxHeight())
            Sidebar(PtiloDetailLayout.DOCKED_RIGHT, 1)
        }
    }
}
