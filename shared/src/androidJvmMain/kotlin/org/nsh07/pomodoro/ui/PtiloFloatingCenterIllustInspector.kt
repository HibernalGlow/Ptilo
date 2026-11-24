package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import org.nsh07.pomodoro.ui.spatial.SpatialAdaptiveInspector
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings

/**
 * 悬浮居中弹窗 / 手机全屏形态下的作品详情审查器入口。
 *
 * 现已统一接入 [SpatialAdaptiveInspector] 空间自适应多方向交互画布：
 * - 初见以最大 Fit 呈现画作，多图默认采用 Expressive 轮播并附带缩略图列；
 * - 依据图片与画布的剩余空间几何分区，支持 X 轴（作者/相关）与 Y 轴（评论/操作/标签）独立及组合展开；
 * - 图片本体向下拉触发 3D 翻折并收拢为顶部缩略图条，原地展开评论与操作；
 * - 桌面端同步支持滚轮/触控板连续驱动、剩余空间悬停露头单击展开及快捷键恢复。
 */
@Composable
internal fun FloatingCenterIllustInspector(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    detailCaption: String,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    relatedItems: List<IllustSummaryDto>,
    relatedStatus: InspectorLoadStatus,
    comments: List<IllustCommentDto>,
    commentsStatus: InspectorLoadStatus,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    isPhone: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    artworkTabs: (@Composable () -> Unit)? = null,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onRetryRelated: () -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit,
    onClose: () -> Unit,
    pixivUseCases: PixivUseCases? = null,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER,
    @Suppress("UNUSED_PARAMETER")
    spotlightState: DetailMediaSpotlightState = rememberDetailMediaSpotlightState(
        illust.id to spotlightContext,
        settings.artworkDetail.currentSpotlightProfile.isDefaultFor(spotlightContext),
        hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
        hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
        isPhone = isPhone,
        seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
    ),
    @Suppress("UNUSED_PARAMETER")
    onToggleDefaultSpotlight: (Boolean) -> Unit = {}
) {
    SpatialAdaptiveInspector(
        illust = illust,
        detailTags = detailTags,
        detailCaption = detailCaption,
        pageUrls = pageUrls,
        activePageIndex = activePageIndex,
        resolvedSeries = resolvedSeries,
        relatedItems = relatedItems,
        relatedStatus = relatedStatus,
        comments = comments,
        commentsStatus = commentsStatus,
        bookmarked = bookmarked,
        isWatchLater = isWatchLater,
        settings = settings,
        isPhone = isPhone,
        presentationStyle = presentationStyle,
        sidebarSide = sidebarSide,
        artworkTabs = artworkTabs,
        onChangeStyle = onChangeStyle,
        onSelectPage = onSelectPage,
        onOpenViewer = onOpenViewer,
        onOpenArtist = onOpenArtist,
        onOpenSeries = onOpenSeries,
        onSelectRelated = onSelectRelated,
        onRetryRelated = onRetryRelated,
        onTagClick = onTagClick,
        onBookmark = onBookmark,
        onDownload = onDownload,
        onOpenComments = onOpenComments,
        onUpdateSettings = onUpdateSettings,
        onOpenFileWithProgram = onOpenFileWithProgram,
        onMessage = onMessage,
        onClose = onClose,
        pixivUseCases = pixivUseCases,
        spotlightContext = spotlightContext
    )
}
