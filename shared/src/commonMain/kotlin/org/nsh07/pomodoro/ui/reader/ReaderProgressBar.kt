package org.nsh07.pomodoro.ui.reader

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.CancellationException
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ReaderDocument
import org.ptilo.core.domain.reader.ReaderImageMarker
import org.ptilo.core.domain.reader.ReaderPreferences
import kotlin.math.roundToInt

/**
 * 小说阅读器进度条：
 * - 在进度条上方标注正文中的插图位置节点；
 * - 桌面端悬停（hover）或移动端/桌面端点击节点即可弹出插图缩略图预览；
 * - 长按节点可直接跳转到对应插图所在的正文位置。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ReaderProgressRow(
    session: ReaderSession,
    document: ReaderDocument,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrevNovel: () -> Unit,
    onNextNovel: () -> Unit,
    onMessage: (String) -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val markers = remember(document) { document.imageMarkers }
    var drag by remember(document) { mutableStateOf<Float?>(null) }
    var hoveredMarker by remember(document) { mutableStateOf<ReaderImageMarker?>(null) }
    var pinnedMarker by remember(document) { mutableStateOf<ReaderImageMarker?>(null) }
    val activePreview = pinnedMarker ?: hoveredMarker
    val pct = (((drag ?: session.progress) * 100).toInt()).coerceIn(0, 100)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (hasPrev) {
            TextButton(onClick = onPrevNovel, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("上一篇", color = ink, style = typography.labelMedium)
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            if (markers.isNotEmpty()) {
                ReaderImageMarkerLane(
                    markers = markers,
                    activePreview = activePreview,
                    pinnedMarker = pinnedMarker,
                    session = session,
                    preferences = preferences,
                    settings = settings,
                    accent = accent,
                    ink = ink,
                    onHoverChanged = { marker, hovered ->
                        if (hovered) {
                            hoveredMarker = marker
                        } else if (hoveredMarker?.index == marker.index) {
                            hoveredMarker = null
                        }
                    },
                    onTogglePin = { marker ->
                        pinnedMarker = if (pinnedMarker?.index == marker.index) null else marker
                    },
                    onDismissPin = { pinnedMarker = null },
                    onJumpToMarker = { marker ->
                        pinnedMarker = null
                        hoveredMarker = null
                        session.seek(marker.offset)
                        onMessage("已跳转到第 ${marker.index + 1} 张插图")
                    }
                )
            }

            Slider(
                value = drag ?: session.progress,
                onValueChange = {
                    drag = it
                    pinnedMarker = null
                },
                onValueChangeFinished = {
                    drag?.let { session.seek((it * document.source.length).toInt()) }
                    drag = null
                },
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Text(
                text = "$pct%",
                style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        if (hasNext) {
            TextButton(onClick = onNextNovel, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                Text("下一篇", color = ink, style = typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ReaderImageMarkerLane(
    markers: List<ReaderImageMarker>,
    activePreview: ReaderImageMarker?,
    pinnedMarker: ReaderImageMarker?,
    session: ReaderSession,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    accent: Color,
    ink: Color,
    onHoverChanged: (ReaderImageMarker, Boolean) -> Unit,
    onTogglePin: (ReaderImageMarker) -> Unit,
    onDismissPin: () -> Unit,
    onJumpToMarker: (ReaderImageMarker) -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val hitSize = 24.dp
    val positionProvider = remember(density) {
        with(density) {
            AboveMarkerPositionProvider(
                gapPx = 8.dp.roundToPx(),
                marginPx = 12.dp.roundToPx()
            )
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val insetPx = with(density) { 10.dp.toPx() }
        val usableWidthPx = (constraints.maxWidth.toFloat() - insetPx * 2f).coerceAtLeast(1f)
        val hitHalfPx = with(density) { (hitSize / 2).toPx() }

        markers.forEach { marker ->
            val centerX = insetPx + usableWidthPx * marker.fraction
            val interactionSource = remember(marker.index) { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            val isActive = activePreview?.index == marker.index
            val isPinned = pinnedMarker?.index == marker.index

            LaunchedEffect(isHovered, marker) {
                onHoverChanged(marker, isHovered)
            }

            val dotSize by animateDpAsState(
                targetValue = if (isActive) 12.dp else 9.dp,
                animationSpec = motionScheme.fastSpatialSpec()
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset((centerX - hitHalfPx).roundToInt(), 0) }
                    .size(width = hitSize, height = 22.dp)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onTogglePin(marker) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onJumpToMarker(marker)
                        }
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(dotSize)
                            .clip(CircleShape)
                            .background(if (isActive) accent else accent.copy(alpha = 0.85f))
                            .border(
                                width = if (isActive) 2.dp else 1.5.dp,
                                color = preferences.paper(),
                                shape = CircleShape
                            )
                    )
                    Box(
                        modifier = Modifier
                            .width(1.5.dp)
                            .height(4.dp)
                            .background(if (isActive) accent else accent.copy(alpha = 0.65f))
                    )
                }

                if (isActive) {
                    Popup(
                        popupPositionProvider = positionProvider,
                        onDismissRequest = { if (isPinned) onDismissPin() },
                        properties = PopupProperties(focusable = isPinned)
                    ) {
                        ReaderImageMarkerPreviewCard(
                            marker = marker,
                            isPinned = isPinned,
                            session = session,
                            preferences = preferences,
                            settings = settings,
                            onJump = { onJumpToMarker(marker) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderImageMarkerPreviewCard(
    marker: ReaderImageMarker,
    isPinned: Boolean,
    session: ReaderSession,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    onJump: () -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    var url by remember(marker.target) { mutableStateOf(session.peekResolvedImage(marker.target)) }
    var failed by remember(marker.target) { mutableStateOf(false) }

    LaunchedEffect(session, marker.target) {
        if (url != null) return@LaunchedEffect
        failed = false
        try {
            url = session.resolveImage(marker.target)
            failed = url == null
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = ink,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.width(182.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ink.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                val resolved = url
                when {
                    resolved != null -> PtiloAsyncImage(
                        url = resolved,
                        settings = settings,
                        contentDescription = "插图 ${marker.index + 1} 预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    failed -> Text(
                        text = "插图暂不可用",
                        style = typography.labelSmall,
                        color = ink.copy(alpha = 0.65f)
                    )
                    else -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = accent
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "插图 ${marker.index + 1} · ${(marker.fraction * 100).roundToInt()}%",
                    style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = ink
                )
                if (isPinned) {
                    Surface(
                        onClick = onJump,
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.16f),
                        contentColor = accent
                    ) {
                        Text(
                            text = "跳转",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Text(
                        text = "长按跳转",
                        style = typography.labelSmall,
                        color = ink.copy(alpha = 0.62f)
                    )
                }
            }
        }
    }
}

private class AboveMarkerPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val desiredX = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = desiredX.coerceIn(marginPx, maxX)
        val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(marginPx)
        return IntOffset(x, y)
    }
}
