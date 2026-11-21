package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import tomato.shared.generated.resources.clear

/**
 * 模块 5：局部独立内滚评论模块 + 右上角「完整查看」独立展开入口
 */
@Composable
internal fun InspectorCommentsModule(
    comments: List<IllustCommentDto>,
    commentDraft: String,
    postingComment: Boolean,
    settings: PtiloSettings,
    onDraftChange: (String) -> Unit,
    onSendComment: () -> Unit,
    onExpandFullComments: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.tertiary,
                        modifier = Modifier.size(width = 4.dp, height = 13.dp)
                    ) {}
                    Text(
                        text = "评论",
                        style = typography.titleSmallEmphasized,
                        color = colorScheme.onSurface
                    )
                    Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                        Text(
                            text = "${comments.size}",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
                Surface(
                    onClick = onExpandFullComments,
                    shape = CircleShape,
                    color = colorScheme.tertiaryContainer,
                    contentColor = colorScheme.onTertiaryContainer
                ) {
                    Text(
                        text = "⤢ 完整查看",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (comments.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无评论，抢个沙发吧",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    items(comments, key = { "${it.id}_${it.userId}" }) { c ->
                        CommentRowItem(comment = c, settings = settings, compact = true)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = onDraftChange,
                    placeholder = { Text("发表评论...", style = typography.bodySmall) },
                    singleLine = true,
                    shape = CircleShape,
                    textStyle = typography.bodySmall,
                    modifier = Modifier.weight(1f).heightIn(min = 38.dp)
                )
                FilledTonalButton(
                    onClick = onSendComment,
                    enabled = !postingComment && commentDraft.isNotBlank(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text("发送", style = typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CommentRowItem(
    comment: IllustCommentDto,
    settings: PtiloSettings,
    compact: Boolean
) {
    val openCommentUser = LocalPtiloOpenArtist.current
    Surface(
        shape = shapes.medium,
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 7.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            PtiloAuthorAvatar(
                avatarUrl = comment.userAvatarUrl,
                authorName = comment.userName,
                settings = settings,
                size = if (compact) 22.dp else 28.dp,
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
                    style = if (compact) typography.labelMedium else typography.labelLarge,
                    color = colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = comment.comment,
                    style = if (compact) typography.bodySmall else typography.bodyMedium,
                    color = colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * 独立完整评论浮层：在侧栏内部拉起，完整浏览所有评论与发评，点返回不丢失作品详情上下文。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorFullCommentsSheet(
    visible: Boolean,
    comments: List<IllustCommentDto>,
    commentDraft: String,
    postingComment: Boolean,
    settings: PtiloSettings,
    onDraftChange: (String) -> Unit,
    onSendComment: () -> Unit,
    onClose: () -> Unit
) {
    val motion = motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it / 3 },
        exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it / 3 }
    ) {
        Surface(
            color = colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DetailSectionHeader(
                        title = "全部评论",
                        badgeText = "${comments.size}",
                        accentColor = colorScheme.tertiary
                    )
                    FilledTonalButton(
                        onClick = onClose,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("返回详情", style = typography.labelMedium)
                    }
                }
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))

                if (comments.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("暂无评论", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(comments, key = { "full_${it.id}_${it.userId}" }) { c ->
                            CommentRowItem(comment = c, settings = settings, compact = false)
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
                        placeholder = { Text("发表评论...", style = typography.bodyMedium) },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = onSendComment,
                        enabled = !postingComment && commentDraft.isNotBlank(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) { Text("发送") }
                }
            }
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
 * B+C 融合零外层滚动侧栏主内容区：
 * 自动调用 `solveZeroScrollSidebarLayout` 计算无黑边最大面积拓扑，并自由拼装五大独立模块。
 */
@Composable
internal fun SidebarZeroScrollContent(
    activeIllust: IllustSummaryDto,
    availableWidthDp: Float,
    availableHeightDp: Float,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    detailTags: List<WorkTagDto>,
    relatedItems: List<IllustSummaryDto>,
    comments: List<IllustCommentDto>,
    commentDraft: String,
    postingComment: Boolean,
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
    onDraftChange: (String) -> Unit,
    onSendComment: () -> Unit,
    onExpandFullComments: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit
) {
    val imageRatio = if (activeIllust.width > 0 && activeIllust.height > 0) {
        activeIllust.width.toFloat() / activeIllust.height.toFloat()
    } else {
        0.85f
    }
    val innerW = (availableWidthDp - 20f).coerceAtLeast(300f)
    val innerH = (availableHeightDp - 18f).coerceAtLeast(480f)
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

    when (solver.topology) {
        SidebarTopology.L_SPLIT_TOP -> {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 9.dp)) {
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
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    InspectorTagsModule(
                        illust = activeIllust,
                        detailTags = detailTags,
                        onTagClick = onTagClick
                    )
                    InspectorRelatedModule(
                        relatedItems = relatedItems,
                        settings = settings,
                        onSelectRelated = onSelectRelated
                    )
                    InspectorCommentsModule(
                        comments = comments,
                        commentDraft = commentDraft,
                        postingComment = postingComment,
                        settings = settings,
                        onDraftChange = onDraftChange,
                        onSendComment = onSendComment,
                        onExpandFullComments = onExpandFullComments,
                        modifier = Modifier.weight(1f).heightIn(min = 96.dp)
                    )
                }
            }
        }

        SidebarTopology.MULTI_SPREAD_TOP,
        SidebarTopology.FULL_TOP_STACK -> {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 9.dp)) {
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
                    modifier = Modifier.weight(1f).fillMaxWidth(),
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
                    InspectorRelatedModule(
                        relatedItems = relatedItems,
                        settings = settings,
                        onSelectRelated = onSelectRelated
                    )
                    InspectorCommentsModule(
                        comments = comments,
                        commentDraft = commentDraft,
                        postingComment = postingComment,
                        settings = settings,
                        onDraftChange = onDraftChange,
                        onSendComment = onSendComment,
                        onExpandFullComments = onExpandFullComments,
                        modifier = Modifier.weight(1f).heightIn(min = 96.dp)
                    )
                }
            }
        }

        SidebarTopology.DUAL_RAIL -> {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Column(
                    modifier = Modifier.width(solver.mediaSlotWidthDp.dp).fillMaxHeight(),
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
                    InspectorRelatedModule(
                        relatedItems = relatedItems,
                        settings = settings,
                        onSelectRelated = onSelectRelated
                    )
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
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
                        onTagClick = onTagClick,
                        inCard = true
                    )
                    InspectorCommentsModule(
                        comments = comments,
                        commentDraft = commentDraft,
                        postingComment = postingComment,
                        settings = settings,
                        onDraftChange = onDraftChange,
                        onSendComment = onSendComment,
                        onExpandFullComments = onExpandFullComments,
                        modifier = Modifier.weight(1f).heightIn(min = 110.dp)
                    )
                }
            }
        }
    }
}
