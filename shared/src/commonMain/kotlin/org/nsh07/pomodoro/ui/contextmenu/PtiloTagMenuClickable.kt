package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** Primary activation keeps normal click semantics; the tag menu follows the platform gesture. */
@Composable
internal expect fun Modifier.ptiloTagMenuClickable(
    onClick: () -> Unit,
    onOpenMenu: (() -> Unit)?,
    interactionSource: MutableInteractionSource? = null,
    onClickLabel: String? = null,
    role: Role? = null
): Modifier
