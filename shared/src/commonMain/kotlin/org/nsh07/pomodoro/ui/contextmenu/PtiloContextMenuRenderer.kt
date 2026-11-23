package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.edit

/**
 * 通用 Material 3 Expressive 上下文菜单渲染容器：
 * 1. 挂载 [PtiloAdaptivePopupPositioner] 动态自适应屏幕边界与可用空间；
 * 2. 具备深色/浅色大圆角浮层（largeIncreased 28dp）、Tonal elevation 与微描边；
 * 3. 内部原生支持「顶部 Pin、普通项、底部 Pin」三段独立布局与独立排序；
 * 4. 支持子菜单多级在容器内部「原地垂直展开与箭头同步旋转」，高度平滑形变；
 * 5. 提供防误触的独立「编辑与排序模式」，支持项的上移/下移/拖拽重排与 Pin 位置切换。
 */
@Composable
fun PtiloContextMenuContainer(
    state: PtiloContextMenuState,
    items: List<PtiloContextMenuItem>,
    modifier: Modifier = Modifier,
    headerTitle: String? = null,
    minWidth: Dp = 230.dp,
    maxWidth: Dp = 340.dp,
    maxHeight: Dp = 560.dp,
    onDismissRequest: () -> Unit = { state.dismiss() }
) {
    if (!state.isExpanded) return

    var placement by remember {
        mutableStateOf(PtiloMenuPlacementDecision(isPoppingUpward = false, isAligningToLeft = false))
    }

    val positioner = remember(state.anchorOffset) {
        PtiloAdaptivePopupPositioner(
            pressOffset = state.anchorOffset,
            onPlacementDecided = { placement = it }
        )
    }

    val transformOrigin = remember(placement) {
        TransformOrigin(
            pivotFractionX = if (placement.isAligningToLeft) 1.0f else 0.0f,
            pivotFractionY = if (placement.isPoppingUpward) 1.0f else 0.0f
        )
    }

    Popup(
        popupPositionProvider = positioner,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        var visible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { visible = true }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(motionScheme.fastEffectsSpec()) +
                scaleIn(motionScheme.defaultSpatialSpec(), transformOrigin = transformOrigin),
            exit = fadeOut(motionScheme.fastEffectsSpec()) +
                scaleOut(motionScheme.fastSpatialSpec(), transformOrigin = transformOrigin)
        ) {
            Surface(
                shape = shapes.largeIncreased,
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.38f)),
                modifier = modifier
                    .widthIn(min = minWidth, max = maxWidth)
                    .heightIn(max = maxHeight)
            ) {
                val (topItems, normalItems, bottomItems) = state.resolveStructuredItems(items)

                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
                ) {
                    // --- 顶部标题与编辑模式入口栏 ---
                    ContextMenuTopToolbar(
                        headerTitle = headerTitle,
                        isEditMode = state.isEditMode,
                        onToggleEditMode = { state.isEditMode = !state.isEditMode }
                    )

                    // --- 1. 顶部 Pin 区域 ---
                    if (topItems.isNotEmpty()) {
                        ContextMenuSectionBlock(
                            sectionLabel = "已固定置顶",
                            items = topItems,
                            state = state,
                            location = PinLocation.TOP,
                            depth = 0
                        )
                    }

                    // --- 2. 普通项区域 ---
                    if (normalItems.isNotEmpty()) {
                        if (topItems.isNotEmpty()) {
                            HorizontalDivider(
                                color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                        ContextMenuSectionBlock(
                            sectionLabel = if (topItems.isNotEmpty() || bottomItems.isNotEmpty()) "常规操作" else null,
                            items = normalItems,
                            state = state,
                            location = PinLocation.NONE,
                            depth = 0
                        )
                    }

                    // --- 3. 底部 Pin 区域 ---
                    if (bottomItems.isNotEmpty()) {
                        if (topItems.isNotEmpty() || normalItems.isNotEmpty()) {
                            HorizontalDivider(
                                color = colorScheme.outlineVariant.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                        ContextMenuSectionBlock(
                            sectionLabel = "已固定置底",
                            items = bottomItems,
                            state = state,
                            location = PinLocation.BOTTOM,
                            depth = 0
                        )
                    }
                }
            }
        }
    }
}

