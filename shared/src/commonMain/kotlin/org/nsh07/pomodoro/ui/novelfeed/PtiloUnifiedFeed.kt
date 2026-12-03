package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.LocalPtiloOpenArtist
import org.nsh07.pomodoro.ui.PtiloAdaptiveSocialFeed
import org.nsh07.pomodoro.ui.PtiloBookmarkStore
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.PtiloMuteStore
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.nsh07.pomodoro.ui.contextmenu.PtiloMenuSceneContext
import org.nsh07.pomodoro.ui.contextmenu.PtiloSceneContextMenuHost
import org.nsh07.pomodoro.ui.contextmenu.rememberPtiloContextMenuState
import org.nsh07.pomodoro.ui.PtiloDetailHighlightStore
import org.nsh07.pomodoro.ui.PtiloFeedProgressController
import org.nsh07.pomodoro.ui.PtiloIllustFeedLayout
import org.nsh07.pomodoro.ui.PtiloResumeProgressBanner
import org.nsh07.pomodoro.ui.PtiloSafeLazyVerticalStaggeredGrid
import org.nsh07.pomodoro.ui.PtiloScrollToTopEffect
import org.nsh07.pomodoro.ui.rememberPtiloSafeStaggeredGridState
import org.nsh07.pomodoro.ui.ViewportChangeEffect
import org.nsh07.pomodoro.ui.ptiloStepScroll
import org.nsh07.pomodoro.ui.rememberSocialImagePage
import org.nsh07.pomodoro.ui.PtiloIllustMasonryCard
import org.nsh07.pomodoro.ui.PtiloSocialIllustPost
import org.nsh07.pomodoro.ui.SOCIAL_MIN_WIDTH_MAX
import org.nsh07.pomodoro.ui.SOCIAL_MIN_WIDTH_MIN
import org.nsh07.pomodoro.ui.SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
import org.nsh07.pomodoro.ui.SOCIAL_MULTI_COLUMN_THRESHOLD_MIN
import org.nsh07.pomodoro.ui.rememberFilteredIllusts
import org.nsh07.pomodoro.ui.rememberFilteredNovelEntries
import org.nsh07.pomodoro.ui.resolveSocialGridCellMinWidth
import org.nsh07.pomodoro.ui.socialPostSpan
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

/**
 * 统一混排流元素：支持插画与小说在同一时间线或网格中异形共存。
 */
sealed interface PtiloUnifiedFeedItem {
    val stableKey: String

    data class IllustItem(val illust: IllustSummaryDto) : PtiloUnifiedFeedItem {
        override val stableKey: String = "illust:${illust.id}"
    }

    data class NovelItem(val entry: NovelFeedEntry) : PtiloUnifiedFeedItem {
        override val stableKey: String = "novel:${entry.novel.id}"
    }
}

/**
 * 将插画与小说按发布时间（若可用）或自然节奏穿插归并，避免一侧长列表把另一侧完全挤出首屏：
 * - 当两者均包含 ISO createDate 时优先按时间降序归并；
 * - 否则按「每 4 张插画穿插 1 篇小说」的稳定节奏融合，保持各自相对顺序并去重。
 */
fun mergeUnifiedFeed(
    illusts: List<IllustSummaryDto>,
    novels: List<NovelFeedEntry>
): List<PtiloUnifiedFeedItem> {
    if (illusts.isEmpty() && novels.isEmpty()) return emptyList()
    val distinctIllusts = illusts.distinctBy { it.id }
    val distinctNovels = novels.distinctBy { it.novel.id }
    if (distinctNovels.isEmpty()) return distinctIllusts.map { PtiloUnifiedFeedItem.IllustItem(it) }
    if (distinctIllusts.isEmpty()) return distinctNovels.map { PtiloUnifiedFeedItem.NovelItem(it) }

    val result = ArrayList<PtiloUnifiedFeedItem>(distinctIllusts.size + distinctNovels.size)
    var iIdx = 0
    var nIdx = 0
    while (iIdx < distinctIllusts.size || nIdx < distinctNovels.size) {
        val illustBatchEnd = (iIdx + 4).coerceAtMost(distinctIllusts.size)
        while (iIdx < illustBatchEnd) {
            result.add(PtiloUnifiedFeedItem.IllustItem(distinctIllusts[iIdx++]))
        }
        if (nIdx < distinctNovels.size) {
            result.add(PtiloUnifiedFeedItem.NovelItem(distinctNovels[nIdx++]))
        }
    }
    return result
}

