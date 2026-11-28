package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/**
 * 标签胶囊的统一点击契约：
 * - 主键单击 / 点按 = [onClick]。普通模式下调用方传“打开标签菜单”，多选模式下传“切换选中”。
 * - [onOpenMenu] 是平台二级手势：Android 长按；桌面右键、`Shift + F10` 与无障碍自定义操作。
 */
@Composable
internal expect fun Modifier.ptiloTagMenuClickable(
    onClick: () -> Unit,
    onOpenMenu: (() -> Unit)?,
    interactionSource: MutableInteractionSource? = null,
    onClickLabel: String? = null,
    role: Role? = null
): Modifier

/** 桌面端优先提示并响应鼠标右键菜单，移动端提示并响应长按。 */
internal expect val ptiloPreferRightClickMenu: Boolean

/** 跨平台二级菜单触发器：桌面端监听鼠标右键与 Shift+F10，移动端保持原样由长按触发。 */
@Composable
internal expect fun Modifier.ptiloSecondaryMenuTrigger(
    onOpenMenu: (() -> Unit)?
): Modifier
