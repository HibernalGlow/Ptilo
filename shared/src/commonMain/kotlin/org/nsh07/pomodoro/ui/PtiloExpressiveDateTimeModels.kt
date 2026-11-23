package org.nsh07.pomodoro.ui

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal enum class DateTimeGranularity(val label: String) {
    YEAR("年"),
    MONTH("月"),
    DAY("日"),
    HOUR("时"),
    MINUTE("分")
}

internal enum class MinuteStep(val step: Int, val label: String) {
    ONE(1, "1分"),
    FIVE(5, "5分"),
    TEN(10, "10分"),
    FIFTEEN(15, "15分");

    fun minutes(): List<Int> = (0 until 60 step step).toList()
}

internal data class ExpressiveDateTime(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int = 0,
    val minute: Int = 0
) : Comparable<ExpressiveDateTime> {

    fun toLocalDate(): LocalDate = LocalDate(year, month, day.coerceIn(1, daysInMonth(year, month)))

    fun toIsoDate(): String = "${year.pad4()}-${month.pad2()}-${day.pad2()}"

    fun toIsoDateTime(): String = "${toIsoDate()} ${hour.pad2()}:${minute.pad2()}"

    fun toCompactLabel(includeTime: Boolean): String = if (includeTime) toIsoDateTime() else toIsoDate()

    fun toEpochMillis(timeZone: TimeZone = TimeZone.currentSystemDefault(), endOfMinute: Boolean = false): Long {
        val dt = LocalDateTime(
            year = year,
            month = month,
            day = day.coerceIn(1, daysInMonth(year, month)),
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            second = if (endOfMinute) 59 else 0,
            nanosecond = if (endOfMinute) 999_000_000 else 0
        )
        return dt.toInstant(timeZone).toEpochMilliseconds()
    }

    fun withYear(newYear: Int): ExpressiveDateTime {
        val clampedYear = newYear.coerceIn(MIN_YEAR, MAX_YEAR)
        return copy(year = clampedYear, day = day.coerceIn(1, daysInMonth(clampedYear, month)))
    }

    fun withMonth(newMonth: Int): ExpressiveDateTime {
        val clampedMonth = newMonth.coerceIn(1, 12)
        return copy(month = clampedMonth, day = day.coerceIn(1, daysInMonth(year, clampedMonth)))
    }

    fun withDay(newDay: Int): ExpressiveDateTime =
        copy(day = newDay.coerceIn(1, daysInMonth(year, month)))

    fun withDate(date: LocalDate): ExpressiveDateTime =
        copy(year = date.year, month = date.month.number, day = date.day)

    fun withHour(newHour: Int): ExpressiveDateTime = copy(hour = newHour.coerceIn(0, 23))

    fun withMinute(newMinute: Int): ExpressiveDateTime = copy(minute = newMinute.coerceIn(0, 59))

    override fun compareTo(other: ExpressiveDateTime): Int =
        compareValuesBy(this, other, { it.year }, { it.month }, { it.day }, { it.hour }, { it.minute })

    companion object {
        const val MIN_YEAR = 2007 // Pixiv launch year
        const val MAX_YEAR = 2035

        private val DATE_ONLY = Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$""")
        private val DATE_TIME = Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})[\sT]+(\d{1,2}):(\d{1,2})$""")

        fun fromLocalDate(date: LocalDate, hour: Int = 0, minute: Int = 0): ExpressiveDateTime =
            ExpressiveDateTime(date.year, date.month.number, date.day, hour, minute)

        fun fromEpochMillis(
            epochMs: Long,
            timeZone: TimeZone = TimeZone.currentSystemDefault()
        ): ExpressiveDateTime {
            val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)
            return ExpressiveDateTime(dt.year, dt.month.number, dt.day, dt.hour, dt.minute)
        }

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
            else -> 30
        }

        /**
         * Parses user-entered date or date-time strings flexibly:
         * `YYYY-MM-DD`, `YYYY/M/D`, `YYYY-MM-DD HH:mm`, `YYYY-MM-DDTHH:mm`.
         */
        fun parseFlexible(
            raw: String,
            defaultHour: Int = 0,
            defaultMinute: Int = 0
        ): ExpressiveDateTime? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            DATE_TIME.matchEntire(trimmed)?.let { m ->
                val y = m.groupValues[1].toIntOrNull() ?: return null
                val mo = m.groupValues[2].toIntOrNull() ?: return null
                val d = m.groupValues[3].toIntOrNull() ?: return null
                val h = m.groupValues[4].toIntOrNull() ?: return null
                val mi = m.groupValues[5].toIntOrNull() ?: return null
                if (y !in MIN_YEAR..MAX_YEAR || mo !in 1..12 || d !in 1..daysInMonth(y, mo)) return null
                if (h !in 0..23 || mi !in 0..59) return null
                return ExpressiveDateTime(y, mo, d, h, mi)
            }
            DATE_ONLY.matchEntire(trimmed)?.let { m ->
                val y = m.groupValues[1].toIntOrNull() ?: return null
                val mo = m.groupValues[2].toIntOrNull() ?: return null
                val d = m.groupValues[3].toIntOrNull() ?: return null
                if (y !in MIN_YEAR..MAX_YEAR || mo !in 1..12 || d !in 1..daysInMonth(y, mo)) return null
                return ExpressiveDateTime(y, mo, d, defaultHour.coerceIn(0, 23), defaultMinute.coerceIn(0, 59))
            }
            return null
        }
    }
}

internal data class ExpressiveDateTimeRangeResult(
    val unrestricted: Boolean,
    val start: ExpressiveDateTime?,
    val end: ExpressiveDateTime?
)

private fun Int.pad2(): String = toString().padStart(2, '0')
private fun Int.pad4(): String = toString().padStart(4, '0')
