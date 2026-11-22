package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneInfo
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState.InProgress
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

// 此阈值仅用于决定完成方式，不得为判断手势类型而延迟绘制进度。
private const val QuickBackDurationMillis = 120L

private enum class PredictiveTransitionKind { Forward, Back, Predictive }

@Stable
private class PredictiveCardTransitionState(
    private val enablePredictiveBackCard: Boolean,
) {
    private var backCard by mutableStateOf<PredictiveBackCardTransition?>(null)

    fun update(
        initial: PredictiveCardScene<*>?,
        target: PredictiveCardScene<*>?,
        kind: PredictiveTransitionKind,
        swipeEdge: Int = NavigationEvent.EDGE_NONE,
    ) {
        if (initial?.key == target?.key) return
        if (!enablePredictiveBackCard || initial == null || target == null) {
            backCard = null
            return
        }
        if (kind == PredictiveTransitionKind.Predictive) {
            if (backCard?.matches(initial.key, target.key) != true || backCard?.swipeEdge != swipeEdge) {
                backCard = PredictiveBackCardTransition(initial.key, target.key, swipeEdge)
            }
        } else if (backCard?.matches(initial.key, target.key) != true) {
            backCard = null
        }
    }

    fun backCardFor(scene: PredictiveCardScene<*>): PredictiveBackCardTransition? =
        backCard?.takeIf { it.contains(scene.key) }

    fun isBackCardActive(transition: PredictiveBackCardTransition): Boolean =
        backCard === transition

    fun finishBackCard(transition: PredictiveBackCardTransition) {
        if (backCard === transition) backCard = null
    }
}

private class PredictiveCardSceneStrategy<T : Any>(
    private val transitionState: PredictiveCardTransitionState,
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(
        entries: List<NavEntry<T>>,
    ): Scene<T>? {
        val top = entries.lastOrNull() ?: return null
        return PredictiveCardScene(
            previousEntries = entries.dropLast(1),
            top = top,
            transitionState = transitionState,
        )
    }
}

private data class PredictiveCardScene<T : Any>(
    override val previousEntries: List<NavEntry<T>>,
    val top: NavEntry<T>,
    val transitionState: PredictiveCardTransitionState,
) : Scene<T> {
    override val key: Any = top.contentKey
    override val entries: List<NavEntry<T>> = listOf(top)
    override val metadata =
        NavDisplay.transitionSpec { predictiveCardTransform(PredictiveTransitionKind.Forward, transitionState) } +
            NavDisplay.popTransitionSpec { predictiveCardTransform(PredictiveTransitionKind.Back, transitionState) } +
            NavDisplay.predictivePopTransitionSpec { edge ->
                predictiveCardTransform(PredictiveTransitionKind.Predictive, transitionState, edge)
            }

    override val content: @Composable () -> Unit = {
        PredictiveBackCard(
            sceneKey = key,
            card = transitionState.backCardFor(this),
            isActive = transitionState::isBackCardActive,
            onFinished = transitionState::finishBackCard,
        ) {
            top.Content()
        }
    }
}

private fun AnimatedContentTransitionScope<Scene<*>>.predictiveCardTransform(
    kind: PredictiveTransitionKind,
    transitionState: PredictiveCardTransitionState,
    swipeEdge: Int = 0,
): ContentTransform {
    val initial = initialState as? PredictiveCardScene<*>
    val target = targetState as? PredictiveCardScene<*>
    transitionState.update(initial, target, kind, swipeEdge)
    if (initial != null && transitionState.backCardFor(initial) != null) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    return fadeIn(tween(220)) togetherWith fadeOut(tween(140))
}

/**
 * 直接复用 Pi Pixiv (`upstream/pipixiv`) 的 PredictiveBackNavDisplay：
 * - 当 [predictiveEnabled] 为 true 时，接入 Navigation3 `NavDisplay` + `NavigationBackHandler` + `PredictiveBackCard`，
 *   支持实时手势缩放/位移/圆角预览与目的地蒙层，并区分快速返回（<120ms）与长按滑动；
 * - 当 [predictiveEnabled] 为 false 时，回退为普通非预测性 `PtiloPlatformBackHandler` + 常规切换动画。
 */
