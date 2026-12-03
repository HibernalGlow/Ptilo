package org.nsh07.pomodoro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.recommend

/** 单个自适应分段项：图标始终显示，文字在空间不足时自动隐藏。 */
data class PtiloSegmentedTab(
    val label: String,
    val icon: DrawableResource,
    val selected: Boolean,
    val onClick: () -> Unit
)

/**
 * 返回 Material 3 Expressive Connected Button Group 的位置形变轮廓：
 * - 首项外侧左半椭圆、内侧小圆角；
 * - 中间项双侧小圆角；
 * - 末项外侧右半椭圆、内侧小圆角；
 * - 选中态统一平滑弹簧形变为完整胶囊/椭圆，无需外层大椭圆包裹。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ptiloConnectedTabShapes(index: Int, count: Int): ToggleButtonShapes = when {
    count <= 1 -> ToggleButtonShapes(
        shape = androidx.compose.foundation.shape.CircleShape,
        pressedShape = androidx.compose.material3.MaterialTheme.shapes.small,
        checkedShape = androidx.compose.foundation.shape.CircleShape
    )
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    index == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

/**
 * Material 3 Expressive 自适应 Connected Button Group 分段 Tab：
 * - 去掉外层大椭圆容器，由相邻 `ToggleButton` 以 `ConnectedSpaceBetween` 直接衔接；
 * - 首尾呈半椭圆朝向，选中态平滑形变为完整椭圆，按压具备弹簧反馈；
 * - 宽度足够时显示「图标 + 文字」，窄屏自动退化为「纯图标」，避免文字被裁切。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloAdaptiveSegmentedTabs(
    tabs: List<PtiloSegmentedTab>,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    forceIconOnly: Boolean = false,
    compact: Boolean = false
) {
    if (tabs.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val textStyle = if (compact) typography.labelMedium else typography.labelLarge
    val density = LocalDensity.current
    val iconSize = if (compact) 16.dp else 18.dp
    val gap = if (compact) 4.dp else ButtonDefaults.IconSpacing
    val horizontalPadding = if (compact) 18.dp else 30.dp
    val spacingPx = with(density) { (ButtonGroupDefaults.ConnectedSpaceBetween * (tabs.size - 1)).toPx() }
    val safetyBufferPx = with(density) { 4.dp.toPx() }

    var availableWidthPx by remember { mutableIntStateOf(-1) }
    val maxLabelWidthPx = remember(tabs, textStyle) {
        val boldStyle = textStyle.copy(fontWeight = FontWeight.Bold)
        tabs.maxOf { tab ->
            textMeasurer.measure(tab.label, boldStyle).size.width.toFloat()
        }
    }
    val showLabels = if (availableWidthPx < 0) {
        !forceIconOnly
    } else {
        ptiloShowTabLabels(
            availableWidthPx = (availableWidthPx.toFloat() - spacingPx).coerceAtLeast(0f),
            tabCount = tabs.size,
            maxLabelWidthPx = maxLabelWidthPx + safetyBufferPx,
            iconWidthPx = with(density) { iconSize.toPx() },
            gapPx = with(density) { gap.toPx() },
            horizontalPaddingPx = with(density) { horizontalPadding.toPx() },
            forceIconOnly = forceIconOnly
        )
    }

    // 使用普通 Box + Modifier.layout 采集可用宽度，避免 BoxWithConstraints(SubcomposeLayout)
    // 在 SegmentedListItem / DropdownMenu 等查询 IntrinsicSize 的容器内崩溃。
    Box(
        modifier = modifier.layout { measurable, constraints ->
            val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else -1
            if (maxW != availableWidthPx) availableWidthPx = maxW
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) {
                placeable.placeRelative(0, 0)
            }
        }
    ) {

        Row(
            modifier = (if (fillWidth) Modifier.fillMaxWidth() else Modifier).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                ToggleButton(
                    checked = tab.selected,
                    onCheckedChange = { tab.onClick() },
                    shapes = ptiloConnectedTabShapes(index, tabs.size),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        checkedContainerColor = colorScheme.primaryContainer,
                        checkedContentColor = colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(
                        horizontal = if (showLabels) (if (compact) 8.dp else 14.dp) else (if (compact) 6.dp else 10.dp),
                        vertical = if (compact) 6.dp else 8.dp
                    ),
                    modifier = (if (fillWidth) Modifier.weight(1f) else Modifier)
                        .heightIn(min = if (compact) 36.dp else 40.dp)
                        .semantics { role = Role.Tab }
                ) {
                    Icon(
                        painter = painterResource(tab.icon),
                        contentDescription = if (showLabels) null else tab.label,
                        modifier = Modifier.size(iconSize)
                    )
                    if (showLabels) {
                        Spacer(Modifier.width(gap))
                        Text(
                            text = tab.label,
                            style = textStyle.copy(
                                fontWeight = if (tab.selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 通用 Material 3 Expressive Connected Button Group Tab 行：
 * - 取代旧版 `SingleChoiceSegmentedButtonRow` 与 `PrimaryTabRow`，无外层椭圆容器；
 * - 支持首尾半椭圆朝向与选中态完整椭圆形变，可选 `fillWidth` 等宽或 `scrollable` 横向滚动；
 * - 支持 `adaptiveLabels`：当提供 `leadingIcon` 且横向空间不足时，自动自适应退化为「纯图标」带 Tooltip，避免文字截断遮挡。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun <T> PtiloConnectedTabGroup(
    items: List<T>,
    selectedItem: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    scrollable: Boolean = false,
    containerColor: Color = colorScheme.surfaceContainerHigh,
    contentColor: Color = colorScheme.onSurfaceVariant,
    checkedContainerColor: Color = colorScheme.primaryContainer,
    checkedContentColor: Color = colorScheme.onPrimaryContainer,
    leadingIcon: ((T) -> DrawableResource?)? = null,
    adaptiveLabels: Boolean = leadingIcon != null,
    compact: Boolean = false,
    wrapWhenNarrow: Boolean = false,
    itemEnabled: (T) -> Boolean = { true },
    itemModifier: (T) -> Modifier = { Modifier }
) {
    if (items.isEmpty()) return

    if (adaptiveLabels || wrapWhenNarrow) {
        val textMeasurer = rememberTextMeasurer()
        val textStyle = if (compact) typography.labelMedium else typography.labelLarge
        val density = LocalDensity.current
        val iconSize = if (compact) 14.dp else 16.dp
        val gap = if (compact) 4.dp else 6.dp
        val horizontalPadding = if (compact) 20.dp else 28.dp

        var availableWidthPx by remember { mutableIntStateOf(-1) }
        val maxLabelWidthPx = remember(items, label, textStyle) {
            items.maxOfOrNull { item ->
                textMeasurer.measure(label(item), textStyle).size.width.toFloat()
            } ?: 0f
        }
        val iconWidthPx = with(density) { iconSize.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val horizPadPx = with(density) { horizontalPadding.toPx() }
        val spacingPx = with(density) { (ButtonGroupDefaults.ConnectedSpaceBetween * (items.size - 1)).toPx() }
        val totalRequiredWidthPx = items.sumOf { item ->
            val w = textMeasurer.measure(label(item), textStyle).size.width.toFloat()
            val iconW = if (leadingIcon?.invoke(item) != null) iconWidthPx + gapPx else 0f
            (w + iconW + horizPadPx).toDouble()
        }.toFloat() + spacingPx
        val equalCellNeededPx = items.size * (
            maxLabelWidthPx + (if (leadingIcon != null) iconWidthPx + gapPx else 0f) + horizPadPx
            ) + spacingPx
        val availablePx = if (availableWidthPx > 0) availableWidthPx.toFloat() else -1f
        val shouldWrap = wrapWhenNarrow &&
            availablePx > 0f &&
            (if (fillWidth) equalCellNeededPx > availablePx + 2f else totalRequiredWidthPx > availablePx + 2f)

        val showLabels = if (adaptiveLabels && leadingIcon != null) {
            if (availablePx <= 0f) {
                true
            } else {
                ptiloShowTabLabels(
                    availableWidthPx = availablePx,
                    tabCount = items.size,
                    maxLabelWidthPx = maxLabelWidthPx,
                    iconWidthPx = iconWidthPx,
                    gapPx = gapPx,
                    horizontalPaddingPx = horizPadPx,
                    forceIconOnly = false
                )
            }
        } else {
            true
        }

        // 使用普通 Box + Modifier.layout 采集可用宽度，避免 BoxWithConstraints(SubcomposeLayout)
        // 在 SegmentedListItem / DropdownMenu 等查询 IntrinsicSize 的容器内崩溃。
        Box(
            modifier = modifier.layout { measurable, constraints ->
                val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else -1
                if (maxW != availableWidthPx) availableWidthPx = maxW
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    placeable.placeRelative(0, 0)
                }
            }
        ) {

            if (shouldWrap) {
                PtiloWrappedOptionGroup(
                    items = items,
                    selectedItem = selectedItem,
                    label = label,
                    onSelect = onSelect,
                    containerColor = containerColor,
                    contentColor = contentColor,
                    checkedContainerColor = checkedContainerColor,
                    checkedContentColor = checkedContentColor,
                    leadingIcon = leadingIcon,
                    compact = compact,
                    itemEnabled = itemEnabled,
                    itemModifier = itemModifier
                )
            } else {
                PtiloConnectedTabGroupContent(
                    items = items,
                    selectedItem = selectedItem,
                    label = label,
                    onSelect = onSelect,
                    modifier = Modifier,
                    fillWidth = fillWidth,
                    scrollable = scrollable,
                    containerColor = containerColor,
                    contentColor = contentColor,
                    checkedContainerColor = checkedContainerColor,
                    checkedContentColor = checkedContentColor,
                    leadingIcon = leadingIcon,
                    showLabels = showLabels,
                    compact = compact,
                    itemEnabled = itemEnabled,
                    itemModifier = itemModifier
                )
            }
        }
    } else {
        PtiloConnectedTabGroupContent(
            items = items,
            selectedItem = selectedItem,
            label = label,
            onSelect = onSelect,
            modifier = modifier,
            fillWidth = fillWidth,
            scrollable = scrollable,
            containerColor = containerColor,
            contentColor = contentColor,
            checkedContainerColor = checkedContainerColor,
            checkedContentColor = checkedContentColor,
            leadingIcon = leadingIcon,
            showLabels = true,
            compact = compact,
            itemEnabled = itemEnabled,
            itemModifier = itemModifier
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun <T> PtiloWrappedOptionGroup(
    items: List<T>,
    selectedItem: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    containerColor: Color,
    contentColor: Color,
    checkedContainerColor: Color,
    checkedContentColor: Color,
    leadingIcon: ((T) -> DrawableResource?)?,
    compact: Boolean,
    itemEnabled: (T) -> Boolean,
    itemModifier: (T) -> Modifier
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            val selected = item == selectedItem
            val iconRes = leadingIcon?.invoke(item)
            val itemLabel = label(item)
            ToggleButton(
                checked = selected,
                onCheckedChange = { onSelect(item) },
                enabled = itemEnabled(item),
                shapes = ToggleButtonShapes(
                    shape = CircleShape,
                    pressedShape = ToggleButtonDefaults.pressedShape,
                    checkedShape = CircleShape
                ),
                colors = ToggleButtonDefaults.colors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    checkedContainerColor = checkedContainerColor,
                    checkedContentColor = checkedContentColor
                ),
                contentPadding = PaddingValues(
                    horizontal = if (compact) 10.dp else 14.dp,
                    vertical = if (compact) 5.dp else 8.dp
                ),
                modifier = itemModifier(item)
                    .heightIn(min = if (compact) 34.dp else 40.dp)
                    .semantics {
                        role = Role.Tab
                        contentDescription = itemLabel
                    }
            ) {
                if (iconRes != null) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                    )
                    Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
                }
                Text(
                    text = itemLabel,
                    style = (if (compact) typography.labelMedium else typography.labelLarge).copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> PtiloConnectedTabGroupContent(
    items: List<T>,
    selectedItem: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier,
    fillWidth: Boolean,
    scrollable: Boolean,
    containerColor: Color,
    contentColor: Color,
    checkedContainerColor: Color,
    checkedContentColor: Color,
    leadingIcon: ((T) -> DrawableResource?)?,
    showLabels: Boolean,
    compact: Boolean,
    itemEnabled: (T) -> Boolean,
    itemModifier: (T) -> Modifier
) {
    val isScrollable = scrollable && !fillWidth
    val scrollState = if (isScrollable) rememberScrollState() else null
    val fadeModifier = if (scrollState != null) {
        Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (scrollState.canScrollForward && size.width > 24f) {
                    val fadeWidthPx = 24.dp.toPx().coerceAtMost(size.width * 0.2f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startX = size.width - fadeWidthPx,
                            endX = size.width
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
            }
    } else {
        Modifier
    }
    val rowModifier = modifier
        .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        .then(fadeModifier)
        .then(if (scrollState != null) Modifier.horizontalScroll(scrollState) else Modifier)
        .then(if (scrollState != null) Modifier.padding(end = 12.dp) else Modifier)
        .selectableGroup()

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val selected = item == selectedItem
            val iconRes = leadingIcon?.invoke(item)
            val itemLabel = label(item)
            val tooltipState = rememberTooltipState()

            val tabButton: @Composable () -> Unit = {
                ToggleButton(
                    checked = selected,
                    onCheckedChange = { onSelect(item) },
                    enabled = itemEnabled(item),
                    shapes = ptiloConnectedTabShapes(index, items.size),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = containerColor,
                        contentColor = contentColor,
                        checkedContainerColor = checkedContainerColor,
                        checkedContentColor = checkedContentColor
                    ),
                    contentPadding = PaddingValues(
                        horizontal = when {
                            !showLabels -> if (compact) 8.dp else 10.dp
                            compact -> 10.dp
                            else -> 14.dp
                        },
                        vertical = if (compact) 4.dp else 8.dp
                    ),
                    modifier = itemModifier(item)
                        .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                        .heightIn(min = if (compact) 34.dp else 40.dp)
                        .semantics {
                            role = Role.Tab
                            contentDescription = itemLabel
                        }
                ) {
                    if (iconRes != null) {
                        Icon(
                            painter = painterResource(iconRes),
                            contentDescription = if (showLabels) null else itemLabel,
                            modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                        )
                    }
                    if (showLabels) {
                        if (iconRes != null) {
                            Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
                        }
                        Text(
                            text = itemLabel,
                            style = (if (compact) typography.labelMedium else typography.labelLarge).copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!showLabels) {
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                    tooltip = { PlainTooltip { Text(itemLabel) } },
                    state = tooltipState
                ) {
                    tabButton()
                }
            } else {
                tabButton()
            }
        }
    }
}

/**
 * 纯函数：给定可用宽度、Tab 数量与最长文字宽度，判断是否显示文字。
 * 供单元测试锁定"窄屏自动退化为图标"的行为。
 */
