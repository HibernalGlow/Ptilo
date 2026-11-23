package org.nsh07.pomodoro.ui.widgets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.keyboard_arrow_right

internal val WIDGET_EDIT_TOP_BAR_HEIGHT = 34.dp
internal val WIDGET_RESIZE_HANDLE_HIT_SIZE = 44.dp

/**
 * 小组件语义配色对：基于 Tomato/M3E 色彩角色派生，不硬编码颜色。
 */
data class PtiloWidgetAccentColors(
    val badgeContainer: Color,
    val badgeContent: Color,
    val highlight: Color
)

@Composable
fun rememberWidgetAccentColors(role: PtiloWidgetAccentRole): PtiloWidgetAccentColors = when (role) {
    PtiloWidgetAccentRole.PRIMARY -> PtiloWidgetAccentColors(
        badgeContainer = colorScheme.primaryContainer,
        badgeContent = colorScheme.onPrimaryContainer,
        highlight = colorScheme.primary
    )
    PtiloWidgetAccentRole.SECONDARY -> PtiloWidgetAccentColors(
        badgeContainer = colorScheme.secondaryContainer,
        badgeContent = colorScheme.onSecondaryContainer,
        highlight = colorScheme.secondary
    )
    PtiloWidgetAccentRole.TERTIARY -> PtiloWidgetAccentColors(
        badgeContainer = colorScheme.tertiaryContainer,
        badgeContent = colorScheme.onTertiaryContainer,
        highlight = colorScheme.tertiary
    )
    PtiloWidgetAccentRole.NEUTRAL -> PtiloWidgetAccentColors(
        badgeContainer = colorScheme.surfaceContainerHighest,
        badgeContent = colorScheme.onSurfaceVariant,
        highlight = colorScheme.onSurface
    )
}