@Composable
internal fun <T : Any> PtiloPredictiveNavDisplay(
    backStack: List<T>,
    predictiveEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backHandlerEnabled: Boolean = true,
    entryDecorators: List<NavEntryDecorator<T>> = listOf(rememberSaveableStateHolderNavEntryDecorator()),
    enableQuickBack: Boolean = true,
    contentKey: (T) -> Any = { it },
    entryContent: @Composable (T) -> Unit,
) {
    require(backStack.isNotEmpty()) { "Navigation back stack cannot be empty" }

    if (!predictiveEnabled) {
        PtiloPlatformBackHandler(
            enabled = backHandlerEnabled && backStack.size > 1,
            predictiveEnabled = false,
            onBack = onBack,
        )
        Box(modifier = modifier) {
            AnimatedContent(
                targetState = backStack.last(),
                contentKey = contentKey,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
                label = "ptilo_non_predictive_nav",
            ) { current ->
                entryContent(current)
            }
        }
        return
    }

    SharedTransitionLayout(modifier = modifier) {
        PtiloPredictiveNavDisplayInternal(
            backStack = backStack,
            onBack = onBack,
            backHandlerEnabled = backHandlerEnabled,
            entryDecorators = entryDecorators,
            sharedTransitionScope = this,
            enableQuickBack = enableQuickBack,
            contentKey = contentKey,
            entryContent = entryContent,
        )
    }
}

@Composable
private fun <T : Any> PtiloPredictiveNavDisplayInternal(
    backStack: List<T>,
    onBack: () -> Unit,
    backHandlerEnabled: Boolean,
    entryDecorators: List<NavEntryDecorator<T>>,
    sharedTransitionScope: SharedTransitionScope,
    enableQuickBack: Boolean,
    contentKey: (T) -> Any,
    entryContent: @Composable (T) -> Unit,
) {
    val transitionState = remember { PredictiveCardTransitionState(enablePredictiveBackCard = true) }
    val sceneStrategies = remember(transitionState) { listOf(PredictiveCardSceneStrategy<T>(transitionState)) }
    val entries = rememberDecoratedNavEntries(
        backStack = backStack,
        entryDecorators = entryDecorators,
        entryProvider = { key ->
            NavEntry(key = key, contentKey = contentKey(key)) {
                entryContent(key)
            }
        },
    )
    val sceneState = rememberSceneState(
        entries = entries,
        sceneStrategies = sceneStrategies,
        sharedTransitionScope = sharedTransitionScope,
        onBack = onBack,
    )
    val scene = sceneState.currentScene
    val currentInfo = SceneInfo(scene)
    val backInfo = sceneState.previousScenes.map { SceneInfo(it) }
    val gestureState = rememberNavigationEventState(currentInfo, backInfo)
    var isLongGesture by remember { mutableStateOf(false) }
    var gestureSequence by remember { mutableIntStateOf(0) }
    var displaySequence by remember { mutableIntStateOf(0) }
    val inProgress by remember(gestureState) {
        derivedStateOf { gestureState.transitionState is InProgress }
    }
    val observedSequence = gestureSequence

    LaunchedEffect(inProgress, observedSequence, enableQuickBack) {
        if (inProgress && enableQuickBack) {
            val startedAt = withFrameMillis { it }
            do {
                val elapsed = withFrameMillis { it } - startedAt
            } while (elapsed < QuickBackDurationMillis)
            if (gestureSequence == observedSequence && gestureState.transitionState is InProgress) {
                isLongGesture = true
            }
        }
    }

    NavigationBackHandler(
        state = gestureState,
        isBackEnabled = backHandlerEnabled && scene.previousEntries.isNotEmpty(),
        onBackCancelled = {
            isLongGesture = false
            gestureSequence++
        },
        onBackCompleted = {
            val popCount = (entries.size - scene.previousEntries.size).coerceAtLeast(0)
            if (enableQuickBack && !isLongGesture && popCount > 0) {
                displaySequence++
            }
            isLongGesture = false
            gestureSequence++
            repeat(popCount) { onBack() }
        },
    )

    key(displaySequence) {
        NavDisplay(
            sceneState = sceneState,
            navigationEventState = gestureState,
        )
    }
}
