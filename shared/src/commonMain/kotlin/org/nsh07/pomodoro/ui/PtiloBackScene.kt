package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/**
 * 创建包装每个场景的装饰器：按手势进度实时缩放/位移/裁剪圆角，
 * 移植自 Flare 的 AndroidBackScene + SceneDecoratorStrategy。
 */
internal fun <T : Any> ptiloBackSceneDecorator(
    motion: PtiloBackMotion,
    cornerShape: State<Shape?>,
    margin: State<Float>,
): SceneDecoratorStrategy<T> =
    SceneDecoratorStrategy<T> { scene -> PtiloBackScene(scene, motion, cornerShape, margin) }

private class PtiloBackScene<T : Any>(
    private val scene: Scene<T>,
    private val motion: PtiloBackMotion,
    private val cornerShape: State<Shape?>,
    private val margin: State<Float>,
) : Scene<T> by scene {
    // 用 class+key 复合，确保同 key 的 list-detail 场景彼此独立，避免误判同场景。
    override val key: Any = scene::class to scene.key

    override val content: @Composable () -> Unit = {
        val transition = LocalNavAnimatedContentScope.current.transition
        val layer = remember { PtiloBackLayer() }
        val latest = motion.gesture
        if (latest != null && (latest.exiting == key || latest.entering == key) && layer.gesture !== latest) {
            val continuing = layer.gesture?.isInProgress == true
            layer.startScale =
                if (latest.entering == key && !continuing) {
                    PTILO_BACK_ENTERING_START_SCALE
                } else {
                    layer.scale
                }
            layer.startY = layer.y
            layer.gesture = latest
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val gesture = layer.gesture
                    if (gesture != null) {
                        val entering = gesture.entering == key
                        val p = gesture.progress
                        val closingScale = ptiloBackLerp(1f, PTILO_BACK_TARGET_SCALE, p)
                        val previewScale =
                            ptiloBackLerp(
                                layer.startScale,
                                if (entering) layer.startScale * PTILO_BACK_TARGET_SCALE else 1f,
                                p,
                            )
                        val previewY = layer.startY * (1f - p) + ptiloBackYOffset(gesture.deltaY, size.height, margin.value)
                        val settled =
                            if (gesture.dragging) {
                                0f
                            } else if (gesture.completed) {
                                ptiloBackSpatialEasing.transform(gesture.settle.value)
                            } else {
                                gesture.settle.value
                            }
                        layer.scale =
                            ptiloBackLerp(previewScale, 1f, settled) * gesture.fling.value.coerceAtMost(1f)
                        layer.y = ptiloBackLerp(previewY, 0f, settled)
                        scaleX = layer.scale
                        scaleY = layer.scale
                        // NavDisplay 会缩放离开场景；补偿使两页共用同一 Y 位移。
                        translationY = layer.y / if (entering) 1f else ptiloBackLerp(closingScale, 1f, settled)
                    }
                    shape = cornerShape.value ?: RectangleShape
                    clip =
                        cornerShape.value != null &&
                        (transition.currentState != transition.targetState || transition.isRunning || gesture?.isInProgress == true)
                },
        ) { scene.content() }
    }
}

private class PtiloBackLayer {
    var gesture by mutableStateOf<PtiloBackGesture?>(null)
    var startScale = 1f
    var startY = 0f
    var scale = 1f
    var y = 0f
}
