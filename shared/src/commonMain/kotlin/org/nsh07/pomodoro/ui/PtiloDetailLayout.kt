package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide

/** Resolved placement, shared by the Dock content and workspace detail hosts. */
internal enum class PtiloDetailLayout {
    DOCKED_LEFT,
    DOCKED_RIGHT,
    FLOATING_LEFT,
    FLOATING_RIGHT,
    CENTER,
    DOME;

    val isDocked: Boolean get() = this == DOCKED_LEFT || this == DOCKED_RIGHT
}

internal fun ArtworkDetailSettings.resolveDetailLayout(isPhone: Boolean): PtiloDetailLayout = when {
    isPhone -> PtiloDetailLayout.CENTER
    else -> when (detailPresentationStyle) {
        DetailPresentationStyle.SIDE_PANEL -> when (detailSidebarSide) {
            DetailSidebarSide.LEFT -> if (detailSidebarPinned) PtiloDetailLayout.DOCKED_LEFT else PtiloDetailLayout.FLOATING_LEFT
            DetailSidebarSide.RIGHT -> if (detailSidebarPinned) PtiloDetailLayout.DOCKED_RIGHT else PtiloDetailLayout.FLOATING_RIGHT
        }
        DetailPresentationStyle.FLOATING_CENTER -> PtiloDetailLayout.CENTER
        DetailPresentationStyle.DOME_SHEET -> PtiloDetailLayout.DOME
    }
}
