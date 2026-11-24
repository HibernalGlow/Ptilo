package org.ptilo.reader.bindings

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.ptilo.core.inputbindings.radial.RadialConfig
import org.ptilo.core.inputbindings.radial.radialInput
import org.ptilo.core.inputbindings.radial.RadialSlotHit
import org.ptilo.core.inputbindings.radial.slotAt
import org.ptilo.core.inputbindings.radial.slotLayout

/**
 * Compose radial (轮盘) overlay. Geometry and hit-testing both come from the Kotlin engine
 * ([slotLayout] / [slotAt]), so what is drawn is exactly what is selected.
 */
@Composable
internal fun RadialMenuContent(
    config: RadialConfig,
    menuId: String,
    highlightedIndex: Int,
    onHighlight: (Int) -> Unit,
    onSelect: (RadialSlotHit) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val menu = remember(config, menuId) { config.menu(menuId) ?: config.activeMenu() }
    if (menu == null) return
    val slots = remember(config, menu) { slotLayout(config, menu) }
    val measurer = rememberTextMeasurer()
    val selectable = remember(slots) { slots.filter { it.selectable } }
    val accent = colorScheme.primary
    val onSurface = colorScheme.onSurface
    val onPrimary = colorScheme.onPrimary
    val surface = colorScheme.surfaceContainerHigh

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .size(((config.outerRadius() * 2) + 16).dp)
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.Escape -> { onDismiss(); true }
                        Key.DirectionRight, Key.DirectionLeft, Key.DirectionUp, Key.DirectionDown -> {
                            if (selectable.isEmpty()) return@onKeyEvent false
                            val current = selectable.indexOfFirst { it.index == highlightedIndex }
                            val step = if (event.key == Key.DirectionRight || event.key == Key.DirectionDown) 1 else -1
                            val next = ((current + step) % selectable.size + selectable.size) % selectable.size
                            onHighlight(selectable[next].index)
                            true
                        }
                        Key.Enter, Key.Spacebar -> {
                            val slot = selectable.firstOrNull { it.index == highlightedIndex } ?: selectable.firstOrNull()
                            if (slot == null) false else {
                                onSelect(org.ptilo.core.inputbindings.radial.RadialSlotHit(
                                    slot.menuId, slot.level, slot.index, slot.itemId, slot.legacyAction, slot.moveToMenuId,
                                ))
                                true
                            }
                        }
                        else -> false
                    }
                }
                .pointerInput(config, menu) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val dx = down.position.x - center.x
                        val dy = down.position.y - center.y
                        val hit = slotAt(config, menu, dx, dy)
                        if (hit != null) onHighlight(hit.index)
                        // Await release at the initial position; a tap selects the highlighted slot.
                        var released = false
                        while (!released) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            released = event.changes.all { !it.pressed }
                        }
                        if (hit != null) onSelect(hit)
                    }
                },
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            slots.forEach { slot ->
                val isSelected = slot.index == highlightedIndex && slot.selectable
                val ringWidth = slot.outerRadius - slot.innerRadius
                drawArc(
                    color = when {
                        isSelected -> accent
                        slot.selectable -> surface
                        else -> surface.copy(alpha = 0.35f)
                    },
                    startAngle = slot.startDeg,
                    sweepAngle = slot.endDeg - slot.startDeg,
                    useCenter = false,
                    topLeft = Offset(center.x - slot.outerRadius, center.y - slot.outerRadius),
                    size = androidx.compose.ui.geometry.Size(slot.outerRadius * 2f, slot.outerRadius * 2f),
                    style = Stroke(width = ringWidth),
                )
            }
            // Draw labels at each slot's mid-angle / mid-radius.
            slots.forEach { slot ->
                if (!slot.selectable || slot.label.isEmpty()) return@forEach
                val mid = slot.midDeg * kotlin.math.PI.toFloat() / 180f
                val radius = (slot.innerRadius + slot.outerRadius) / 2f
                val lx = center.x + cos(mid) * radius
                val ly = center.y + sin(mid) * radius
                val textLayout = measurer.measure(slot.label, androidx.compose.ui.text.TextStyle(
                    color = if (slot.index == highlightedIndex) onPrimary else onSurface,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                ))
                drawText(
                    textLayout,
                    topLeft = Offset(lx - textLayout.size.width / 2f, ly - textLayout.size.height / 2f),
                )
            }
        }
    }
}

@Composable
internal fun RadialMenuOverlay(
    config: RadialConfig,
    dispatcher: ReaderActionDispatcher,
    onCommand: (ReaderCommand) -> Unit,
    onDismiss: () -> Unit,
) {
    var menuId by remember(config) { mutableStateOf(config.activeMenuId) }
    var highlighted by remember { mutableIntStateOf(-1) }
    RadialMenuContent(
        config = config,
        menuId = menuId,
        highlightedIndex = highlighted,
        onHighlight = { highlighted = it },
        onSelect = { hit ->
            val moveTarget = hit.moveToMenuId
            if (!moveTarget.isNullOrEmpty() && config.menu(moveTarget) != null) {
                menuId = moveTarget
                highlighted = -1
            } else {
                dispatcher.dispatch(radialInput(hit.menuId, hit.itemId.orEmpty())).forEach(onCommand)
                onDismiss()
            }
        },
        onDismiss = onDismiss,
    )
}


*/
