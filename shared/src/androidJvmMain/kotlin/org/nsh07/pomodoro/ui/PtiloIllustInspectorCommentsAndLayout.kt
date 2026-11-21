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
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings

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
    onMessage: (String?) -> Unit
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

    val tagHeight = if (hasTags) 58f else 0f
    // 14dp handle, 48dp comments and the gaps between rows are reserved before sizing thumbnails.
    val relatedHeight = when (solver.topology) {
        SidebarTopology.DUAL_RAIL -> innerH - solver.mediaSlotHeightDp - 8f
        SidebarTopology.L_SPLIT_TOP -> innerH - solver.mediaSlotHeightDp - tagHeight - 14f - 48f - 14f
        else -> innerH - solver.mediaSlotHeightDp - tagHeight - 14f - 48f - 21f - 106f
    }.dp

    val body = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 9.dp)
    when (solver.topology) {
        SidebarTopology.L_SPLIT_TOP -> {
            Column(modifier = body) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(solver.mediaSlotHeightDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InspectorMediaModule(
                        illust = activeIllust,
                        pageUrls = pageUrls,
                        activePageIndex = activePageIndex,
                        solver = solver,
                        settings = settings,
                        onSelectPage = onSelectPage,
                        onOpenViewer = onOpenViewer
                    )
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
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                InspectorSplitDragHandle(
                    onDragDeltaDp = { delta ->
                        val base = userTopHeightRatio ?: (solver.mediaSlotHeightDp / innerH)
                        onChangeTopHeightRatio((base + delta / innerH).coerceIn(0.24f, 0.56f))
                    },
                    onReset = { onChangeTopHeightRatio(null) }
                )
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
            }
        }

        SidebarTopology.MULTI_SPREAD_TOP,
        SidebarTopology.FULL_TOP_STACK -> {
            Column(modifier = body) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    InspectorMediaModule(
                        illust = activeIllust,
                        pageUrls = pageUrls,
                        activePageIndex = activePageIndex,
                        solver = solver,
                        settings = settings,
                        onSelectPage = onSelectPage,
                        onOpenViewer = onOpenViewer
                    )
                }
                InspectorSplitDragHandle(
                    onDragDeltaDp = { delta ->
                        val base = userTopHeightRatio ?: (solver.mediaSlotHeightDp / innerH)
                        onChangeTopHeightRatio((base + delta / innerH).coerceIn(0.22f, 0.54f))
                    },
                    onReset = { onChangeTopHeightRatio(null) }
                )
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
            }
        }

        SidebarTopology.DUAL_RAIL -> {
            Row(
                modifier = body,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Column(
                    modifier = Modifier.width(solver.mediaSlotWidthDp.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InspectorMediaModule(
                        illust = activeIllust,
                        pageUrls = pageUrls,
                        activePageIndex = activePageIndex,
                        solver = solver,
                        settings = settings,
                        onSelectPage = onSelectPage,
                        onOpenViewer = onOpenViewer
                    )
                    InspectorRelatedPreview(
                        items = relatedItems,
                        status = relatedStatus,
                        settings = settings,
                        availableHeight = relatedHeight,
                        onSelect = onSelectRelated,
                        onRetry = onRetryRelated
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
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
            }
        }
    }
}
