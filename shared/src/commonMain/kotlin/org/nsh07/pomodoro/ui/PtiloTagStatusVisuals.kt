package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.dnd
import tomato.shared.generated.resources.favorite

internal data class TagStatusColors(val container: Color, val content: Color, val accent: Color)

internal fun ColorScheme.tagStatusColors(kind: TagHighlightKind): TagStatusColors = when (kind) {
    TagHighlightKind.NORMAL -> TagStatusColors(surfaceContainerHigh, onSurfaceVariant, primary)
    TagHighlightKind.FAVORITE -> TagStatusColors(tertiaryContainer, onTertiaryContainer, tertiary)
    TagHighlightKind.BLOCKED -> TagStatusColors(errorContainer, onErrorContainer, error)
}

internal val TagHighlightKind.statusLabel: String
    get() = when (this) {
        TagHighlightKind.NORMAL -> "普通标签"
        TagHighlightKind.FAVORITE -> "已收藏标签"
        TagHighlightKind.BLOCKED -> "已屏蔽标签"
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun tagStatusShape(kind: TagHighlightKind, selected: Boolean = false): RoundedCornerShape {
    val radius = when (kind) {
        TagHighlightKind.NORMAL -> if (selected) 6.dp else 8.dp
        TagHighlightKind.FAVORITE -> if (selected) 12.dp else 18.dp
        TagHighlightKind.BLOCKED -> if (selected) 3.dp else 5.dp
    }
    val corner by animateDpAsState(radius, MaterialTheme.motionScheme.fastSpatialSpec(), label = "tag_status_shape")
    return RoundedCornerShape(corner.coerceAtLeast(0.dp))
}

/** Visual mark; interactive callers expose the status on the parent, not as a second focus target. */
@Composable
internal fun TagStatusMark(kind: TagHighlightKind, tint: Color, size: Dp, showHash: Boolean = true) {
    val icon = when (kind) {
        TagHighlightKind.NORMAL -> null
        TagHighlightKind.FAVORITE -> Res.drawable.favorite
        TagHighlightKind.BLOCKED -> Res.drawable.dnd
    }
    if (icon != null) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(size))
    } else if (showHash) {
        Text("#", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}
