package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back

@Composable
private fun CommentRowItem(
    comment: IllustCommentDto,
    settings: PtiloSettings
) {
    val openCommentUser = LocalPtiloOpenArtist.current
    Surface(
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            PtiloAuthorAvatar(
                avatarUrl = comment.userAvatarUrl,
                authorName = comment.userName,
                settings = settings,
                size = 28.dp,
                modifier = Modifier
                    .clip(CircleShape)
                    .then(
                        if (comment.userId > 0L && openCommentUser != null) {
                            Modifier.clickable { openCommentUser(comment.userId, comment.userName) }
                        } else Modifier
                    )
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = comment.userName,
                    style = typography.labelLarge,
                    color = colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = comment.comment.ifBlank { "无文字内容" },
                    style = typography.bodyMedium,
                    color = colorScheme.onSurface
                )
            }
        }
    }
}

/** Only the detail body is replaced; the Return action stays in the fixed inspector header. */
@Composable
internal fun InspectorFullComments(
    comments: List<IllustCommentDto>,
    status: InspectorLoadStatus,
    initialCommentId: Long?,
    onRetry: () -> Unit,
    commentDraft: String,
    postingComment: Boolean,
    settings: PtiloSettings,
    onDraftChange: (String) -> Unit,
    onSendComment: () -> Unit,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().imePadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (comments.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (status) {
                    InspectorLoadStatus.Loading -> Text("正在加载评论…", style = typography.bodyMedium)
                    InspectorLoadStatus.Ready -> Text("暂无评论", style = typography.bodyMedium)
                    InspectorLoadStatus.Failed -> TextButton(onClick = onRetry) { Text("评论未加载 · 重试") }
                }
            }
        } else {
            val initialIndex = comments.indexOfFirst { it.id == initialCommentId }.coerceAtLeast(0)
            LazyColumn(
                state = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(comments, key = { it.id }) { comment ->
                    CommentRowItem(comment, settings)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onBack,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.arrow_back),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("返回", maxLines = 1)
            }
            OutlinedTextField(
                value = commentDraft,
                onValueChange = onDraftChange,
                placeholder = { Text("发表评论…", style = typography.bodyMedium) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onSendComment,
                enabled = !postingComment && commentDraft.isNotBlank(),
                shape = CircleShape
            ) { Text("发送") }
        }
    }
}

/**
 * 方案 C 可上下拖拽药丸分割线：拖拽时实时调整上区高度，轻点重置为算法默认比例。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorSplitDragHandle(
    onDragDeltaDp: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    var dragging by remember { mutableStateOf(false) }
    val pillWidth by animateDpAsState(
        targetValue = if (dragging) 68.dp else 44.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "split_handle_width"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onVerticalDrag = { _, dragAmount ->
                        onDragDeltaDp(dragAmount / density)
                    }
                )
            }
            .clickable(onClick = onReset),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (dragging) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
            modifier = Modifier.width(pillWidth).height(4.dp)
        ) {}
    }
}

/**
 * 侧栏按实际剩余高度展示推荐，窗口极矮或大字号时才需要纵向滚动。
 */