/**
 * 统一流排版器：
 * - [PtiloMediaLens.PICTURES]：复用原版插画瀑布流 / 社交布局
 * - [PtiloMediaLens.NOVELS]：复用原版小说列表
 * - [PtiloMediaLens.ALL]：插画保持瀑布流竖卡，小说使用占满整行（FullLine）的横向异形书签卡穿插共存
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PtiloUnifiedFeedLayout(
    lens: PtiloMediaLens,
    illustItems: List<IllustSummaryDto>,
    novelSnapshot: FeedSnapshot<NovelFeedEntry>,
    settings: PtiloSettings,
    layoutMode: FeedLayoutMode,
    selectedIllustId: Long?,
    bottomPadding: Dp,
    minCardWidth: Dp,
    spacing: Dp,
    illustHasMore: Boolean = false,
    illustLoading: Boolean = false,
    autoLoadMore: Boolean = false,
    onLoadMoreIllusts: () -> Unit = {},
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onSearchTag: ((String) -> Unit)? = null,
    onOpenMarker: ((NovelFeedEntry) -> Unit)? = null,
    onRefreshNovels: () -> Unit = {},
    onRetryNovels: () -> Unit = {},
    onLoadMoreNovels: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onViewportChange: ((Int, Int) -> Unit)? = null,
    progressController: PtiloFeedProgressController? = null,
    initialViewport: Pair<Int, Int> = 0 to 0,
    muteContext: MuteFilterContext? = null
) {
    val filteredIllusts = rememberFilteredIllusts(illustItems, settings, muteContext)
    val filteredNovelItems = rememberFilteredNovelEntries(novelSnapshot.items, settings, muteContext)
    val filteredNovelSnapshot = remember(novelSnapshot, filteredNovelItems) {
        if (filteredNovelItems === novelSnapshot.items) novelSnapshot else novelSnapshot.copy(items = filteredNovelItems)
    }
    val motion = motionScheme
    when (lens) {
        PtiloMediaLens.PICTURES -> {
            PtiloIllustFeedLayout(
                items = filteredIllusts,
                settings = settings,
                layoutMode = layoutMode,
                selectedId = selectedIllustId,
                bottomPadding = bottomPadding,
                hasMore = illustHasMore,
                isLoading = illustLoading,
                minCardWidth = minCardWidth,
                spacing = spacing,
                autoLoadMore = autoLoadMore,
                onLoadMore = onLoadMoreIllusts,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                header = header,
                modifier = modifier,
                onViewportChange = onViewportChange,
                progressController = progressController,
                initialViewport = initialViewport
            )
        }
        PtiloMediaLens.NOVELS -> {
            PtiloNovelFeedList(
                snapshot = filteredNovelSnapshot,
                bottomPadding = bottomPadding,
                onRefresh = onRefreshNovels,
                onRetry = onRetryNovels,
                onLoadMore = onLoadMoreNovels,
                onOpenNovel = onOpenNovel,
                onOpenAuthor = onOpenAuthor,
                onSearchTag = onSearchTag,
                onOpenMarker = onOpenMarker,
                onViewportChange = onViewportChange,
                initialViewport = initialViewport
            )
        }
        PtiloMediaLens.ALL -> {
            val merged = remember(filteredIllusts, filteredNovelSnapshot.items) {
                mergeUnifiedFeed(filteredIllusts, filteredNovelSnapshot.items)
            }
            val anyHasMore = illustHasMore || novelSnapshot.nextCursor != null
            val anyLoading = illustLoading || novelSnapshot.loading
            val onLoadMoreBoth: () -> Unit = {
                if (illustHasMore && !illustLoading) onLoadMoreIllusts()
                if (novelSnapshot.nextCursor != null && !novelSnapshot.loading) onLoadMoreNovels()
            }
            val shouldAutoLoad = autoLoadMore && anyHasMore && !anyLoading && merged.isNotEmpty()
            val padding = PaddingValues(bottom = bottomPadding)
            val arrangement = Arrangement.spacedBy(spacing)
            val feedMenuState = rememberPtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_FEED_ILLUST)
            var activeMenuIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
            var lastPressOffsetInFeed by remember { mutableStateOf(Offset.Zero) }
            val clipboard = LocalClipboardManager.current
            val uriHandler = LocalUriHandler.current
            val openArtistFromLocal = LocalPtiloOpenArtist.current
            val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
            val keptIds by PtiloKeepStore.keptIds.collectAsState()
            val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
            val openIllustContextMenu: (IllustSummaryDto) -> Unit = { illust ->
                activeMenuIllust = illust
                feedMenuState.show(offset = lastPressOffsetInFeed)
            }

            val renderIllustCard: @Composable (IllustSummaryDto) -> Unit = { illust ->
                val selected = illust.id == selectedIllustId
                val open = {
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    onSelectIllust(illust)
                }
                val openPage = { index: Int ->
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    settings.rememberSocialImagePage(illust.id, index)
                    open()
                }
                val download = { onQuickDownload(illust) }
                val longClick: () -> Unit = { openIllustContextMenu(illust) }
                when (layoutMode) {
                    FeedLayoutMode.MASONRY -> PtiloIllustMasonryCard(illust, settings, selected, open, download, onLongClick = longClick, onSelectPage = openPage)
                    FeedLayoutMode.SOCIAL -> PtiloSocialIllustPost(illust, settings, selected, open, download, onSelectPage = openPage, onLongClick = longClick)
                }
            }
            val renderNovelCard: @Composable (NovelFeedEntry) -> Unit = { entry ->
                PtiloNovelCard(
                    entry = entry,
                    onOpen = {
                        if (entry.markerPage != null && onOpenMarker != null) onOpenMarker(entry)
                        else onOpenNovel(entry.novel)
                    },
                    onOpenAuthor = onOpenAuthor,
                    onSearchTag = onSearchTag,
                    settings = settings
                )
            }
            val endFooter: (@Composable () -> Unit)? = if (anyHasMore || anyLoading) {
                {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (illustHasMore) {
                            FilledTonalButton(
                                onClick = onLoadMoreIllusts,
                                enabled = !illustLoading,
                                shape = CircleShape
                            ) {
                                Text(if (illustLoading) "加载插画中…" else "加载更多插画")
                            }
                        }
                        if (novelSnapshot.nextCursor != null) {
                            FilledTonalButton(
                                onClick = onLoadMoreNovels,
                                enabled = !novelSnapshot.loading,
                                shape = CircleShape
                            ) {
                                Text(if (novelSnapshot.loading) "加载小说中…" else "加载更多小说")
                            }
                        }
                    }
                }
            } else null

            val effectiveViewportChange: ((Int, Int) -> Unit)? = if (progressController != null || onViewportChange != null) {
                { index, offset ->
                    val actualIndex = if (header != null) (index - 1).coerceAtLeast(0) else index
                    val illustIndex = when (val item = merged.getOrNull(actualIndex)) {
                        is PtiloUnifiedFeedItem.IllustItem -> illustItems.indexOfFirst { it.id == item.illust.id }.takeIf { it != -1 }
                        else -> null
                    } ?: actualIndex
                    progressController?.onViewportChanged(illustIndex, offset)
                    onViewportChange?.invoke(index, offset)
                }
            } else null

            val resolveScrollTarget: (Int, Float) -> Int = { targetIllustIndex, ratio ->
                if (targetIllustIndex == 0 && ratio == 0f) {
                    0
                } else {
                    val targetWorkId = illustItems.getOrNull(targetIllustIndex)?.id
                    val mergedIndex = if (targetWorkId != null) {
                        merged.indexOfFirst { (it as? PtiloUnifiedFeedItem.IllustItem)?.illust?.id == targetWorkId }
                    } else -1
                    (if (mergedIndex != -1) mergedIndex else targetIllustIndex) + (if (header != null) 1 else 0)
                }
            }

            Box(
                modifier = modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press) {
                                    event.changes.firstOrNull()?.let { change ->
                                        lastPressOffsetInFeed = change.position
                                    }
                                }
                            }
                        }
                    }
            ) {
            when {
                layoutMode == FeedLayoutMode.MASONRY -> {
                    val state = rememberPtiloSafeStaggeredGridState(initialViewport.first, initialViewport.second)
                    val hasHeader = header != null
                    LaunchedEffect(state, progressController, merged, illustItems, hasHeader) {
                        progressController?.bindScroller { index, offsetRatio ->
                            state.animateScrollToItem(resolveScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                        }
                    }
                    PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                    ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, effectiveViewportChange)
                    UnifiedAutoLoadEffect(state, shouldAutoLoad, onLoadMoreBoth) {
                        val info = state.layoutInfo ?: return@UnifiedAutoLoadEffect false
                        val last = info.visibleItemsInfo.maxOfOrNull { it.index }
                        last != null && last >= info.totalItemsCount - 6
                    }
                    PtiloSafeLazyVerticalStaggeredGrid(
                        minCellWidth = minCardWidth,
                        state = state,
                        contentPadding = padding,
                        horizontalSpacing = spacing,
                        verticalItemSpacing = spacing,
                        modifier = Modifier
                            .fillMaxSize()
                            .ptiloStepScroll(
                                enabled = settings.feedPresentation.masonrySwipeStepScroll,
                                thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp,
                                state = state
                            )
                    ) {
                        if (header != null) item(span = StaggeredGridItemSpan.FullLine) { header() }
                        items(
                            items = merged,
                            key = { it.stableKey },
                            span = { item ->
                                when (item) {
                                    is PtiloUnifiedFeedItem.NovelItem -> StaggeredGridItemSpan.FullLine
                                    is PtiloUnifiedFeedItem.IllustItem -> StaggeredGridItemSpan.SingleLane
                                }
                            }
                        ) { item ->
                            Box(
                                Modifier.animateItem(
                                    fadeInSpec = motion.fastEffectsSpec(),
                                    placementSpec = motion.defaultSpatialSpec(),
                                    fadeOutSpec = motion.fastEffectsSpec()
                                )
                            ) {
                                when (item) {
                                    is PtiloUnifiedFeedItem.IllustItem -> renderIllustCard(item.illust)
                                    is PtiloUnifiedFeedItem.NovelItem -> renderNovelCard(item.entry)
                                }
                            }
                        }
                        if (anyLoading && merged.isNotEmpty()) {
                            item(span = StaggeredGridItemSpan.FullLine) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        }
                        if (endFooter != null) item(span = StaggeredGridItemSpan.FullLine) { endFooter() }
                    }
                }
                settings.mergeSingleImagePosts -> PtiloAdaptiveSocialFeed(
                    items = merged,
                    illustOf = { (it as? PtiloUnifiedFeedItem.IllustItem)?.illust },
                    itemKey = { _, item -> item.stableKey },
                    settings = settings,
                    selectedId = selectedIllustId,
                    padding = padding,
                    spacing = spacing,
                    autoLoad = shouldAutoLoad,
                    onLoadMore = onLoadMoreBoth,
                    onSelectIllust = onSelectIllust,
                    onQuickDownload = onQuickDownload,
                    onLongClickIllust = openIllustContextMenu,
                    modifier = modifier,
                    header = header,
                    footer = endFooter,
                    onViewportChange = effectiveViewportChange,
                    progressController = progressController,
                    resolveItemIndex = { targetIllustIndex ->
                        val targetWorkId = illustItems.getOrNull(targetIllustIndex)?.id
                        val mergedIdx = if (targetWorkId != null) {
                            merged.indexOfFirst { (it as? PtiloUnifiedFeedItem.IllustItem)?.illust?.id == targetWorkId }
                        } else -1
                        if (mergedIdx != -1) mergedIdx else targetIllustIndex
                    }
                ) { item ->
                    when (item) {
                        is PtiloUnifiedFeedItem.IllustItem -> renderIllustCard(item.illust)
                        is PtiloUnifiedFeedItem.NovelItem -> renderNovelCard(item.entry)
                    }
                }
                settings.socialPostColumnMode == SocialPostColumnMode.DOUBLE -> {
                    val socialMinWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX).dp
                    val multiColumnThreshold = settings.socialMultiColumnThresholdDp.coerceIn(
                        SOCIAL_MULTI_COLUMN_THRESHOLD_MIN,
                        SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
                    ).dp
                    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                        val columns = if (maxWidth >= multiColumnThreshold) {
                            GridCells.Adaptive(minSize = resolveSocialGridCellMinWidth(maxWidth, spacing, socialMinWidth))
                        } else {
                            GridCells.Fixed(2)
                        }
                        val state = rememberLazyGridState(initialViewport.first, initialViewport.second)
                        val hasHeader = header != null
                        LaunchedEffect(state, progressController, merged, illustItems, hasHeader) {
                            progressController?.bindScroller { index, offsetRatio ->
                                state.animateScrollToItem(resolveScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                            }
                        }
                        PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                        ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, effectiveViewportChange)
                        UnifiedAutoLoadEffect(state, shouldAutoLoad, onLoadMoreBoth) {
                            val last = state.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index }
                            last != null && last >= state.layoutInfo.totalItemsCount - 6
                        }
                        LazyVerticalGrid(
                            state = state,
                            columns = columns,
                            contentPadding = padding,
                            horizontalArrangement = arrangement,
                            verticalArrangement = arrangement,
                            modifier = Modifier
                                .fillMaxSize()
                                .ptiloStepScroll(
                                    enabled = settings.feedPresentation.socialSwipeStepScroll,
                                    thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp,
                                    state = state
                                )
                        ) {
                            if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
                            items(
                                items = merged,
                                key = { it.stableKey },
                                span = { item ->
                                    when (item) {
                                        is PtiloUnifiedFeedItem.NovelItem -> GridItemSpan(maxLineSpan)
                                        is PtiloUnifiedFeedItem.IllustItem -> GridItemSpan(socialPostSpan(item.illust, maxLineSpan))
                                    }
                                }
                            ) { item ->
                                when (item) {
                                    is PtiloUnifiedFeedItem.IllustItem -> renderIllustCard(item.illust)
                                    is PtiloUnifiedFeedItem.NovelItem -> renderNovelCard(item.entry)
                                }
                            }
                            if (endFooter != null) item(span = { GridItemSpan(maxLineSpan) }) { endFooter() }
                        }
                    }
                }
                else -> {
                    val state = rememberLazyListState(initialViewport.first, initialViewport.second)
                    val hasHeader = header != null
                    LaunchedEffect(state, progressController, merged, illustItems, hasHeader) {
                        progressController?.bindScroller { index, offsetRatio ->
                            state.animateScrollToItem(resolveScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                        }
                    }
                    PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                    ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, effectiveViewportChange)
                    UnifiedAutoLoadEffect(state, shouldAutoLoad, onLoadMoreBoth) {
                        val last = state.layoutInfo.visibleItemsInfo.maxOfOrNull { it.index }
                        last != null && last >= state.layoutInfo.totalItemsCount - 6
                    }
                    LazyColumn(
                        state = state,
                        contentPadding = padding,
                        verticalArrangement = arrangement,
                        modifier = modifier
                            .fillMaxSize()
                            .ptiloStepScroll(
                                enabled = settings.feedPresentation.socialSwipeStepScroll,
                                thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp,
                                state = state
                            )
                    ) {
                        if (header != null) item { header() }
                        items(merged, key = { it.stableKey }) { item ->
                            when (item) {
                                is PtiloUnifiedFeedItem.IllustItem -> renderIllustCard(item.illust)
                                is PtiloUnifiedFeedItem.NovelItem -> renderNovelCard(item.entry)
                            }
                        }
                        if (endFooter != null) item { endFooter() }
                    }
                }
            }

            if (progressController != null) {
                PtiloResumeProgressBanner(
                    controller = progressController,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                )
            }

            val targetIllust = activeMenuIllust
            val feedSceneContext = targetIllust?.let { item ->
                val pixivUrl = "https://www.pixiv.net/artworks/${item.id}"
                val isBookmarked = bookmarkOverrides[item.id] ?: item.isBookmarked
                val isKept = item.id in keptIds
                val isWatchLater = watchLaterItems.any { it.id == item.id }
                val isMuted = PtiloMuteStore.isWorkMuted(item.id)
                PtiloMenuSceneContext.FeedIllust(
                    illust = item,
                    bookmarked = isBookmarked,
                    isKept = isKept,
                    isWatchLater = isWatchLater,
                    isMuted = isMuted,
                    onOpenDetail = {
                        PtiloDetailHighlightStore.markDetailEntered(item.id)
                        onSelectIllust(item)
                    },
                    onToggleBookmark = { PtiloBookmarkStore.toggle(item) },
                    onToggleKeep = { PtiloKeepStore.toggle(item) },
                    onToggleWatchLater = { PtiloWatchLaterStore.toggle(item) },
                    onDownload = { onQuickDownload(item) },
                    onOpenArtist = if (item.authorId != 0L && (onOpenAuthor != null || openArtistFromLocal != null)) {
                        { (onOpenAuthor ?: openArtistFromLocal)?.invoke(item.authorId, item.authorName) }
                    } else null,
                    onToggleMuteWork = {
                        if (isMuted) PtiloMuteStore.unmuteWork(item.id)
                        else PtiloMuteStore.muteWork(item.id, item.title)
                    },
                    onCopyLink = { clipboard.setText(AnnotatedString(pixivUrl)) },
                    onOpenInBrowser = { runCatching { uriHandler.openUri(pixivUrl) } }
                )
            }
            PtiloSceneContextMenuHost(
                state = feedMenuState,
                context = feedSceneContext,
                onDismissRequest = {
                    feedMenuState.dismiss()
                    activeMenuIllust = null
                }
            )
        }
    }
}
}

@Composable
private fun UnifiedAutoLoadEffect(
    state: Any,
    enabled: Boolean,
    onLoadMore: () -> Unit,
    isNearEnd: () -> Boolean
) {
    val loadMore by rememberUpdatedState(onLoadMore)
    val nearEnd by rememberUpdatedState(isNearEnd)
    if (enabled) {
        LaunchedEffect(state) {
            snapshotFlow { nearEnd() }.collect { if (it) loadMore() }
        }
    }
}
