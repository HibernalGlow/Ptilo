package org.nsh07.pomodoro.ui.rhythm

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloPulseHubHost
import org.nsh07.pomodoro.ui.PulseHubCard
import org.nsh07.pomodoro.ui.hub.PtiloGlobalHubAction
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.BubbleAvatarImage
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.restore

/** Rhythm MiniPlayer 的 Expressive 动效参数，与 `ref/Rhythm` 的 `MiniPlayerMotion.kt` 对齐。 */
private object FusedBarMotion {
    const val SpatialDamping = 0.8f
    const val SpatialStiffness = 380f
}

/**
 * 融合气泡播放条的统一条目模型：
 * 按优先级聚合「高优通知 > 活跃工作区气泡 > Pulse Hub 轮播卡」，上下滑动在同一胶囊内切换。
 */
sealed interface FusedBarEntry {
    val id: String
    val title: String
    val subtitle: String
    val badgeText: String?
    val progress: Float?
    val isPriority: Boolean
    val actionLabel: String

    /** 高优恢复进度/定位通知（可左滑关闭）。 */
    data class Interrupt(
        val card: PulseHubCard,
        override val progress: Float? = null
    ) : FusedBarEntry {
        override val id: String get() = "interrupt:${card.kind}:${card.title}"
        override val title: String get() = card.title
        override val subtitle: String get() = card.detailText
        override val badgeText: String? get() = card.compactLabel
        override val isPriority: Boolean get() = true
        override val actionLabel: String get() = card.actionLabel
    }

    /** 后台画师/小说/特殊面板工作区气泡。 */
    data class WorkspaceBubble(val workspace: ArtistWorkspace) : FusedBarEntry {
        override val id: String get() = "workspace:${workspace.workspaceId}"
        override val title: String get() = workspace.displayTitle
        override val subtitle: String
            get() = when (workspace.kind) {
                org.nsh07.pomodoro.ui.workspace.WorkspaceKind.NOVEL -> "小说工作区"
                org.nsh07.pomodoro.ui.workspace.WorkspaceKind.NOVEL_SERIES -> "小说系列"
                org.nsh07.pomodoro.ui.workspace.WorkspaceKind.SPECIAL_PANEL -> "快捷面板"
                else -> "画师工作区 · ${workspace.artworkTabs.size} 件作品"
            }
        override val badgeText: String? get() = null
        override val progress: Float? get() = null
        override val isPriority: Boolean get() = false
        override val actionLabel: String get() = "打开工作区"
    }

    /** Pulse Hub 轮播卡（同步、预设更新、榜单单、统计等）。 */
    data class PulseCard(val card: PulseHubCard) : FusedBarEntry {
        override val id: String get() = "pulse:${card.kind}:${card.title}"
        override val title: String get() = card.title
        override val subtitle: String get() = card.detailText
        override val badgeText: String? get() = card.compactLabel
        override val progress: Float? get() = null
        override val isPriority: Boolean get() = card.isPriorityInterrupt
        override val actionLabel: String get() = card.actionLabel
    }
}

/**
 * 聚合当前可用的融合条目：高优通知 > 工作区气泡 > 轮播卡，并去重。
 * 直接在当前组合中调用；读取 [PtiloPulseHubHost] 与工作区列表的状态即可自动响应变化。
 */
fun buildFusedBarEntries(
    host: PtiloPulseHubHost,
    workspaces: List<ArtistWorkspace>
): List<FusedBarEntry> = buildList {
    val interrupt = resolveFusedInterruptCard(host)
    if (interrupt != null) add(FusedBarEntry.Interrupt(interrupt, interruptProgress(host)))
    workspaces.forEach { add(FusedBarEntry.WorkspaceBubble(it)) }
    host.carouselCards.forEach { card ->
        if (interrupt == null || card.title != interrupt.title) add(FusedBarEntry.PulseCard(card))
    }
}

private fun interruptProgress(host: PtiloPulseHubHost): Float? {
    val controller = host.notificationCenter.activeProgressController ?: return null
    return if (controller.isLocating) (controller.locatingPage.coerceIn(1, 5) / 5f) else null
}

