package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check

/**
 * 顶部常驻实时 App 骨架预览舞台：
 * 所见即所得地反映当前编辑平台的 Dock 形态、标签文字、顶栏元素与第三种气泡开关状态。
 */
@Composable
internal fun NavigationLivePreviewStage(
    settings: PtiloSettings,
    editedPlatform: DockPlatform,
    editedProfile: DockProfile,
    modifier: Modifier = Modifier
) {
    val strings = LocalPtiloStrings.current
    val visibleTabs = remember(editedProfile) { editedProfile.visibleTabs() }
    val dockContainerColor = if (editedProfile.vibrant) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
    val dockActiveColor = if (editedProfile.vibrant) colorScheme.primary else colorScheme.secondaryContainer
    val dockActiveTextColor = if (editedProfile.vibrant) colorScheme.onPrimary else colorScheme.onSecondaryContainer

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "实时结构预览 · ${editedPlatform.label}",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                    Text(
                        text = buildString {
                            append(
                                when (editedProfile.style) {
                                    DockStyle.FLOATING_BOTTOM -> "底部悬浮"
                                    DockStyle.DOCKED_BOTTOM -> "底部通栏"
                                    DockStyle.SIDE_RAIL -> "悬浮导航岛"
                                }
                            )
                            append(" · ")
                            append(visibleTabs.size)
                            append(" 入口")
                            if (settings.navigation.specialPanelBubblesEnabled) append(" · 气泡开")
                        },
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // 微缩 App 骨架窗口
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colorScheme.surfaceContainer)
                    .padding(8.dp)
            ) {
                // 顶部标题栏微缩行
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth()
                ) {
                    if (settings.topBarShowLogo) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(TopicShape.COOKIE_9_SIDED.toShape())
                                .background(colorScheme.primary)
                        )
                    }
                    if (settings.topBarShowSearch) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .weight(1f)
                                .height(16.dp)
                                .clip(CircleShape)
                                .background(colorScheme.surfaceContainerLowest)
                                .padding(horizontal = 8.dp)
                        ) {
                            Text("搜索作品或画师", fontSize = 8.sp, lineHeight = 10.sp, color = colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (settings.navigation.topBarShowQuickReview) {
                        MiniTopIconPill(colorScheme.tertiaryContainer)
                    }
                    if (settings.navigation.topBarShowSync) {
                        MiniTopIconPill(colorScheme.secondaryContainer)
                    }
                    if (settings.topBarShowDownloads) {
                        MiniTopIconPill(colorScheme.primaryContainer)
                    }
                    if (settings.topBarShowSettings) {
                        MiniTopIconPill(colorScheme.surfaceContainerHighest)
                    }
                    if (settings.topBarShowAccount) {
                        MiniTopIconPill(colorScheme.primary.copy(alpha = 0.72f))
                    }
                    if (settings.topBarShowHostBadge) {
                        Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                            Text(
                                "CDN",
                                fontSize = 7.sp,
                                lineHeight = 9.sp,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                // 中央微缩内容网格（表示主界面）
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(
                            top = 22.dp,
                            bottom = if (editedProfile.style == DockStyle.SIDE_RAIL) 4.dp else 28.dp,
                            start = if (editedProfile.style == DockStyle.SIDE_RAIL) 54.dp else 4.dp,
                            end = if (settings.navigation.specialPanelBubblesEnabled) 26.dp else 4.dp
                        )
                ) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when (idx) {
                                        0 -> colorScheme.surfaceContainerHigh
                                        1 -> colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                                        else -> colorScheme.surfaceContainerHigh
                                    }
                                )
                        )
                    }
                }

                // 第三种气泡（特殊界面）悬浮角标
                if (settings.navigation.specialPanelBubblesEnabled) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(22.dp)
                            .clip(TopicShape.SUNNY.toShape())
                            .background(colorScheme.tertiary)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colorScheme.onTertiary)
                        )
                    }
                }

                // Dock / 悬浮导航岛预览
                when (editedProfile.style) {
                    DockStyle.SIDE_RAIL -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(top = 20.dp)
                                .width(46.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(dockContainerColor)
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                        ) {
                            visibleTabs.take(4).forEachIndexed { idx, tab ->
                                val isFirst = idx == 0
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(12.dp)
                                        .clip(CircleShape)
                                        .background(if (isFirst) dockActiveColor else colorScheme.surface.copy(alpha = 0.25f))
                                ) {
                                    if (editedProfile.sidebarExpanded || editedProfile.labelMode != DockLabelMode.ICON_ONLY) {
                                        Text(
                                            text = tab.label(strings).take(2),
                                            fontSize = 7.sp,
                                            lineHeight = 9.sp,
                                            color = if (isFirst) dockActiveTextColor else colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DockStyle.DOCKED_BOTTOM -> {
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(24.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(dockContainerColor)
                                .padding(horizontal = 6.dp)
                        ) {
                            MiniDockItemsRow(visibleTabs, editedProfile.labelMode, dockActiveColor, dockActiveTextColor)
                        }
                    }

                    DockStyle.FLOATING_BOTTOM -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .height(24.dp)
                                .clip(CircleShape)
                                .background(dockContainerColor)
                                .padding(horizontal = 10.dp)
                        ) {
                            MiniDockItemsRow(visibleTabs, editedProfile.labelMode, dockActiveColor, dockActiveTextColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniTopIconPill(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .size(13.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun MiniDockItemsRow(
    visibleTabs: List<PtiloTab>,
    labelMode: DockLabelMode,
    activeColor: androidx.compose.ui.graphics.Color,
    activeTextColor: androidx.compose.ui.graphics.Color
) {
    val strings = LocalPtiloStrings.current
    visibleTabs.take(5).forEachIndexed { idx, tab ->
        val isActive = idx == 0
        val showText = when (labelMode) {
            DockLabelMode.ALWAYS -> true
            DockLabelMode.SELECTED_ONLY -> isActive
            DockLabelMode.ICON_ONLY -> false
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .clip(CircleShape)
                .background(if (isActive) activeColor else colorScheme.surface.copy(alpha = 0f))
                .padding(horizontal = if (isActive || showText) 7.dp else 4.dp, vertical = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (isActive) activeTextColor else colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
            )
            if (showText) {
                Text(
                    text = tab.label(strings),
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive) activeTextColor else colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Dock 形态横向露边图文轮播（Peek Carousel）：
 * 一眼看见 3 种 Dock 形态的微缩结构图，左右滑/点击即切换，无需弹窗或层层展开。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DockStylePeekCarousel(
    selectedStyle: DockStyle,
    onSelectStyle: (DockStyle) -> Unit
) {
    val items = remember {
        listOf(
            Triple(DockStyle.FLOATING_BOTTOM, "底部悬浮胶囊", "漂浮在内容上方，轻盈不遮挡边角"),
            Triple(DockStyle.DOCKED_BOTTOM, "底部通栏", "全宽贴底停靠，单手点击命中率最高"),
            Triple(DockStyle.SIDE_RAIL, "悬浮导航岛", "平板/桌面左侧独立悬浮，释放垂直空间")
        )
    }
    val listState = rememberLazyListState()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    LazyRow(
        state = listState,
        flingBehavior = snapBehavior,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items, key = { it.first.name }) { (style, title, desc) ->
            val isSelected = selectedStyle == style
            val bg by animateColorAsState(
                targetValue = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                label = "dockStyleBg"
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = bg,
                border = if (isSelected) BorderStroke(2.dp, colorScheme.primary) else null,
                modifier = Modifier
                    .width(214.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onSelectStyle(style) }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colorScheme.surfaceContainerLow)
                            .padding(6.dp)
                    ) {
                        when (style) {
                            DockStyle.FLOATING_BOTTOM -> {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .height(14.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) colorScheme.primary else colorScheme.secondaryContainer)
                                        .padding(horizontal = 12.dp)
                                ) {
                                    repeat(3) { idx ->
                                        Box(
                                            Modifier
                                                .size(if (idx == 0) 10.dp else 5.dp, 5.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) colorScheme.onPrimary else colorScheme.onSecondaryContainer)
                                        )
                                    }
                                }
                            }
                            DockStyle.DOCKED_BOTTOM -> {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSelected) colorScheme.primary else colorScheme.secondaryContainer)
                                ) {
                                    repeat(3) { idx ->
                                        Box(
                                            Modifier
                                                .size(if (idx == 0) 12.dp else 5.dp, 5.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) colorScheme.onPrimary else colorScheme.onSecondaryContainer)
                                        )
                                    }
                                }
                            }
                            DockStyle.SIDE_RAIL -> {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(18.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) colorScheme.primary else colorScheme.secondaryContainer)
                                        .padding(vertical = 4.dp)
                                ) {
                                    repeat(3) { idx ->
                                        Box(
                                            Modifier
                                                .size(6.dp, if (idx == 0) 10.dp else 5.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) colorScheme.onPrimary else colorScheme.onSecondaryContainer)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                            maxLines = 1
                        )
                        if (isSelected) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(TopicShape.COOKIE_9_SIDED.toShape())
                                    .background(colorScheme.primary)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.check),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = desc,
                        style = typography.labelSmall,
                        color = if (isSelected) colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * 2 列 Expressive 开关方格：把原本占满两屏的竖排 Switch 压缩为高对比度可点方格。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveBentoToggleCard(
    checked: Boolean,
    icon: DrawableResource,
    title: String,
    subtitle: String,
    badgeShape: TopicShape = TopicShape.COOKIE_9_SIDED,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (isPressed) 14.dp else 22.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "toggleRadius"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "toggleScale"
    )
    val bg by animateColorAsState(
        targetValue = if (checked) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        label = "toggleBg"
    )
    val shape = RoundedCornerShape(corner)

    Surface(
        shape = shape,
        color = bg,
        border = if (checked) BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.65f)) else null,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple()
            ) {
                haptic.performToggle(!checked)
                onCheckedChange(!checked)
            }
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().height(98.dp).padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(badgeShape.toShape())
                        .background(if (checked) colorScheme.primary else colorScheme.surfaceContainerHighest)
                ) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        tint = if (checked) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (checked) colorScheme.primary else colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = if (checked) "开" else "关",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (checked) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (checked) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = typography.labelSmall,
                    color = if (checked) colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
