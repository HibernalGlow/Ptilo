package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.keyboard_arrow_right

internal enum class InspectorLoadStatus { Loading, Ready, Failed }

@Composable
internal fun InspectorCommentStrip(
    comments: List<IllustCommentDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    onOpenComments: (Long?) -> Unit,
    expandedList: Boolean = false,
    maxListHeight: Dp = 240.dp
) {
    if (expandedList) {
        InspectorExpandedCommentsList(
            comments = comments,
            status = status,
            settings = settings,
            onOpenComments = onOpenComments,
            maxListHeight = maxListHeight
        )
        return
    }

    Surface(shape = shapes.medium, color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        if (comments.isEmpty()) {
            val label = when (status) {
                InspectorLoadStatus.Loading -> "正在加载评论…"
                InspectorLoadStatus.Ready -> "暂无评论 · 写评论"
                InspectorLoadStatus.Failed -> "评论未加载 · 查看"
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = "打开全部评论") { onOpenComments(null) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Text(label, style = typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else {
            val previews = remember(comments) { comments.sortedBy { it.comment.isBlank() } }
            val pager = rememberPagerState { previews.size }
            val scope = rememberCoroutineScope()
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalPager(
                    state = pager,
                    key = { previews[it].id },
                    modifier = Modifier.weight(1f).semantics {
                        stateDescription = "评论 ${pager.currentPage + 1} / ${previews.size}"
                    }
                ) { index ->
                    val comment = previews[index]
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = "打开全部评论") { onOpenComments(comment.id) }
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PtiloAuthorAvatar(comment.userAvatarUrl, comment.userName, settings, size = 24.dp)
                        Text(
                            inspectorCommentPreviewText(comment.comment),
                            modifier = Modifier.weight(1f),
                            style = typography.bodySmall,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (previews.size > 1) {
                    IconButton(
                        onClick = {
                            if (!pager.isScrollInProgress) {
                                scope.launch { pager.scrollToPage((pager.currentPage + 1) % previews.size) }
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(painterResource(Res.drawable.keyboard_arrow_right), "下一条评论")
                    }
                }
            }
        }
    }
}

/**
 * 空间充足时主动展开的多条可内部滚动评论列表，避免在宽屏便当布局下仍缩成单行轮播。
 */
@Composable
private fun InspectorExpandedCommentsList(
    comments: List<IllustCommentDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    onOpenComments: (Long?) -> Unit,
    maxListHeight: Dp
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailSectionHeader(
            title = "作品评论",
            badgeText = if (comments.isNotEmpty()) "${comments.size}" else if (status == InspectorLoadStatus.Loading) "…" else "0",
            accentColor = colorScheme.tertiary,
            trailingAction = {
                TextButton(
                    onClick = { onOpenComments(null) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("全部 ›", style = typography.labelSmall)
                }
            }
        )
        if (comments.isEmpty()) {
            val label = when (status) {
                InspectorLoadStatus.Loading -> "正在加载评论…"
                InspectorLoadStatus.Ready -> "暂无评论 · 点击发表第一条评论"
                InspectorLoadStatus.Failed -> "评论加载失败 · 点击重试"
            }
            Surface(
                onClick = { onOpenComments(null) },
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        } else {
            val ordered = remember(comments) { comments.sortedBy { it.comment.isBlank() } }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp, max = maxListHeight),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(ordered, key = { it.id }) { comment ->
                    Surface(
                        onClick = { onOpenComments(comment.id) },
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            PtiloAuthorAvatar(comment.userAvatarUrl, comment.userName, settings, size = 26.dp)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = comment.userName.ifBlank { "用户 #${comment.userId}" },
                                        style = typography.labelMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (comment.date.isNotBlank()) {
                                        Text(
                                            text = comment.date.take(10),
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                        )
                                    }
                                }
                                Text(
                                    text = inspectorCommentPreviewText(comment.comment),
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun inspectorCommentPreviewText(text: String): String =
    text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        .ifBlank { "无文字内容 · 查看评论" }
