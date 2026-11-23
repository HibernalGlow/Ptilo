package org.nsh07.pomodoro.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全局减弱动态效果开关（通过 CompositionLocal 向下透传给自定义动效 Modifier 与形状变形器）。
 */
val LocalPtiloReducedMotion = staticCompositionLocalOf { false }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object PtiloReducedMotionScheme : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * Ptilo Expressive 动态方案：
 * 基于 Material 3 Expressive 刚度体系（stiffness 800f/380f/200f），但将 spatial 弹性规格（fastSpatialSpec /
 * defaultSpatialSpec / slowSpatialSpec）的阻尼比设为 [Spring.DampingRatioNoBouncy] (1.0f)，彻底消除弹簧过冲。
 *
 * 崩溃机理与防护：
 * Material 3 Expressive 形状变形组件（rememberAnimatedShape，被 ListItem, Button, Chip, ToggleButton, Menu 等原生使用）
 * 依赖 fastSpatialSpec/defaultSpatialSpec 对前后形状做 `(startShape as Interpolatable).lerp(targetShape, progress)`。
 * 当目标形状存在 0 圆角（如 ListItemDefaults.shape 对应的 CornerNone，或分段列表平角）时，
 * 原生欠阻尼弹簧（dampingRatio 0.6f / 0.8f）产生的 1.5%~9.5% 过冲会让 `(1 - progress)` 变成负数，
 * 导致计算出的 cornerSize < 0（例如 28dp 在 2x 屏幕上过冲到 -0.8459244px），
 * 最终触发 `CornerBasedShape.createOutline` 的断言崩溃：
 * "Corner size in Px can't be negative(topStart = -0.8459244, ...)"。
 *
 * 将 spatial 阻尼比设为 1.0f 后，progress 严格单调收敛于 [0f, 1f]，保证任何形状在变形过程中圆角永不为负，
 * 同时保留了高刚度带来的敏捷跟手动效体验；颜色/透明度等 effects 规格仍保持 Expressive 默认设定。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object PtiloExpressiveMotionScheme : MotionScheme {
    private val fastSpatial = spring<Any>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 800f)
    private val defaultSpatial = spring<Any>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f)
    private val slowSpatial = spring<Any>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 200f)
    private val fastEffects = spring<Any>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 3800f)
    private val defaultEffects = spring<Any>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 1600f)
    private val slowEffects = spring<Any>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 800f)

    @Suppress("UNCHECKED_CAST")
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = fastSpatial as FiniteAnimationSpec<T>

    @Suppress("UNCHECKED_CAST")
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = defaultSpatial as FiniteAnimationSpec<T>

    @Suppress("UNCHECKED_CAST")
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = slowSpatial as FiniteAnimationSpec<T>

    @Suppress("UNCHECKED_CAST")
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = fastEffects as FiniteAnimationSpec<T>

    @Suppress("UNCHECKED_CAST")
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = defaultEffects as FiniteAnimationSpec<T>

    @Suppress("UNCHECKED_CAST")
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = slowEffects as FiniteAnimationSpec<T>
}

/**
 * 根据 [reducedMotion] 返回全局 [MotionScheme]：
 * - 关闭时使用消除过冲负圆角的 [PtiloExpressiveMotionScheme]；
 * - 开启时统一降级为零位移/瞬时切换的 [PtiloReducedMotionScheme]，无需修改业务组件即可全仓生效。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberPtiloMotionScheme(reducedMotion: Boolean = LocalPtiloReducedMotion.current): MotionScheme =
    remember(reducedMotion) {
        if (reducedMotion) PtiloReducedMotionScheme else PtiloExpressiveMotionScheme
    }

/**
 * 全局弹性按压指示器（基于 [IndicationNodeFactory]）：
 * - 注入 `LocalIndication` 后，全仓所有 M3 Button、IconButton、Chip、ListItem 与 `.clickable()` 自动获得统一按压微缩放与弹簧回弹；
 * - 内部委托原生 M3 [rippleIndication]，保留完整水波纹与焦点反馈；
 * - 开启 [reducedMotion] 时自动跳过缩放动画，仅保留标准水波纹。
 */
class PtiloExpressiveIndication(
    private val rippleIndication: IndicationNodeFactory,
    private val pressedScale: Float = 0.96f,
    private val reducedMotion: Boolean = false,
) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PtiloExpressiveIndicationNode(
            interactionSource = interactionSource,
            rippleIndication = rippleIndication,
            pressedScale = pressedScale,
            reducedMotion = reducedMotion,
        )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PtiloExpressiveIndication) return false
        return rippleIndication == other.rippleIndication &&
            pressedScale == other.pressedScale &&
            reducedMotion == other.reducedMotion
    }

    override fun hashCode(): Int {
        var result = rippleIndication.hashCode()
        result = 31 * result + pressedScale.hashCode()
        result = 31 * result + reducedMotion.hashCode()
        return result
    }
}

