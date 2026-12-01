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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.FloatingStageStyle
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.detail_dock_center

/** 当前工作区窗口的展示形态（全屏态 / 悬浮台）。 */
val LocalWorkspaceWindowMode = compositionLocalOf { WorkspaceWindowMode.FULLSCREEN }

/** 切换当前工作区在「悬浮台 ↔ 独占全屏」之间的回调，仅在气泡宿主内非空。 */
val LocalToggleWorkspaceFloating = compositionLocalOf<(() -> Unit)?> { null }

/** 悬浮台是否已统一托管收起/全屏/关闭等窗口级操作，供内部底栏和顶栏隐藏重复按钮。 */
val LocalFloatingStageHostsWindowActions = compositionLocalOf { false }

/**
 * 气泡三态悬浮台容器（参考 Android 17 Bubbles）：
 * - [WorkspaceWindowMode.FULLSCREEN]：透传子内容，由各工作区按原沉浸全屏呈现；
 * - [WorkspaceWindowMode.FLOATING]：
 *   - 桌面与平板端（`!isPhone`）：气泡条统一置于左侧竖排，释放纵向空间；
 *     - [FloatingStageStyle.FLOATING]：独立悬浮竖胶囊 + 右侧大圆角悬浮窗口；
 *     - [FloatingStageStyle.FUSED]：单一大圆角窗体内嵌左侧色调侧栏，零外置间隙；
 *   - 手机端（`isPhone`）：紧凑横向气泡条位于顶部（悬浮式为独立胶囊，融合式内嵌窗体顶栏）；
 *   - 收起、全屏切换与关闭当前工作区均统一收拢到气泡条中。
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

    val stageStyle = settings.navigation.floatingStageStyle
    val useSideRail = !isPhone
    val activeWorkspaceId = manager.activeWorkspace?.workspaceId
    val onSelectWorkspace: (String) -> Unit = { manager.selectWorkspace(it, collapseBar = true) }
    val onExpandFullscreen: () -> Unit = { manager.setWindowMode(WorkspaceWindowMode.FULLSCREEN) }
    val onCollapseToFeed: () -> Unit = { manager.collapseToFeed() }
    val onCloseActiveWorkspace: (() -> Unit)? = activeWorkspaceId?.let { id ->
        { manager.dismissWorkspace(id) }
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
        CompositionLocalProvider(LocalFloatingStageHostsWindowActions provides true) {
            val outerModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    horizontal = if (isPhone) 8.dp else 16.dp,
                    vertical = if (isPhone) 8.dp else 12.dp
                )

            when {
                useSideRail && stageStyle == FloatingStageStyle.FUSED -> {
                    // 桌面/平板融合式：单一悬浮窗体，左侧内嵌竖排气泡与操作栏
                    FloatingWindowSurface(
                        modifier = outerModifier.testTag("workspace_floating_window")
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            PtiloFloatingBubbleStrip(
                                manager = manager,
                                settings = settings,
                                vertical = true,
                                fused = true,
                                onSelectWorkspace = onSelectWorkspace,
                                onExpandFullscreen = onExpandFullscreen,
                                onCollapseToFeed = onCollapseToFeed,
                                onCloseActiveWorkspace = onCloseActiveWorkspace,
                                modifier = Modifier.fillMaxHeight()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(colorScheme.outlineVariant.copy(alpha = 0.55f))
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                content()
                            }
                        }
                    }
                }

                useSideRail -> {
                    // 桌面/平板悬浮式：左侧独立竖排悬浮胶囊 + 右侧满高大圆角悬浮窗口
                    Row(
                        modifier = outerModifier,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PtiloFloatingBubbleStrip(
                            manager = manager,
                            settings = settings,
                            vertical = true,
                            fused = false,
                            onSelectWorkspace = onSelectWorkspace,
                            onExpandFullscreen = onExpandFullscreen,
                            onCollapseToFeed = onCollapseToFeed,
                            onCloseActiveWorkspace = onCloseActiveWorkspace
                        )
                        FloatingWindowSurface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("workspace_floating_window")
                        ) {
                            content()
                        }
                    }
                }

                stageStyle == FloatingStageStyle.FUSED -> {
                    // 手机融合式：单一悬浮窗体，顶部内嵌紧凑气泡与操作条
                    FloatingWindowSurface(
                        modifier = outerModifier.testTag("workspace_floating_window")
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PtiloFloatingBubbleStrip(
                                manager = manager,
                                settings = settings,
                                vertical = false,
                                fused = true,
                                onSelectWorkspace = onSelectWorkspace,
                                onExpandFullscreen = onExpandFullscreen,
                                onCollapseToFeed = onCollapseToFeed,
                                onCloseActiveWorkspace = onCloseActiveWorkspace,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colorScheme.outlineVariant.copy(alpha = 0.55f))
                            )
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                content()
                            }
                        }
                    }
                }

                else -> {
                    // 手机悬浮式：顶部紧凑独立胶囊 + 下方大圆角悬浮窗口
                    Column(
                        modifier = outerModifier,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PtiloFloatingBubbleStrip(
                            manager = manager,
                            settings = settings,
                            vertical = false,
                            fused = false,
                            onSelectWorkspace = onSelectWorkspace,
                            onExpandFullscreen = onExpandFullscreen,
                            onCollapseToFeed = onCollapseToFeed,
                            onCloseActiveWorkspace = onCloseActiveWorkspace
                        )
                        FloatingWindowSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("workspace_floating_window")
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingWindowSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null
        ) {},
        content = content
    )
}

/**
 * 悬浮台的多气泡与窗口控制条：
 * - [vertical] = true（桌面/平板左侧栏）：竖排气泡列表 + 底部/末端统一窗口操作（添加、全屏、收起、关闭）；
 * - [vertical] = false（手机顶栏）：横向气泡列表 + 右侧统一窗口操作；
 * - [fused] = true：无外边框阴影，以低对比色调容器直接融入窗体边缘；
 * - [fused] = false：独立悬浮胶囊样式。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloFloatingBubbleStrip(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    onSelectWorkspace: (String) -> Unit,
    onExpandFullscreen: () -> Unit,
    onCollapseToFeed: () -> Unit,
    onCloseActiveWorkspace: (() -> Unit)? = null,
    vertical: Boolean = false,
    fused: Boolean = false,
    modifier: Modifier = Modifier
) {
    val consumeClick = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
    ) {}

    val stripBody: @Composable () -> Unit = {
        if (vertical) {
            Column(
                modifier = Modifier
                    .then(if (fused) Modifier.fillMaxHeight().width(62.dp) else Modifier)
                    .padding(
                        horizontal = if (fused) 6.dp else 7.dp,
                        vertical = if (fused) 10.dp else 10.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .then(if (fused) Modifier.weight(1f, fill = true) else Modifier.weight(1f, fill = false))
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    manager.workspaces.forEach { ws ->
                        FloatingStripBubbleItem(
                            workspace = ws,
                            settings = settings,
                            selected = manager.selectedWorkspaceId == ws.workspaceId,
                            vertical = true,
                            onClick = { onSelectWorkspace(ws.workspaceId) }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(1.dp)
                        .background(colorScheme.outlineVariant.copy(alpha = 0.65f))
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FloatingStripActionButtons(
                        onExpandFullscreen = onExpandFullscreen,
                        onCollapseToFeed = onCollapseToFeed,
                        onCloseActiveWorkspace = onCloseActiveWorkspace
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .then(if (fused) Modifier.fillMaxWidth() else Modifier)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .then(if (fused) Modifier.weight(1f) else Modifier.weight(1f, fill = false))
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    manager.workspaces.forEach { ws ->
                        FloatingStripBubbleItem(
                            workspace = ws,
                            settings = settings,
                            selected = manager.selectedWorkspaceId == ws.workspaceId,
                            vertical = false,
                            onClick = { onSelectWorkspace(ws.workspaceId) }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(colorScheme.outlineVariant.copy(alpha = 0.65f))
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FloatingStripActionButtons(
                        onExpandFullscreen = onExpandFullscreen,
                        onCollapseToFeed = onCollapseToFeed,
                        onCloseActiveWorkspace = onCloseActiveWorkspace
                    )
                }
            }
        }
    }

    if (fused) {
        Box(
            modifier = modifier
                .background(colorScheme.surfaceContainerLow)
                .then(consumeClick)
                .testTag("workspace_floating_bubble_strip")
        ) {
            stripBody()
        }
    } else {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = modifier
                .then(consumeClick)
                .testTag("workspace_floating_bubble_strip")
        ) {
            stripBody()
        }
    }
}

@Composable
private fun FloatingStripBubbleItem(
    workspace: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    vertical: Boolean,
    onClick: () -> Unit
) {
    if (vertical) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .clip(shapes.medium)
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp)
                .semantics { contentDescription = "切换到 ${workspace.displayTitle}" }
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(if (selected) 16.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (selected) colorScheme.primary else Color.Transparent)
            )
            BubbleAvatarImage(
                workspace = workspace,
                settings = settings,
                selected = selected,
                sizeDp = 38.dp
            )
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .clip(shapes.medium)
                .clickable(onClick = onClick)
                .padding(horizontal = 2.dp)
                .semantics { contentDescription = "切换到 ${workspace.displayTitle}" }
        ) {
            BubbleAvatarImage(
                workspace = workspace,
                settings = settings,
                selected = selected,
                sizeDp = 36.dp
            )
            Box(
                modifier = Modifier
                    .width(if (selected) 16.dp else 4.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(if (selected) colorScheme.primary else Color.Transparent)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingStripActionButtons(
    onExpandFullscreen: () -> Unit,
    onCollapseToFeed: () -> Unit,
    onCloseActiveWorkspace: (() -> Unit)?
) {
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

    if (onCloseActiveWorkspace != null) {
        FilledTonalIconButton(
            onClick = onCloseActiveWorkspace,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer
            ),
            modifier = Modifier.size(36.dp).testTag("floating_strip_close")
        ) {
            Icon(
                painter = painterResource(Res.drawable.clear),
                contentDescription = "关闭当前工作区",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
