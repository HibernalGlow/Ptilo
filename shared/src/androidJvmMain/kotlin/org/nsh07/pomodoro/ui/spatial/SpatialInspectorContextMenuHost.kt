package org.nsh07.pomodoro.ui.spatial

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.PtiloMuteStore
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.nsh07.pomodoro.ui.contextmenu.PtiloContextMenuState
import org.nsh07.pomodoro.ui.contextmenu.PtiloMenuSceneContext
import org.nsh07.pomodoro.ui.contextmenu.PtiloSceneContextMenuHost
import org.ptilo.core.contracts.IllustSummaryDto

/** 空间详情页的右键/长按上下文菜单宿主（从 SpatialAdaptiveInspector 拆出以保持单文件职责清晰）。 */
@Composable
internal fun SpatialInspectorContextMenuHost(
    state: PtiloContextMenuState,
    illust: IllustSummaryDto,
    activePageIndex: Int,
    urls: List<String>,
    bookmarked: Boolean,
    isKept: Boolean,
    isWatchLater: Boolean,
    resolvedSeries: Pair<Long, String>?,
    onOpenViewer: (List<String>, Int) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onScrollToTop: () -> Unit,
    onRestoreLayout: () -> Unit,
    onMessage: (String?) -> Unit,
    onClose: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val pixivUrl = "https://www.pixiv.net/artworks/${illust.id}"
    val isMuted = PtiloMuteStore.isWorkMuted(illust.id)
    PtiloSceneContextMenuHost(
        state = state,
        context = PtiloMenuSceneContext.ArtworkDetail(
            illust = illust,
            activePageIndex = activePageIndex,
            pageCount = urls.size,
            bookmarked = bookmarked,
            isKept = isKept,
            isWatchLater = isWatchLater,
            isMuted = isMuted,
            onOpenViewer = { onOpenViewer(urls, activePageIndex) },
            onToggleBookmark = onBookmark,
            onToggleKeep = {
                val kept = PtiloKeepStore.toggle(illust)
                onMessage(if (kept) "已加入本地留存" else "已移出本地留存")
            },
            onToggleWatchLater = {
                PtiloWatchLaterStore.toggle(illust)
                onMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
            },
            onDownload = onDownload,
            onOpenArtist = onOpenArtist,
            onOpenComments = { onOpenComments(null) },
            onOpenSeries = resolvedSeries?.let { (sid, title) -> { onOpenSeries(sid, title) } },
            onScrollToTop = onScrollToTop,
            onRestoreLayout = onRestoreLayout,
            onCopyLink = {
                clipboard.setText(AnnotatedString(pixivUrl))
                onMessage("已复制作品链接")
            },
            onOpenInBrowser = { runCatching { uriHandler.openUri(pixivUrl) } },
            onToggleMuteWork = {
                if (isMuted) {
                    PtiloMuteStore.unmuteWork(illust.id)
                    onMessage("已解除屏蔽")
                } else {
                    PtiloMuteStore.muteWork(illust.id, illust.title)
                    onMessage("已屏蔽该作品")
                }
            },
            onCloseDetail = onClose
        )
    )
}
