package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.contextmenu.PtiloContextMenuItem
import org.nsh07.pomodoro.ui.contextmenu.PtiloMenuSceneContext
import org.nsh07.pomodoro.ui.contextmenu.PtiloSceneContextMenuHost
import org.nsh07.pomodoro.ui.contextmenu.rememberPtiloContextMenuState
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

/**
 * 方案 B · B4 统一作品流入口：
 * 直接消费 [PtiloArtworkItem]，以 `MediaKey.toCanonicalString()` 作为稳定列表 Key，
 * 复用到 Ptilo 共享的瀑布流 / 社交动态流与上下文菜单引擎。
 */
@Composable
internal fun PtiloArtworkFeedLayout(
    items: List<PtiloArtworkItem>,
    settings: PtiloSettings,
    layoutMode: FeedLayoutMode,
    selectedKey: MediaKey?,
    bottomPadding: Dp,
    hasMore: Boolean = false,
    isLoading: Boolean = false,
    minCardWidth: Dp,
    spacing: Dp,
    autoLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onSelectArtwork: (PtiloArtworkItem) -> Unit,
    onQuickDownload: (PtiloArtworkItem) -> Unit,
    modifier: Modifier = Modifier,
    multiSelectMode: Boolean = false,
    selectedKeys: Set<MediaKey> = emptySet(),
    onLongClickArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    loadMoreLabel: String = "加载更多作品",
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    onViewportChange: ((Int, Int) -> Unit)? = null,
    progressController: PtiloFeedProgressController? = null,
    initialViewport: Pair<Int, Int> = 0 to 0,
    muteContext: MuteFilterContext? = null
) {
    val projected = remember(items) { items.map { it.toIllustSummaryDto() } }
    LaunchedEffect(items) {
        org.nsh07.pomodoro.ui.source.PtiloLocalSourceBookmarkStore.rememberActiveItems(items)
    }
    val itemByProjectedId = remember(items, projected) {
        projected.zip(items).associate { (dto, artwork) -> dto.id to artwork }
    }
    val selectedProjectedId = remember(selectedKey, items, projected) {
        if (selectedKey == null) null
        else {
            val idx = items.indexOfFirst { it.key == selectedKey }
            if (idx >= 0) projected.getOrNull(idx)?.id else selectedKey.pixivIdOrNull()
        }
    }
    val selectedProjectedIds = remember(selectedKeys, items, projected) {
        if (selectedKeys.isEmpty()) emptySet()
        else items.indices.mapNotNull { i -> if (items[i].key in selectedKeys) projected[i].id else null }.toSet()
    }
    PtiloIllustFeedLayout(
        items = projected,
        settings = settings,
        layoutMode = layoutMode,
        selectedId = selectedProjectedId,
        bottomPadding = bottomPadding,
        hasMore = hasMore,
        isLoading = isLoading,
        minCardWidth = minCardWidth,
        spacing = spacing,
        autoLoadMore = autoLoadMore,
        onLoadMore = onLoadMore,
        onSelectIllust = { dto -> itemByProjectedId[dto.id]?.let(onSelectArtwork) },
        onQuickDownload = { dto -> itemByProjectedId[dto.id]?.let(onQuickDownload) },
        modifier = modifier,
        multiSelectMode = multiSelectMode,
        selectedIds = selectedProjectedIds,
        onLongClickIllust = onLongClickArtwork?.let { handler ->
            { dto -> itemByProjectedId[dto.id]?.let(handler) }
        },
        itemKey = { _, dto -> itemByProjectedId[dto.id]?.canonicalKey ?: dto.id },
        loadMoreLabel = loadMoreLabel,
        header = header,
        footer = footer,
        onViewportChange = onViewportChange,
        progressController = progressController,
        initialViewport = initialViewport,
        muteContext = muteContext
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PtiloIllustFeedLayout(
    items: List<IllustSummaryDto>,
    settings: PtiloSettings,
    layoutMode: FeedLayoutMode,
    selectedId: Long?,
    bottomPadding: Dp,
    hasMore: Boolean = false,
    isLoading: Boolean = false,
    minCardWidth: Dp,
    spacing: Dp,
    autoLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier,
    multiSelectMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onLongClickIllust: ((IllustSummaryDto) -> Unit)? = null,
    extraContextMenuItems: ((IllustSummaryDto) -> List<PtiloContextMenuItem>)? = null,
    itemKey: (Int, IllustSummaryDto) -> Any = { _, illust -> illust.id },
    loadMoreLabel: String = "加载更多作品",
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    itemContent: @Composable (IllustSummaryDto, @Composable () -> Unit) -> Unit = { _, card -> card() },
    onViewportChange: ((Int, Int) -> Unit)? = null,
    progressController: PtiloFeedProgressController? = null,
    initialViewport: Pair<Int, Int> = 0 to 0,
    muteContext: MuteFilterContext? = null
) {
    val filteredItems = rememberFilteredIllusts(items, settings, muteContext)
    val menuScope = rememberCoroutineScope()
    val feedMenuState = rememberPtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_FEED_ILLUST)
    var activeMenuIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var lastPressOffsetInFeed by remember { mutableStateOf(Offset.Zero) }
    var feedRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val cardBoundsInFeed = remember { mutableMapOf<Long, IntRect>() }
    var localScrollToTop by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scrollToTopDispatcher = LocalScrollToTopDispatcher.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val openArtistFromLocal = LocalPtiloOpenArtist.current
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val keptIds by PtiloKeepStore.keptIds.collectAsState()
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val trackCardBounds: (Long, LayoutCoordinates) -> Unit = { illustId, coords ->
        val root = feedRootCoords
        if (root != null && root.isAttached && coords.isAttached) {
            val rect = root.localBoundingBoxOf(coords, clipBounds = false)
            cardBoundsInFeed[illustId] = IntRect(
                left = rect.left.roundToInt(),
                top = rect.top.roundToInt(),
                right = rect.right.roundToInt(),
                bottom = rect.bottom.roundToInt()
            )
        }
    }
    val trackedItemContent: @Composable (IllustSummaryDto, @Composable () -> Unit) -> Unit = { illust, content ->
        Box(
            modifier = Modifier.onGloballyPositioned { coords ->
                trackCardBounds(illust.id, coords)
            }
        ) {
            itemContent(illust, content)
        }
    }
    val openIllustContextMenu: (IllustSummaryDto) -> Unit = { illust ->
        if (multiSelectMode && onLongClickIllust != null) {
            onLongClickIllust(illust)
        } else {
            activeMenuIllust = illust
            feedMenuState.show(
                offset = lastPressOffsetInFeed,
                avoidRect = cardBoundsInFeed[illust.id]
            )
        }
    }
    val card: @Composable (IllustSummaryDto) -> Unit = { illust ->
        val isHighlighted = progressController?.highlightWorkId == illust.id
        HighlightPulseCardContainer(isHighlighted = isHighlighted) {
            trackedItemContent(illust) {
                val selected = if (multiSelectMode) illust.id in selectedIds else illust.id == selectedId
                val open = {
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    onSelectIllust(illust)
                }
                val openPage = { index: Int ->
                    PtiloDetailHighlightStore.markDetailEntered(illust.id)
                    if (!multiSelectMode) settings.rememberSocialImagePage(illust.id, index)
                    open()
                }
                val download = { onQuickDownload(illust) }
                val longClick: () -> Unit = { openIllustContextMenu(illust) }
                when (layoutMode) {
                    FeedLayoutMode.MASONRY -> PtiloIllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = selected,
                        multiSelectMode = multiSelectMode,
                        onClick = open,
                        onLongClick = longClick,
                        onDownload = download,
                        onSelectPage = openPage
                    )
                    FeedLayoutMode.SOCIAL -> PtiloSocialIllustPost(
                        illust = illust,
                        settings = settings,
                        selected = selected,
                        onClick = open,
                        onDownload = download,
                        onSelectPage = openPage,
                        onLongClick = longClick
                    )
                }
            }
        }
    }
    val endContent = footer ?: if (hasMore) {
        @Composable {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                    Text(if (isLoading) "正在加载更多..." else loadMoreLabel)
                }
            }
        }
    } else null
    val shouldAutoLoad = autoLoadMore && hasMore && !isLoading && filteredItems.isNotEmpty()
    val padding = PaddingValues(bottom = bottomPadding)
    val arrangement = Arrangement.spacedBy(spacing)
    // 统一列表增删/筛选补位动效：新增淡入、移除淡出、其余条目按默认空间规格滑到新位置。
    val placementSpec: FiniteAnimationSpec<IntOffset> = motionScheme.defaultSpatialSpec()
    val itemFadeSpec: FiniteAnimationSpec<Float> = motionScheme.fastEffectsSpec()

    val effectiveViewportChange: ((Int, Int) -> Unit)? = if (progressController != null || onViewportChange != null) {
        { index, offset ->
            val actualIndex = if (header != null) (index - 1).coerceAtLeast(0) else index
            progressController?.onViewportChanged(actualIndex, offset)
            onViewportChange?.invoke(index, offset)
        }
    } else null

    val resolveScrollTarget: (Int, Float) -> Int = { targetIndex, ratio ->
        if (targetIndex == 0 && ratio == 0f) {
            0
        } else {
            targetIndex + (if (header != null) 1 else 0)
        }
    }

    val hasHeader = header != null
    val safeItemKeys = androidx.compose.runtime.remember(filteredItems, itemKey) {
        org.ptilo.core.domain.buildUniqueLazyKeys(filteredItems.indices.toList()) { idx -> itemKey(idx, filteredItems[idx]) }
    }
    val safeItemKey: (Int, IllustSummaryDto) -> Any = { idx, illust ->
        safeItemKeys.getOrElse(idx) { "${itemKey(idx, illust)}#$idx" }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { feedRootCoords = it }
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
                LaunchedEffect(state, progressController, hasHeader) {
                    localScrollToTop = { menuScope.launch { state.animateScrollToItem(0) } }
                    progressController?.bindScroller { index, offsetRatio ->
                        state.animateScrollToItem(resolveScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                    }
                }
                PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, effectiveViewportChange)
                FeedLoadMoreEffect(state, shouldAutoLoad, onLoadMore) {
                    state.layoutInfo?.let { info ->
                        isNearFeedEnd(info.totalItemsCount, info.visibleItemsInfo.maxOfOrNull { it.index })
                    } ?: false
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
                    itemsIndexed(filteredItems, key = safeItemKey) { _, illust ->
                        Box(Modifier.animateItem(fadeInSpec = itemFadeSpec, placementSpec = placementSpec, fadeOutSpec = itemFadeSpec)) {
                            card(illust)
                        }
                    }
                    if (endContent != null) item(span = StaggeredGridItemSpan.FullLine) { endContent() }
                }
            }
            settings.mergeSingleImagePosts -> PtiloAdaptiveSocialFeed(
                items = filteredItems,
                illustOf = { it },
                itemKey = safeItemKey,
                settings = settings,
                selectedId = selectedId,
                padding = padding,
                spacing = spacing,
                autoLoad = shouldAutoLoad,
                onLoadMore = onLoadMore,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onLongClickIllust = openIllustContextMenu,
                modifier = Modifier.fillMaxSize(),
                header = header,
                footer = endContent,
                itemContent = trackedItemContent,
                onViewportChange = effectiveViewportChange,
                progressController = progressController,
                renderPost = card
            )
            settings.socialPostColumnMode == SocialPostColumnMode.DOUBLE -> {
                val socialMinWidth = settings.socialFeedMinWidthDp.coerceIn(SOCIAL_MIN_WIDTH_MIN, SOCIAL_MIN_WIDTH_MAX).dp
                val multiColumnThreshold = settings.socialMultiColumnThresholdDp.coerceIn(
                    SOCIAL_MULTI_COLUMN_THRESHOLD_MIN,
                    SOCIAL_MULTI_COLUMN_THRESHOLD_MAX
                ).dp
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = if (maxWidth >= multiColumnThreshold) {
                        GridCells.Adaptive(minSize = resolveSocialGridCellMinWidth(maxWidth, spacing, socialMinWidth))
                    } else {
                        GridCells.Fixed(2)
                    }
                    val state = rememberLazyGridState(initialViewport.first, initialViewport.second)
                    LaunchedEffect(state, progressController, hasHeader) {
                        localScrollToTop = { menuScope.launch { state.animateScrollToItem(0) } }
                        progressController?.bindScroller { index, offsetRatio ->
                            state.animateScrollToItem(resolveScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                        }
                    }
                    PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                    ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, effectiveViewportChange)
                    FeedLoadMoreEffect(state, shouldAutoLoad, onLoadMore) {
                        with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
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
                        itemsIndexed(filteredItems, key = safeItemKey, span = { _, illust ->
                            GridItemSpan(socialPostSpan(illust, maxLineSpan))
                        }) { _, illust ->
                            Box(Modifier.animateItem(fadeInSpec = itemFadeSpec, placementSpec = placementSpec, fadeOutSpec = itemFadeSpec)) {
                                card(illust)
                            }
                        }
                        if (endContent != null) item(span = { GridItemSpan(maxLineSpan) }) { endContent() }
                    }
                }
            }
            else -> {
                val state = rememberLazyListState(initialViewport.first, initialViewport.second)
                LaunchedEffect(state, progressController, hasHeader) {
                    localScrollToTop = { menuScope.launch { state.animateScrollToItem(0) } }
                    progressController?.bindScroller { index, offsetRatio ->
                        state.animateScrollToItem(resolveScrollTarget(index, offsetRatio), (offsetRatio * 500).toInt())
                    }
                }
                PtiloScrollToTopEffect { state.animateScrollToItem(0) }
                ViewportChangeEffect({ state.firstVisibleItemIndex }, { state.firstVisibleItemScrollOffset }, effectiveViewportChange)
                FeedLoadMoreEffect(state, shouldAutoLoad, onLoadMore) {
                    with(state.layoutInfo) { isNearFeedEnd(totalItemsCount, visibleItemsInfo.maxOfOrNull { it.index }) }
                }
                LazyColumn(
                    state = state,
                    contentPadding = padding,
                    verticalArrangement = arrangement,
                    modifier = Modifier
                        .fillMaxSize()
                        .ptiloStepScroll(
                            enabled = settings.feedPresentation.socialSwipeStepScroll,
                            thresholdDp = settings.feedPresentation.feedSwipeStepThresholdDp,
                            state = state
                        )
                ) {
                    if (header != null) item { header() }
                    itemsIndexed(filteredItems, key = safeItemKey) { _, illust ->
                        Box(Modifier.animateItem(fadeInSpec = itemFadeSpec, placementSpec = placementSpec, fadeOutSpec = itemFadeSpec)) {
                            card(illust)
                        }
                    }
                    if (endContent != null) item { endContent() }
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
            val scrollToTop: (() -> Unit)? = localScrollToTop ?: scrollToTopDispatcher?.let { d -> { d.trigger() } }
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
                onOpenArtist = if (item.authorId != 0L && openArtistFromLocal != null) {
                    { openArtistFromLocal(item.authorId, item.authorName) }
                } else null,
                onScrollToTop = scrollToTop,
                onEnterMultiSelect = onLongClickIllust?.let { handler -> { handler(item) } },
                onToggleMuteWork = {
                    if (isMuted) PtiloMuteStore.unmuteWork(item.id)
                    else PtiloMuteStore.muteWork(item.id, item.title)
                },
                onCopyLink = { clipboard.setText(AnnotatedString(pixivUrl)) },
                onOpenInBrowser = { runCatching { uriHandler.openUri(pixivUrl) } },
                extraItems = extraContextMenuItems?.invoke(item).orEmpty()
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

@Composable
private fun HighlightPulseCardContainer(
    isHighlighted: Boolean,
    content: @Composable () -> Unit
) {
    if (!isHighlighted) {
        content()
        return
    }

    val transition = rememberInfiniteTransition(label = "highlight_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )
    val scale by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(
                width = 2.5.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = alpha),
                shape = MaterialTheme.shapes.medium
            )
            .padding(2.dp)
    ) {
        content()
    }
}

internal fun isNearFeedEnd(total: Int, lastVisible: Int?): Boolean =
    lastVisible != null && lastVisible >= total - 6

@Composable
internal fun FeedLoadMoreEffect(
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
