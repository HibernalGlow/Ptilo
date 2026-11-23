package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * 窄屏安全的 Material 3 Expressive Connected Button Group 导航条：
 * - 手机端可横向滚动并自动滚动至选中项，避免文字裁切；
 * - 相邻项以 `ConnectedSpaceBetween` 紧凑衔接，首尾呈半椭圆朝向，选中态平滑形变为完整椭圆。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMobileTabStrip(
    selectedIndex: Int,
    itemCount: Int,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    val state = rememberLazyListState()

    LaunchedEffect(selectedIndex, itemCount) {
        if (selectedIndex in 0 until itemCount) {
            state.animateScrollToItem(selectedIndex)
        }
    }

    LazyRow(
        state = state,
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMobileTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int = -1,
    count: Int = 0,
    icon: DrawableResource? = null
) {
    val resolvedShapes = if (index in 0 until count) {
        ptiloConnectedTabShapes(index, count)
    } else {
        ToggleButtonShapes(
            shape = shapes.medium,
            pressedShape = shapes.small,
            checkedShape = CircleShape
        )
    }
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        colors = ToggleButtonDefaults.colors(
            containerColor = colorScheme.surfaceContainerHigh,
            contentColor = colorScheme.onSurfaceVariant,
            checkedContainerColor = colorScheme.primaryContainer,
            checkedContentColor = colorScheme.onPrimaryContainer
        ),
        shapes = resolvedShapes,
        contentPadding = PaddingValues(
            horizontal = if (icon != null) 10.dp else 14.dp,
            vertical = 6.dp
        ),
        modifier = modifier.semantics { role = Role.Tab }
    ) {
        if (icon != null) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