@Composable
internal fun ScrollableSidebarInspectorContent(
    activeIllust: IllustSummaryDto,
    availableWidthDp: Float,
    availableHeightDp: Float,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    detailTags: List<WorkTagDto>,
    relatedItems: List<IllustSummaryDto>,
    comments: List<IllustCommentDto>,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    userTopHeightRatio: Float?,
    onChangeTopHeightRatio: (Float?) -> Unit,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onTagClick: (String) -> Unit,
    onDownload: () -> Unit,
    onBookmark: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    commentsStatus: InspectorLoadStatus = InspectorLoadStatus.Ready,
    relatedStatus: InspectorLoadStatus = InspectorLoadStatus.Ready,
    onRetryRelated: () -> Unit = {},
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit,
    spotlightState: DetailMediaSpotlightState? = null
) {
    val imageRatio = if (activeIllust.width > 0 && activeIllust.height > 0) {
        activeIllust.width.toFloat() / activeIllust.height.toFloat()
    } else {
        0.85f
    }
    val innerW = (availableWidthDp - 20f).coerceAtLeast(300f)
    val innerH = availableHeightDp - 18f
    val effectivePageCount = maxOf(activeIllust.pageCount, pageUrls.size)
    val hasTags = detailTags.isNotEmpty() || activeIllust.tagDetails.isNotEmpty() || activeIllust.tags.isNotEmpty()

    val solver = remember(
        innerW,
        innerH,
        imageRatio,
        effectivePageCount,
        hasTags,
        relatedItems.isNotEmpty(),
        userTopHeightRatio
    ) {
        solveZeroScrollSidebarLayout(
            availableWidthDp = innerW,
            availableHeightDp = innerH,
            imageAspectRatio = imageRatio,
            pageCount = effectivePageCount,
            hasTags = hasTags,
            hasRelated = relatedItems.isNotEmpty(),
            userTopHeightRatio = userTopHeightRatio
        )
    }

    val spotlightProgress = spotlightState?.let { animateSpotlightProgress(it) } ?: 0f
    val isSpotlightExpanded = spotlightProgress > 0.25f
    val mediaHoverModifier = if (spotlightState != null) {
        Modifier.detailSpotlightHoverTarget(spotlightState)
    } else Modifier
    val hPadDp = lerpFloat(10f, 3f, spotlightProgress)
    val vPadDp = lerpFloat(9f, 3f, spotlightProgress)
    val activeInnerW = (availableWidthDp - hPadDp * 2f).coerceAtLeast(300f)
    val activeInnerH = (availableHeightDp - vPadDp * 2f).coerceAtLeast(240f)

    val tagHeight = if (hasTags) 58f else 0f
    // 14dp handle, 48dp comments and the gaps between rows are reserved before sizing thumbnails.
    val relatedHeight = when (solver.topology) {
        SidebarTopology.DUAL_RAIL -> innerH - solver.mediaSlotHeightDp - 8f
        SidebarTopology.L_SPLIT_TOP -> innerH - solver.mediaSlotHeightDp - tagHeight - 14f - 48f - 14f
        else -> innerH - solver.mediaSlotHeightDp - tagHeight - 14f - 48f - 21f - 106f
    }.dp

    val body = Modifier.fillMaxSize().verticalScroll(rememberScrollState(), enabled = spotlightProgress < 0.08f)
        .padding(horizontal = hPadDp.dp, vertical = vPadDp.dp)
    when (solver.topology) {
        SidebarTopology.L_SPLIT_TOP -> {
            val bottomMetrics = computeDetailSpotlightMetrics(
                containerWidthDp = activeInnerW,
                containerHeightDp = activeInnerH,
                imageAspectRatio = imageRatio,
                normalMediaSizeDp = solver.mediaSlotHeightDp,
                edge = DetailSpotlightEdge.BOTTOM,
                gapDp = 6f
            )
            val animMediaW = lerpFloat(solver.mediaSlotWidthDp, activeInnerW, spotlightProgress).dp
            val animMediaH = lerpFloat(solver.mediaSlotHeightDp, bottomMetrics.expandedMediaSizeDp, spotlightProgress).dp
            val sideGap = lerpFloat(8f, 0f, spotlightProgress).dp
            val sideMetaW = (activeInnerW - animMediaW.value - sideGap.value).coerceAtLeast(0f).dp
            val belowToolbar = LocalDetailSpotlightToolbarBar.current
            val barReserveDp = if (belowToolbar != null) 46f else 6f
            val lowerPeekH = (activeInnerH - animMediaH.value - barReserveDp).coerceAtLeast(bottomMetrics.edgePeekDp).dp

            Column(modifier = body) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(animMediaH),
                    horizontalArrangement = Arrangement.spacedBy(sideGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InspectorMediaShowcaseModule(
                        illust = activeIllust,
                        urls = pageUrls,
                        activePageIndex = activePageIndex,
                        settings = settings,
                        onSelectPage = onSelectPage,
                        onOpenViewer = onOpenViewer,
                        modifier = mediaHoverModifier
                    )
                    if (sideMetaW > 4.dp) {
                        Box(modifier = Modifier.width(sideMetaW).fillMaxHeight().clip(shapes.extraLarge)) {
                            InspectorMetaActionModule(
                                illust = activeIllust,
                                resolvedSeries = resolvedSeries,
                                bookmarked = bookmarked,
                                isWatchLater = isWatchLater,
                                settings = settings,
                                pageUrls = pageUrls,
                                activePageIndex = activePageIndex,
                                compactHorizontalBar = false,
                                onOpenArtist = onOpenArtist,
                                onOpenSeries = onOpenSeries,
                                onDownload = onDownload,
                                onBookmark = onBookmark,
                                onUpdateSettings = onUpdateSettings,
                                onMessage = onMessage,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (spotlightState != null) {
                                DetailSpotlightEdgeOverlay(
                                    progress = spotlightProgress,
                                    edge = DetailSpotlightEdge.END,
                                    onCollapse = { spotlightState.collapseFromEdge() },
                                    hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                                    hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                                    suppressHover = spotlightState.anyHovered,
                                    seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                                )
                            }
                        }
                    }
                }
                if (spotlightProgress < 0.08f) {
                    InspectorSplitDragHandle(
                        onDragDeltaDp = { delta ->
                            val base = userTopHeightRatio ?: (solver.mediaSlotHeightDp / innerH)
                            onChangeTopHeightRatio((base + delta / innerH).coerceIn(0.36f, 0.68f))
                        },
                        onReset = { onChangeTopHeightRatio(null) }
                    )
                } else if (belowToolbar != null) {
                    belowToolbar()
                } else {
                    Spacer(Modifier.height(6.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (spotlightProgress > 0.08f) Modifier.height(lowerPeekH).clip(shapes.large) else Modifier)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        InspectorTagsModule(
                            illust = activeIllust,
                            detailTags = detailTags,
                            onTagClick = onTagClick
                        )
                        InspectorRelatedPreview(
                            items = relatedItems,
                            status = relatedStatus,
                            settings = settings,
                            availableHeight = relatedHeight,
                            onSelect = onSelectRelated,
                            onRetry = onRetryRelated
                        )
                        InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments)
                    }
                    if (spotlightState != null) {
                        DetailSpotlightEdgeOverlay(
                            progress = spotlightProgress,
                            edge = DetailSpotlightEdge.BOTTOM,
                            onCollapse = { spotlightState.collapseFromEdge() },
                            hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                            hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                            suppressHover = spotlightState.anyHovered,
                            seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                        )
                    }
                }
            }
        }

        SidebarTopology.MULTI_SPREAD_TOP,
        SidebarTopology.FULL_TOP_STACK -> {
            val bottomMetrics = computeDetailSpotlightMetrics(
                containerWidthDp = activeInnerW,
                containerHeightDp = activeInnerH,
                imageAspectRatio = imageRatio,
                normalMediaSizeDp = solver.mediaSlotHeightDp,
                edge = DetailSpotlightEdge.BOTTOM,
                gapDp = 6f
            )
            val animMediaH = lerpFloat(solver.mediaSlotHeightDp, bottomMetrics.expandedMediaSizeDp, spotlightProgress).dp
            val belowToolbar = LocalDetailSpotlightToolbarBar.current
            val barReserveDp = if (belowToolbar != null) 46f else 6f
            val lowerPeekH = (activeInnerH - animMediaH.value - barReserveDp).coerceAtLeast(bottomMetrics.edgePeekDp).dp

            Column(modifier = body) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    InspectorMediaShowcaseModule(
                        illust = activeIllust,
                        urls = pageUrls,
                        activePageIndex = activePageIndex,
                        settings = settings,
                        onSelectPage = onSelectPage,
                        onOpenViewer = onOpenViewer,
                        modifier = mediaHoverModifier
                    )
                }
                if (spotlightProgress < 0.08f) {
                    InspectorSplitDragHandle(
                        onDragDeltaDp = { delta ->
                            val base = userTopHeightRatio ?: (solver.mediaSlotHeightDp / innerH)
                            onChangeTopHeightRatio((base + delta / innerH).coerceIn(0.34f, 0.68f))
                        },
                        onReset = { onChangeTopHeightRatio(null) }
                    )
                } else if (belowToolbar != null) {
                    belowToolbar()
                } else {
                    Spacer(Modifier.height(6.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (spotlightProgress > 0.08f) Modifier.height(lowerPeekH).clip(shapes.large) else Modifier)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        InspectorMetaActionModule(
                            illust = activeIllust,
                            resolvedSeries = resolvedSeries,
                            bookmarked = bookmarked,
                            isWatchLater = isWatchLater,
                            settings = settings,
                            pageUrls = pageUrls,
                            activePageIndex = activePageIndex,
                            compactHorizontalBar = true,
                            onOpenArtist = onOpenArtist,
                            onOpenSeries = onOpenSeries,
                            onDownload = onDownload,
                            onBookmark = onBookmark,
                            onUpdateSettings = onUpdateSettings,
                            onMessage = onMessage
                        )
                        InspectorTagsModule(
                            illust = activeIllust,
                            detailTags = detailTags,
                            onTagClick = onTagClick
                        )
                        InspectorRelatedPreview(
                            items = relatedItems,
                            status = relatedStatus,
                            settings = settings,
                            availableHeight = relatedHeight,
                            onSelect = onSelectRelated,
                            onRetry = onRetryRelated
                        )
                        InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments)
                    }
                    if (spotlightState != null) {
                        DetailSpotlightEdgeOverlay(
                            progress = spotlightProgress,
                            edge = DetailSpotlightEdge.BOTTOM,
                            onCollapse = { spotlightState.collapseFromEdge() },
                            hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                            hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                            suppressHover = spotlightState.anyHovered,
                            seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                        )
                    }
                }
            }
        }

        SidebarTopology.DUAL_RAIL -> {
            val normalRightW = (activeInnerW - solver.mediaSlotWidthDp - 9f).coerceAtLeast(180f)
            val endMetrics = computeDetailSpotlightMetrics(
                containerWidthDp = activeInnerW,
                containerHeightDp = activeInnerH,
                imageAspectRatio = imageRatio,
                normalMediaSizeDp = solver.mediaSlotWidthDp,
                edge = DetailSpotlightEdge.END,
                gapDp = 6f
            )
            val bottomMetrics = computeDetailSpotlightMetrics(
                containerWidthDp = endMetrics.expandedMediaSizeDp,
                containerHeightDp = activeInnerH,
                imageAspectRatio = imageRatio,
                normalMediaSizeDp = solver.mediaSlotHeightDp,
                edge = DetailSpotlightEdge.BOTTOM,
                gapDp = 6f
            )
            val animMediaW = lerpFloat(solver.mediaSlotWidthDp, endMetrics.expandedMediaSizeDp, spotlightProgress).dp
            val animMediaH = lerpFloat(solver.mediaSlotHeightDp, bottomMetrics.expandedMediaSizeDp, spotlightProgress).dp
            val animRightW = lerpFloat(normalRightW, endMetrics.edgePeekDp, spotlightProgress).dp
            val lowerPeekH = (activeInnerH - animMediaH.value - 6f).coerceAtLeast(bottomMetrics.edgePeekDp).dp

            Row(
                modifier = body,
                horizontalArrangement = Arrangement.spacedBy(lerpFloat(9f, 6f, spotlightProgress).dp)
            ) {
                Column(
                    modifier = Modifier.width(animMediaW),
                    verticalArrangement = Arrangement.spacedBy(lerpFloat(8f, 6f, spotlightProgress).dp)
                ) {
                    InspectorMediaShowcaseModule(
                        illust = activeIllust,
                        urls = pageUrls,
                        activePageIndex = activePageIndex,
                        settings = settings,
                        onSelectPage = onSelectPage,
                        onOpenViewer = onOpenViewer,
                        modifier = mediaHoverModifier
                    )
                    LocalDetailSpotlightToolbarBar.current?.invoke()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (spotlightProgress > 0.08f) Modifier.height(lowerPeekH).clip(shapes.large) else Modifier)
                    ) {
                        InspectorRelatedPreview(
                            items = relatedItems,
                            status = relatedStatus,
                            settings = settings,
                            availableHeight = relatedHeight,
                            onSelect = onSelectRelated,
                            onRetry = onRetryRelated
                        )
                        if (spotlightState != null) {
                            DetailSpotlightEdgeOverlay(
                                progress = spotlightProgress,
                                edge = DetailSpotlightEdge.BOTTOM,
                                onCollapse = { spotlightState.collapseFromEdge() },
                                hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                                hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                                suppressHover = spotlightState.anyHovered,
                                seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(animRightW)
                        .height(innerH.coerceAtLeast(240f).dp)
                        .clip(shapes.large)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        InspectorMetaActionModule(
                            illust = activeIllust,
                            resolvedSeries = resolvedSeries,
                            bookmarked = bookmarked,
                            isWatchLater = isWatchLater,
                            settings = settings,
                            pageUrls = pageUrls,
                            activePageIndex = activePageIndex,
                            compactHorizontalBar = false,
                            onOpenArtist = onOpenArtist,
                            onOpenSeries = onOpenSeries,
                            onDownload = onDownload,
                            onBookmark = onBookmark,
                            onUpdateSettings = onUpdateSettings,
                            onMessage = onMessage,
                            modifier = Modifier.heightIn(min = 190.dp, max = 240.dp)
                        )
                        InspectorTagsModule(
                            illust = activeIllust,
                            detailTags = detailTags,
                            onTagClick = onTagClick
                        )
                        InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments)
                    }
                    if (spotlightState != null) {
                        DetailSpotlightEdgeOverlay(
                            progress = spotlightProgress,
                            edge = DetailSpotlightEdge.END,
                            onCollapse = { spotlightState.collapseFromEdge() },
                            hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                            hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                            suppressHover = spotlightState.anyHovered,
                            seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                        )
                    }
                }
            }
        }
    }
}