/**
 * 统一的 M3E 小组件卡片外壳：
 * - 常规态使用 surfaceContainerLow -> surfaceContainerHigh 语义色阶与形变图标徽章；
 * - 编辑态自动在顶部预留与编辑控制条严格等高的安全区，彻底避免遮挡下方标题和正文。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloWidgetCardShell(
    scope: PtiloWidgetScope,
    icon: DrawableResource,
    title: String,
    accentRole: PtiloWidgetAccentRole = PtiloWidgetAccentRole.PRIMARY,
    subtitle: String? = null,
    badgeText: String? = null,
    index: Int = 0,
    onCardClick: (() -> Unit)? = null,
    onOpenFullView: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = rememberWidgetAccentColors(accentRole)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val cornerRadius by animateDpAsState(
        targetValue = when {
            scope.isEditing -> 22.dp
            isHovered && onCardClick != null -> 28.dp
            else -> 24.dp
        },
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "widget_corner_${scope.id}"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            scope.isEditing -> colorScheme.surfaceContainer
            isHovered && onCardClick != null -> colorScheme.surfaceContainerHigh
            else -> colorScheme.surfaceContainerLow
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "widget_bg_${scope.id}"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            scope.isEditing -> colorScheme.primary.copy(alpha = 0.45f)
            isHovered && onCardClick != null -> accent.highlight.copy(alpha = 0.45f)
            else -> colorScheme.outlineVariant.copy(alpha = 0.28f)
        },
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "widget_border_${scope.id}"
    )
    val iconShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        interactionSource = interactionSource,
        groupKey = "ptilo_widget_badge",
        index = index
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (isHovered && !scope.isEditing) 1.06f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "widget_badge_scale_${scope.id}"
    )

    val cardShape = RoundedCornerShape(cornerRadius)
    // flexibleHeight 小组件的内容必须按「无界高度」测量：网格的画布高度本身由内容高度反馈而来，
    // 若这里沿用默认 unbounded=false，内容会被画布高度约束，内部 fillMaxSize 的卡片又会撑满该高度，
    // 形成「内容变高 → 行变高 → 画布变高 → 内容再变高」的正反馈，导致小组件无限拉长。
    val sizeModifier = if (scope.flexibleHeight) {
        Modifier.fillMaxWidth().wrapContentHeight(unbounded = true)
    } else {
        Modifier.fillMaxSize()
    }
    Surface(
        shape = cardShape,
        color = containerColor,
        tonalElevation = if (scope.isEditing) 2.dp else 1.dp,
        border = BorderStroke(if (scope.isEditing) 1.25.dp else 1.dp, borderColor),
        modifier = modifier
            .then(sizeModifier)
            .clip(cardShape)
            .then(
                if (!scope.isEditing && onCardClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onCardClick
                    )
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                .then(sizeModifier)
                .padding(
                    start = if (scope.isCompact) 12.dp else 14.dp,
                    end = if (scope.isCompact) 12.dp else 14.dp,
                    top = if (scope.isEditing) WIDGET_EDIT_TOP_BAR_HEIGHT + 4.dp else 12.dp,
                    bottom = if (scope.isEditing) 16.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (scope.isCompact) 6.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().widgetGridDragHandle(scope.id),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = iconShape,
                    color = accent.badgeContainer,
                    contentColor = accent.badgeContent,
                    modifier = Modifier
                        .size(if (scope.isCompact) 28.dp else 32.dp)
                        .graphicsLayer {
                            scaleX = badgeScale
                            scaleY = badgeScale
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(icon),
                            contentDescription = null,
                            modifier = Modifier.size(if (scope.isCompact) 14.dp else 16.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = if (scope.isCompact) typography.labelLarge else typography.titleSmallEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank() && !scope.isCompact) {
                        Text(
                            text = subtitle,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!badgeText.isNullOrBlank() && !scope.isEditing) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = badgeText,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (onOpenFullView != null && !scope.isEditing) {
                    Surface(
                        onClick = onOpenFullView,
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(28.dp)
                            .semantics { contentDescription = "打开${title}完整页面" }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(Res.drawable.keyboard_arrow_right),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            content()
        }
    }
}

/**
 * 拖拽/缩放实时落位预览色块：
 * 类似桌面与主屏拖动图标时的半透明色块占位，提前直观展示松手后的目标位置与跨度。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloWidgetGhostPlaceholder(
    spanLabel: String,
    isResizing: Boolean,
    modifier: Modifier = Modifier
) {
    val fillColor = colorScheme.primaryContainer.copy(alpha = 0.34f)
    val strokeColor = colorScheme.primary.copy(alpha = 0.85f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = 24.dp.toPx()
            drawRoundRect(
                color = fillColor,
                cornerRadius = CornerRadius(radius, radius)
            )
            drawRoundRect(
                color = strokeColor,
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                )
            )
        }
        Surface(
            shape = CircleShape,
            color = colorScheme.primaryContainer.copy(alpha = 0.92f),
            contentColor = colorScheme.onPrimaryContainer
        ) {
            Text(
                text = if (isResizing) "调整为 $spanLabel" else "松手放置 · $spanLabel",
                style = typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

/**
 * 编辑态顶部控制条：
 * - 严格限制在顶部 [WIDGET_EDIT_TOP_BAR_HEIGHT] 安全区内，不与正文重叠；
 * - 1×1 窄卡片自动折叠为单枚“尺寸轮换胶囊”，宽卡片展示完整尺寸档位胶囊，彻底避免溢出遮挡。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun WidgetEditTopOverlay(
    widgetTitle: String,
    moveActions: List<CustomAccessibilityAction>,
    currentSpan: WidgetSpan,
    availableSpans: List<WidgetSpan>,
    isCompactWidth: Boolean,
    onSelectSpan: (WidgetSpan) -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(WIDGET_EDIT_TOP_BAR_HEIGHT)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier.width(if (isCompactWidth) 36.dp else 48.dp).fillMaxHeight()
                    .semantics {
                        contentDescription = "拖动「$widgetTitle」调整位置"
                        customActions = moveActions
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(Res.drawable.menu),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = colorScheme.onSurfaceVariant
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                if (isCompactWidth && availableSpans.size > 1) {
                    val nextIndex = (availableSpans.indexOf(currentSpan) + 1) % availableSpans.size
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSpan(availableSpans[nextIndex])
                        },
                        shape = CircleShape,
                        color = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                        modifier = Modifier.height(22.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 9.dp)
                        ) {
                            Text(
                                text = "${currentSpan.label} ↻",
                                style = typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        availableSpans.forEach { span ->
                            val selected = span == currentSpan
                            Surface(
                                onClick = {
                                    if (!selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectSpan(span)
                                    }
                                },
                                shape = CircleShape,
                                color = if (selected) colorScheme.primary else colorScheme.surfaceContainerHighest,
                                contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.height(22.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 7.dp)
                                ) {
                                    Text(
                                        text = span.label,
                                        style = typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHide()
                },
                shape = CircleShape,
                color = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer,
                modifier = Modifier
                    .size(22.dp)
                    .semantics { contentDescription = "隐藏小组件" }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(Res.drawable.clear),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

/** 右下角缩放手柄视觉指示器，外层提供更大的手势区域。 */
@Composable
internal fun WidgetResizeCornerVisual(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val handleColor = if (isActive) colorScheme.primary else colorScheme.primary.copy(alpha = 0.78f)
    val bgColor = if (isActive) {
        colorScheme.primaryContainer
    } else {
        colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
    }
    Surface(
        shape = RoundedCornerShape(topStart = 14.dp, bottomEnd = 20.dp),
        color = bgColor,
        modifier = modifier
            .size(28.dp)
            .semantics { contentDescription = "按住并向右下拖拽调整小组件尺寸" }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val w = size.width
            val h = size.height
            drawLine(
                color = handleColor,
                start = Offset(w * 0.2f, h),
                end = Offset(w, h * 0.2f),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = handleColor.copy(alpha = 0.65f),
                start = Offset(w * 0.58f, h),
                end = Offset(w, h * 0.58f),
                strokeWidth = 2.0.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun WidgetSelectablePill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        border = if (selected) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
        modifier = modifier.height(30.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(text, style = typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun WidgetTinyBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor, modifier = modifier) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(text, style = typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun WidgetTonalToggleCard(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = RoundedCornerShape(16.dp),
        color = if (checked) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainerHigh,
        border = if (checked) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.5f)) else null,
        modifier = modifier
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = typography.labelMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Surface(
                shape = CircleShape,
                color = if (checked) colorScheme.primary else colorScheme.outlineVariant,
                modifier = Modifier.size(width = 30.dp, height = 18.dp)
            ) {
                Box(
                    contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
                    modifier = Modifier.fillMaxSize().padding(2.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (checked) colorScheme.onPrimary else colorScheme.surface,
                        modifier = Modifier.size(14.dp)
                    ) {}
                }
            }
        }
    }
}
