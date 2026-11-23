package org.nsh07.pomodoro.ui

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloExpressiveDateTimeModelsTest {

    @Test
    fun parsesFlexibleDateAndDateTimeFormats() {
        val dateOnly = ExpressiveDateTime.parseFlexible("2026-3-5", defaultHour = 23, defaultMinute = 59)
        assertNotNull(dateOnly)
        assertEquals("2026-03-05", dateOnly.toIsoDate())
        assertEquals("2026-03-05 23:59", dateOnly.toIsoDateTime())

        val dateTimeSlash = ExpressiveDateTime.parseFlexible("2026/11/22 7:05")
        assertNotNull(dateTimeSlash)
        assertEquals("2026-11-22 07:05", dateTimeSlash.toIsoDateTime())

        val isoT = ExpressiveDateTime.parseFlexible("2024-02-29T18:45")
        assertNotNull(isoT)
        assertEquals(2024, isoT.year)
        assertEquals(2, isoT.month)
        assertEquals(29, isoT.day)
        assertEquals(18, isoT.hour)
        assertEquals(45, isoT.minute)

        assertNull(ExpressiveDateTime.parseFlexible("2025-02-29")) // non-leap year
        assertNull(ExpressiveDateTime.parseFlexible("2026-11-22 25:00")) // invalid hour
    }

    @Test
    fun clampsDayWhenChangingMonthOrYear() {
        val jan31 = ExpressiveDateTime(2025, 1, 31, 14, 30)
        val feb28 = jan31.withMonth(2)
        assertEquals(LocalDate(2025, 2, 28), feb28.toLocalDate())
        assertEquals(14, feb28.hour)
        assertEquals(30, feb28.minute)

        val leapFeb29 = ExpressiveDateTime(2024, 2, 29, 9, 15)
        val nonLeap = leapFeb29.withYear(2025)
        assertEquals(LocalDate(2025, 2, 28), nonLeap.toLocalDate())
    }

    @Test
    fun minuteStepProducesExpectedGridValues() {
        assertEquals(60, MinuteStep.ONE.minutes().size)
        assertEquals(listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55), MinuteStep.FIVE.minutes())
        assertEquals(listOf(0, 10, 20, 30, 40, 50), MinuteStep.TEN.minutes())
        assertEquals(listOf(0, 15, 30, 45), MinuteStep.FIFTEEN.minutes())
    }

    @Test
    fun epochMillisRoundTripsAndEndOfMinuteIsInclusive() {
        val tz = TimeZone.UTC
        val start = ExpressiveDateTime(2026, 11, 22, 8, 30)
        val startMs = start.toEpochMillis(tz, endOfMinute = false)
        val endMs = start.toEpochMillis(tz, endOfMinute = true)
        assertTrue(endMs > startMs)
        assertEquals(59_999L, endMs - startMs)
        assertEquals(start, ExpressiveDateTime.fromEpochMillis(startMs, tz))
    }
}
