package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.rhythm.PtiloRhythmActionSegment
import org.nsh07.pomodoro.ui.rhythm.PtiloRhythmButtonGroup
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.detail_dock_bottom
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.open_in_browser

/** 全屏工作区底栏是否使用 Rhythm 联动按钮组，由导航设置中的开关控制。 */
val LocalWorkspaceRhythmConnectedBar = compositionLocalOf { true }

/**
 * 统一的跨上下文 MD3E 悬浮胶囊底栏：
 * 供「在线搜索」「本地热度榜」「快速回顾」等工作区直接复用，
 * 将收起/返回、悬浮台↔全屏切换、转为气泡、上下文高频操作、关闭与气泡切换入口收拢在拇指可达区域。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloWorkspaceContextBottomBar(
    onMinimize: (() -> Unit)? = null,
    onPopOutToBubble: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onToggleFloating: (() -> Unit)? = LocalToggleWorkspaceFloating.current,
    windowMode: WorkspaceWindowMode = LocalWorkspaceWindowMode.current,
    trailingBubbleSlot: (@Composable () -> Unit)? = null,
    hasContextActions: Boolean = false,
    actionSize: Dp = 38.dp,
    barTestTag: String = "workspace_context_bottom_bar",
    minimizeTestTag: String = "workspace_bottom_minimize",
    closeTestTag: String = "workspace_bottom_close",
    modifier: Modifier = Modifier,
    contextActions: @Composable RowScope.() -> Unit = {}
) {
    val inBubble = onMinimize != null || onClose != null
    val stageHostsWindowActions =
        inBubble && windowMode == WorkspaceWindowMode.FLOATING && LocalFloatingStageHostsWindowActions.current
    if (stageHostsWindowActions && !hasContextActions) {
        return
    }
    if (stageHostsWindowActions) {
        Box(
            modifier = modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.testTag(barTestTag)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = contextActions
                )
            }
        }
        return
    }
    val useRhythmConnectedBar = inBubble && windowMode != WorkspaceWindowMode.FLOATING && LocalWorkspaceRhythmConnectedBar.current
    Box(
        modifier = modifier.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (useRhythmConnectedBar) {
            // Rhythm Expressive Player 风格全屏工作区底栏：连接式分段按钮组（外端全圆角 + 内侧紧凑圆角 + 按压弹性扩宽）
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.testTag(barTestTag)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PtiloRhythmButtonGroup(spacing = 3.dp) {
                        val hasToggle = onToggleFloating != null
                        val hasClose = onClose != null
                        if (onMinimize != null) {
                            PtiloRhythmActionSegment(
                                onClick = onMinimize,
                                icon = Res.drawable.arrow_down,
                                contentDescription = "收起为气泡",
                                useWeight = false,
                                height = actionSize + 4.dp,
                                iconSize = 19.dp,
                                isFirst = true,
                                isLast = !hasToggle && !hasClose,
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                modifier = Modifier.testTag(minimizeTestTag)
                            )
                        }
                        if (onToggleFloating != null) {
                            PtiloRhythmActionSegment(
                                onClick = onToggleFloating,
                                icon = Res.drawable.detail_dock_bottom,
                                contentDescription = "切换为悬浮台",
                                useWeight = false,
                                height = actionSize + 4.dp,
                                iconSize = 19.dp,
                                isFirst = onMinimize == null,
                                isLast = !hasClose,
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurface,
                                modifier = Modifier.testTag("workspace_toggle_floating_mode")
                            )
                        }
                        contextActions()
                        if (onClose != null) {
                            PtiloRhythmActionSegment(
                                onClick = onClose,
                                icon = Res.drawable.clear,
                                contentDescription = "关闭",
                                useWeight = false,
                                height = actionSize + 4.dp,
                                iconSize = 19.dp,
                                isFirst = onMinimize == null && !hasToggle,
                                isLast = true,
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer,
                                modifier = Modifier.testTag(closeTestTag)
                            )
                        }
                    }
                    trailingBubbleSlot?.invoke()
                }
            }
            return
        }

        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier.testTag(barTestTag)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onMinimize != null) {
                    FilledTonalIconButton(
                        onClick = onMinimize,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(actionSize).testTag(minimizeTestTag)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.arrow_down),
                            contentDescription = "收起为气泡",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else if (onPopOutToBubble != null) {
                    FilledTonalIconButton(
                        onClick = onPopOutToBubble,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(actionSize).testTag("special_panel_pop_out_bubble")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.open_in_browser),
                            contentDescription = "转为悬浮气泡",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (inBubble && onToggleFloating != null) {
                    val isFloating = windowMode == WorkspaceWindowMode.FLOATING
                    FilledTonalIconButton(
                        onClick = onToggleFloating,
                        shapes = IconButtonDefaults.shapes(),
                        colors = if (isFloating) {
                            IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer
                            )
                        } else {
                            IconButtonDefaults.filledTonalIconButtonColors()
                        },
                        modifier = Modifier.size(actionSize).testTag("workspace_toggle_floating_mode")
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isFloating) Res.drawable.detail_dock_center else Res.drawable.detail_dock_bottom
                            ),
                            contentDescription = if (isFloating) "切换为独占全屏" else "切换为悬浮台",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                contextActions()

                if (onClose != null) {
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.size(actionSize).testTag(closeTestTag)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 在 FLOATING 悬浮台下顶部已有完整多气泡工具条，底栏无需重复展示气泡芯片。
                if (windowMode != WorkspaceWindowMode.FLOATING) {
                    trailingBubbleSlot?.invoke()
                }
            }
        }
    }
}
