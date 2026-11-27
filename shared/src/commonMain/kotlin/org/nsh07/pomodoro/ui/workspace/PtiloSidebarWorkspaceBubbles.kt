package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear

/**
 * 嵌入桌面/平板左侧导航栏内的画师气泡区：
 * - 空间足够时直接显示最多 3 个工作区气泡（窄侧栏显示紧凑圆头像，宽侧栏显示头像+昵称胶囊）；
 * - 超出数量或点击「更多/展开」按钮时，在侧栏右侧弹出完整的悬浮 Bubble Bar。
 */
@Composable
fun PtiloSidebarWorkspaceBubbles(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    sidebarExpanded: Boolean,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return

    val maxInline = 3
    val inlineItems = manager.workspaces.take(maxInline)
    val overflowCount = (manager.workspaces.size - inlineItems.size).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (sidebarExpanded) 12.dp else 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HorizontalDivider(
            color = colorScheme.outlineVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 2.dp)
        )

        if (sidebarExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "工作区气泡 (${manager.workspaces.size})",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = CircleShape,
                    color = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            manager.setBarState(
                                if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED
                                else BubbleBarVisualState.EXPANDED
                            )
                        }
                ) {
                    Text(
                        text = if (overflowCount > 0) "+$overflowCount 展开" else "悬浮栏",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        inlineItems.forEach { ws ->
            val selected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
            if (sidebarExpanded) {
                Surface(
                    shape = if (selected) shapes.medium else CircleShape,
                    color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (selected) shapes.medium else CircleShape)
                        .clickable { onSelectWorkspace(ws.workspaceId) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BubbleAvatarImage(workspace = ws, settings = settings, selected = selected, sizeDp = 30.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ws.displayTitle,
                                style = typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = when (ws.kind) {
                                WorkspaceKind.SPECIAL_PANEL -> buildString {
                                    append("特殊界面")
                                    if (ws.dormant) append(" · 休眠")
                                    else if (ws.backgroundLoading) append(" · 加载中")
                                }
                                WorkspaceKind.NOVEL -> buildString {
                                    append("小说 ${(ws.novelProgress * 100).toInt().coerceIn(0, 100)}%")
                                    if (ws.dormant) append(" · 休眠")
                                    else if (ws.backgroundLoading) append(" · 加载中")
                                }
                                WorkspaceKind.NOVEL_SERIES -> buildString {
                                    append(if (ws.novelSeriesChapterCount > 0) "小说系列 · ${ws.novelSeriesChapterCount} 章" else "小说系列")
                                    if (ws.dormant) append(" · 休眠")
                                    else if (ws.backgroundLoading) append(" · 加载中")
                                }
                                WorkspaceKind.ARTIST -> buildString {
                                    if (ws.artworkTabs.isNotEmpty()) append("${ws.artworkTabs.size} 作品")
                                    if (ws.dormant) {
                                        if (isNotEmpty()) append(" · ")
                                        append("休眠")
                                    } else if (ws.backgroundLoading) {
                                        if (isNotEmpty()) append(" · ")
                                        append("加载中")
                                    }
                                }
                            }
                            if (sub.isNotEmpty()) {
                                Text(
                                    text = sub,
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭 ${ws.displayTitle} 工作区",
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .clickable { onDismissWorkspace(ws.workspaceId) }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { onSelectWorkspace(ws.workspaceId) },
                    contentAlignment = Alignment.Center
                ) {
                    BubbleAvatarImage(workspace = ws, settings = settings, selected = selected, sizeDp = 38.dp)
                    if (ws.artworkTabs.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.tertiary,
                            contentColor = colorScheme.onTertiary,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            Text(
                                text = "${ws.artworkTabs.size}",
                                style = typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        // 窄侧栏下，有更多工作区或希望浮出管理时，提供胶囊按钮在侧栏右侧展开悬浮气泡栏
        if (!sidebarExpanded && (overflowCount > 0 || manager.workspaces.size > 1)) {
            Surface(
                shape = CircleShape,
                color = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.primary else colorScheme.secondaryContainer,
                contentColor = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.onPrimary else colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        manager.setBarState(
                            if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED
                            else BubbleBarVisualState.EXPANDED
                        )
                    }
                    .semantics { contentDescription = "在侧栏旁展开全部画师工作区" }
            ) {
                Text(
                    text = if (overflowCount > 0) "+$overflowCount" else "•••",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
