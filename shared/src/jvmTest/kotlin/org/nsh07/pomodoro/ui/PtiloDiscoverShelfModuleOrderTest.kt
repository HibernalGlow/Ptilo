package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import kotlin.test.Test
import kotlin.test.assertEquals

class PtiloDiscoverShelfModuleOrderTest {

    @Test
    fun `default order matches enum declaration order`() {
        val resolved = resolveDiscoverModuleOrder(PtiloSettings())
        assertEquals(DiscoverShelfModule.defaultOrder, resolved)
    }

    @Test
    fun `saved order filters unknown or duplicate keys and appends missing modules`() {
        val settings = updateTabOrder(
            PtiloSettings(),
            PtiloTabGroups.DISCOVER_SHELF_MODULE,
            listOf("RECENT_HOT", "UNKNOWN_KEY", "RECENT_HOT", "PIXIVISION")
        )
        val resolved = resolveDiscoverModuleOrder(settings)
        assertEquals(DiscoverShelfModule.RECENT_HOT, resolved[0])
        assertEquals(DiscoverShelfModule.PIXIVISION, resolved[1])
        assertEquals(DiscoverShelfModule.entries.size, resolved.size)
        assertEquals(DiscoverShelfModule.entries.toSet(), resolved.toSet())
    }

    @Test
    fun `move and pin operations reorder modules safely`() {
        val initial = DiscoverShelfModule.defaultOrder
        val movedUp = moveDiscoverModule(initial, fromIndex = 2, toIndex = 1)
        assertEquals(initial[2], movedUp[1])
        assertEquals(initial[1], movedUp[2])

        val pinned = pinDiscoverModuleToTop(initial, index = initial.lastIndex)
        assertEquals(initial.last(), pinned.first())
        assertEquals(initial.size, pinned.size)

        // Out-of-bounds indices are a safe no-op.
        assertEquals(initial, moveDiscoverModule(initial, fromIndex = -1, toIndex = 0))
        assertEquals(initial, moveDiscoverModule(initial, fromIndex = 0, toIndex = 99))
    }

    @Test
    fun `module order persists across ShaftSettingsCompat json round trip`() {
        val customOrder = pinDiscoverModuleToTop(DiscoverShelfModule.defaultOrder, 4)
        val updated = updateTabOrder(
            PtiloSettings(),
            PtiloTabGroups.DISCOVER_SHELF_MODULE,
            customOrder.map { it.name }
        )

        val exported = ShaftSettingsCompat.exportToJson(updated)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings

        assertEquals(customOrder, resolveDiscoverModuleOrder(imported))
    }

    @Test
    fun `empty order resets module order back to default`() {
        val customized = updateTabOrder(
            PtiloSettings(),
            PtiloTabGroups.DISCOVER_SHELF_MODULE,
            listOf(DiscoverShelfModule.PLAZA.name, DiscoverShelfModule.LATEST.name)
        )
        val reset = updateTabOrder(customized, PtiloTabGroups.DISCOVER_SHELF_MODULE, emptyList())
        assertEquals(DiscoverShelfModule.defaultOrder, resolveDiscoverModuleOrder(reset))
    }
}
