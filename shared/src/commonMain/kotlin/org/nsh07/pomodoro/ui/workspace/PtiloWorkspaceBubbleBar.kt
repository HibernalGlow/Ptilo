package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.mobile_text
import kotlin.math.roundToInt

/**
 * 嵌入桌面/平板左侧导航栏内的画师气泡区：
 * - 空间足够时直接显示最多 3 个工作区气泡（窄侧栏显示紧凑圆头像，宽侧栏显示头像+昵称胶囊）；
 * - 超出数量或点击「更多/展开」按钮时，在侧栏右侧弹出完整的悬浮 Bubble Bar。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloSidebarWorkspaceBubbles(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    sidebarExpanded: Boolean,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return

    val maxInline = 3
    val inlineItems = manager.workspaces.take(maxInline)
    val overflowCount = (manager.workspaces.size - inlineItems.size).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (sidebarExpanded) 12.dp else 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HorizontalDivider(
            color = colorScheme.outlineVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 2.dp)
        )

        if (sidebarExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "画师工作区 (${manager.workspaces.size})",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = CircleShape,
                    color = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            manager.setBarState(
                                if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED
                                else BubbleBarVisualState.EXPANDED
                            )
                        }
                ) {
                    Text(
                        text = if (overflowCount > 0) "+$overflowCount 展开" else "悬浮栏",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        inlineItems.forEach { ws ->
            val selected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
            if (sidebarExpanded) {
                Surface(
                    shape = if (selected) shapes.medium else CircleShape,
                    color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                    contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(if (selected) shapes.medium else CircleShape)
                        .clickable { onSelectWorkspace(ws.workspaceId) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BubbleAvatarImage(workspace = ws, settings = settings, selected = selected, sizeDp = 30.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ws.artistName.ifBlank { "画师 #${ws.artistId}" },
                                style = typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ws.artworkTabs.isNotEmpty() || ws.dormant) {
                                Text(
                                    text = buildString {
                                        if (ws.artworkTabs.isNotEmpty()) append("${ws.artworkTabs.size} 作品")
                                        if (ws.dormant) {
                                            if (isNotEmpty()) append(" · ")
                                            append("休眠")
                                        }
                                    },
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭 ${ws.artistName} 工作区",
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .clickable { onDismissWorkspace(ws.workspaceId) }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { onSelectWorkspace(ws.workspaceId) },
                    contentAlignment = Alignment.Center
                ) {
                    BubbleAvatarImage(workspace = ws, settings = settings, selected = selected, sizeDp = 38.dp)
                    if (ws.artworkTabs.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.tertiary,
                            contentColor = colorScheme.onTertiary,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            Text(
                                text = "${ws.artworkTabs.size}",
                                style = typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        // 窄侧栏下，有更多工作区或希望浮出管理时，提供胶囊按钮在侧栏右侧展开悬浮气泡栏
        if (!sidebarExpanded && (overflowCount > 0 || manager.workspaces.size > 1)) {
            Surface(
                shape = CircleShape,
                color = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.primary else colorScheme.secondaryContainer,
                contentColor = if (manager.barState == BubbleBarVisualState.EXPANDED) colorScheme.onPrimary else colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        manager.setBarState(
                            if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED
                            else BubbleBarVisualState.EXPANDED
                        )
                    }
                    .semantics { contentDescription = "在侧栏旁展开全部画师工作区" }
            ) {
                Text(
                    text = if (overflowCount > 0) "+$overflowCount" else "•••",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Workspace Bubble Bar 浮层：
 * - 桌面/平板启用左侧栏（[hasSideRail] = true）时，平时收纳在左侧栏内；仅当展开悬浮态时浮出在**侧栏右侧旁边**（BottomStart）；
 * - 平板/桌面未启用左侧栏时，停靠在底部左侧（BottomStart），不再占用右下角；
 * - 手机端采用更贴合单手拇指热区的布局：在发现流中位于底部导航栏正上方，展开时底部居中弹出；收起/把手态仍支持边缘拖动吸附。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloWorkspaceBubbleBarOverlay(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    hasSideRail: Boolean = false,
    onSelectWorkspace: (String) -> Unit,
    onDismissWorkspace: (String) -> Unit,
    onOpenDiscoverFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return

    val motion = motionScheme
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val density = LocalDensity.current

    // 有左侧栏或开启底栏融合模式时，平时不显示边缘悬浮球，仅展开态浮出选择面板
    val mergeInBottomBar = if (isPhone) settings.workspaceBubblesInBottomDockMobile else settings.workspaceBubblesInBottomDockDesktop
    val showBubbleHost = (!hasSideRail && !mergeInBottomBar) || manager.barState == BubbleBarVisualState.EXPANDED
    if (!showBubbleHost) return

    var draggingBubbleId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dropHot by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize().zIndex(24f)) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }

        // 展开态外部遮罩：点击空白处收起为 Collapsed，不销毁工作区
        AnimatedVisibility(
            visible = manager.barState == BubbleBarVisualState.EXPANDED,
            enter = fadeIn(motion.fastEffectsSpec()),
            exit = fadeOut(motion.fastEffectsSpec())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.16f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        manager.setBarState(BubbleBarVisualState.COLLAPSED)
                    }
            )
        }

        // 拖拽关闭目标区域（底部居中红色胶囊）
        AnimatedVisibility(
            visible = draggingBubbleId != null,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.85f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .zIndex(30f)
        ) {
            val zoneContainer by animateColorAsState(if (dropHot) colorScheme.error else colorScheme.errorContainer)
            val zoneContent by animateColorAsState(if (dropHot) colorScheme.onError else colorScheme.onErrorContainer)
            Surface(
                shape = CircleShape,
                color = zoneContainer,
                contentColor = zoneContent,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(painter = painterResource(Res.drawable.clear), contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (dropHot) "松手关闭该工作区" else "拖到此处关闭工作区",
                        style = typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 溢出列表弹层（超出 5 个工作区时，跟随气泡栏停靠在侧栏右侧或手机底部）
        val overflowItems = manager.overflowWorkspaces()
        AnimatedVisibility(
            visible = manager.barState == BubbleBarVisualState.EXPANDED && manager.overflowOpen && overflowItems.isNotEmpty(),
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f),
            modifier = Modifier
                .align(if (isPhone) Alignment.BottomCenter else Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 86.dp)
                .zIndex(28f)
        ) {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.widthIn(min = 240.dp, max = 300.dp).heightIn(max = 280.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "更多后台工作区 (${overflowItems.size})",
                        style = typography.labelLarge,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(overflowItems, key = { it.workspaceId }) { ws ->
                            Surface(
                                shape = shapes.medium,
                                color = colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shapes.medium)
                                    .clickable { onSelectWorkspace(ws.workspaceId) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    BubbleAvatarImage(workspace = ws, settings = settings, selected = false, sizeDp = 32.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ws.artistName.ifBlank { "画师 #${ws.artistId}" },
                                            style = typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${ws.artworkTabs.size} 个作品${if (ws.dormant) " · 休眠" else ""}",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { onDismissWorkspace(ws.workspaceId) }) {
                                        Text("关闭", color = colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 定位策略：
        // 1. 桌面/平板：悬浮在左侧栏右侧旁边（BottomStart），完全避开右下角；
        // 2. 手机端：展开态在底部居中（单手拇指区），收起/把手态在发现流中位于底部导航栏上方且支持左右边缘拖动吸附。
        val isPhoneFloatingEdge = isPhone && manager.barState != BubbleBarVisualState.EXPANDED
        var phoneTempDragX by remember { mutableFloatStateOf(0f) }
        var phoneTempDragY by remember { mutableFloatStateOf(0f) }
        var isDraggingPhoneStack by remember { mutableStateOf(false) }

        val bubbleAlignment = when {
            isPhoneFloatingEdge -> if (manager.phoneEdgeSide == BubbleEdgeSide.LEFT) Alignment.TopStart else Alignment.TopEnd
            isPhone -> Alignment.BottomCenter
            else -> Alignment.BottomStart
        }

        val phoneTopDp = with(density) {
            (containerHeightPx * manager.phoneVerticalFraction).toDp().coerceIn(72.dp, (maxHeight - 136.dp).coerceAtLeast(80.dp))
        }

        Box(
            modifier = Modifier
                .align(bubbleAlignment)
                .then(
                    if (isPhoneFloatingEdge) {
                        Modifier
                            .padding(
                                top = phoneTopDp,
                                start = if (manager.phoneEdgeSide == BubbleEdgeSide.LEFT) 10.dp else 0.dp,
                                end = if (manager.phoneEdgeSide == BubbleEdgeSide.RIGHT) 10.dp else 0.dp
                            )
                            .offset {
                                if (isDraggingPhoneStack) IntOffset(phoneTempDragX.roundToInt(), phoneTempDragY.roundToInt())
                                else IntOffset.Zero
                            }
                            .pointerInput(manager.phoneEdgeSide, manager.phoneVerticalFraction, containerWidthPx, containerHeightPx) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDraggingPhoneStack = true
                                        phoneTempDragX = 0f
                                        phoneTempDragY = 0f
                                    },
                                    onDragEnd = {
                                        val baseX = if (manager.phoneEdgeSide == BubbleEdgeSide.LEFT) 40f else containerWidthPx - 40f
                                        val finalX = baseX + phoneTempDragX
                                        val nextSide = if (finalX < containerWidthPx * 0.5f) BubbleEdgeSide.LEFT else BubbleEdgeSide.RIGHT
                                        val baseY = containerHeightPx * manager.phoneVerticalFraction
                                        val nextFraction = ((baseY + phoneTempDragY) / containerHeightPx.coerceAtLeast(1f)).coerceIn(0.14f, 0.78f)
                                        manager.updatePhonePosition(nextSide, nextFraction)
                                        isDraggingPhoneStack = false
                                        phoneTempDragX = 0f
                                        phoneTempDragY = 0f
                                    },
                                    onDragCancel = {
                                        isDraggingPhoneStack = false
                                        phoneTempDragX = 0f
                                        phoneTempDragY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        phoneTempDragX += dragAmount.x
                                        phoneTempDragY += dragAmount.y
                                    }
                                )
                            }
                    } else {
                        Modifier
                            .navigationBarsPadding()
                            .padding(
                                start = 14.dp,
                                end = 14.dp,
                                bottom = if (isPhone) 16.dp else 18.dp
                            )
                    }
                )
        ) {
            AnimatedContent(
                targetState = manager.barState,
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.9f))
                        .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastEffectsSpec(), targetScale = 0.9f))
                }
            ) { currentBarState ->
                when (currentBarState) {
                    BubbleBarVisualState.STASHED -> {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.inverseSurface.copy(alpha = 0.9f),
                            contentColor = colorScheme.inverseOnSurface,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { manager.setBarState(BubbleBarVisualState.COLLAPSED) }
                                .semantics { contentDescription = "展开画师工作区气泡栏" }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(26.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.inverseOnSurface.copy(alpha = 0.78f))
                                )
                                Text(text = "${manager.workspaces.size}", style = typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    BubbleBarVisualState.COLLAPSED -> {
                        val visible = manager.visibleCollapsedBubbles()
                        val extra = (manager.workspaces.size - visible.size).coerceAtLeast(0)
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainer,
                            tonalElevation = 6.dp,
                            shadowElevation = 8.dp,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { manager.setBarState(BubbleBarVisualState.EXPANDED) }
                                .semantics { contentDescription = "展开画师工作区列表，当前共 ${manager.workspaces.size} 个" }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = if (extra > 0) 10.dp else 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                visible.forEachIndexed { idx, ws ->
                                    Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                                        BubbleAvatarImage(
                                            workspace = ws,
                                            settings = settings,
                                            selected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId,
                                            sizeDp = 38.dp
                                        )
                                    }
                                }
                                if (extra > 0) {
                                    Spacer(Modifier.width((2 - visible.size * 4).coerceAtLeast(2).dp))
                                    Surface(shape = CircleShape, color = colorScheme.primaryContainer, contentColor = colorScheme.onPrimaryContainer) {
                                        Text(
                                            text = "+$extra",
                                            style = typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BubbleBarVisualState.EXPANDED -> {
                        val visible = manager.visibleExpandedBubbles()
                        val overflowCount = manager.overflowWorkspaces().size
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = colorScheme.surfaceContainer,
                            tonalElevation = 8.dp,
                            shadowElevation = 12.dp,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                visible.forEach { ws ->
                                    val isSelected = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                                    val isBeingDragged = draggingBubbleId == ws.workspaceId
                                    val sameArtistCount = manager.workspaces.count { it.artistId == ws.artistId }
                                    Box(
                                        modifier = Modifier
                                            .then(
                                                if (isBeingDragged) {
                                                    Modifier
                                                        .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                                                        .zIndex(40f)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .pointerInput(ws.workspaceId) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        draggingBubbleId = ws.workspaceId
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                    },
                                                    onDragEnd = {
                                                        val shouldDismiss = dropHot
                                                        draggingBubbleId = null
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                        if (shouldDismiss) onDismissWorkspace(ws.workspaceId)
                                                    },
                                                    onDragCancel = {
                                                        draggingBubbleId = null
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        dropHot = false
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetX += dragAmount.x
                                                        dragOffsetY += dragAmount.y
                                                        dropHot = dragOffsetY > 42f || dragOffsetY < -110f
                                                    }
                                                )
                                            }
                                    ) {
                                        BubbleItemTile(
                                            workspace = ws,
                                            settings = settings,
                                            selected = isSelected,
                                            showInstanceBadge = sameArtistCount > 1,
                                            onClick = { onSelectWorkspace(ws.workspaceId) },
                                            onDismiss = { onDismissWorkspace(ws.workspaceId) }
                                        )
                                    }
                                }

                                if (overflowCount > 0) {
                                    FilledTonalIconButton(
                                        onClick = { manager.toggleOverflow() },
                                        shapes = IconButtonDefaults.shapes(),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Text("+$overflowCount", style = typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }

                                FilledTonalIconButton(
                                    onClick = onOpenDiscoverFeed,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(painter = painterResource(Res.drawable.add), contentDescription = "返回发现流打开新画师", modifier = Modifier.size(18.dp))
                                }

                                FilledTonalIconButton(
                                    onClick = { manager.setBarState(if (hasSideRail || mergeInBottomBar) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.STASHED) },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(painter = painterResource(Res.drawable.arrow_down), contentDescription = "收起气泡栏（不关闭工作区）", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleItemTile(
    workspace: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    showInstanceBadge: Boolean,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(modifier = Modifier.size(46.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .clickable(onClick = onClick)
                .semantics { contentDescription = "${workspace.displayTitle} 工作区 ${workspace.workspaceId}" }
        ) {
            BubbleAvatarImage(workspace = workspace, settings = settings, selected = selected, sizeDp = 42.dp)
        }

        if (workspace.kind == WorkspaceKind.NOVEL) {
            Surface(
                shape = CircleShape,
                color = colorScheme.tertiary,
                contentColor = colorScheme.onTertiary,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = "${(workspace.novelProgress * 100).toInt().coerceIn(0, 100)}%",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (workspace.artworkTabs.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = colorScheme.tertiary,
                contentColor = colorScheme.onTertiary,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = "${workspace.artworkTabs.size}",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        } else if (showInstanceBadge) {
            Surface(
                shape = CircleShape,
                color = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Text(
                    text = workspace.workspaceId.removePrefix("ws-"),
                    style = typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        if (selected) {
            Surface(
                shape = CircleShape,
                color = colorScheme.error,
                contentColor = colorScheme.onError,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
                    .semantics { contentDescription = "关闭 ${workspace.displayTitle} 工作区" }
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(painter = painterResource(Res.drawable.clear), contentDescription = null, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}

@Composable
private fun BubbleAvatarImage(
    workspace: ArtistWorkspace,
    settings: PtiloSettings,
    selected: Boolean,
    sizeDp: Dp
) {
    val isNovel = workspace.kind == WorkspaceKind.NOVEL
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isNovel -> 10.dp
            selected -> 14.dp
            else -> sizeDp / 2
        }
    )
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor by animateColorAsState(
        targetValue = when {
            selected && isNovel -> colorScheme.tertiary
            selected -> colorScheme.primary
            else -> colorScheme.surfaceContainerLowest
        }
    )
    val trackColor = colorScheme.tertiary.copy(alpha = 0.22f)
    val progressColor = colorScheme.tertiary

    Box(modifier = Modifier.size(sizeDp).alpha(if (workspace.dormant) 0.58f else 1f)) {
        Surface(
            shape = shape,
            color = if (isNovel) colorScheme.tertiaryContainer else colorScheme.primaryContainer,
            border = BorderStroke(if (selected) 2.5.dp else 1.5.dp, borderColor),
            modifier = Modifier.fillMaxSize()
        ) {
            if (isNovel) {
                if (workspace.novelCoverUrl.isNotBlank()) {
                    PtiloAsyncImage(
                        url = workspace.novelCoverUrl,
                        settings = settings,
                        contentDescription = workspace.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(shape)
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(tomato.shared.generated.resources.Res.drawable.mobile_text),
                            contentDescription = workspace.displayTitle,
                            tint = colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(sizeDp * 0.48f)
                        )
                    }
                }
            } else if (workspace.avatarUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = workspace.avatarUrl,
                    settings = settings,
                    contentDescription = workspace.artistName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(shape)
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = workspace.artistName.take(2).ifBlank { "P" },
                        style = typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (isNovel) {
            val pct = workspace.novelProgress.coerceIn(0f, 1f)
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 2.5.dp.toPx()
                val inset = strokeWidth / 2f
                val w = size.width - strokeWidth
                val h = size.height - strokeWidth
                val r = 10.dp.toPx()
                drawRoundRect(
                    color = trackColor,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(w, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth)
                )
                if (pct > 0.005f) {
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * pct,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(w, h),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth)
                    )
                }
            }
        }
    }
}

/**
 * 嵌入底栏（主底部 Dock 与工作区底部胶囊）的紧凑工作区气泡入口：
 * - 单个工作区时展示 1 个画师头像；多个工作区时展示最多 2 个重叠堆叠头像 + 数量角标；
 * - 点击：展开/收起完整 Bubble Bar 面板以切换、新建或关闭；
 * - 左右滑动手势：直接在上/下一个工作区之间快速切换。
 */
