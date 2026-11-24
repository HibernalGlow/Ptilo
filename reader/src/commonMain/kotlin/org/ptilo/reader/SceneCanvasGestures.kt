package org.ptilo.reader

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.util.fastCoerceIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.ptilo.reader.kototoro.core.MutableReaderScene
import org.ptilo.reader.kototoro.core.SceneReadingDirection
import kotlin.math.abs

/**
 * Scroll origin along a scene's primary axis, in px. Owns an [Animatable] so drags, snaps and
 * programmatic page turns share one source of truth; [origin] drives [SceneCanvas] recomposition.
 */
class SceneScrollState internal constructor(
    private val animatable: Animatable<Float, *>,
    internal val scope: CoroutineScope,
) {
    /** Compose State so callers read the live value with `by state.origin`. */
    val origin: State<Float> = animatable.asState()
    val value: Float get() = animatable.value

    fun maxOrigin(extentPx: Float, sceneExtent: Float): Float =
        (sceneExtent - extentPx).fastCoerceIn(0f, Float.MAX_VALUE)

    fun updateDuringDrag(delta: Float, max: Float) {
        scope.launch { animatable.snapTo((animatable.value + delta).fastCoerceIn(0f, max)) }
    }

    suspend fun animateTo(originPx: Float, max: Float, spec: AnimationSpec<Float>) {
        animatable.animateTo(originPx.fastCoerceIn(0f, max), animationSpec = spec)
    }

    /** Fire-and-forget animated page turn; safe to call from a click/tap callback. */
    fun animateToAsync(originPx: Float, max: Float, spec: AnimationSpec<Float>) {
        scope.launch { animateTo(originPx, max, spec) }
    }

    suspend fun snapTo(originPx: Float, max: Float) {
        animatable.snapTo(originPx.fastCoerceIn(0f, max))
    }
}

@Composable
fun rememberSceneScrollState(initialOriginPx: Float): SceneScrollState {
    val scope = rememberCoroutineScope()
    val animatable = remember { Animatable(initialOriginPx) }
    return remember(animatable, scope) { SceneScrollState(animatable, scope) }
}

/**
 * Drag handling for an engine scene. Drag delta is applied directly to the viewport origin:
 * the sign is derived from the reading direction so that dragging toward the "next" side always
 * advances. RTL is encoded in scene bounds, but the gesture must reverse because a right swipe
 * physically moves the viewport left in an RTL strip.
 */
@Composable
fun Modifier.sceneDrag(
    state: SceneScrollState,
    scene: MutableReaderScene,
    primaryExtentPx: Float,
    enabled: Boolean = true,
): Modifier {
    val snapSpec: AnimationSpec<Float> = motionScheme.defaultSpatialSpec()
    return if (!enabled) this else pointerInput(scene, primaryExtentPx) {
        val max = state.maxOrigin(primaryExtentPx, scene.totalSceneExtent)
        var lastRevision = scene.revision
        detectDragGestures(
            onDragStart = { lastRevision = scene.revision },
            onDrag = { change, dragAmount ->
                change.consume()
                val raw = if (scene.readingDirection.isHorizontal) dragAmount.x else dragAmount.y
                val forward = when (scene.readingDirection) {
                    SceneReadingDirection.RIGHT_TO_LEFT -> -raw
                    else -> raw
                }
                state.updateDuringDrag(-forward, max)
            },
            onDragEnd = {
                if (scene.revision != lastRevision) return@detectDragGestures
                val target = nearestPageOrigin(scene, state.value, primaryExtentPx) ?: return@detectDragGestures
                state.scope.launch { state.animateTo(target, max, snapSpec) }
            },
        )
    }
}

/** Pick the page whose aligned origin is closest to [current]. */
fun nearestPageOrigin(scene: MutableReaderScene, current: Float, extentPx: Float): Float? {
    var best: Float? = null
    var bestDistance = Float.MAX_VALUE
    for (id in scene.pageGeometries.map { it.pageId }) {
        val origin = scene.resolveViewportOriginForPage(id, extentPx) ?: continue
        val distance = abs(origin - current)
        if (distance < bestDistance) {
            bestDistance = distance
            best = origin
        }
    }
    return best
}

*/
