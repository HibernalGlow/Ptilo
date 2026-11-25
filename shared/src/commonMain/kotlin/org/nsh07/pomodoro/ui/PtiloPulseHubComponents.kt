package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.settings

/**
 * 桌面端侧栏中部「通知与轮播中枢」（Pulse Hub）：
 * - 利用上下导航组之间的天然空档，避免桌面端再把恢复进度等胶囊浮在画作上；
 * - 实时测量可用高度，若空间不足（< 116dp）或开关关闭，自动通知宿主回退为普通浮动通知。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloDesktopSidebarPulseHub(
    host: PtiloPulseHubHost,
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    val nav = host.settings.navigation
    val featureEnabled = nav.pulseHubEnabled && nav.pulseHubDesktopSidebarEnabled

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val hasSpace = maxHeight >= 116.dp
        LaunchedEffect(hasSpace) {
            host.desktopSidebarHasSpace = hasSpace
        }
        DisposableEffect(Unit) {
            onDispose { host.desktopSidebarHasSpace = true }
        }
        org.nsh07.pomodoro.ui.notification.ClaimNotificationChannelEffect(
            center = host.notificationCenter,
            hostId = "desktop_sidebar_pulse",
            enabled = featureEnabled && hasSpace && nav.pulseHubReceiveNotifications && nav.pulseHubShowResumeProgressCard,
            channels = setOf(org.nsh07.pomodoro.ui.notification.PtiloNotificationChannel.RESUME_PROGRESS)
        )

        if (!featureEnabled || !hasSpace) return@BoxWithConstraints

        val card = host.currentCard() ?: return@BoxWithConstraints
        val hoverInteraction = remember { MutableInteractionSource() }
        val isHovered by hoverInteraction.collectIsHoveredAsState()
        LaunchedEffect(isHovered) { host.isPaused = isHovered }

        val motion = motionScheme
        val containerColor = if (card.isPriorityInterrupt) {
            colorScheme.secondaryContainer
        } else {
            colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        }
        val contentColor = if (card.isPriorityInterrupt) {
            colorScheme.onSecondaryContainer
        } else {
            colorScheme.onSurface
        }
        val badgeShape = rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "desktop_pulse_badge",
            index = card.kind.ordinal
        )

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = if (card.isPriorityInterrupt) 6.dp else 3.dp,
            border = BorderStroke(
                1.dp,
                if (card.isPriorityInterrupt) colorScheme.primary.copy(alpha = 0.35f)
                else colorScheme.outlineVariant.copy(alpha = 0.25f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 148.dp, max = 232.dp)
                .hoverable(hoverInteraction)
                .clip(RoundedCornerShape(28.dp))
                .clickable {
                    if (expanded) card.onPrimaryAction() else host.nextCard()
                }
        ) {
            AnimatedContent(
                targetState = card,
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it / 4 })
                        .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { -it / 4 })
                },
                label = "desktop_pulse_card"
            ) { current ->
                if (!expanded) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 14.dp)
                    ) {
                        RhythmExpressiveShapeBadge(
                            icon = current.icon,
                            contentDescription = current.title,
                            containerColor = if (current.isPriorityInterrupt) colorScheme.primary else colorScheme.primaryContainer,
                            contentColor = if (current.isPriorityInterrupt) colorScheme.onPrimary else colorScheme.onPrimaryContainer,
                            size = 34.dp,
                            iconSize = 18.dp,
                            seedIndex = current.kind.ordinal,
                            modifier = Modifier.clickable { current.onPrimaryAction() }
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = current.title,
                                style = typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current.compactLabel,
                                style = typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 13.sp),
                                color = contentColor.copy(alpha = 0.84f),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = current.onPrimaryAction,
                                shape = CircleShape,
                                color = colorScheme.primary,
                                contentColor = colorScheme.onPrimary
                            ) {
                                Text(
                                    text = current.actionLabel,
                                    style = typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            if (current.onDismiss != null || current.onMuteForSession != null) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (current.onMuteForSession != null) {
                                        IconButton(
                                            onClick = current.onMuteForSession,
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            ExpressiveBellDndIcon(
                                                tint = contentColor.copy(alpha = 0.85f),
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    if (current.onDismiss != null) {
                                        IconButton(
                                            onClick = current.onDismiss,
                                            modifier = Modifier.size(22.dp)
                                        ) {
                                            Icon(
                                                painterResource(Res.drawable.clear),
                                                contentDescription = "关闭",
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            } else if (host.carouselCards.size > 1) {
                                PulseCarouselDots(
                                    count = host.carouselCards.size,
                                    activeIndex = host.carouselIndex.mod(host.carouselCards.size)
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxSize().padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RhythmExpressiveShapeBadge(
                                icon = current.icon,
                                contentDescription = null,
                                containerColor = if (current.isPriorityInterrupt) colorScheme.primary else colorScheme.primaryContainer,
                                contentColor = if (current.isPriorityInterrupt) colorScheme.onPrimary else colorScheme.onPrimaryContainer,
                                size = 30.dp,
                                iconSize = 16.dp,
                                seedIndex = current.kind.ordinal
                            )
                            Text(
                                text = current.title,
                                style = typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (current.onMuteForSession != null) {
                                IconButton(
                                    onClick = current.onMuteForSession,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    ExpressiveBellDndIcon(
                                        tint = contentColor.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            if (current.onDismiss != null) {
                                IconButton(
                                    onClick = current.onDismiss,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.clear),
                                        contentDescription = "关闭",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else if (host.carouselCards.size > 1) {
                                Text(
                                    text = "›",
                                    style = typography.titleMedium,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { host.nextCard() }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = current.detailText,
                            style = typography.bodySmall,
                            color = contentColor.copy(alpha = 0.88f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (!current.isPriorityInterrupt && host.carouselCards.size > 1) {
                                PulseCarouselDots(
                                    count = host.carouselCards.size,
                                    activeIndex = host.carouselIndex.mod(host.carouselCards.size)
                                )
                            } else {
                                Spacer(Modifier.width(4.dp))
                            }
                            Button(
                                onClick = current.onPrimaryAction,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary
                                ),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(current.actionLabel, style = typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 移动端顶栏微胶囊（Pulse Pill）：
 * - 在顶栏弹出通知或轮播信息时，配合搜索框收拢为按钮，占位 `weight(1f)`；
 * - 点击主胶囊展开富详情便当浮层（支持切换轮播、直接同步/继续、直达设置）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloMobileTopBarPulsePill(
    host: PtiloPulseHubHost,
    card: PulseHubCard,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expandedPopover by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val motion = motionScheme

    LaunchedEffect(expandedPopover) {
        host.isPaused = expandedPopover
    }
    val nav = host.settings.navigation
    org.nsh07.pomodoro.ui.notification.ClaimNotificationChannelEffect(
        center = host.notificationCenter,
        hostId = "mobile_topbar_pulse",
        enabled = nav.pulseHubEnabled && nav.pulseHubMobileTopBarEnabled && nav.pulseHubReceiveNotifications && nav.pulseHubShowResumeProgressCard,
        channels = setOf(org.nsh07.pomodoro.ui.notification.PtiloNotificationChannel.RESUME_PROGRESS)
    )

    val badgeShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "mobile_pulse_badge",
        index = card.kind.ordinal
    )

    Box(modifier = modifier) {
        Surface(
            onClick = { expandedPopover = !expandedPopover },
            shape = CircleShape,
            color = if (card.isPriorityInterrupt) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
            contentColor = if (card.isPriorityInterrupt) colorScheme.onSecondaryContainer else colorScheme.onSurface,
            border = BorderStroke(
                1.dp,
                if (card.isPriorityInterrupt) colorScheme.primary.copy(alpha = 0.35f)
                else colorScheme.outlineVariant.copy(alpha = 0.32f)
            ),
            modifier = Modifier.fillMaxWidth().height(42.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(start = 6.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(badgeShape)
                        .background(
                            if (card.isPriorityInterrupt) colorScheme.primary
                            else colorScheme.primaryContainer.copy(alpha = 0.78f)
                        )
                ) {
                    Icon(
                        painterResource(card.icon),
                        contentDescription = card.title,
                        tint = if (card.isPriorityInterrupt) colorScheme.onPrimary else colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                }

                AnimatedContent(
                    targetState = card,
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 2 })
                            .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 2 })
                    },
                    modifier = Modifier.weight(1f),
                    label = "mobile_pulse_text"
                ) { current ->
                    Text(
                        text = current.compactLabel,
                        style = typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (card.isPriorityInterrupt) {
                    Surface(
                        onClick = card.onPrimaryAction,
                        shape = CircleShape,
                        color = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ) {
                        Text(
                            text = card.actionLabel,
                            style = typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (host.carouselCards.size > 1) {
                    PulseCarouselDots(
                        count = host.carouselCards.size,
                        activeIndex = host.carouselIndex.mod(host.carouselCards.size)
                    )
                }
            }
        }

        if (expandedPopover) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, with(density) { 48.dp.roundToPx() }),
                onDismissRequest = { expandedPopover = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface,
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
                    modifier = Modifier.widthIn(min = 240.dp, max = 336.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(badgeShape)
                                    .background(colorScheme.primaryContainer)
                            ) {
                                Icon(
                                    painterResource(card.icon),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = card.title,
                                style = typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    expandedPopover = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.settings),
                                    contentDescription = "中枢设置",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = card.detailText,
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!card.isPriorityInterrupt && host.carouselCards.size > 1) {
                                    TextButton(
                                        onClick = { host.prevCard() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("上一条") }
                                    TextButton(
                                        onClick = { host.nextCard() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("下一条") }
                                } else if (card.onDismiss != null) {
                                    TextButton(
                                        onClick = {
                                            card.onDismiss.invoke()
                                            expandedPopover = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) { Text("忽略") }
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    card.onPrimaryAction()
                                    expandedPopover = false
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(card.actionLabel, style = typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class TopBarCompactActionItem(
    val icon: DrawableResource,
    val label: String,
    val selected: Boolean = false,
    val badgeCount: Int = 0,
    val onClick: () -> Unit
)

/**
 * 移动端空间紧张时，将多个顶栏工具按钮堆叠成一个比单个按钮略宽（~54dp）的 Expressive 叠层簇按钮，
 * 点击后弹出菜单完整呈现所有动作，绝不裁剪或溢出。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloMobileTopBarStackedActions(
    actions: List<TopBarCompactActionItem>,
    workspaceBubbleSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (actions.isEmpty()) return
    var menuExpanded by remember { mutableStateOf(false) }
    val previewActions = actions.take(3)
    val totalBadge = actions.sumOf { it.badgeCount }

    Box(modifier = modifier) {
        Surface(
            onClick = { menuExpanded = true },
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.32f)),
            modifier = Modifier
                .width(if (previewActions.size >= 3) 56.dp else 50.dp)
                .height(42.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                previewActions.forEachIndexed { index, item ->
                    val step = (index * 13).dp
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset(x = step)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(
                                if (item.selected) colorScheme.primaryContainer
                                else colorScheme.surfaceContainerHighest
                            )
                            .border(1.5.dp, colorScheme.surfaceContainerHigh, CircleShape)
                    ) {
                        Icon(
                            painterResource(item.icon),
                            contentDescription = null,
                            tint = if (item.selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                if (totalBadge > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 1.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            actions.forEach { item ->
                DropdownMenuItem(
                    leadingIcon = {
                        Icon(
                            painterResource(item.icon),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    text = {
                        val suffix = if (item.badgeCount > 0) " (${item.badgeCount})" else ""
                        Text("${item.label}$suffix")
                    },
                    onClick = {
                        menuExpanded = false
                        item.onClick()
                    }
                )
            }
            if (workspaceBubbleSlot != null) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    workspaceBubbleSlot()
                }
            }
        }
    }
}

@Composable
private fun PulseCarouselDots(
    count: Int,
    activeIndex: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count.coerceAtMost(5)) { idx ->
            val active = idx == activeIndex
            Box(
                modifier = Modifier
                    .size(width = if (active) 10.dp else 4.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) colorScheme.primary
                        else colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
                    )
            )
        }
    }
}
