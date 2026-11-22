package org.ptilo.core.inputbindings

import org.ptilo.core.inputbindings.editing.nextBindingId
import org.ptilo.core.inputbindings.editing.removeBinding
import org.ptilo.core.inputbindings.editing.withBinding
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputBindingsConfig
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.radial.RadialConfig
import org.ptilo.core.inputbindings.radial.RadialMenuItem
import org.ptilo.core.inputbindings.radial.RadialMenuDefinition
import org.ptilo.core.inputbindings.radial.decodeRadialConfig
import org.ptilo.core.inputbindings.radial.defaultRadialConfig
import org.ptilo.core.inputbindings.radial.defaultRadialMenu
import org.ptilo.core.inputbindings.radial.encodeRadialConfig
import org.ptilo.core.inputbindings.radial.isRadialConfigValid
import org.ptilo.core.inputbindings.radial.layerSlotCount
import org.ptilo.core.inputbindings.radial.pruneRadialBindings
import org.ptilo.core.inputbindings.radial.radialInput
import org.ptilo.core.inputbindings.radial.radialPresetBindings
import org.ptilo.core.inputbindings.radial.slotAt
import org.ptilo.core.inputbindings.radial.slotLayout
import org.ptilo.core.inputbindings.radial.validateRadial
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RadialTest {

    @Test
    fun defaultMenuHasThreeLayersWithFourSlotsEach() {
        val menu = defaultRadialMenu()
        assertEquals(3, menu.layers.size)
        menu.layers.forEach { assertEquals(4, it.size) }
        assertEquals(listOf(0, 2, 4, 6), menu.layers[0].map { it.slotIndex })
        assertTrue(isRadialConfigValid(defaultRadialConfig()))
    }

    @Test
    fun layerSlotCountIsAtLeastEightAndAtMostSixtyFour() {
        assertEquals(8, layerSlotCount(emptyList()))
        assertEquals(8, layerSlotCount(listOf(RadialMenuItem(slotIndex = 3))))
        assertEquals(10, layerSlotCount(listOf(RadialMenuItem(slotIndex = 9))))
        assertEquals(64, layerSlotCount(listOf(RadialMenuItem(slotIndex = 63))))
    }

    @Test
    fun slotAtCenterIsNoSelectionAndBandsWork() {
        val config = defaultRadialConfig()
        val menu = defaultRadialMenu()
        // Center hole: innerRadius=40, so distance 0 is outside every band.
        assertNull(slotAt(config, menu, 0f, 0f))
        // First ring (40..120), angle 0deg (east). startAngle=-90, offset=90 -> slot index with 8 slots = 2.
        val hit = slotAt(config, menu, 80f, 0f)
        assertNotNull(hit)
        assertEquals(1, hit.level)
        assertEquals("radial-previous-page", hit.itemId) // slot 2
    }

    @Test
    fun slotAtRejectsNegativeAngleWraparoundBug() {
        val config = defaultRadialConfig().copy(sweepAngle = 360f)
        val menu = defaultRadialMenu()
        // Angle just counter-clockwise from start (-90): atan2 gives -95deg; offset must be ~355 not -5.
        val angle = -95f
        val rad = Math.toRadians(angle.toDouble()).toFloat()
        // Default menu leaves slot 7 empty, so a raw negative offset would wrongly land on slot 0
        // ("radial-next-page"); with proper [0,360) normalization it lands on the empty slot 7 -> null.
        assertNull(slotAt(config, menu, 80f * kotlin.math.cos(rad), 80f * kotlin.math.sin(rad)))
        // Fill all 8 slots to prove the wrap maps to slot 7, not slot 0.
        val full = menu.copy(layers = listOf((0 until 8).map { RadialMenuItem("i$it", "i$it", slotIndex = it) }))
        val fullHit = slotAt(config, full, 80f * kotlin.math.cos(rad), 80f * kotlin.math.sin(rad))
        assertNotNull(fullHit)
        assertEquals(7, fullHit.index)
    }

    @Test
    fun slotAtRejectsEmptyDisabledAndOutsideSweep() {
        val config = defaultRadialConfig()
        val menu = defaultRadialMenu()
        // slot 1 is empty in default menu. angle=-90+45=-45 -> slot 1.
        val rad = Math.toRadians(-45.0).toFloat()
        assertNull(slotAt(config, menu, 80f * kotlin.math.cos(rad), 80f * kotlin.math.sin(rad)))
        // disabled item rejection
        val disabled = menu.copy(layers = listOf(listOf(RadialMenuItem("x", "x", slotIndex = 0, disabled = true))))
        assertNull(slotAt(config, disabled, 80f, 0f))
        // outside sweep
        val narrow = config.copy(sweepAngle = 90f)
        val rad2 = Math.toRadians(90.0).toFloat() // offset 180 > 90
        assertNull(slotAt(narrow, menu, 80f * kotlin.math.cos(rad2), 80f * kotlin.math.sin(rad2)))
    }

    @Test
    fun slotLayoutIncludesEmptySlotsAsNonSelectable() {
        val slots = slotLayout(defaultRadialConfig(), defaultRadialMenu())
        assertEquals(24, slots.size) // 3 layers × 8 slots
        assertTrue(slots.any { !it.selectable })
        assertTrue(slots.all { it.innerRadius < it.outerRadius })
    }

    @Test
    fun validationReportsProblems() {
        val bad = RadialConfig(menus = emptyList(), layerCount = 5)
        val problems = validateRadial(bad)
        assertTrue(problems.any { it.contains("至少需要一个轮盘") })
        assertTrue(problems.any { it.contains("层数") })
        assertTrue(!isRadialConfigValid(bad))
    }

    @Test
    fun presetBindingsProduceValidRadialDescriptors() {
        val bindings = radialPresetBindings()
        assertEquals(12, bindings.size)
        assertTrue(bindings.all { it.input is InputDescriptor.Radial })
        assertTrue(bindings.all { it.context == "reader" })
        val config = InputBindingsConfig(
            format = "operation-bindings", formatVersion = 2, contexts = listOf(
                org.ptilo.core.inputbindings.context.ContextDefinition("reader", 100)
            ), bindings = bindings
        )
        OperationBindings.validate(config)
    }

    @Test
    fun radialConfigJsonRoundTrip() {
        val config = defaultRadialConfig()
        val encoded = encodeRadialConfig(config)
        val decoded = decodeRadialConfig(encoded)
        assertEquals(config.activeMenuId, decoded.activeMenuId)
        assertEquals(3, decoded.menus.first().layers.size)
    }

    @Test
    fun pruneDropsBindingsToDeletedItems() {
        val bindings = radialPresetBindings()
        val configWithOneItem = defaultRadialConfig().copy(
            menus = listOf(defaultRadialMenu().copy(layers = listOf(listOf(RadialMenuItem(id = "radial-next-page", label = "下一页", slotIndex = 0)))) ),
        )
        val pruned = pruneRadialBindings(configWithOneItem, bindings)
        assertEquals(1, pruned.size)
        assertEquals("radial-next-page", (pruned.first().input as InputDescriptor.Radial).itemId)
    }

    @Test
    fun editingHelpersAllocateUniqueIds() {
        val config = InputBindingsConfig("operation-bindings", 2, emptyList(), emptyList())
        val b1 = InputBinding("user-1", "a", context = "reader", enabled = true, input = InputDescriptor.Command("x"))
        val withOne = config.withBinding(b1)
        assertEquals("user-2", withOne.nextBindingId())
        assertEquals(0, withOne.removeBinding("user-1").bindings.size)
    }
}
