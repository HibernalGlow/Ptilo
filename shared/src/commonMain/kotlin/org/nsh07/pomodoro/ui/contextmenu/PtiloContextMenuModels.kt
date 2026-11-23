package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.DrawableResource

/**
 * 菜单项的固定（Pin）区域位置：
 * - [TOP]：固定在菜单顶部
 * - [NONE]：普通菜单项区域（默认）
 * - [BOTTOM]：固定在菜单底部
 */
enum class PinLocation {
    TOP,
    NONE,
    BOTTOM
}

/**
 * 点击菜单项后的关闭策略：
 * - [DISMISS_ALL]：立即关闭整个上下文菜单（默认）
 * - [KEEP_OPEN]：保持菜单打开状态（如复选框切换、原地子菜单展开等）
 */
enum class MenuDismissPolicy {
    DISMISS_ALL,
    KEEP_OPEN
}

/**
 * 菜单项的选择类型：
 * - [NONE]：普通操作项
 * - [RADIO]：单选项（互斥）
 * - [CHECKBOX]：多选项（可独立勾选）
 */
enum class MenuItemSelectionType {
    NONE,
    RADIO,
    CHECKBOX
}

/**
 * 菜单项树形数据模型：
 * 支持多级嵌套子菜单（原地垂直展开）、双端 Pin、图标、选中态、禁用态与自定义样式。
 */
@Immutable
data class PtiloContextMenuItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val icon: DrawableResource? = null,
    val iconContent: (@Composable () -> Unit)? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val badgeText: String? = null,
    val badgeContainerColor: Color? = null,
    val badgeContentColor: Color? = null,
    val children: List<PtiloContextMenuItem> = emptyList(),
    val selectionType: MenuItemSelectionType = MenuItemSelectionType.NONE,
    val isSelected: Boolean = false,
    val isEnabled: Boolean = true,
    val isVisible: Boolean = true,
    val isDestructive: Boolean = false,
    val isEmphasized: Boolean = false,
    val defaultPinLocation: PinLocation = PinLocation.NONE,
    val dismissPolicy: MenuDismissPolicy = MenuDismissPolicy.DISMISS_ALL,
    val onClick: (() -> Unit)? = null
) {
    val hasChildren: Boolean
        get() = children.isNotEmpty()
}

/**
 * 菜单分组（带可选组标签）
 */
@Immutable
data class PtiloContextMenuSection(
    val id: String,
    val title: String? = null,
    val items: List<PtiloContextMenuItem>
)
