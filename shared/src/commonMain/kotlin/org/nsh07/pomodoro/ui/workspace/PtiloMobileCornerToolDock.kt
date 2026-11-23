package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.LocalExpressiveShapeProvider
import org.nsh07.pomodoro.ui.LocalPtiloStrings
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloTab
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled

private fun primaryCollapsedToolIcon(actions: PtiloCollapsedTopBarActions): DrawableResource {
    if (actions.enabledToolCount == 1) {
        return when {
            actions.showSearch -> Res.drawable.search
            actions.showQuickReview -> Res.drawable.play
            actions.showSync -> Res.drawable.backup
            actions.showDownloads -> Res.drawable.download
            actions.showSettings -> Res.drawable.settings
            else -> Res.drawable.pfp
        }
    }
    return Res.drawable.grid_view
}

/**
 * 手机端无工作区气泡时，收起后的顶部标题栏工具悬浮按钮（锚定在底栏右上方）：
 * - 采用 MD3E 柔和方圆/有机形变轮廓与弹簧按压缩放；
 * - 存在下载任务时展示角标；点击后弹簧展开已启用的顶栏工具栏。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFloatingToolsBubble(
    actions: PtiloCollapsedTopBarActions,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!actions.hasAnyTool) return
    val motion = motionScheme
    val provider = LocalExpressiveShapeProvider.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "floating_tools_scale"
    )
    val cornerDp by animateDpAsState(
        targetValue = if (pressed) 12.dp else 20.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "floating_tools_corner"
    )
    val bubbleShape: Shape = if (provider.isRoleEnabled(ExpressiveShapeRole.FEATURE_BADGE)) {
        rememberInteractiveRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            interactionSource = interaction,
            groupKey = "floating_tools_bubble",
            index = 0
        )
    } else {
        RoundedCornerShape(cornerDp)
    }

    val badgeCount = if (actions.showDownloads) actions.activeDownloadCount else 0

    Surface(
        shape = bubbleShape,
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(bubbleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onExpand()
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "展开收起的标题栏工具（共 ${actions.enabledToolCount} 项）"
            }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(primaryCollapsedToolIcon(actions)),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .clearAndSetSemantics {}
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

/**
 * 手机端底栏右上角融合胶囊：
 * - 当标题栏未收起时，平滑保持为经典的 56dp 圆形工作区气泡；
 * - 当标题栏随上滑收起且存在可用工具时，通过弹簧形变横向延展为一体式 MD3E 融合胶囊，
 *   左侧承载收起的标题栏工具入口，右侧无缝融合当前工作区头像与角标。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFusedCornerCapsule(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    collapsedTopBarActions: PtiloCollapsedTopBarActions?,
    onExpand: () -> Unit,
    onSelectWorkspace: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return
    val motion = motionScheme
    val haptic = LocalHapticFeedback.current
    val current = manager.activeWorkspace ?: manager.workspaces.first()
    val focused = manager.isWorkspaceFocused && current.workspaceId == manager.selectedWorkspaceId
    val showFusedTools = collapsedTopBarActions != null && collapsedTopBarActions.hasAnyTool
    // A lone bubble has nothing to choose: one tap goes straight back to that workspace.
    val returnDirectly = manager.workspaces.size == 1 && !showFusedTools

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "fused_capsule_scale"
    )
    val container by animateColorAsState(
        targetValue = if (focused) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
        animationSpec = motion.fastEffectsSpec(),
        label = "fused_capsule_bg"
    )
    val border by animateColorAsState(
        targetValue = when {
            focused -> colorScheme.primary
            showFusedTools -> colorScheme.primary.copy(alpha = 0.42f)
            else -> colorScheme.outlineVariant
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "fused_capsule_border"
    )
    val toolChipCorner by animateDpAsState(
        targetValue = if (pressed) 11.dp else 18.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "fused_tool_corner"
    )

    val downloadBadge = if (collapsedTopBarActions?.showDownloads == true) collapsedTopBarActions.activeDownloadCount else 0

    val clickSemanticsModifier = modifier
        .testTag("workspace_fused_capsule")
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = if (returnDirectly) {
                "点击返回 ${current.displayTitle}"
            } else if (showFusedTools) {
                "已融合标题栏工具与 ${manager.workspaces.size} 个工作区气泡，点击展开"
            } else {
                "画师工作区气泡，当前 ${manager.workspaces.size} 个，点击展开"
            }
        }

    if (!showFusedTools) {
        // 独立气泡形态：不套外层椭圆边框，直接展现工作区气泡自身的 Expressive 头像形状
        Box(
            modifier = clickSemanticsModifier
                .size(52.dp)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(bounded = false, radius = 28.dp),
                    role = Role.Button
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (returnDirectly) onSelectWorkspace(current.workspaceId) else onExpand()
                },
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.clearAndSetSemantics {}) {
                BubbleAvatarImage(
                    workspace = current,
                    settings = settings,
                    selected = focused,
                    sizeDp = 46.dp
                )
            }
            if (manager.workspaces.size > 1) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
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
        return
    }

    Surface(
        shape = CircleShape,
        color = container,
        contentColor = if (focused) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, border),
        modifier = clickSemanticsModifier
            .height(56.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onExpand()
            }
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(
                visible = true,
                enter = expandHorizontally(motion.defaultSpatialSpec(), expandFrom = Alignment.End) +
                    fadeIn(motion.fastEffectsSpec()) +
                    scaleIn(motion.fastSpatialSpec(), initialScale = 0.78f),
                exit = shrinkHorizontally(motion.defaultSpatialSpec(), shrinkTowards = Alignment.End) +
                    fadeOut(motion.fastEffectsSpec()) +
                    scaleOut(motion.fastSpatialSpec(), targetScale = 0.78f)
            ) {
                if (collapsedTopBarActions != null) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(toolChipCorner))
                            .background(colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(primaryCollapsedToolIcon(collapsedTopBarActions)),
                            contentDescription = null,
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        if (downloadBadge > 0) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 2.dp, end = 2.dp)
                                    .clearAndSetSemantics {}
                            ) {
                                Text(
                                    text = if (downloadBadge > 99) "99+" else "$downloadBadge",
                                    style = typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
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
}

/**
 * 展开态标题栏快捷工具栏：
 * - 独立模式（无工作区气泡）：自带 Expressive 悬浮卡片容器，包含所有已启用的顶栏功能 + 恢复顶栏 + 收起按钮；
 * - 融合模式（存在工作区气泡）：无缝嵌入工作区气泡展开面板上方，共享同一圆角容器与弹簧动效。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun PtiloExpandedTopBarToolsStrip(
    actions: PtiloCollapsedTopBarActions,
    settings: PtiloSettings,
    fused: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!actions.hasAnyTool) return
    val strings = LocalPtiloStrings.current

    val stripContent: @Composable () -> Unit = {
        FlowRow(
            modifier = Modifier.padding(
                horizontal = if (fused) 10.dp else 12.dp,
                vertical = if (fused) 8.dp else 10.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (actions.showSearch) {
                ExpressiveCollapsedToolTile(
                    icon = Res.drawable.search,
                    label = strings.tabSearch,
                    selected = actions.activeTab == PtiloTab.SEARCH,
                    badgeCount = 0,
                    onClick = {
                        onDismiss()
                        actions.onOpenSearch()
                    }
                )
            }
            if (actions.showQuickReview) {
                ExpressiveCollapsedToolTile(
                    icon = Res.drawable.play,
                    label = strings.tabQuickReview,
                    selected = actions.activeTab == PtiloTab.QUICK_REVIEW,
                    badgeCount = 0,
                    onClick = {
                        onDismiss()
                        actions.onOpenQuickReview()
                    }
                )
            }
            if (actions.showSync) {
                ExpressiveCollapsedToolTile(
                    icon = Res.drawable.backup,
                    label = if (actions.isSyncing) "同步中…" else "同步",
                    selected = actions.isSyncing,
                    badgeCount = 0,
                    onClick = {
                        onDismiss()
                        actions.onTriggerSync()
                    }
                )
            }
            if (actions.showDownloads) {
                ExpressiveCollapsedToolTile(
                    icon = Res.drawable.download,
                    label = strings.tabDownloads,
                    selected = actions.activeTab == PtiloTab.DOWNLOADS || actions.activeDownloadCount > 0,
                    badgeCount = actions.activeDownloadCount,
                    onClick = {
                        onDismiss()
                        actions.onOpenDownloads()
                    }
                )
            }
            if (actions.showSettings) {
                ExpressiveCollapsedToolTile(
                    icon = if (actions.activeTab == PtiloTab.SETTINGS) Res.drawable.settings_filled else Res.drawable.settings,
                    label = strings.tabSettings,
                    selected = actions.activeTab == PtiloTab.SETTINGS,
                    badgeCount = 0,
                    onClick = {
                        onDismiss()
                        actions.onOpenSettings()
                    }
                )
            }
            if (actions.showAccount) {
                ExpressiveCollapsedAccountTile(
                    actions = actions,
                    settings = settings,
                    onClick = {
                        onDismiss()
                        actions.onAccountClick()
                    }
                )
            }

            // 一键展开顶栏按钮（旋转箭头向上）
            FilledTonalIconButton(
                onClick = {
                    onDismiss()
                    actions.onRestoreTopBar()
                },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "展开顶部标题栏" }
            ) {
                Icon(
                    painter = painterResource(Res.drawable.arrow_down),
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = 180f }
                )
            }

            if (!fused) {
                FilledTonalIconButton(
                    onClick = onDismiss,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "收起标题栏工具" }
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (fused) {
        Box(modifier = modifier) {
            stripContent()
        }
    } else {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainer,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = modifier.widthIn(max = 340.dp)
        ) {
            stripContent()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveCollapsedToolTile(
    icon: DrawableResource,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val motion = motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "collapsed_tool_scale"
    )
    val cornerDp by animateDpAsState(
        targetValue = if (pressed) 10.dp else 16.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "collapsed_tool_corner"
    )
    val container by animateColorAsState(
        targetValue = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = motion.fastEffectsSpec(),
        label = "collapsed_tool_bg"
    )
    val content by animateColorAsState(
        targetValue = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = motion.fastEffectsSpec(),
        label = "collapsed_tool_fg"
    )

    val tileShape = RoundedCornerShape(cornerDp)
    BadgedBox(
        badge = {
            if (badgeCount > 0) {
                Badge(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ) {
                    Text(if (badgeCount > 99) "99+" else "$badgeCount")
                }
            }
        }
    ) {
        Surface(
            shape = tileShape,
            color = container,
            contentColor = content,
            modifier = Modifier
                .height(48.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(tileShape)
                .clickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    role = Role.Button,
                    onClick = onClick
                )
                .semantics {
                    role = Role.Button
                    contentDescription = label
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveCollapsedAccountTile(
    actions: PtiloCollapsedTopBarActions,
    settings: PtiloSettings,
    onClick: () -> Unit
) {
    val motion = motionScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = motion.fastSpatialSpec(),
        label = "collapsed_account_scale"
    )
    val cornerDp by animateDpAsState(
        targetValue = if (pressed) 10.dp else 16.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "collapsed_account_corner"
    )
    val activeAcc = actions.authStatus?.activeAccount
    val tileShape = RoundedCornerShape(cornerDp)

    Surface(
        shape = tileShape,
        color = colorScheme.surfaceContainerHigh,
        contentColor = colorScheme.onSurface,
        modifier = Modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(tileShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                role = Role.Button
                contentDescription = activeAcc?.userName ?: "账号"
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (activeAcc != null) {
                PtiloAuthorAvatar(
                    avatarUrl = activeAcc.avatarUrl,
                    authorName = activeAcc.userName,
                    settings = settings,
                    size = 24.dp,
                    groupKey = "collapsed_topbar_account",
                    shapeIndex = 0
                )
            } else {
                Icon(
                    painter = painterResource(Res.drawable.pfp),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = activeAcc?.userName?.take(8) ?: "账号",
                style = typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
