package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.resolveMenuItemShape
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
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloContextMenuContainer(
    state: PtiloContextMenuState,
    items: List<PtiloContextMenuItem>,
    modifier: Modifier = Modifier,
    headerTitle: String? = null,
    headerSubtitle: String? = null,
    headerIcon: DrawableResource? = null,
    minWidth: Dp = 220.dp,
    maxWidth: Dp = 296.dp,
    maxHeight: Dp = Dp.Unspecified,
    onDismissRequest: () -> Unit = { state.dismiss() }
) {
    if (!state.isExpanded) return

    var placement by remember {
        mutableStateOf(PtiloMenuPlacementDecision(isPoppingUpward = false, isAligningToLeft = false))
    }

    val positioner = remember(state.anchorOffset, state.anchorAvoidRect) {
        PtiloAdaptivePopupPositioner(
            pressOffset = state.anchorOffset,
            avoidRect = state.anchorAvoidRect,
            onPlacementDecided = { placement = it }
        )
    }

    val transformOrigin = remember(placement) {
        TransformOrigin(
            pivotFractionX = if (placement.isAligningToLeft) 1.0f else 0.0f,
            pivotFractionY = if (placement.isPoppingUpward) 0.85f else 0.15f
        )
    }

    Popup(
        popupPositionProvider = positioner,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        val visibleState = remember(state.anchorOffset, state.anchorAvoidRect) {
            MutableTransitionState(false).apply { targetState = true }
        }

        AnimatedVisibility(
            visibleState = visibleState,
            enter = fadeIn(motionScheme.fastEffectsSpec()) +
                scaleIn(
                    animationSpec = motionScheme.fastSpatialSpec(),
                    initialScale = 0.92f,
                    transformOrigin = transformOrigin
                ) +
                slideInHorizontally(animationSpec = motionScheme.fastSpatialSpec()) {
                    if (placement.isAligningToLeft) 14 else -14
                },
            exit = fadeOut(motionScheme.fastEffectsSpec()) +
                scaleOut(
                    animationSpec = motionScheme.fastEffectsSpec(),
                    targetScale = 0.96f,
                    transformOrigin = transformOrigin
                )
        ) {
            val (topItems, normalItems, bottomItems) = state.resolveStructuredItems(items)
            val sections = buildList {
                if (topItems.isNotEmpty()) add(Triple("已固定置顶", PinLocation.TOP, topItems))
                if (normalItems.isNotEmpty()) {
                    val label = if (topItems.isNotEmpty() || bottomItems.isNotEmpty()) "常规操作" else null
                    add(Triple(label, PinLocation.NONE, normalItems))
                }
                if (bottomItems.isNotEmpty()) add(Triple("已固定置底", PinLocation.BOTTOM, bottomItems))
            }

            Column(
                modifier = modifier
                    .widthIn(min = minWidth, max = maxWidth)
                    .then(if (maxHeight != Dp.Unspecified) Modifier.heightIn(max = maxHeight) else Modifier.wrapContentHeight())
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(animationSpec = motionScheme.fastSpatialSpec())
            ) {
                // --- 独立悬浮头部胶囊（与标签 PtiloExpressiveMenuHeader 风格完全一致） ---
                ContextMenuTopToolbar(
                    headerTitle = headerTitle,
                    headerSubtitle = headerSubtitle,
                    headerIcon = headerIcon,
                    isEditMode = state.isEditMode,
                    onToggleEditMode = { state.isEditMode = !state.isEditMode },
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                // --- 分段独立的 M3E DropdownMenuGroup 卡片 ---
                sections.forEachIndexed { groupIndex, (label, location, groupItems) ->
                    val groupShape = MenuDefaults.groupShape(groupIndex, sections.size)
                    DropdownMenuGroup(shapes = groupShape) {
                        if (!label.isNullOrBlank()) {
                            Text(
                                text = label,
                                style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                        val itemIds = remember(groupItems) { groupItems.map { it.id } }
                        groupItems.forEachIndexed { index, item ->
                            ContextMenuItemView(
                                item = item,
                                state = state,
                                location = location,
                                itemIndex = index,
                                totalCount = groupItems.size,
                                currentIds = itemIds,
                                depth = 0,
                                itemShape = resolveMenuItemShape(index, groupItems.size)
                            )
                        }
                    }
                    if (groupIndex < sections.lastIndex) {
                        Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                    }
                }
            }
        }
    }
}

/**
 * 顶部悬浮头部胶囊（对齐 PtiloExpressiveMenuHeader）+ 编辑排序切换
 */
@Composable
private fun ContextMenuTopToolbar(
    headerTitle: String?,
    headerSubtitle: String?,
    headerIcon: DrawableResource?,
    isEditMode: Boolean,
    onToggleEditMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (headerTitle.isNullOrBlank() && !isEditMode) return

    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (headerIcon != null) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(headerIcon),
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = if (isEditMode) "自定义排序与固定" else headerTitle.orEmpty(),
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isEditMode) colorScheme.primary else colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!headerSubtitle.isNullOrBlank() && !isEditMode) {
                    Text(
                        text = headerSubtitle,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (isEditMode) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleEditMode)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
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
    depth: Int,
    itemShape: Shape = RoundedCornerShape(12.dp)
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

    val rowShape = itemShape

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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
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
                                modifier = Modifier.size(18.dp)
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
                                modifier = Modifier.size(20.dp)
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