internal fun ptiloShowTabLabels(
    availableWidthPx: Float,
    tabCount: Int,
    maxLabelWidthPx: Float,
    iconWidthPx: Float,
    gapPx: Float,
    horizontalPaddingPx: Float,
    forceIconOnly: Boolean
): Boolean {
    if (forceIconOnly || tabCount <= 0 || availableWidthPx <= 0f) return false
    val perTabAvailable = availableWidthPx / tabCount
    val requiredPerTab = iconWidthPx + gapPx + maxLabelWidthPx + horizontalPaddingPx
    return perTabAvailable >= requiredPerTab
}

@Preview
@Composable
private fun PtiloAdaptiveSegmentedTabsLightPreview() {
    PtiloTomatoTheme(darkTheme = false, seedColor = Color(0xFF4F8A5B), blackTheme = false) {
        Surface(color = colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PtiloAdaptiveSegmentedTabs(
                    tabs = listOf(
                        PtiloSegmentedTab("插画", Res.drawable.palette, true, {}),
                        PtiloSegmentedTab("漫画", Res.drawable.recommend, false, {}),
                        PtiloSegmentedTab("小说", Res.drawable.mobile_text, false, {}),
                        PtiloSegmentedTab("热门", Res.drawable.label, false, {})
                    ),
                    fillWidth = true
                )
                PtiloConnectedTabGroup(
                    items = listOf("推荐内容", "热门标签"),
                    selectedItem = "热门标签",
                    label = { it },
                    onSelect = {},
                    fillWidth = true
                )
            }
        }
    }
}

@Preview
@Composable
private fun PtiloAdaptiveSegmentedTabsDarkPreview() {
    PtiloTomatoTheme(darkTheme = true, seedColor = Color(0xFF4F8A5B), blackTheme = false) {
        Surface(color = colorScheme.surfaceContainer) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PtiloConnectedTabGroup(
                    items = listOf("总览", "浏览", "兴趣", "发现", "图库"),
                    selectedItem = "兴趣",
                    label = { it },
                    onSelect = {},
                    scrollable = true
                )
            }
        }
    }
}
