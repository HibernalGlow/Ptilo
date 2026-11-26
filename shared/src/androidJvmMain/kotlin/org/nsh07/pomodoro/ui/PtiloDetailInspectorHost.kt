package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import org.nsh07.pomodoro.ui.quickreview.recordBookmarkedWork
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import kotlinx.coroutines.launch
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings

/**
 * 详情侧栏宿主：插画与小说共用同一套详情侧栏 / 悬浮居中 / 圆顶抽屉框架。
 * 选中插画时渲染 [IllustInspectorPane]，选中小说时渲染 [NovelInspectorPane]，
 * 均未选中且开启占位开关时渲染占位面板。
 */
@Composable
internal fun DetailInspectorHost(
    illust: IllustSummaryDto?,
    novel: NovelSummaryDto? = null,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    presentationStyle: DetailPresentationStyle,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    bottomPadding: Dp,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleSidebarPinned: (Boolean) -> Unit = {},
    onChangeSidebarWidth: (Int) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onClose: () -> Unit,
    onOpenArtist: (IllustSummaryDto) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (IllustSummaryDto, List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmarkUpdated: (IllustSummaryDto) -> Unit,
    onDownloadRequested: (IllustSummaryDto) -> Unit,
    onStartReadingNovel: (NovelSummaryDto) -> Unit = {},
    onPinNovelBubble: ((NovelSummaryDto) -> Unit)? = null,
    onOpenNovelAuthor: (Long, String) -> Unit = { _, _ -> },
    onSelectRelatedNovel: ((NovelSummaryDto) -> Unit)? = null,
    onNovelTagClick: (String) -> Unit = onTagClick,
    onNovelBookmarkUpdated: (NovelSummaryDto) -> Unit = {},
    onMessage: (String?) -> Unit,
    onRequireAuth: () -> Unit,
    onCollapsePlaceholder: () -> Unit,
    artworkTabs: (@Composable () -> Unit)? = null,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER
) {
    val scope = rememberCoroutineScope()

    if (novel != null) {
        NovelInspectorPane(
            novel = novel,
            settings = settings,
            pixivUseCases = pixivUseCases,
            bottomPadding = bottomPadding,
            presentationStyle = presentationStyle,
            sidebarSide = settings.detailSidebarSide,
            sidebarPinned = settings.detailSidebarPinned,
            isPhone = isPhone,
            isWideOverlay = isWideOverlay,
            sidebarWidthDp = settings.detailSidebarWidthDp,
            onChangeStyle = onChangeStyle,
            onToggleSidebarPinned = onToggleSidebarPinned,
            onChangeSidebarWidth = onChangeSidebarWidth,
            onUpdateSettings = onUpdateSettings,
            onClose = onClose,
            onStartReading = onStartReadingNovel,
            onPinBubble = onPinNovelBubble,
            onOpenArtist = onOpenNovelAuthor,
            onSelectRelatedNovel = onSelectRelatedNovel,
            onTagClick = onNovelTagClick,
            onBookmark = { current ->
                val target = !current.isBookmarked
                scope.launch {
                    val res = if (target) pixivUseCases.addNovelBookmark(current.id)
                    else pixivUseCases.removeNovelBookmark(current.id)
                    if (res.ok) {
                        if (target) recordBookmarkedWork(res.meta?.activeUserId, current.id, QuickReviewMedia.NOVELS)
                        onNovelBookmarkUpdated(current.copy(isBookmarked = target))
                        onMessage(if (target) "已收藏小说 #${current.id}" else "已取消小说收藏")
                    } else {
                        onMessage(res.error?.message)
                        if (res.error?.code?.name == "UNAUTHORIZED") onRequireAuth()
                    }
                }
            },
            onMessage = onMessage,
            spotlightContext = spotlightContext
        )
        return
    }

    if (illust == null) {
        if (presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
            IllustInspectorPlaceholder(
                sidebarSide = settings.detailSidebarSide,
                widthDp = settings.detailSidebarWidthDp,
                bottomPadding = bottomPadding,
                onWidthChange = onChangeSidebarWidth,
                onCollapse = onCollapsePlaceholder
            )
        }
        return
    }

    IllustInspectorPane(
        illust = illust,
        settings = settings,
        pixivUseCases = pixivUseCases,
        bottomPadding = bottomPadding,
        presentationStyle = presentationStyle,
        sidebarSide = settings.detailSidebarSide,
        sidebarPinned = settings.detailSidebarPinned,
        isPhone = isPhone,
        isWideOverlay = isWideOverlay,
        sidebarWidthDp = settings.detailSidebarWidthDp,
        onChangeStyle = onChangeStyle,
        onToggleSidebarPinned = onToggleSidebarPinned,
        onChangeSidebarWidth = onChangeSidebarWidth,
        onUpdateSettings = onUpdateSettings,
        onClose = onClose,
        artworkTabs = artworkTabs,
        spotlightContext = spotlightContext,
        onOpenArtist = { onOpenArtist(illust) },
        onOpenSeries = onOpenSeries,
        onSelectRelated = onSelectRelated,
        onOpenViewer = { pages, initialIdx -> onOpenViewer(illust, pages, initialIdx) },
        onTagClick = onTagClick,
        onBookmark = {
            val target = !PtiloBookmarkStore.isBookmarked(illust)
            onBookmarkUpdated(illust.copy(isBookmarked = target))
            PtiloBookmarkStore.toggle(
                illust = illust,
                onMessage = onMessage,
                onRequireAuth = onRequireAuth,
                onRollback = {
                    onBookmarkUpdated(illust.copy(isBookmarked = !target))
                }
            )
        },
        onDownload = { onDownloadRequested(illust) },
        onMessage = onMessage
    )
}
