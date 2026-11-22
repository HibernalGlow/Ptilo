package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 窄屏安全的 Tomato Expressive 分段 / 页签导航条：
 * - 手机端可横向滚动并自动滚动至选中项，避免文字裁切；
 * - 每个页签采用 M3E `ToggleButton` 状态形变（未选中方圆 `shapes.medium` → 按压 `shapes.small` → 选中胶囊 `CircleShape`）。
 */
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
    modifier: Modifier = Modifier
) {
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        colors = ToggleButtonDefaults.colors(
            containerColor = colorScheme.surfaceContainerHigh,
            contentColor = colorScheme.onSurfaceVariant,
            checkedContainerColor = colorScheme.primaryContainer,
            checkedContentColor = colorScheme.onPrimaryContainer
        ),
        shapes = ToggleButtonShapes(
            shape = shapes.medium,
            pressedShape = shapes.small,
            checkedShape = CircleShape
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
