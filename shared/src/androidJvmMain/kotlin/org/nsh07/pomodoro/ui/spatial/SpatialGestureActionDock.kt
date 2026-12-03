package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.person
import tomato.shared.generated.resources.person_filled
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.view_day

internal enum class SpatialChevronDirection(val degrees: Float) {
    RIGHT(0f),
    DOWN(90f),
    LEFT(180f),
    UP(270f)
}

/**
 * 空间详情页统一的方向箭头矢量图标：全部基于同一套 Material Symbols Rounded 几何路径，
 * 通过弹簧旋转在不同方向间过渡，消除字符箭头（‹ › ⌃ ⌄）字形与基线不统一的问题。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialDirectionArrowIcon(
    direction: SpatialChevronDirection,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
    tint: Color = colorScheme.onSurfaceVariant
) {
    val rotation by animateFloatAsState(
        targetValue = direction.degrees,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "spatial_chevron_rotation"
    )
    Icon(
        painter = painterResource(Res.drawable.keyboard_arrow_right),
        contentDescription = null,
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation }
    )
}

/**
 * 插画空间详情页底栏顶部的 Material 3 Expressive 快捷交互坞：
 * - 顶部居中精简拖动手柄（支持点击与上下滑动展开/收起）；
 * - 左侧独立色调胶囊：「作者·推荐」一键展开/收起侧栏（同时保留右滑手势），不再在画作左缘叠加遮挡露边图的隐形热区；
 * - 右侧相连双段胶囊（M3E Connected Capsule Pair）：「阅读」直达大图阅读器 + 「更多/收起」平滑旋转箭头切态。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialGestureActionDock(
    isSideDrawerOpen: Boolean,
    isExpanded: Boolean,
    onToggleSideDrawer: () -> Unit,
    onOpenReader: () -> Unit,
    onToggleExpand: () -> Unit,
    onHandleClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    val handleWidth by animateDpAsState(
        targetValue = if (isExpanded) 44.dp else 36.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "spatial_dock_handle_width"
    )
    val handleColor by animateColorAsState(
        targetValue = if (isExpanded) colorScheme.primary.copy(alpha = 0.72f) else colorScheme.outlineVariant.copy(alpha = 0.62f),
        animationSpec = motion.fastEffectsSpec(),
        label = "spatial_dock_handle_color"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onHandleClick
                )
                .padding(top = 7.dp, bottom = 5.dp)
                .semantics {
                    contentDescription = if (isExpanded) "收起作品详情，回到原图" else "展开更多作品详情"
                    role = Role.Button
                },
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = handleColor,
                modifier = Modifier.size(width = handleWidth, height = 4.dp)
            ) {}
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SpatialAuthorDrawerPill(
                isOpen = isSideDrawerOpen,
                onClick = onToggleSideDrawer
            )

            Spacer(Modifier.weight(1f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SpatialConnectedCapsuleSegment(
                    label = "阅读",
                    leadingIcon = Res.drawable.view_day,
                    trailingChevron = null,
                    containerColor = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer,
                    isLeadingSegment = true,
                    accessibilityLabel = "进入大图阅读器，也可左滑进入",
                    onClick = onOpenReader
                )
                SpatialConnectedCapsuleSegment(
                    label = if (isExpanded) "收起" else "更多",
                    leadingIcon = null,
                    trailingChevron = if (isExpanded) SpatialChevronDirection.DOWN else SpatialChevronDirection.UP,
                    containerColor = if (isExpanded) colorScheme.tertiaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (isExpanded) colorScheme.onTertiaryContainer else colorScheme.onSurfaceVariant,
                    isLeadingSegment = false,
                    accessibilityLabel = if (isExpanded) "收起详情回到原图，也可下滑收起" else "展开更多详情，也可上滑展开",
                    onClick = onToggleExpand
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpatialAuthorDrawerPill(
    isOpen: Boolean,
    onClick: () -> Unit
) {
    val motion = motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 10.dp
            isOpen -> 12.dp
            else -> 18.dp
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "spatial_author_pill_corner"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isOpen) colorScheme.primaryContainer else colorScheme.secondaryContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "spatial_author_pill_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (isOpen) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
        animationSpec = motion.fastEffectsSpec(),
        label = "spatial_author_pill_fg"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(corner),
        color = bgColor,
        contentColor = fgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.10f)),
        modifier = Modifier
            .heightIn(min = 32.dp)
            .semantics {
                contentDescription = if (isOpen) "收起作者与推荐侧栏，也可左滑收起" else "打开作者与推荐侧栏，也可右滑展开"
            }
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isOpen) {
                SpatialDirectionArrowIcon(
                    direction = SpatialChevronDirection.LEFT,
                    size = 14.dp,
                    tint = fgColor
                )
            } else {
                Icon(
                    painter = painterResource(Res.drawable.person),
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = if (isOpen) "收起侧栏" else "作者·推荐",
                style = typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!isOpen) {
                SpatialDirectionArrowIcon(
                    direction = SpatialChevronDirection.RIGHT,
                    size = 14.dp,
                    tint = fgColor.copy(alpha = 0.82f)
                )
            } else {
                Icon(
                    painter = painterResource(Res.drawable.person_filled),
                    contentDescription = null,
                    tint = fgColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpatialConnectedCapsuleSegment(
    label: String,
    leadingIcon: DrawableResource?,
    trailingChevron: SpatialChevronDirection?,
    containerColor: Color,
    contentColor: Color,
    isLeadingSegment: Boolean,
    accessibilityLabel: String,
    onClick: () -> Unit
) {
    val motion = motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val outerCorner by animateDpAsState(
        targetValue = if (pressed) 10.dp else 18.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "spatial_segment_outer_corner"
    )
    val innerCorner by animateDpAsState(
        targetValue = if (pressed) 8.dp else 6.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "spatial_segment_inner_corner"
    )
    val animatedBg by animateColorAsState(
        targetValue = containerColor,
        animationSpec = motion.fastEffectsSpec(),
        label = "spatial_segment_bg"
    )
    val animatedFg by animateColorAsState(
        targetValue = contentColor,
        animationSpec = motion.fastEffectsSpec(),
        label = "spatial_segment_fg"
    )
    val shape = if (isLeadingSegment) {
        RoundedCornerShape(
            topStart = outerCorner,
            bottomStart = outerCorner,
            topEnd = innerCorner,
            bottomEnd = innerCorner
        )
    } else {
        RoundedCornerShape(
            topStart = innerCorner,
            bottomStart = innerCorner,
            topEnd = outerCorner,
            bottomEnd = outerCorner
        )
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = shape,
        color = animatedBg,
        contentColor = animatedFg,
        border = BorderStroke(1.dp, animatedFg.copy(alpha = 0.08f)),
        modifier = Modifier
            .heightIn(min = 32.dp)
            .semantics { contentDescription = accessibilityLabel }
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (isLeadingSegment) 11.dp else 10.dp,
                end = if (isLeadingSegment) 10.dp else 9.dp,
                top = 5.dp,
                bottom = 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    painter = painterResource(leadingIcon),
                    contentDescription = null,
                    tint = animatedFg,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingChevron != null) {
                SpatialDirectionArrowIcon(
                    direction = trailingChevron,
                    size = 14.dp,
                    tint = animatedFg.copy(alpha = 0.85f)
                )
            }
        }
    }
}

/**
 * 小说空间详情页顶部 Expressive 快捷交互坞（与插画详情页保持同一套胶囊语言与图标体系）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialNovelExpressiveActionDock(
    hasAuthor: Boolean,
    hasCover: Boolean,
    onOpenAuthorDrawer: () -> Unit,
    onOpenCover: () -> Unit,
    onStartReading: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasAuthor) {
            SpatialAuthorDrawerPill(
                isOpen = false,
                onClick = onOpenAuthorDrawer
            )
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (hasCover) {
                SpatialConnectedCapsuleSegment(
                    label = "封面",
                    leadingIcon = Res.drawable.recommend,
                    trailingChevron = SpatialChevronDirection.UP,
                    containerColor = colorScheme.tertiaryContainer,
                    contentColor = colorScheme.onTertiaryContainer,
                    isLeadingSegment = true,
                    accessibilityLabel = "查看小说原封面，也可在封面上滑查看",
                    onClick = onOpenCover
                )
                SpatialConnectedCapsuleSegment(
                    label = "阅读",
                    leadingIcon = Res.drawable.mobile_text,
                    trailingChevron = null,
                    containerColor = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer,
                    isLeadingSegment = false,
                    accessibilityLabel = "开始阅读小说，也可左滑进入",
                    onClick = onStartReading
                )
            } else {
                Surface(
                    onClick = onStartReading,
                    shape = CircleShape,
                    color = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer,
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.mobile_text),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text("阅读", style = typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Preview(name = "空间交互坞 · 窄屏深色 · 默认态", widthDp = 360)
@Composable
private fun PreviewSpatialGestureActionDockNarrowDark() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(
            modifier = Modifier.width(360.dp),
            color = colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            SpatialGestureActionDock(
                isSideDrawerOpen = false,
                isExpanded = false,
                onToggleSideDrawer = {},
                onOpenReader = {},
                onToggleExpand = {},
                onHandleClick = {}
            )
        }
    }
}

@Preview(name = "空间交互坞 · 窄屏浅色 · 默认态", widthDp = 360)
@Composable
private fun PreviewSpatialGestureActionDockNarrowLight() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(
            modifier = Modifier.width(360.dp),
            color = colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            SpatialGestureActionDock(
                isSideDrawerOpen = false,
                isExpanded = false,
                onToggleSideDrawer = {},
                onOpenReader = {},
                onToggleExpand = {},
                onHandleClick = {}
            )
        }
    }
}

@Preview(name = "空间交互坞 · 窄屏深色 · 展开态", widthDp = 360)
@Composable
private fun PreviewSpatialGestureActionDockExpandedDark() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(
            modifier = Modifier.width(360.dp),
            color = colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            SpatialGestureActionDock(
                isSideDrawerOpen = true,
                isExpanded = true,
                onToggleSideDrawer = {},
                onOpenReader = {},
                onToggleExpand = {},
                onHandleClick = {}
            )
        }
    }
}

@Preview(name = "小说交互坞 · 窄屏深色", widthDp = 360)
@Composable
private fun PreviewSpatialNovelExpressiveActionDockDark() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(
            modifier = Modifier.width(360.dp),
            color = colorScheme.surfaceContainerLowest
        ) {
            Box(Modifier.padding(10.dp)) {
                SpatialNovelExpressiveActionDock(
                    hasAuthor = true,
                    hasCover = true,
                    onOpenAuthorDrawer = {},
                    onOpenCover = {},
                    onStartReading = {}
                )
            }
        }
    }
}
