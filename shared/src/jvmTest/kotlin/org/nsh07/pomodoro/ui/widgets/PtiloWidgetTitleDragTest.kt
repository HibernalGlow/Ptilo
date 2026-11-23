package org.nsh07.pomodoro.ui.widgets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.edit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloWidgetTitleDragTest {
    private val initial = listOf("A", "B", "C", "D").map { WidgetPlacement(it, 1, 1) }
    private val descriptors = initial.associate { item ->
        item.id to PtiloWidgetDescriptor(
            id = item.id, title = item.id, subtitle = "", defaultSpan = item.span,
            supportedSpans = listOf(item.span, WidgetSpan(2, 1))
        ) {
            PtiloWidgetCardShell(this, Res.drawable.edit, item.id) { Text("内容 ${item.id}") }
        }
    }

    private fun ComposeUiTest.showBoard(saved: MutableList<List<WidgetPlacement>>, editing: Boolean = true) {
        setContent {
            var placements by remember { mutableStateOf(initial) }
            MaterialExpressiveTheme {
                Box(Modifier.size(360.dp, 400.dp).verticalScroll(rememberScrollState())) {
                    PtiloWidgetGrid(
                        placements, descriptors, columns = 2, isEditing = editing, onEditingChange = {},
                        onPlacementsChange = { next, persist ->
                            placements = next
                            if (persist) saved += next
                        },
                        onResetDefault = {}, cellHeight = 132.dp, spacing = 10.dp, showHeaderBar = false
                    )
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.centerInRoot(): Offset = fetchSemanticsNode().boundsInRoot.center

    @Test
    fun gripFollowsTheSameWidgetAcrossColumnsAndRowsAndSavesOnce() = runComposeUiTest {
        val saved = mutableListOf<List<WidgetPlacement>>()
        showBoard(saved)
        fun grip(id: String) = onNodeWithContentDescription("拖动「$id」调整位置").centerInRoot()
        val start = grip("A")
        val across = grip("B")
        val below = grip("D")
        onRoot().performTouchInput { down(start); moveTo(across) }
        waitForIdle()
        onRoot().performTouchInput { moveTo(below) }
        waitForIdle()
        assertTrue(saved.isEmpty())
        onRoot().performTouchInput { up() }
        waitForIdle()
        assertEquals(listOf("B", "C", "D", "A"), saved.single().map { it.id })
    }

    @Test
    fun cardTitleCanStartDragAndCancelRestoresOrder() = runComposeUiTest {
        val saved = mutableListOf<List<WidgetPlacement>>()
        showBoard(saved)
        val a = onNodeWithText("A").centerInRoot()
        val c = onNodeWithText("C").centerInRoot()
        onRoot().performTouchInput { down(a); moveTo(c) }
        waitForIdle()
        onRoot().performTouchInput { cancel() }
        waitForIdle()
        assertTrue(saved.isEmpty())
        assertEquals(a, onNodeWithText("A").centerInRoot())
        onRoot().performTouchInput { down(a); moveTo(c); up() }
        waitForIdle()
        assertEquals(listOf("B", "C", "A", "D"), saved.single().map { it.id })
    }

    @Test
    fun tapOnSizeOrHideStillPerformsOnlyThatAction() = runComposeUiTest {
        val saved = mutableListOf<List<WidgetPlacement>>()
        showBoard(saved)
        onAllNodesWithText("1×1 ↻")[0].performTouchInput { click() }
        waitForIdle()
        assertEquals(initial.first().copy(cols = 2), saved.single().first())
        onAllNodesWithContentDescription("隐藏小组件")[0].performTouchInput { click() }
        waitForIdle()
        assertEquals(initial.map { it.id }, saved.last().map { it.id })
        assertEquals(false, saved.last().first().visible)
    }

    @Test
    fun readingTitleDoesNotReorder() = runComposeUiTest {
        val saved = mutableListOf<List<WidgetPlacement>>()
        showBoard(saved, editing = false)
        val a = onNodeWithText("A").centerInRoot()
        val b = onNodeWithText("B").centerInRoot()
        onRoot().performTouchInput { down(a); moveTo(b); up() }
        waitForIdle()
        assertTrue(saved.isEmpty())
        assertEquals(a, onNodeWithText("A").centerInRoot())
    }
}
