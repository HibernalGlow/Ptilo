package org.ptilo.core.application

import kotlinx.datetime.LocalDate
import org.junit.Test
import org.ptilo.core.domain.*
import kotlin.test.*

class PresetCollectionDatesTest {
    @Test fun `date slices are inclusive disjoint and intersect the preset`() {
        val filter = ShaftSearchFilterV3(startDate = "2026-11-01", endDate = "2026-11-20")
        assertEquals(listOf(PresetDateWindow("2026-11-14", "2026-11-20"), PresetDateWindow("2026-11-07", "2026-11-13"),
            PresetDateWindow("2026-11-03", "2026-11-06")), presetCollectionWindows(filter, PresetCollectionMode.BACKFILL,
            LocalDate.parse("2026-11-21"), PresetDateWindow("2026-11-03", "2026-11-21"), null))
        assertEquals(
            listOf(PresetDateWindow(null, null)),
            presetCollectionWindows(ShaftSearchFilterV3(), PresetCollectionMode.BACKFILL, LocalDate.parse("2026-11-21"), null, null)
        )
        assertEquals(
            listOf(PresetDateWindow(null, null)),
            presetCollectionWindows(filter, PresetCollectionMode.BACKFILL, LocalDate.parse("2026-11-21"), PresetDateWindow(null, null), null)
        )
    }

    @Test fun `unrestricted mode ignores preset date limits on initial incremental and backfill`() {
        val filter = ShaftSearchFilterV3(startDate = "2026-11-01", endDate = "2026-11-10")
        val today = LocalDate.parse("2026-11-21")
        assertEquals(
            listOf(PresetDateWindow(null, null)),
            presetCollectionWindows(filter, PresetCollectionMode.INCREMENTAL, today, null, null, unrestricted = true)
        )
        assertEquals(
            listOf(PresetDateWindow(null, null)),
            presetCollectionWindows(filter, PresetCollectionMode.BACKFILL, today, null, null, unrestricted = true)
        )
        assertEquals(
            listOf(PresetDateWindow("2026-11-15", "2026-11-21")),
            presetCollectionWindows(
                filter,
                PresetCollectionMode.INCREMENTAL,
                today,
                null,
                PresetWatermark(1_795_219_200_000L, 1L),
                unrestricted = true
            )
        )
    }

    @Test fun `an empty filtered page still advances and a repeated single day is incomplete`() {
        val checkpoint = PresetCollectionCheckpoint("2026-11-21", listOf(PresetDateWindow("2026-11-20", "2026-11-20")))
        val empty = checkpoint.advanceDiscovery(PresetCollectionMode.BACKFILL, emptyList(), emptySet(), null, "next")
        assertEquals("next", empty.cursor)
        assertFalse(empty.coverageIncomplete)
        val repeated = empty.advanceDiscovery(PresetCollectionMode.BACKFILL, emptyList(), emptySet(), null, "next")
        assertTrue(repeated.windows.isEmpty())
        assertTrue(repeated.coverageIncomplete)
    }

    @Test fun `five distinct linked older works are required and equal timestamps do not qualify`() {
        val windows = listOf(PresetDateWindow("2026-11-10", "2026-11-21"))
        val root = PresetCollectionCheckpoint("2026-11-21", windows)
        val known = PresetWatermark(100, 100)
        val ids = (1L..6L).toSet()
        val first = root.advanceDiscovery(PresetCollectionMode.INCREMENTAL,
            listOf(work(6, 100), work(1, 99), work(1, 99), work(2, 98)), ids, known, "p2")
        assertEquals(listOf(1L, 2L), first.knownTailIds)
        val second = first.advanceDiscovery(PresetCollectionMode.INCREMENTAL,
            listOf(work(2, 98), work(3, 97), work(4, 96), work(5, 95)), ids, known, "p3")
        assertEquals(5, second.knownTailIds.size)
        assertTrue(second.windows.isEmpty())
        assertNull(second.cursor)
    }

    @Test fun `single-pass incremental refresh follows age-tiered cooldowns`() {
        val now = 200L * 86_400_000L
        val config = PresetCollectionConfig()
        val youngWork = work(10, now - 10L * 86_400_000L) // < 30 days -> 6h
        val midWork = work(11, now - 90L * 86_400_000L)   // 30..180 days -> 48h
        val oldWork = work(12, now - 250L * 86_400_000L)  // > 180 days -> 30d

        assertFalse(needsDetails(PresetWorkUpdate(youngWork, now - 3 * 3_600_000L, 0), config, PresetCollectionMode.INCREMENTAL, now))
        assertTrue(needsDetails(PresetWorkUpdate(youngWork, now - 6 * 3_600_000L, 0), config, PresetCollectionMode.INCREMENTAL, now))
        assertFalse(needsDetails(PresetWorkUpdate(midWork, now - 24 * 3_600_000L, 0), config, PresetCollectionMode.INCREMENTAL, now))
        assertTrue(needsDetails(PresetWorkUpdate(midWork, now - 48 * 3_600_000L, 0), config, PresetCollectionMode.INCREMENTAL, now))
        assertFalse(needsDetails(PresetWorkUpdate(oldWork, now - 15 * 86_400_000L, 0), config, PresetCollectionMode.INCREMENTAL, now))
        assertTrue(needsDetails(PresetWorkUpdate(oldWork, now - 30 * 86_400_000L, 0), config, PresetCollectionMode.INCREMENTAL, now))
    }

    @Test fun `ranking export outputs valid csv and json`() {
        val row = PresetRankRow(work(42, 1_795_219_200_000L), 1_795_219_200_000L, 10.0, null, null)
        val csv = exportPresetRankingCsv(listOf(row))
        assertTrue(csv.startsWith("rank,id,title,"))
        assertTrue(csv.contains("1,42,Title,1,Author,"))
        val json = exportPresetRankingJson(listOf(row))
        assertTrue(json.contains("\"rank\": 1"))
        assertTrue(json.contains("\"id\": 42"))
    }

    private fun work(id: Long, time: Long) = CollectedPresetWork(id, "Title", 1, "Author", "", emptyList(), 0, 0,
        time, "2026-11-21", 1, 10)
}
