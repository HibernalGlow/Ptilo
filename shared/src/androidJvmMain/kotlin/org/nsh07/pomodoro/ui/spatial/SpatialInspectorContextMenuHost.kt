package org.nsh07.pomodoro.ui.spatial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import org.nsh07.pomodoro.ui.LocalPtiloOpenArtist
import org.nsh07.pomodoro.ui.PtiloBookmarkStore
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

/** 详情页内「画师更多作品 / 相关推荐」卡片的长按/右键上下文菜单宿主。 */
@Composable
internal fun SpatialRelatedWorkContextMenuHost(
    state: PtiloContextMenuState,
    work: IllustSummaryDto?,
    onSelectWork: (IllustSummaryDto) -> Unit,
    onMessage: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val item = work ?: return
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val openArtistFromLocal = LocalPtiloOpenArtist.current
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val keptIds by PtiloKeepStore.keptIds.collectAsState()
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isBookmarked = bookmarkOverrides[item.id] ?: item.isBookmarked
    val isKept = item.id in keptIds
    val isWatchLater = watchLaterItems.any { it.id == item.id }
    val isMuted = PtiloMuteStore.isWorkMuted(item.id)
    val pixivUrl = "https://www.pixiv.net/artworks/${item.id}"
    PtiloSceneContextMenuHost(
        state = state,
        context = PtiloMenuSceneContext.FeedIllust(
            illust = item,
            bookmarked = isBookmarked,
            isKept = isKept,
            isWatchLater = isWatchLater,
            isMuted = isMuted,
            onOpenDetail = { onSelectWork(item) },
            onToggleBookmark = { PtiloBookmarkStore.toggle(item, onMessage = onMessage) },
            onToggleKeep = {
                val kept = PtiloKeepStore.toggle(item)
                onMessage(if (kept) "已加入本地留存" else "已移出本地留存")
            },
            onToggleWatchLater = {
                PtiloWatchLaterStore.toggle(item)
                onMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
            },
            onDownload = { onSelectWork(item) },
            onOpenArtist = if (item.authorId != 0L && openArtistFromLocal != null) {
                { openArtistFromLocal(item.authorId, item.authorName) }
            } else null,
            onToggleMuteWork = {
                if (isMuted) {
                    PtiloMuteStore.unmuteWork(item.id)
                    onMessage("已解除屏蔽")
                } else {
                    PtiloMuteStore.muteWork(item.id, item.title)
                    onMessage("已屏蔽该作品")
                }
            },
            onCopyLink = {
                clipboard.setText(AnnotatedString(pixivUrl))
                onMessage("已复制作品链接")
            },
            onOpenInBrowser = { runCatching { uriHandler.openUri(pixivUrl) } }
        ),
        onDismissRequest = onDismiss
    )
}
