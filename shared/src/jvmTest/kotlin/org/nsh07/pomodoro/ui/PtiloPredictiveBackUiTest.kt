package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 无设备预测性返回回归（对应 Flare AndroidPredictiveBackTest 的可移植断言）：
 * 用 DirectNavigationEventInput 驱动手势，验证提交出栈、取消保留、root fallback
 * 与连续手势接管。圆角/像素断言在 jvm 端跳过（corner=null）。
 */
@OptIn(ExperimentalTestApi::class)
class PtiloPredictiveBackUiTest {

    private val input = DirectNavigationEventInput()
    private val stack = mutableStateListOf(0, 1)
    private var fallbacks = 0
    private var eventTime = 1_000L

    @Test
    fun commitPopsBackStack() = driven {
        backCompleted(NavigationEvent.EDGE_LEFT)
        waitForIdle()
        assertEquals(listOf(0), stack.toList())
        onNodeWithTag("page-0").assertIsDisplayed()
    }

    @Test
    fun cancelKeepsBackStack() = driven {
        startGesture(0.6f, NavigationEvent.EDGE_LEFT)
        input.backCancelled()
        waitForIdle()
        assertEquals(listOf(0, 1), stack.toList())
    }

    @Test
    fun rootBackFallsBackToSystem() = driven {
        // 回到单条目栈后提交返回应走 dispatcher fallback
        stack.removeLast()
        waitForIdle()
        input.backCompleted()
        waitForIdle()
        assertEquals(1, fallbacks)
        assertEquals(listOf(0), stack.toList())
    }

    @Test
    fun twoConsecutiveGesturesPopTwoEntries() = driven {
        stack.add(2)
        waitForIdle()
        backCompleted(NavigationEvent.EDGE_LEFT)
        waitForIdle()
        assertEquals(listOf(0, 1), stack.toList())
        backCompleted(NavigationEvent.EDGE_RIGHT)
        waitForIdle()
        assertEquals(listOf(0), stack.toList())
    }

    private fun driven(block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest {
        fallbacks = 0
        eventTime = 1_000L
        stack.clear()
        stack.addAll(listOf(0, 1))
        val owner =
            object : NavigationEventDispatcherOwner {
                override val navigationEventDispatcher =
                    NavigationEventDispatcher(onBackCompletedFallback = { fallbacks++ }).apply { addInput(input) }
            }
        setContent {
            DisposableEffect(owner) { onDispose { owner.navigationEventDispatcher.dispose() } }
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                PtiloPredictiveNavDisplay(
                    backStack = stack,
                    predictiveEnabled = true,
                    onBack = { stack.removeLastOrNull() },
                    entryContent = { key ->
                        Box(Modifier.fillMaxSize().background(Color.Cyan).testTag("page-$key"))
                    },
                )
            }
        }
        waitForIdle()
        block()
    }

    private fun startGesture(progress: Float, edge: Int) {
        input.backStarted(NavigationEvent(swipeEdge = edge, frameTimeMillis = ++eventTime))
        input.backProgressed(
            NavigationEvent(swipeEdge = edge, progress = progress, touchY = 360f, frameTimeMillis = ++eventTime),
        )
    }

    private fun backCompleted(edge: Int) {
        input.backStarted(NavigationEvent(swipeEdge = edge, frameTimeMillis = ++eventTime))
        input.backProgressed(
            NavigationEvent(swipeEdge = edge, progress = 0.8f, touchY = 360f, frameTimeMillis = ++eventTime),
        )
        input.backCompleted()
    }
}