/**
 * 顶部标题与编辑模式切换工具条
 */
@Composable
private fun ContextMenuTopToolbar(
    headerTitle: String?,
    isEditMode: Boolean,
    onToggleEditMode: () -> Unit
) {
    if (headerTitle.isNullOrBlank() && !isEditMode) return

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        if (!headerTitle.isNullOrBlank()) {
            Text(
                text = if (isEditMode) "自定义排序与固定" else headerTitle,
                style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isEditMode) colorScheme.primary else colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        } else {
            Text(
                text = "自定义排序与固定",
                style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colorScheme.primary
            )
        }

        Surface(
            shape = CircleShape,
            color = if (isEditMode) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleEditMode)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Icon(
                    painter = painterResource(if (isEditMode) Res.drawable.check else Res.drawable.edit),
                    contentDescription = if (isEditMode) "完成编辑" else "自定义排序",
                    tint = if (isEditMode) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (isEditMode) "完成" else "排序",
                    style = typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = if (isEditMode) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 单个区域块渲染（支持独立重排与编辑操作）
 */
@Composable
private fun ContextMenuSectionBlock(
    sectionLabel: String?,
    items: List<PtiloContextMenuItem>,
    state: PtiloContextMenuState,
    location: PinLocation,
    depth: Int
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!sectionLabel.isNullOrBlank()) {
            Text(
                text = sectionLabel,
                style = typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }

        val itemIds = remember(items) { items.map { it.id } }

        items.forEachIndexed { index, item ->
            ContextMenuItemView(
                item = item,
                state = state,
                location = location,
                itemIndex = index,
                totalCount = items.size,
                currentIds = itemIds,
                depth = depth
            )
        }
    }
}

/**
 * 核心菜单项视图：
 * 具备原地垂直展开树形嵌套、微弹簧压感反馈、单选/多选状态展示与独立编辑操作条。
 */
@Composable
private fun ContextMenuItemView(
    item: PtiloContextMenuItem,
    state: PtiloContextMenuState,
    location: PinLocation,
    itemIndex: Int,
    totalCount: Int,
    currentIds: List<String>,
    depth: Int
) {
    val isExpanded = state.isItemExpanded(item.id)
    val isSelected = state.isSelected(item)
    val hasChildren = item.hasChildren

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "menu_press_scale"
    )

    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "submenu_arrow"
    )

    val contentColor = when {
        !item.isEnabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        item.isDestructive -> colorScheme.error
        item.isEmphasized -> colorScheme.tertiary
        isSelected -> colorScheme.primary
        else -> colorScheme.onSurface
    }

    val iconColor = when {
        !item.isEnabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        item.isDestructive -> colorScheme.error
        item.isEmphasized -> colorScheme.tertiary
        isSelected -> colorScheme.primary
        else -> colorScheme.onSurfaceVariant
    }

    val rowShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
    ) {
        Surface(
            shape = rowShape,
            color = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = (depth * 14).dp)
                .clip(rowShape)
                .clickable(
                    enabled = item.isEnabled,
                    interactionSource = interactionSource,
                    indication = ripple()
                ) {
                    if (state.isEditMode) return@clickable

                    if (hasChildren) {
                        // 原地垂直展开/收起
                        state.toggleExpand(item.id)
                    } else {
                        // 执行操作
                        when (item.selectionType) {
                            MenuItemSelectionType.RADIO -> state.toggleSelection(item.id, isRadio = true)
                            MenuItemSelectionType.CHECKBOX -> state.toggleSelection(item.id, isRadio = false)
                            MenuItemSelectionType.NONE -> Unit
                        }
                        item.onClick?.invoke()
                        if (item.dismissPolicy == MenuDismissPolicy.DISMISS_ALL) {
                            state.dismiss()
                        }
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                // 1. 前缀图标 / 状态标记
                Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    when {
                        item.selectionType == MenuItemSelectionType.CHECKBOX -> {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        item.selectionType == MenuItemSelectionType.RADIO && isSelected -> {
                            Icon(
                                painter = painterResource(Res.drawable.check),
                                contentDescription = "已选择",
                                tint = colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        item.iconContent != null -> {
                            item.iconContent.invoke()
                        }
                        item.icon != null -> {
                            Icon(
                                painter = painterResource(item.icon),
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // 2. 文本与说明
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.title,
                            style = typography.labelLarge.copy(
                                fontWeight = if (isSelected || item.isEmphasized) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!item.badgeText.isNullOrBlank()) {
                            val badgeBg = item.badgeContainerColor ?: colorScheme.secondaryContainer
                            val badgeFg = item.badgeContentColor ?: colorScheme.onSecondaryContainer
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = item.badgeText,
                                    style = typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }

                    if (!item.subtitle.isNullOrBlank()) {
                        Text(
                            text = item.subtitle,
                            style = typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (item.isDestructive) colorScheme.error.copy(alpha = 0.78f) else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // 3. 后缀自定义内容 / 展开箭头 / 编辑手柄
                if (state.isEditMode) {
                    ContextMenuEditControls(
                        location = location,
                        itemIndex = itemIndex,
                        totalCount = totalCount,
                        itemId = item.id,
                        currentIds = currentIds,
                        state = state
                    )
                } else {
                    if (item.trailingContent != null) {
                        item.trailingContent.invoke()
                    }

                    if (hasChildren) {
                        Icon(
                            painter = painterResource(Res.drawable.arrow_down),
                            contentDescription = if (isExpanded) "收起子菜单" else "展开子菜单",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = arrowRotation }
                        )
                    }
                }
            }
        }

        // 4. 原地垂直展开子菜单（Disclosed Accordion 递归）
        if (hasChildren && isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val childIds = remember(item.children) { item.children.map { it.id } }
                item.children.forEachIndexed { childIndex, child ->
                    ContextMenuItemView(
                        item = child,
                        state = state,
                        location = location,
                        itemIndex = childIndex,
                        totalCount = item.children.size,
                        currentIds = childIds,
                        depth = depth + 1
                    )
                }
            }
        }
    }
}

/**
 * 编辑模式专用操作手柄：支持上移、下移与跨区域 Pin 切换
 */
@Composable
private fun ContextMenuEditControls(
    location: PinLocation,
    itemIndex: Int,
    totalCount: Int,
    itemId: String,
    currentIds: List<String>,
    state: PtiloContextMenuState
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Pin 状态切换循环：NONE -> TOP -> BOTTOM -> NONE
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = when (location) {
                PinLocation.TOP -> colorScheme.primaryContainer
                PinLocation.BOTTOM -> colorScheme.tertiaryContainer
                PinLocation.NONE -> colorScheme.surfaceContainerHighest
            },
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                val nextLocation = when (location) {
                    PinLocation.NONE -> PinLocation.TOP
                    PinLocation.TOP -> PinLocation.BOTTOM
                    PinLocation.BOTTOM -> PinLocation.NONE
                }
                state.setPinLocation(itemId, nextLocation)
            }
        ) {
            Text(
                text = when (location) {
                    PinLocation.TOP -> "置顶"
                    PinLocation.BOTTOM -> "置底"
                    PinLocation.NONE -> "Pin"
                },
                style = typography.labelSmall.copy(fontSize = 10.sp),
                color = when (location) {
                    PinLocation.TOP -> colorScheme.onPrimaryContainer
                    PinLocation.BOTTOM -> colorScheme.onTertiaryContainer
                    PinLocation.NONE -> colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // 上移
        if (itemIndex > 0) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable {
                    state.moveItem(location, itemIndex, itemIndex - 1, currentIds)
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = "上移",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp).graphicsLayer { rotationZ = 180f }
                    )
                }
            }
        }

        // 下移
        if (itemIndex < totalCount - 1) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable {
                    state.moveItem(location, itemIndex, itemIndex + 1, currentIds)
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = "下移",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
