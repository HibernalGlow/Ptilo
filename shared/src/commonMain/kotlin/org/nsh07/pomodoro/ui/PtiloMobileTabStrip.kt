package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 窄屏安全的分段 / 页签导航条。
 *
 * `SingleChoiceSegmentedButtonRow` 在手机上会把按钮压窄，`maxLines = 1` 的文字被直接裁切
 * （例如「为你推荐」只剩「为你」、「浏览历史」只剩「浏览历」）。手机端统一改用可横向滚动的
 * 胶囊标签：每个标签按内容宽度完整显示，超出屏幕时横向滚动，选中项自动滚入可视区域。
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

@Composable
fun PtiloMobileTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        },
        shape = CircleShape,
        modifier = modifier
    )
}
