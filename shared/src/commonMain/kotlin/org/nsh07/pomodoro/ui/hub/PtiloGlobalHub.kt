package org.nsh07.pomodoro.ui.hub

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.LocalExpressiveShapeProvider
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.nsh07.pomodoro.ui.workspace.BubbleAvatarImage
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.grid_view

/**
 * 全局上下文中枢的单个快捷动作项：
 * 由当前活跃页面按上下文动态注册，点击后自动收起中枢并执行操作。
 */
data class PtiloGlobalHubAction(
    val id: String,
    val label: String,
    val icon: DrawableResource,
    val selected: Boolean = false,
    val badgeCount: Int = 0,
    val isPrimary: Boolean = false,
    val onClick: () -> Unit
)

/**
 * 全局上下文中枢控制器：
 * 统一管理展开态与各页面动态注册的上下文操作，自动与后台工作区气泡及隐藏的顶栏工具融合。
 */
@Stable
class PtiloGlobalHubController {
    var expanded by mutableStateOf(false)
        private set

    private val registry = mutableStateMapOf<String, List<PtiloGlobalHubAction>>()

    val activeContextActions: List<PtiloGlobalHubAction>
        get() = registry.values.flatten().distinctBy { it.id }

    fun toggle() {
        expanded = !expanded
    }

    fun open() {
        expanded = true
    }

    fun dismiss() {
        expanded = false
    }

    fun register(ownerKey: String, actions: List<PtiloGlobalHubAction>) {
        if (actions.isEmpty()) registry.remove(ownerKey)
        else registry[ownerKey] = actions
    }

    fun unregister(ownerKey: String) {
        registry.remove(ownerKey)
    }
}

val LocalGlobalHubController = compositionLocalOf<PtiloGlobalHubController?> { null }

/**
 * 声明式向全局中枢注册当前页面的上下文动作；页面退出组合时自动注销。
 */
@Composable
fun RegisterGlobalHubActions(
    ownerKey: String,
    actions: List<PtiloGlobalHubAction>,
    enabled: Boolean = true
) {
    val controller = LocalGlobalHubController.current ?: return
    LaunchedEffect(controller, ownerKey, actions, enabled) {
        if (enabled) controller.register(ownerKey, actions)
        else controller.unregister(ownerKey)
    }
    DisposableEffect(controller, ownerKey) {
        onDispose { controller.unregister(ownerKey) }
    }
}

/**
 * 全局上下文 Expressive 触发按钮：
 * - 支持三种尺寸/场景：底栏内嵌（46dp）、底栏右侧独立大按钮（56dp，对齐 Rhythm 悬浮搜索 FAB）、标题栏内嵌（40dp）；
 * - 当存在后台工作区气泡且未展开时，平滑展示当前活跃气泡头像与数量角标；展开态旋转形变为关闭图标。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloGlobalHubTriggerButton(
    controller: PtiloGlobalHubController,
    workspaceManager: WorkspaceManager,
    settings: PtiloSettings,
    size: Dp = 48.dp,
    elevatedCompanionFab: Boolean = false,
    badgeCountOverride: Int = 0,
    /** 非空时由外部（如底部融合播放条）接管展开态，气泡自身不再读取控制器。 */
    expandedOverride: Boolean? = null,
    /** 非空时替换默认的「打开完整中枢」点击行为，用于把点击改为横向展开融合条。 */
    onClickOverride: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    val provider = LocalExpressiveShapeProvider.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val expanded = expandedOverride ?: controller.expanded
    val activeWorkspace = workspaceManager.activeWorkspace ?: workspaceManager.workspaces.firstOrNull()
    val workspaceCount = workspaceManager.workspaces.size
    val totalBadge = if (workspaceCount > 0) workspaceCount else badgeCountOverride

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.90f
            expanded -> 1.04f
            else -> 1f
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "global_hub_trigger_scale"
    )
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = motion.fastSpatialSpec(),
        label = "global_hub_trigger_rot"
    )
    val cornerDp by animateDpAsState(
        targetValue = when {
            pressed -> 12.dp
            expanded -> size / 2
            elevatedCompanionFab -> 20.dp
            else -> 16.dp
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "global_hub_trigger_corner"
    )
    val shape: Shape = if (!expanded && provider.isRoleEnabled(ExpressiveShapeRole.FEATURE_BADGE)) {
        rememberInteractiveRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            interactionSource = interaction,
            groupKey = "global_hub_trigger",
            index = 0
        )
    } else {
        RoundedCornerShape(cornerDp)
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            expanded -> colorScheme.primary
            elevatedCompanionFab -> colorScheme.primaryContainer
            else -> colorScheme.tertiaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "global_hub_trigger_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            expanded -> colorScheme.onPrimary
            elevatedCompanionFab -> colorScheme.onPrimaryContainer
            else -> colorScheme.onTertiaryContainer
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "global_hub_trigger_fg"
    )

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = if (elevatedCompanionFab) 6.dp else 2.dp,
        shadowElevation = if (elevatedCompanionFab) 10.dp else 0.dp,
        border = if (elevatedCompanionFab) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)) else null,
        modifier = modifier
            .testTag("ptilo_global_hub_trigger")
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (onClickOverride != null) onClickOverride() else controller.toggle()
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = if (expanded) {
                    "关闭全局快捷菜单与气泡"
                } else {
                    "打开全局快捷菜单与气泡（$workspaceCount 个工作区）"
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!expanded && activeWorkspace != null) {
                Box(modifier = Modifier.clearAndSetSemantics {}) {
                    BubbleAvatarImage(
                        workspace = activeWorkspace,
                        settings = settings,
                        selected = workspaceManager.isWorkspaceFocused,
                        sizeDp = (size - 8.dp).coerceAtLeast(28.dp)
                    )
                }
            } else {
                Icon(
                    painter = painterResource(if (expanded) Res.drawable.clear else Res.drawable.grid_view),
                    contentDescription = null,
                    modifier = Modifier
                        .size(if (elevatedCompanionFab) 24.dp else 21.dp)
                        .graphicsLayer { rotationZ = rotation }
                )
            }
            if (!expanded && totalBadge > 0) {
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
                        text = if (totalBadge > 99) "99+" else "$totalBadge",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}
