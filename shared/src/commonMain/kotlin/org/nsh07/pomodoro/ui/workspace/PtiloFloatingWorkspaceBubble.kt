package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PtiloSettings

/**
 * 手机端浮在底栏右上方的工作区气泡按钮（独立于底栏，不占用 Dock 槽位）：
 * - 展示当前/最近使用的工作区头像，右上角角标显示后台工作区总数；
 * - 点击展开完整 Bubble Bar 面板；再点空白处或返回键收起。
 */
@Composable
fun PtiloFloatingWorkspaceBubble(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return
    val current = manager.activeWorkspace ?: manager.workspaces.first()
    val focused = manager.isWorkspaceFocused && current.workspaceId == manager.selectedWorkspaceId
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = motionScheme.defaultSpatialSpec()
    )
    val container by animateColorAsState(
        targetValue = if (focused) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
    )
    val border by animateColorAsState(
        targetValue = if (focused) colorScheme.primary else colorScheme.outlineVariant
    )

    Surface(
        shape = CircleShape,
        color = container,
        contentColor = if (focused) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null) {
                manager.setBarState(
                    if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED
                    else BubbleBarVisualState.EXPANDED
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "画师工作区气泡，当前 ${manager.workspaces.size} 个，点击展开"
            }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(modifier = Modifier.clearAndSetSemantics {}) {
                BubbleAvatarImage(
                    workspace = current,
                    settings = settings,
                    selected = focused,
                    sizeDp = 40.dp
                )
            }
            if (manager.workspaces.size > 1) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 3.dp, end = 3.dp)
                        .clearAndSetSemantics {}
                ) {
                    Text(
                        text = "${manager.workspaces.size}",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
