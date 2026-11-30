package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun PtiloInspectorHost(
    illust: IllustSummaryDto? = null,
    artworkItem: PtiloArtworkItem? = null,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    presentationStyle: DetailPresentationStyle,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    bottomPadding: Dp = 16.dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onClose: () -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmarkToggle: () -> Unit,
    onDownload: () -> Unit
) {
    val resolvedItem = artworkItem ?: illust?.toPtiloArtworkItem() ?: return
    val summary = illust ?: resolvedItem.toIllustSummaryDto()

    IllustInspectorPane(
        artworkItem = resolvedItem,
        settings = settings,
        pixivUseCases = pixivUseCases,
        bottomPadding = bottomPadding,
        presentationStyle = presentationStyle,
        sidebarSide = settings.detailSidebarSide,
        sidebarPinned = settings.detailSidebarPinned,
        isPhone = isPhone,
        isWideOverlay = isWideOverlay,
        sidebarWidthDp = settings.detailSidebarWidthDp,
        onChangeStyle = { nextStyle, nextSide ->
            onUpdateSettings(settings.copy(
                artworkDetail = settings.artworkDetail.copy(
                    detailPresentationStyle = nextStyle,
                    detailSidebarSide = nextSide,
                ),
            ))
        },
        onToggleSidebarPinned = { pinned ->
            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = pinned)))
        },
        onChangeSidebarWidth = { widthDp ->
            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = widthDp)))
        },
        onClose = onClose,
        onOpenArtist = {
            if (summary.authorId != 0L) onOpenArtist(summary.authorId, summary.authorName)
        },
        onOpenSeries = onOpenSeries,
        onSelectRelated = onSelectRelated,
        onOpenViewer = { pages, initialIdx ->
            val pageUrls = pages.ifEmpty { listOf(summary.previewUrl) }
            onOpenViewer(pageUrls, initialIdx)
        },
        onTagClick = { tag ->
            if (presentationStyle != DetailPresentationStyle.SIDE_PANEL) onClose()
            onTagClick(tag)
        },
        onBookmark = onBookmarkToggle,
        onDownload = onDownload
    )
}