/**
 * 圆顶展开（Dome Sheet）宽屏双栏与纵向堆叠响应体，支持悬停/默认大图弹开并将信息栏推至边缘。
 */
@Composable
internal fun DomeSheetResponsiveInspectorBody(
    displayIllust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    isPhone: Boolean,
    maxWidthDp: Float,
    maxHeightDp: Float,
    imageRatio: Float,
    spotlightState: DetailMediaSpotlightState,
    onOpenViewer: (List<String>, Int) -> Unit,
    onSelectPage: (Int) -> Unit,
    metadataContent: @Composable (twoColumnBento: Boolean, modifier: Modifier) -> Unit
) {
    val spotlightProgress = animateSpotlightProgress(spotlightState)
    val isSpotlightExpanded = spotlightProgress > 0.25f
    val padDp = lerpFloat(12f, 4f, spotlightProgress)
    val safeBounds = remember(maxWidthDp, maxHeightDp, imageRatio) {
        computeMainMediaSafeBounds(
            availableWidthDp = (maxWidthDp - 24f).coerceAtLeast(240f),
            availableHeightDp = (maxHeightDp - 24f).coerceAtLeast(320f),
            imageAspectRatio = imageRatio
        )
    }
    val mediaHeightBudget = maxOf(
        maxHeightDp.dp - 280.dp,
        safeBounds.minHeightDp.dp
    ).coerceAtMost(safeBounds.maxHeightDp.dp)
    val plan = remember(maxWidthDp, maxHeightDp, imageRatio, isPhone, pageUrls.size) {
        computeDetailResponsivePlan(
            availableWidthDp = (maxWidthDp - 24f).coerceAtLeast(240f),
            availableHeightDp = (maxHeightDp - 24f).coerceAtLeast(320f),
            imageAspectRatio = imageRatio,
            isPhone = isPhone,
            isMultiPage = pageUrls.size > 1
        )
    }

    if (plan.mode == DetailResponsiveMode.SPLIT_HORIZONTAL) {
        val endMetrics = computeDetailSpotlightMetrics(
            containerWidthDp = (maxWidthDp - padDp * 2f).coerceAtLeast(240f),
            containerHeightDp = (maxHeightDp - padDp * 2f).coerceAtLeast(320f),
            imageAspectRatio = imageRatio,
            normalMediaSizeDp = (maxWidthDp - 24f - plan.sideMetaWidthDp - 12f).coerceAtLeast(180f),
            edge = DetailSpotlightEdge.END,
            gapDp = lerpFloat(12f, 6f, spotlightProgress)
        )
        val animSideW = lerpFloat(plan.sideMetaWidthDp, endMetrics.edgePeekDp, spotlightProgress).dp
        Row(
            modifier = Modifier.fillMaxSize().padding(padDp.dp),
            horizontalArrangement = Arrangement.spacedBy(lerpFloat(12f, 6f, spotlightProgress).dp)
        ) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .detailSpotlightHoverTarget(spotlightState)
                ) {
                    IllustMediaShowcase(
                        illust = displayIllust,
                        pageUrls = pageUrls,
                        settings = settings,
                        fillAvailableHeight = true,
                        isPhone = isPhone,
                        carouselHeightDp = plan.carouselHeightDp.dp,
                        onOpenViewer = onOpenViewer,
                        onCurrentPageChange = onSelectPage,
                        modifier = Modifier.fillMaxSize(),
                        activePageIndex = activePageIndex,
                        spotlightExpanded = isSpotlightExpanded
                    )
                    LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                }
                LocalDetailSpotlightToolbarBar.current?.invoke()
            }
            Box(Modifier.width(animSideW).fillMaxHeight().clip(shapes.extraLarge)) {
                metadataContent(
                    false,
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState(), enabled = spotlightProgress < 0.08f || settings.artworkDetail.currentSpotlightProfile.seamlessExit)
                )
                DetailSpotlightEdgeOverlay(
                    progress = spotlightProgress,
                    edge = DetailSpotlightEdge.END,
                    onCollapse = { spotlightState.collapseFromEdge() },
                    hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                    hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                    isPhone = isPhone,
                    suppressHover = spotlightState.anyHovered,
                    seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                )
            }
        }
    } else {
        val baseMediaH = minOf(plan.stackedMediaMaxHeightDp.dp, mediaHeightBudget)
        val bottomMetrics = computeDetailSpotlightMetrics(
            containerWidthDp = (maxWidthDp - padDp * 2f).coerceAtLeast(240f),
            containerHeightDp = (maxHeightDp - padDp * 2f).coerceAtLeast(300f),
            imageAspectRatio = imageRatio,
            normalMediaSizeDp = baseMediaH.value,
            edge = DetailSpotlightEdge.BOTTOM,
            gapDp = lerpFloat(12f, 6f, spotlightProgress)
        )
        val animMediaH = lerpFloat(baseMediaH.value, bottomMetrics.expandedMediaSizeDp, spotlightProgress).dp
        val peekH = (maxHeightDp.dp - padDp.dp * 2 - animMediaH - 6.dp).coerceAtLeast(bottomMetrics.edgePeekDp.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = padDp.dp, vertical = padDp.dp)
                .verticalScroll(rememberScrollState(), enabled = spotlightProgress < 0.08f || settings.artworkDetail.currentSpotlightProfile.seamlessExit),
            verticalArrangement = Arrangement.spacedBy(lerpFloat(12f, 6f, spotlightProgress).dp)
        ) {
            Box(Modifier.fillMaxWidth().detailSpotlightHoverTarget(spotlightState, enableSwipeToExpand = isPhone)) {
                IllustMediaShowcase(
                    illust = displayIllust,
                    pageUrls = pageUrls,
                    settings = settings,
                    fillAvailableHeight = false,
                    isPhone = isPhone,
                    maxHeightDp = animMediaH,
                    carouselHeightDp = animMediaH,
                    onOpenViewer = onOpenViewer,
                    onCurrentPageChange = onSelectPage,
                    modifier = Modifier.fillMaxWidth(),
                    activePageIndex = activePageIndex,
                    spotlightExpanded = isSpotlightExpanded
                )
                LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
            }
            LocalDetailSpotlightToolbarBar.current?.invoke()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (spotlightProgress > 0.08f) Modifier.height(peekH).clip(shapes.extraLarge) else Modifier)
            ) {
                metadataContent(plan.stackedTwoColumnMeta, Modifier.fillMaxWidth())
                DetailSpotlightEdgeOverlay(
                    progress = spotlightProgress,
                    edge = DetailSpotlightEdge.BOTTOM,
                    onCollapse = { spotlightState.collapseFromEdge() },
                    hoverToRestore = settings.artworkDetail.currentSpotlightProfile.hoverToRestore,
                    hoverRestoreDelayMs = settings.artworkDetail.currentSpotlightProfile.hoverRestoreDelayMs,
                    isPhone = isPhone,
                    suppressHover = spotlightState.anyHovered,
                    seamlessExit = settings.artworkDetail.currentSpotlightProfile.seamlessExit
                )
            }
        }
    }
}
