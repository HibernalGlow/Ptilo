package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

@Composable
internal actual fun Modifier.ptiloTagMenuClickable(
    onClick: () -> Unit,
    onOpenMenu: (() -> Unit)?,
    interactionSource: MutableInteractionSource?,
    onClickLabel: String?,
    role: Role?
): Modifier = combinedClickable(
    interactionSource = interactionSource,
    onClick = onClick,
    onClickLabel = onClickLabel,
    role = role,
    onLongClick = onOpenMenu,
    onLongClickLabel = if (onOpenMenu != null) "打开标签菜单" else null
)

internal actual val ptiloPreferRightClickMenu: Boolean = false

@Composable
internal actual fun Modifier.ptiloSecondaryMenuTrigger(
    onOpenMenu: (() -> Unit)?
): Modifier = this
