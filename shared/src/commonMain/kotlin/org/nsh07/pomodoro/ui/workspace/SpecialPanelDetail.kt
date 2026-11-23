package org.nsh07.pomodoro.ui.workspace

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.ArtworkDetailSettings

sealed interface SpecialPanelDetail {
    data class Illust(val work: IllustSummaryDto) : SpecialPanelDetail
    data class Novel(val work: NovelSummaryDto) : SpecialPanelDetail
}

/** Moving Search between the Dock and a bubble changes its container, not its layout settings. */
internal fun ArtistWorkspace.detailSettings(shared: ArtworkDetailSettings): ArtworkDetailSettings =
    if (specialPanelKind == SpecialPanelKind.SEARCH) shared else shared.copy(
        detailPresentationStyle = presentationState.style,
        detailSidebarSide = presentationState.sidebarSide,
        detailSidebarPinned = presentationState.sidebarPinned,
    )
