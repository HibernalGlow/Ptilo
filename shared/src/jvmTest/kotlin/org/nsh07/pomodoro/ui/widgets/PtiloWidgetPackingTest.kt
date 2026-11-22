package org.nsh07.pomodoro.ui.widgets

import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloWidgetPackingTest {

    @Test
    fun packPreservesReadingOrderAndAvoidsOverlap() {
        val items = listOf(
            WidgetPlacement("a", cols = 2, rows = 2),
            WidgetPlacement("b", cols = 2, rows = 1),
            WidgetPlacement("c", cols = 1, rows = 1),
            WidgetPlacement("d", cols = 1, rows = 1),
            WidgetPlacement("e", cols = 4, rows = 1)
        )
        val result = packWidgetSlots(items, columns = 4)
        assertEquals(3, result.totalRows)
        assertEquals(5, result.rects.size)

        val byId = result.rects.associateBy { it.id }
        assertEquals(0 to 0, byId.getValue("a").let { it.col to it.row })
        assertEquals(2 to 0, byId.getValue("b").let { it.col to it.row })
        assertEquals(2 to 1, byId.getValue("c").let { it.col to it.row })
        assertEquals(3 to 1, byId.getValue("d").let { it.col to it.row })
        assertEquals(0 to 2, byId.getValue("e").let { it.col to it.row })
    }

    @Test
    fun packClampsOversizedSpanOnCompactColumns() {
        val items = listOf(
            WidgetPlacement("wide", cols = 4, rows = 2),
            WidgetPlacement("small", cols = 1, rows = 1)
        )
        val result = packWidgetSlots(items, columns = 2)
        assertEquals(3, result.totalRows)
        assertEquals(2, result.rects[0].colSpan)
        assertEquals(2, result.rects[0].rowSpan)
        assertEquals(0, result.rects[1].col)
        assertEquals(2, result.rects[1].row)
    }

    @Test
    fun resolveWidgetBoardMergesSavedOrderAndNewDefaults() {
        val defaults = listOf(
            WidgetPlacement("one", 2, 1),
            WidgetPlacement("two", 2, 2),
            WidgetPlacement("three", 1, 1)
        )
        val saved = WidgetBoardLayout(
            items = listOf(
                WidgetPlacement("two", 4, 2, visible = true),
                WidgetPlacement("removed_legacy", 1, 1, visible = true),
                WidgetPlacement("one", 1, 1, visible = false)
            )
        )
        val resolved = resolveWidgetBoard(saved, defaults)
        assertEquals(listOf("two", "one", "three"), resolved.map { it.id })
        assertEquals(WidgetSpan(4, 2), resolved[0].span)
        assertEquals(false, resolved[1].visible)
        assertTrue(resolved[2].visible)
    }
}
