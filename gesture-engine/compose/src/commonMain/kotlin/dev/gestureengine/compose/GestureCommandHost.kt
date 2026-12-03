package dev.gestureengine.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.gestureengine.core.GestureCommandBinding
import dev.gestureengine.core.GestureCommandEngine
import dev.gestureengine.core.GestureDispatchResult
import dev.gestureengine.core.GesturePoint
import dev.gestureengine.core.GestureRecognitionResult
import dev.gestureengine.core.GestureStroke
import kotlinx.coroutines.delay

/**
 * Live state exposed to custom HUD renderers or observers.
 */
data class GestureHudSnapshot(
    val isDrawing: Boolean,
    val symbol: String,
    val title: String,
    val subtitle: String,
    val isRecognized: Boolean,
)

/**
 * Drop-in Compose Multiplatform container that adds non-intrusive Gesture Command capture,
 * smooth trail preview, floating HUD feedback, and scoped command dispatch to any screen.
 */
@Composable
fun GestureCommandHost(
    engine: GestureCommandEngine,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeScopes: List<String> = listOf(GestureCommandBinding.SCOPE_GLOBAL),
    activationMode: GestureActivationMode = GestureActivationMode.CrossPlatformDefault,
    style: GestureOverlayStyle = GestureOverlayStyle(
        strokeColor = MaterialTheme.colorScheme.primary,
        glowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
    ),
    onDispatchResult: ((GestureDispatchResult) -> Unit)? = null,
    hudContent: (@Composable BoxScope.(GestureHudSnapshot) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val currentEngine by rememberUpdatedState(engine)
    val currentScopes by rememberUpdatedState(activeScopes)
    val currentMode by rememberUpdatedState(activationMode)
    val currentOnResult by rememberUpdatedState(onDispatchResult)
    val haptic = LocalHapticFeedback.current

    val livePoints = remember { mutableStateListOf<Offset>() }
    var isDrawing by remember { mutableStateOf(false) }
    var hudSnapshot by remember { mutableStateOf<GestureHudSnapshot?>(null) }
    var previewCounter by remember { mutableStateOf(0) }

    val trailAlpha by animateFloatAsState(
        targetValue = if (isDrawing) 1f else 0f,
        animationSpec = tween(durationMillis = style.trailFadeDurationMs),
        label = "gestureTrailAlpha",
    )

    LaunchedEffect(isDrawing, hudSnapshot) {
        if (!isDrawing && hudSnapshot != null) {
            delay(style.resultHoldDurationMs)
            hudSnapshot = null
            livePoints.clear()
        }
    }

    Box(
        modifier = modifier.pointerInput(enabled, currentMode) {
            if (!enabled) return@pointerInput
            val touchSlop = viewConfiguration.touchSlop

            awaitPointerEventScope {
                while (true) {
                    val startEvent = awaitPointerEvent(PointerEventPass.Initial)
                    val down = startEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: continue

                    val matchedMode = resolveTriggerMode(
                        mode = currentMode,
                        change = down,
                        event = startEvent,
                    ) ?: continue

                    val started = awaitGestureActivation(
                        mode = matchedMode,
                        down = down,
                        touchSlop = touchSlop,
                        onLongPressActivated = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                    ) ?: continue

                    livePoints.clear()
                    livePoints.add(down.position)
                    if (started.position != down.position) {
                        livePoints.add(started.position)
                    }
                    isDrawing = true
                    previewCounter = 0

                    val rawPoints = ArrayList<GesturePoint>(64)
                    rawPoints.add(GesturePoint(down.position.x, down.position.y, down.uptimeMillis))
                    if (started.position != down.position) {
                        rawPoints.add(GesturePoint(started.position.x, started.position.y, started.uptimeMillis))
                    }

                    val pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                        if (!change.pressed) {
                            change.consume()
                            break
                        }

                        change.consume()
                        val pos = change.position
                        val last = livePoints.lastOrNull()
                        if (last == null || (pos - last).getDistance() >= 4f) {
                            livePoints.add(pos)
                            rawPoints.add(GesturePoint(pos.x, pos.y, change.uptimeMillis))
                            previewCounter++
                            if (style.showLiveHud && previewCounter % 4 == 0) {
                                hudSnapshot = buildPreviewHud(
                                    engine = currentEngine,
                                    points = rawPoints,
                                    scopes = currentScopes,
                                    showDirectionOnUnbound = style.showDirectionChainOnUnbound,
                                )
                            }
                        }
                    }

                    isDrawing = false
                    val stroke = GestureStroke(rawPoints)
                    val result = currentEngine.recognizeAndDispatch(stroke, currentScopes)
                    currentOnResult?.invoke(result)
                    if (style.showLiveHud) {
                        hudSnapshot = buildResultHud(result)
                    } else {
                        livePoints.clear()
                    }
                }
            }
        },
    ) {
        content()

        if (trailAlpha > 0.01f && livePoints.size >= 2) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = Path().apply {
                    moveTo(livePoints.first().x, livePoints.first().y)
                    for (i in 1 until livePoints.size) {
                        val prev = livePoints[i - 1]
                        val curr = livePoints[i]
                        quadraticTo(prev.x, prev.y, (prev.x + curr.x) * 0.5f, (prev.y + curr.y) * 0.5f)
                    }
                    lineTo(livePoints.last().x, livePoints.last().y)
                }
                drawPath(
                    path = path,
                    color = style.glowColor.copy(alpha = style.glowColor.alpha * trailAlpha),
                    style = Stroke(width = style.glowWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = path,
                    color = style.strokeColor.copy(alpha = style.strokeColor.alpha * trailAlpha),
                    style = Stroke(width = style.strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }

        val snapshot = hudSnapshot
        if (style.showLiveHud && snapshot != null) {
            if (hudContent != null) {
                hudContent(snapshot)
            } else {
                DefaultGestureHud(
                    snapshot = snapshot,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 28.dp),
                )
            }
        }
    }
}

@Composable
private fun DefaultGestureHud(
    snapshot: GestureHudSnapshot,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            tonalElevation = 6.dp,
            shadowElevation = 4.dp,
            color = if (snapshot.isRecognized) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (snapshot.symbol.isNotEmpty()) {
                    Text(
                        text = snapshot.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (snapshot.isRecognized) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                Text(
                    text = snapshot.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (snapshot.isRecognized) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (snapshot.subtitle.isNotEmpty()) {
                    Text(
                        text = snapshot.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun resolveTriggerMode(
    mode: GestureActivationMode,
    change: PointerInputChange,
    event: PointerEvent,
): GestureActivationMode? {
    return when (mode) {
        is GestureActivationMode.Combined -> {
            mode.modes.firstNotNullOfOrNull { resolveTriggerMode(it, change, event) }
        }
        GestureActivationMode.SecondaryMouseDrag -> {
            if (event.buttons.isSecondaryPressed) mode else null
        }
        GestureActivationMode.TertiaryMouseDrag -> {
            if (event.buttons.isTertiaryPressed) mode else null
        }
        GestureActivationMode.AltPrimaryDrag -> {
            if (event.buttons.isPrimaryPressed && event.keyboardModifiers.isAltPressed) mode else null
        }
        GestureActivationMode.PrimaryDrag -> {
            if (change.type == PointerType.Touch || event.buttons.isPrimaryPressed) mode else null
        }
        is GestureActivationMode.LongPressThenDrag -> {
            if (change.type == PointerType.Touch) mode else null
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitGestureActivation(
    mode: GestureActivationMode,
    down: PointerInputChange,
    touchSlop: Float,
    onLongPressActivated: () -> Unit,
): PointerInputChange? {
    val pointerId = down.id
    when (mode) {
        is GestureActivationMode.LongPressThenDrag -> {
            val canceledOrMoved = withTimeoutOrNull(mode.holdTimeoutMs) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: return@withTimeoutOrNull true
                    if (!change.pressed) return@withTimeoutOrNull true
                    if ((change.position - down.position).getDistance() > touchSlop) {
                        return@withTimeoutOrNull true
                    }
                }
            }
            return if (canceledOrMoved == true) {
                null
            } else {
                onLongPressActivated()
                down
            }
        }
        else -> {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: return null
                if (!change.pressed) return null
                if ((change.position - down.position).getDistance() >= touchSlop) {
                    change.consume()
                    return change
                }
            }
        }
    }
}

private fun buildPreviewHud(
    engine: GestureCommandEngine,
    points: List<GesturePoint>,
    scopes: List<String>,
    showDirectionOnUnbound: Boolean,
): GestureHudSnapshot? {
    val (result, binding) = engine.preview(GestureStroke(points), scopes)
    return when (result) {
        is GestureRecognitionResult.Matched -> {
            val actionTitle = binding?.label?.takeIf { it.isNotEmpty() }
                ?: binding?.actionId
                ?: result.displayName
            GestureHudSnapshot(
                isDrawing = true,
                symbol = result.symbol,
                title = actionTitle,
                subtitle = "${(result.score * 100).toInt()}%",
                isRecognized = binding != null,
            )
        }
        is GestureRecognitionResult.NoMatch -> {
            if (showDirectionOnUnbound && result.directionChain.isNotEmpty()) {
                GestureHudSnapshot(
                    isDrawing = true,
                    symbol = result.directionChain.joinToString("") { it.symbol },
                    title = "Drawing...",
                    subtitle = "",
                    isRecognized = false,
                )
            } else {
                null
            }
        }
    }
}

private fun buildResultHud(result: GestureDispatchResult): GestureHudSnapshot? =
    when (result) {
        is GestureDispatchResult.Executed -> GestureHudSnapshot(
            isDrawing = false,
            symbol = result.match.symbol,
            title = result.binding.label.ifEmpty { result.binding.actionId },
            subtitle = "${(result.match.score * 100).toInt()}%",
            isRecognized = true,
        )
        is GestureDispatchResult.UnboundGesture -> GestureHudSnapshot(
            isDrawing = false,
            symbol = result.match.symbol,
            title = result.match.displayName,
            subtitle = "Unbound",
            isRecognized = false,
        )
        is GestureDispatchResult.NotRecognized -> null
    }