/**
 * Rhythm 融合气泡播放条：
 * - 左侧专辑封面位承载当前工作区头像或条目徽标，点击进入对应工作区/执行条目动作；
 * - 中部为上下滑动切换的弹性双行文本，右侧依次为当前页面注册的上下文按钮、完整菜单入口与收起按钮；
 * - 条目自带进度时在胶囊底边渲染细进度条；高优通知支持左滑关闭/静音。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloRhythmFusedBubbleBar(
    entries: List<FusedBarEntry>,
    registeredActions: List<PtiloGlobalHubAction>,
    settings: PtiloSettings,
    onOpenFullMenu: () -> Unit,
    onCollapse: () -> Unit,
    onActivateEntry: (FusedBarEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return

    var activeIndex by rememberSaveable { mutableIntStateOf(0) }
    var swipeDirection by remember { mutableIntStateOf(1) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    LaunchedEffect(entries.size) {
        if (activeIndex > entries.lastIndex) activeIndex = 0
    }
    val currentEntry = entries[activeIndex.coerceIn(0, entries.lastIndex)]

    val containerColor by animateColorAsState(
        targetValue = if (currentEntry.isPriority) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = spring(stiffness = FusedBarMotion.SpatialStiffness),
        label = "fused_bar_bg"
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val directActionLimit = if (maxWidth < 420.dp) 1 else 2
        val dragThresholdPx = with(density) { 26.dp.toPx() }

        Surface(
            shape = RoundedCornerShape(percent = 50),
            color = containerColor,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (currentEntry.isPriority) colorScheme.primary.copy(alpha = 0.35f)
                else colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .height(64.dp)
                .testTag("rhythm_fused_bubble_bar")
                .pointerInput(entries.size, currentEntry.id) {
                    if (entries.size <= 1 && currentDismissAction(currentEntry) == null) return@pointerInput
                    var totalX = 0f
                    var totalY = 0f
                    detectDragGestures(
                        onDragStart = {
                            totalX = 0f
                            totalY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalX += dragAmount.x
                            totalY += dragAmount.y
                        },
                        onDragEnd = {
                            val horizontal = kotlin.math.abs(totalX) > kotlin.math.abs(totalY)
                            when {
                                horizontal && totalX < -dragThresholdPx -> {
                                    val dismiss = currentDismissAction(currentEntry)
                                    if (dismiss != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        dismiss()
                                    }
                                }
                                horizontal -> Unit
                                totalY < -dragThresholdPx -> {
                                    swipeDirection = 1
                                    activeIndex = (activeIndex + 1) % entries.size
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                totalY > dragThresholdPx -> {
                                    swipeDirection = -1
                                    activeIndex = (activeIndex - 1 + entries.size) % entries.size
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    )
                }
                .semantics {
                    role = Role.Button
                    contentDescription = buildString {
                        append(currentEntry.title)
                        append("：")
                        append(currentEntry.subtitle)
                        if (entries.size > 1) append("。上下滑动切换，共 ${entries.size} 条")
                        if (currentDismissAction(currentEntry) != null) append("，左滑关闭")
                    }
                }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, end = 8.dp)
                ) {
                    FusedArtworkSlot(
                        entry = currentEntry,
                        settings = settings,
                        onClick = { onActivateEntry(currentEntry) }
                    )

                    AnimatedContent(
                        targetState = currentEntry,
                        contentKey = { it.id },
                        transitionSpec = { fusedEntryTransition(swipeDirection) },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                role = Role.Button
                            ) { onActivateEntry(currentEntry) },
                        label = "fused_bar_text"
                    ) { entry ->
                        Column(verticalArrangement = Arrangement.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = entry.title,
                                    style = typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val hint = entry.badgeText ?: if (entries.size > 1) "${activeIndex + 1}/${entries.size}" else null
                                if (hint != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = hint,
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = entry.subtitle,
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        registeredActions.take(directActionLimit).forEach { action ->
                            FilledTonalIconButton(
                                onClick = action.onClick,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    painter = painterResource(action.icon),
                                    contentDescription = action.label,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = onOpenFullMenu,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.grid_view),
                                contentDescription = "打开完整中枢菜单",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        FilledIconButton(
                            onClick = onCollapse,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.arrow_down),
                                contentDescription = "收起融合播放条",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                currentEntry.progress?.let { value ->
                    LinearProgressIndicator(
                        progress = { value.coerceIn(0f, 1f) },
                        color = colorScheme.primary,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(3.dp)
                    )
                }
            }
        }
    }
}

private fun currentDismissAction(entry: FusedBarEntry): (() -> Unit)? = when (entry) {
    is FusedBarEntry.Interrupt -> entry.card.onDismiss ?: entry.card.onMuteForSession
    is FusedBarEntry.PulseCard -> entry.card.onDismiss ?: entry.card.onMuteForSession
    is FusedBarEntry.WorkspaceBubble -> null
}

@Composable
private fun FusedArtworkSlot(
    entry: FusedBarEntry,
    settings: PtiloSettings,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(if (entry is FusedBarEntry.WorkspaceBubble) CircleShape else RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = entry.actionLabel },
        contentAlignment = Alignment.Center
    ) {
        when (entry) {
            is FusedBarEntry.WorkspaceBubble -> BubbleAvatarImage(
                workspace = entry.workspace,
                settings = settings,
                selected = false,
                sizeDp = 48.dp
            )
            is FusedBarEntry.Interrupt -> FusedIconTile(entry.card.icon, entry.isPriority)
            is FusedBarEntry.PulseCard -> FusedIconTile(entry.card.icon, entry.isPriority)
        }
    }
}

@Composable
private fun FusedIconTile(icon: DrawableResource, isPriority: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(if (isPriority) colorScheme.primary else colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (isPriority) colorScheme.onPrimary else colorScheme.onSecondaryContainer,
            modifier = Modifier.size(22.dp)
        )
    }
}

private fun fusedEntryTransition(direction: Int): ContentTransform =
    (
        slideInVertically(
            animationSpec = spring(
                dampingRatio = FusedBarMotion.SpatialDamping,
                stiffness = FusedBarMotion.SpatialStiffness
            ),
            initialOffsetY = { height -> if (direction >= 0) height else -height }
        ) + fadeIn()
        ).togetherWith(
        slideOutVertically(
            animationSpec = spring(
                dampingRatio = FusedBarMotion.SpatialDamping,
                stiffness = FusedBarMotion.SpatialStiffness
            ),
            targetOffsetY = { height -> if (direction >= 0) -height else height }
        ) + fadeOut()
    )

private fun resolveFusedInterruptCard(host: PtiloPulseHubHost): PulseHubCard? {
    val controller = host.notificationCenter.activeProgressController ?: return null
    if (org.nsh07.pomodoro.ui.PtiloNotificationDndStore.mutedForSession) return null
    return when {
        controller.isLocating -> PulseHubCard(
            kind = org.nsh07.pomodoro.ui.PulseHubCardKind.RESUME_PROGRESS,
            title = "正在定位进度",
            compactLabel = "定位 ${controller.locatingPage}/5",
            detailText = "正在定位第 ${controller.locatingPage}/5 页…",
            actionLabel = "停止",
            icon = Res.drawable.restore,
            isPriorityInterrupt = true,
            onPrimaryAction = { controller.cancelLocating() }
        )
        controller.showUndoTop -> PulseHubCard(
            kind = org.nsh07.pomodoro.ui.PulseHubCardKind.RESUME_PROGRESS,
            title = "已恢复上次位置",
            compactLabel = "已定位 · 回顶部",
            detailText = "点击可快速返回列表顶部",
            actionLabel = "回顶部",
            icon = Res.drawable.restore,
            isPriorityInterrupt = true,
            onPrimaryAction = { controller.undoToTop() },
            onDismiss = { controller.dismissUndo() },
            onMuteForSession = { controller.muteForSession() }
        )
        controller.shouldShowBanner -> {
            val checkpoint = controller.targetCheckpoint
            val detail = when {
                checkpoint == null -> "上次看到历史位置"
                checkpoint.deviceId.isNotBlank() && checkpoint.deviceId != controller.currentDeviceId ->
                    "接力 ${checkpoint.deviceLabel.ifBlank { "其他设备" }} · 第 ${checkpoint.approxIndex + 1} 项"
                else -> "上次看到第 ${checkpoint.approxIndex + 1} 项 · 点击立即恢复"
            }
            PulseHubCard(
                kind = org.nsh07.pomodoro.ui.PulseHubCardKind.RESUME_PROGRESS,
                title = "恢复阅读进度",
                compactLabel = "恢复进度",
                detailText = detail,
                actionLabel = "恢复",
                icon = Res.drawable.restore,
                isPriorityInterrupt = true,
                onPrimaryAction = { controller.resume() },
                onDismiss = { controller.dismissBanner() },
                onMuteForSession = { controller.muteForSession() }
            )
        }
        else -> null
    }
}