private class PtiloExpressiveIndicationNode(
    private val interactionSource: InteractionSource,
    rippleIndication: IndicationNodeFactory,
    private val pressedScale: Float,
    private val reducedMotion: Boolean,
) : DelegatingNode(), DrawModifierNode {

    private val rippleNode = delegate(rippleIndication.create(interactionSource))
    private val scaleAnim = Animatable(1f)

    override fun onAttach() {
        if (reducedMotion) return
        coroutineScope.launch {
            val activePresses = mutableListOf<PressInteraction.Press>()
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        activePresses.add(interaction)
                        launch {
                            scaleAnim.animateTo(
                                targetValue = pressedScale,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = 900f),
                            )
                        }
                    }
                    is PressInteraction.Release -> {
                        activePresses.remove(interaction.press)
                        if (activePresses.isEmpty()) {
                            launch {
                                scaleAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
                                )
                            }
                        }
                    }
                    is PressInteraction.Cancel -> {
                        activePresses.remove(interaction.press)
                        if (activePresses.isEmpty()) {
                            launch {
                                scaleAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = scaleAnim.value
        val rippleDrawNode = rippleNode as? DrawModifierNode
        if (s != 1f) {
            scale(scaleX = s, scaleY = s) {
                if (rippleDrawNode != null) {
                    with(rippleDrawNode) { this@draw.draw() }
                } else {
                    this@draw.drawContent()
                }
            }
        } else {
            if (rippleDrawNode != null) {
                with(rippleDrawNode) { this@draw.draw() }
            } else {
                this@draw.drawContent()
            }
        }
    }
}

@Composable
fun rememberPtiloExpressiveIndication(
    reducedMotion: Boolean = LocalPtiloReducedMotion.current,
    pressedScale: Float = 0.96f,
): IndicationNodeFactory {
    val defaultRipple = ripple() as IndicationNodeFactory
    return remember(defaultRipple, pressedScale, reducedMotion) {
        PtiloExpressiveIndication(
            rippleIndication = defaultRipple,
            pressedScale = pressedScale,
            reducedMotion = reducedMotion,
        )
    }
}

/**
 * Material 3 Expressive 共享轴 + 容器深度页面转场：
 * - 前进（如「我的」-> 收藏/小说/下载/设置）：新页面从右侧 16% 弹性滑入并伴随轻缩放与淡入，旧页面轻幅左退并沉降。
 * - 返回（子页 ->「我的」）：根页面从左侧轻幅回弹浮起，子页面向右弹性滑出淡出。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun expressiveSharedAxisTransition(
    isForward: Boolean,
    motion: MotionScheme
): ContentTransform {
    return if (isForward) {
        (slideInHorizontally(motion.defaultSpatialSpec()) { (it * 0.16f).toInt() } +
            fadeIn(motion.defaultEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.965f))
            .togetherWith(
                slideOutHorizontally(motion.defaultSpatialSpec()) { -(it * 0.06f).toInt() } +
                    fadeOut(motion.fastEffectsSpec()) +
                    scaleOut(motion.defaultSpatialSpec(), targetScale = 0.965f)
            ).apply {
                targetContentZIndex = 1f
            }
    } else {
        (slideInHorizontally(motion.defaultSpatialSpec()) { -(it * 0.08f).toInt() } +
            fadeIn(motion.defaultEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.965f))
            .togetherWith(
                slideOutHorizontally(motion.defaultSpatialSpec()) { (it * 0.16f).toInt() } +
                    fadeOut(motion.fastEffectsSpec()) +
                    scaleOut(motion.defaultSpatialSpec(), targetScale = 0.955f)
            ).apply {
                targetContentZIndex = 0f
            }
    }
}

/**
 * Material 3 Expressive 交错入场微动效：
 * 仅作用于图形层（alpha / translationY / scale），不触发布局重算，适合 Bento 卡片与分区入场。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.expressiveStaggeredEntrance(
    index: Int,
    initialOffsetYDp: Float = 16f,
    stepDelayMs: Long = 36L
): Modifier = composed {
    if (LocalPtiloReducedMotion.current) return@composed this

    val spatial = motionScheme.defaultSpatialSpec<Float>()
    val effects = motionScheme.fastEffectsSpec<Float>()
    val offsetPx = with(LocalDensity.current) { initialOffsetYDp.dp.toPx() }
    val spatialProgress = remember { Animatable(0f) }
    val alphaProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val waitMs = (index * stepDelayMs).coerceIn(0L, 180L)
        if (waitMs > 0L) delay(waitMs)
        launch { spatialProgress.animateTo(1f, animationSpec = spatial) }
        launch { alphaProgress.animateTo(1f, animationSpec = effects) }
    }

    graphicsLayer {
        val p = spatialProgress.value
        alpha = alphaProgress.value.coerceIn(0f, 1f)
        translationY = (1f - p) * offsetPx
        val s = 0.975f + 0.025f * p
        scaleX = s
        scaleY = s
    }
}

/**
 * Material 3 Expressive 弹窗弹性入场动效：
 * 配合 Dialog / AlertDialog 根容器使用，使从「我的」打开的个人主页、关注画师、卡片/Dock 定制与账号管理弹窗具备丝滑弹性浮现质感。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Modifier.expressiveDialogEntrance(
    initialScale: Float = 0.92f,
    initialOffsetYDp: Float = 18f
): Modifier = composed {
    if (LocalPtiloReducedMotion.current) return@composed this

    val spatial = motionScheme.defaultSpatialSpec<Float>()
    val effects = motionScheme.fastEffectsSpec<Float>()
    val offsetPx = with(LocalDensity.current) { initialOffsetYDp.dp.toPx() }
    val spatialProgress = remember { Animatable(0f) }
    val alphaProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { spatialProgress.animateTo(1f, animationSpec = spatial) }
        launch { alphaProgress.animateTo(1f, animationSpec = effects) }
    }

    graphicsLayer {
        val p = spatialProgress.value
        alpha = alphaProgress.value.coerceIn(0f, 1f)
        val s = initialScale + (1f - initialScale) * p
        scaleX = s
        scaleY = s
        translationY = (1f - p) * offsetPx
    }
}
