package org.nsh07.pomodoro.ui.workspace

import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.PtiloSettings

sealed interface SpecialPanelDetail {
    data class Illust(
        val work: IllustSummaryDto,
        val item: PtiloArtworkItem = work.toPtiloArtworkItem()
    ) : SpecialPanelDetail
    data class Novel(val work: NovelSummaryDto) : SpecialPanelDetail
}

/** Search follows app defaults until its own presentation controls are adjusted. */
internal fun ArtistWorkspace.detailSettings(shared: ArtworkDetailSettings): ArtworkDetailSettings {
    val layout = if (specialPanelKind == SpecialPanelKind.SEARCH && !hasLocalPresentation) shared else shared.copy(
        detailPresentationStyle = presentationState.style,
        detailSidebarSide = presentationState.sidebarSide,
        detailSidebarPinned = presentationState.sidebarPinned
    )
    return layout.copy(detailSidebarWidthDp = presentationState.sidebarWidthDp ?: shared.detailSidebarWidthDp)
}

/** Persist shared options without leaking the workspace's effective layout into app defaults. */
internal fun PtiloSettings.withSharedDetailLayout(shared: PtiloSettings) = copy(
    artworkDetail = artworkDetail.copy(
        detailPresentationStyle = shared.detailPresentationStyle,
        detailSidebarSide = shared.detailSidebarSide,
        detailSidebarPinned = shared.detailSidebarPinned,
        detailSidebarWidthDp = shared.detailSidebarWidthDp
    )
)
