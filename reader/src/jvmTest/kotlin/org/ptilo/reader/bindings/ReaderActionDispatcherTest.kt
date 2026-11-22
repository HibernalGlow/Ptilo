package org.ptilo.reader.bindings

import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.reader.ReaderPage
import org.ptilo.reader.kototoro.core.SceneReadingDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ReaderActionDispatcherTest {

    private fun dispatcher(direction: ReadingDirection = ReadingDirection.LeftToRight) =
        ReaderActionDispatcher(ReaderBindingDefaults.config(), direction)

    @Test
    fun defaultConfigValidates() {
        val config = ReaderBindingDefaults.config()
        assertEquals(2, config.formatVersion)
        assertTrue(config.bindings.isNotEmpty())
    }

    @Test
    fun keyboardArrowRightAdvancesInLtr() {
        val commands = dispatcher().dispatch(InputDescriptor.Keyboard("ArrowRight"))
        assertIs<ReaderCommand.NextPage>(commands.single())
    }

    @Test
    fun keyboardArrowRightGoesBackInRtl() {
        val commands = dispatcher(ReadingDirection.RightToLeft).dispatch(InputDescriptor.Keyboard("ArrowRight"))
        assertIs<ReaderCommand.PreviousPage>(commands.single())
    }

    @Test
    fun wheelDownIsSemanticNextRegardlessOfDirection() {
        val ltr = dispatcher().dispatch(InputDescriptor.Wheel(org.ptilo.core.inputbindings.model.WheelDirection.Down))
        val rtl = dispatcher(ReadingDirection.RightToLeft)
            .dispatch(InputDescriptor.Wheel(org.ptilo.core.inputbindings.model.WheelDirection.Down))
        assertIs<ReaderCommand.NextPage>(ltr.single())
        assertIs<ReaderCommand.NextPage>(rtl.single())
    }

    @Test
    fun tapAreaRightAdvancesAndLeftGoesBack() {
        val right = dispatcher().dispatch(
            InputDescriptor.Mouse(area = "middle-right", button = 0,
                action = org.ptilo.core.inputbindings.model.PointerAction.Click),
        )
        val left = dispatcher().dispatch(
            InputDescriptor.Mouse(area = "middle-left", button = 0,
                action = org.ptilo.core.inputbindings.model.PointerAction.Click),
        )
        assertIs<ReaderCommand.NextPage>(right.single())
        assertIs<ReaderCommand.PreviousPage>(left.single())
    }

    @Test
    fun unboundKeyDispatchesNothing() {
        assertTrue(dispatcher().dispatch(InputDescriptor.Keyboard("KeyQ")).isEmpty())
    }

    @Test
    fun toggleDirectionCommandReturned() {
        val commands = dispatcher().dispatch(InputDescriptor.Keyboard("KeyR"))
        assertIs<ReaderCommand.ToggleReadingDirection>(commands.single())
    }
}

class ReaderEngineTest {
    @Test
    fun resolvesSingleSlotForSinglePage() {
        val engine = ReaderEngine()
        val pages = listOf(ReaderPage("1", 0.7f))
        val slots = engine.resolveSlots(pages, 400, 800, ReadingDirection.LeftToRight)
        assertEquals(1, slots.size)
        assertEquals(0, engine.activePageIndex(slots, 0))
        assertEquals(0, engine.slotOfPage(slots, 0))
    }

    @Test
    fun doublePagePairsTwoPagesIntoSameSlot() {
        val engine = ReaderEngine(isDoublePage = true)
        val pages = listOf(
            ReaderPage("1", 0.7f), ReaderPage("2", 0.7f),
            ReaderPage("3", 0.7f), ReaderPage("4", 0.7f),
        )
        val slots = engine.resolveSlots(pages, 800, 600, ReadingDirection.LeftToRight)
        assertEquals(2, slots.size)
        assertEquals(2, slots[0].placements.size)
    }

    @Test
    fun rtlDirectionReachesKototoroScene() {
        assertEquals(SceneReadingDirection.RIGHT_TO_LEFT, ReadingDirection.RightToLeft.toSceneDirection())
        assertEquals(SceneReadingDirection.LEFT_TO_RIGHT, ReadingDirection.LeftToRight.toSceneDirection())
    }

    @Test
    fun tapGridAreaMapping() {
        assertEquals("top-left", tapGridArea(10f, 10f, 300f, 300f))
        assertEquals("middle-center", tapGridArea(150f, 150f, 300f, 300f))
        assertEquals("bottom-right", tapGridArea(290f, 290f, 300f, 300f))
    }
}