@Composable
fun PtiloBottomBarWorkspaceChip(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 24.dp.toPx() }
    val visible = manager.visibleCollapsedBubbles()
    val extra = (manager.workspaces.size - visible.size).coerceAtLeast(0)

    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }
    var swipeTriggered by remember { mutableStateOf(false) }

    Surface(
        shape = CircleShape,
        color = if (manager.isWorkspaceFocused) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
        contentColor = if (manager.isWorkspaceFocused) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        border = BorderStroke(1.dp, if (manager.isWorkspaceFocused) colorScheme.primary else colorScheme.outlineVariant),
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .pointerInput(manager.workspaces.size, manager.selectedWorkspaceId, manager.isWorkspaceFocused) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAccumulatedX = 0f
                        swipeTriggered = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (swipeTriggered) return@detectHorizontalDragGestures
                        dragAccumulatedX += dragAmount
                        if (kotlin.math.abs(dragAccumulatedX) >= swipeThresholdPx) {
                            swipeTriggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val list = manager.workspaces
                            if (list.size > 1) {
                                val currentIdx = list.indexOfFirst { it.workspaceId == manager.selectedWorkspaceId }.coerceAtLeast(0)
                                val step = if (dragAccumulatedX < 0f) 1 else -1
                                val nextIdx = (currentIdx + step + list.size) % list.size
                                manager.selectWorkspace(list[nextIdx].workspaceId, collapseBar = true)
                            } else if (list.size == 1) {
                                if (manager.isWorkspaceFocused) manager.collapseToFeed()
                                else manager.selectWorkspace(list.first().workspaceId, collapseBar = true)
                            }
                        }
                    }
                )
            }
            .clickable {
                val nextState = if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
                manager.setBarState(nextState)
            }
            .semantics { contentDescription = "画师工作区入口（点击展开，左右滑动切换），当前共 ${manager.workspaces.size} 个" }
    ) {
        Row(
            modifier = Modifier.padding(
                start = 5.dp,
                end = if (extra > 0) 9.dp else 5.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visible.forEachIndexed { idx, ws ->
                val isCurrent = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                    BubbleAvatarImage(workspace = ws, settings = settings, selected = isCurrent, sizeDp = 30.dp)
                }
            }
            if (extra > 0) {
                Spacer(Modifier.width((2 - visible.size * 3).coerceAtLeast(2).dp))
                Surface(shape = CircleShape, color = colorScheme.primary, contentColor = colorScheme.onPrimary) {
                    Text(
                        text = "+$extra",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
