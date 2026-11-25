package org.nsh07.pomodoro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check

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

/**
 * 零滑动极速切换 Tab 栏（Material 3 Expressive 规范）：
 * - 彻底告别窄屏横向拖拽滑动：当前选中项展开为 [图标 + 名称 + ▾]，未选中项紧凑平铺为 [图标] 胶囊；
 * - 5 个 Tab 刚好在同一行内全量排开，用户可一键单点任何图标秒切（1 步直达）；
 * - 点击当前选中的 Tab 可就地弹出全量下拉菜单，清晰查看所有分类名称与实时数量徽章（2 步直达）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> PtiloQuickSwitchTabStrip(
    items: List<T>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    icon: (T) -> DrawableResource,
    modifier: Modifier = Modifier,
    count: ((T) -> Int)? = null
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = item == selectedItem
            val resolvedShapes = ptiloConnectedTabShapes(index, items.size)
            if (isSelected) {
                Box {
                    ToggleButton(
                        checked = true,
                        onCheckedChange = { menuExpanded = !menuExpanded },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                            checkedContainerColor = colorScheme.primaryContainer,
                            checkedContentColor = colorScheme.onPrimaryContainer
                        ),
                        shapes = resolvedShapes,
                        contentPadding = PaddingValues(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        modifier = Modifier.semantics {
                            role = Role.Tab
                            contentDescription = "${label(item)}，点击展开分类菜单"
                        }
                    ) {
                        Icon(
                            painter = painterResource(icon(item)),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label(item),
                            style = typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            painter = painterResource(Res.drawable.arrow_down),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = shapes.large,
                        containerColor = colorScheme.surfaceContainer
                    ) {
                        items.forEach { menuItem ->
                            val isCurrent = menuItem == selectedItem
                            val itemCount = count?.invoke(menuItem) ?: 0
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(icon(menuItem)),
                                        contentDescription = null,
                                        tint = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = label(menuItem),
                                            style = typography.bodyMedium.copy(
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                            ),
                                            color = if (isCurrent) colorScheme.primary else colorScheme.onSurface
                                        )
                                        if (itemCount > 0) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (isCurrent) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    text = "$itemCount",
                                                    style = typography.labelSmall,
                                                    color = if (isCurrent) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                trailingIcon = if (isCurrent) {
                                    {
                                        Icon(
                                            painter = painterResource(Res.drawable.check),
                                            contentDescription = "当前选中",
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    menuExpanded = false
                                    onSelect(menuItem)
                                }
                            )
                        }
                    }
                }
            } else {
                val tooltipText = buildString {
                    append(label(item))
                    val c = count?.invoke(item) ?: 0
                    if (c > 0) append(" ($c)")
                }
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                    tooltip = { PlainTooltip { Text(tooltipText) } },
                    state = rememberTooltipState()
                ) {
                    ToggleButton(
                        checked = false,
                        onCheckedChange = { onSelect(item) },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        ),
                        shapes = resolvedShapes,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 40.dp, minHeight = 40.dp)
                            .semantics {
                                role = Role.Tab
                                contentDescription = tooltipText
                            }
                    ) {
                        Icon(
                            painter = painterResource(icon(item)),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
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

