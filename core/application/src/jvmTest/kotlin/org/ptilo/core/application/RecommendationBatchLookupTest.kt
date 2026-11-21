package org.ptilo.core.application

import org.junit.Test
import org.ptilo.core.domain.RecommendationBatchLookup
import kotlin.test.*
import kotlin.time.Instant

class RecommendationBatchLookupTest {
    @Test fun `full and short identifiers preserve the literal prefix`() {
        val id = "a1b2c3d4-1111-2222-3333-444444444444"
        assertEquals(RecommendationBatchLookup.IdPrefix(id), parseRecommendationBatchLookup("  $id  "))
        assertEquals(RecommendationBatchLookup.IdPrefix("A1B2"), parseRecommendationBatchLookup("#A1B2"))
    }

    @Test fun `numeric short ids and explicitly prefixed numeric ids are not timestamps`() {
        assertEquals(RecommendationBatchLookup.IdPrefix("12345678"), parseRecommendationBatchLookup("12345678"))
        assertEquals(RecommendationBatchLookup.IdPrefix("1800000000123"), parseRecommendationBatchLookup("#1800000000123"))
    }

    @Test fun `second and millisecond timestamps have unambiguous precision`() {
        assertEquals(RecommendationBatchLookup.CreatedBetween(1_800_000_000_000, 1_800_000_001_000), parseRecommendationBatchLookup("1800000000"))
        assertEquals(RecommendationBatchLookup.CreatedBetween(1_800_000_000_123, 1_800_000_000_124), parseRecommendationBatchLookup("1800000000123"))
    }

    @Test fun `UTC day minute and second inputs expand only to their requested interval`() {
        val day = Instant.parse("2026-11-20T00:00:00Z").toEpochMilliseconds()
        val minute = Instant.parse("2026-11-20T12:30:00Z").toEpochMilliseconds()
        val second = Instant.parse("2026-11-20T12:30:45Z").toEpochMilliseconds()
        assertEquals(RecommendationBatchLookup.CreatedBetween(day, day + 86_400_000), parseRecommendationBatchLookup("2026-11-20"))
        assertEquals(RecommendationBatchLookup.CreatedBetween(minute, minute + 60_000), parseRecommendationBatchLookup("2026-11-20 12:30"))
        assertEquals(RecommendationBatchLookup.CreatedBetween(second, second + 1000), parseRecommendationBatchLookup("2026-11-20T12:30:45 UTC"))
    }

    @Test fun `ISO and displayed UTC milliseconds can be pasted back into the locator`() {
        val time = Instant.parse("2026-11-20T12:30:45.123Z").toEpochMilliseconds()
        val expected = RecommendationBatchLookup.CreatedBetween(time, time + 1)
        assertEquals(expected, parseRecommendationBatchLookup("2026-11-20T12:30:45.123Z"))
        assertEquals(expected, parseRecommendationBatchLookup("2026-11-20 12:30:45.123 UTC"))
    }

    @Test fun `invalid dates short ids wildcard and malformed timestamp inputs fail before querying`() {
        listOf("", "abc", "123", "123456789", "18000000001234", "2026-02-30", "2026-11-20 25:00", "2026-11-20TbadZ", "%_", "id' OR 1=1").forEach {
            assertFailsWith<IllegalArgumentException>(it) { parseRecommendationBatchLookup(it) }
        }
    }

    @Test fun `domain query rejects an empty prefix or an invalid time interval`() {
        assertFailsWith<IllegalArgumentException> { RecommendationBatchLookup.IdPrefix("") }
        assertFailsWith<IllegalArgumentException> { RecommendationBatchLookup.CreatedBetween(100, 100) }
        assertFailsWith<IllegalArgumentException> { RecommendationBatchLookup.CreatedBetween(101, 100) }
    }
}
