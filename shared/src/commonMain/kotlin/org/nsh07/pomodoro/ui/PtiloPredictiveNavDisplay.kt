package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.NavigationBackHandler
import androidx.navigation3.scene.SceneDecoratorStrategy
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventTransitionState.InProgress
import kotlinx.coroutines.flow.collectLatest

/**
 * 基于 Flare AndroidNavDisplay 的预测性返回导航容器：
 * - [predictiveEnabled]=true 时接入 Navigation3 的 SceneDecorator + 新版 NavigationBackHandler，
 *   支持跟手缩放/位移/圆角、速度带入的提交动画、同场景守卫与 root-back fallback；
 * - [predictiveEnabled]=false 时回退为普通非预测性 PtiloPlatformBackHandler + 淡入淡出。
 *
 * 公开签名保持不变，4 个调用点无需改动。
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

    val motion = motionScheme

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
                transitionSpec = {
                    fadeIn(motion.defaultEffectsSpec()) togetherWith
                        fadeOut(motion.fastEffectsSpec())
                },
                label = "ptilo_non_predictive_nav",
            ) { current ->
                entryContent(current)
            }
        }
        return
    }

    PtiloSharedTransitionHost(modifier = modifier) {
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
    val density = LocalDensity.current
    val margin = remember(density) { with(density) { ptiloBackDisplayMargin.roundToPx() } }
    val enteringOffset = remember(density) { with(density) { ptiloBackEnteringStartOffset.roundToPx() } }
    val slideDistance = remember(density) { with(density) { ptiloBackSlideDistance.roundToPx() } }
    val scrim =
        Color.Black.copy(
            alpha = if (isSystemInDarkTheme()) PTILO_BACK_SCRIM_ALPHA_DARK else PTILO_BACK_SCRIM_ALPHA_LIGHT,
        )

    val deviceCornerShape = rememberPtiloDeviceCornerShape()
    val currentCornerShape = rememberUpdatedState(deviceCornerShape)
    val currentMargin = rememberUpdatedState(margin.toFloat())

    val scope = rememberCoroutineScope()
    val motion = remember(scope, enableQuickBack) { PtiloBackMotion(scope, enableQuickBack) }
    val sceneStrategies = remember { listOf(SinglePaneSceneStrategy<T>()) }
    val decorators =
        remember(motion) {
            listOf<SceneDecoratorStrategy<T>>(
                ptiloBackSceneDecorator(motion, currentCornerShape, currentMargin),
            )
        }
    val entries =
        rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators = entryDecorators,
            entryProvider = { key ->
                NavEntry(key = key, contentKey = contentKey(key)) { entryContent(key) }
            },
        )
    val onBackUpdated = rememberUpdatedState(onBack)
    val sceneState =
        rememberSceneState(
            entries = entries,
            sceneStrategies = sceneStrategies,
            sceneDecoratorStrategies = decorators,
            sharedTransitionScope = sharedTransitionScope,
            onBack = { if (backHandlerEnabled) onBackUpdated.value() },
        )

    val events = rememberNavigationEventState(sceneState)

    LaunchedEffect(events, motion) {
        snapshotFlow { events.transitionState }.collectLatest { state ->
            if (state is InProgress) {
                val previous = events.backInfo.lastOrNull()?.scene
                if (previous != null && events.currentInfo.scene.key != previous.key) {
                    motion.progress(events.currentInfo.scene.key, previous.key, state.latestEvent)
                }
            } else {
                motion.finish(completed = false)
            }
        }
    }
    DisposableEffect(motion) {
        onDispose { motion.gesture?.dispose() }
    }

    if (backHandlerEnabled) {
        NavigationBackHandler(
            sceneState = sceneState,
            state = events,
            onBackCancelled = { motion.finish(completed = false) },
            onBackCompleted = {
                motion.finish(completed = true)
                onBackUpdated.value()
            },
        )
    }

    NavDisplay(
        sceneState = sceneState,
        navigationEventState = events,
        modifier = Modifier.clipToBounds(),
        transitionSpec = { ptiloBackOpenTransition(slideDistance) },
        popTransitionSpec = {
            val committed = motion.commits[initialState.key]?.takeIf { it.entering == targetState.key }
            if (committed == null) {
                ptiloBackCloseTransition(slideDistance)
            } else {
                ptiloBackPredictiveCommitTransition(
                    progress = committed.progress,
                    swipeEdge = committed.edge,
                    displayMargin = margin,
                    enteringStartOffset = enteringOffset,
                    scrimColor = scrim,
                )
            }
        },
        predictivePopTransitionSpec = { edge ->
            ptiloBackPredictivePopTransition(
                swipeEdge = edge,
                displayMargin = margin,
                enteringStartOffset = enteringOffset,
                scrimColor = scrim,
            )
        },
    )
}
