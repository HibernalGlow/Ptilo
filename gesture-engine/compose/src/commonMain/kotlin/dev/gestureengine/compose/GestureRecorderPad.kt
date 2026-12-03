package dev.gestureengine.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.gestureengine.core.DirectionChainExtractor
import dev.gestureengine.core.GestureCommandEngine
import dev.gestureengine.core.GesturePoint
import dev.gestureengine.core.GestureRecognitionResult
import dev.gestureengine.core.GestureStroke

/**
 * Reusable Compose Multiplatform testing & custom-gesture recording pad.
 *
 * Drop this directly into any app's Settings screen:
 * - In test mode, draws live strokes and displays matched template, confidence score, and direction chain.
 * - In record mode, invokes [onStrokeCaptured] with the raw [GestureStroke] so the host can save a
 *   custom [dev.gestureengine.core.GestureTemplate].
 */
@Composable
fun GestureRecorderPad(
    engine: GestureCommandEngine,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
    placeholderText: String = "Draw a gesture here to test or record",
    onStrokeCaptured: ((GestureStroke, GestureRecognitionResult) -> Unit)? = null,
) {
    val currentEngine by rememberUpdatedState(engine)
    val currentOnCaptured by rememberUpdatedState(onStrokeCaptured)

    val points = remember { mutableStateListOf<Offset>() }
    var lastResult by remember { mutableStateOf<GestureRecognitionResult?>(null) }
    var lastDirectionChain by remember { mutableStateOf("") }

    val strokeColor = MaterialTheme.colorScheme.primary
    val glowColor = strokeColor.copy(alpha = 0.25f)
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .border(1.dp, borderColor, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val firstEvent = awaitPointerEvent()
                                val down = firstEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                                    ?: continue
                                down.consume()

                                points.clear()
                                points.add(down.position)
                                val raw = ArrayList<GesturePoint>(64)
                                raw.add(GesturePoint(down.position.x, down.position.y, down.uptimeMillis))

                                val pointerId = down.id
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                    val pos = change.position
                                    val prev = points.lastOrNull()
                                    if (prev == null || (pos - prev).getDistance() >= 3f) {
                                        points.add(pos)
                                        raw.add(GesturePoint(pos.x, pos.y, change.uptimeMillis))
                                    }
                                }

                                val stroke = GestureStroke(raw)
                                val (result, _) = currentEngine.preview(stroke)
                                lastResult = result
                                lastDirectionChain = DirectionChainExtractor.extract(stroke)
                                    .joinToString(" ") { it.symbol }
                                currentOnCaptured?.invoke(stroke, result)
                            }
                        }
                    },
            ) {
                if (points.isEmpty()) {
                    Text(
                        text = placeholderText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    )
                }

                if (points.size >= 2) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 1 until points.size) {
                                val p = points[i - 1]
                                val c = points[i]
                                quadraticTo(p.x, p.y, (p.x + c.x) * 0.5f, (p.y + c.y) * 0.5f)
                            }
                            lineTo(points.last().x, points.last().y)
                        }
                        drawPath(
                            path = path,
                            color = glowColor,
                            style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                        drawPath(
                            path = path,
                            color = strokeColor,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
            }
        }

        // Compact readout bar below the pad
        val res = lastResult
        if (res != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (res) {
                    is GestureRecognitionResult.Matched -> {
                        Text(
                            text = "${res.symbol} ${res.displayName} (${(res.score * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    is GestureRecognitionResult.NoMatch -> {
                        Text(
                            text = "No match (${res.reason}, best ${(res.bestScore * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (lastDirectionChain.isNotEmpty()) {
                    Text(
                        text = lastDirectionChain,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
