package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.detail_dock_center

/** 当前工作区窗口的展示形态（全屏态 / 悬浮台）。 */
val LocalWorkspaceWindowMode = compositionLocalOf { WorkspaceWindowMode.FULLSCREEN }

/** 切换当前工作区在「悬浮台 ↔ 独占全屏」之间的回调，仅在气泡宿主内非空。 */
val LocalToggleWorkspaceFloating = compositionLocalOf<(() -> Unit)?> { null }

/**
 * 气泡三态悬浮台容器（参考 Android 17 Bubbles）：
 * - [WorkspaceWindowMode.FULLSCREEN]：透传子内容，由各工作区按原沉浸全屏呈现；
 * - [WorkspaceWindowMode.FLOATING]：顶部多气泡工具条与下方大圆角悬浮窗口共存，
 *   点击工具条中的任意气泡头像可原地切换窗口内容，点击空白遮罩可收起回主界面。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloWorkspaceFloatingStage(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    isPhone: Boolean,
    content: @Composable () -> Unit
) {
    if (manager.windowMode != WorkspaceWindowMode.FLOATING) {
        content()
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.36f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { manager.navigateBackInWorkspace() }
            .testTag("workspace_floating_stage")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    horizontal = if (isPhone) 10.dp else 24.dp,
                    vertical = if (isPhone) 8.dp else 14.dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PtiloFloatingBubbleStrip(
                manager = manager,
                settings = settings,
                onSelectWorkspace = { manager.selectWorkspace(it, collapseBar = true) },
                onExpandFullscreen = { manager.setWindowMode(WorkspaceWindowMode.FULLSCREEN) },
                onCollapseToFeed = { manager.collapseToFeed() }
            )

            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .testTag("workspace_floating_window")
            ) {
                content()
            }
        }
    }
}

/**
 * 悬浮台顶部的多气泡工具条：与下方悬浮窗口共存，支持一键切窗、切全屏或收起。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloFloatingBubbleStrip(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    onSelectWorkspace: (String) -> Unit,
    onExpandFullscreen: () -> Unit,
    onCollapseToFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .testTag("workspace_floating_bubble_strip")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            manager.workspaces.forEach { ws ->
                val isSelected = manager.selectedWorkspaceId == ws.workspaceId
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(shapes.medium)
                        .clickable { onSelectWorkspace(ws.workspaceId) }
                        .padding(horizontal = 2.dp)
                        .semantics { contentDescription = "切换到 ${ws.displayTitle}" }
                ) {
                    BubbleAvatarImage(
                        workspace = ws,
                        settings = settings,
                        selected = isSelected,
                        sizeDp = 38.dp
                    )
                    Box(
                        modifier = Modifier
                            .width(if (isSelected) 16.dp else 4.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) colorScheme.primary
                                else Color.Transparent
                            )
                    )
                }
            }

            FilledTonalIconButton(
                onClick = onCollapseToFeed,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(36.dp).testTag("floating_strip_add_feed")
            ) {
                Icon(
                    painter = painterResource(Res.drawable.add),
                    contentDescription = "回到主界面添加气泡",
                    modifier = Modifier.size(18.dp)
                )
            }

            FilledTonalIconButton(
                onClick = onExpandFullscreen,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.size(36.dp).testTag("floating_strip_fullscreen")
            ) {
                Icon(
                    painter = painterResource(Res.drawable.detail_dock_center),
                    contentDescription = "切换为独占全屏",
                    modifier = Modifier.size(18.dp)
                )
            }

            FilledTonalIconButton(
                onClick = onCollapseToFeed,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(36.dp).testTag("floating_strip_collapse")
            ) {
                Icon(
                    painter = painterResource(Res.drawable.arrow_down),
                    contentDescription = "收起气泡",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
