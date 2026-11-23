package org.ptilo.core.domain.download

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val formatterCache = ConcurrentHashMap<String, DateTimeFormatter>()

actual fun formatEpochMillis(epochMillis: Long, pattern: String): String {
    if (epochMillis <= 0L) return ""
    val safePattern = pattern.ifBlank { "yyyy-MM-dd" }
    val formatter = runCatching {
        formatterCache.getOrPut(safePattern) {
            DateTimeFormatter.ofPattern(safePattern, Locale.ROOT)
        }
    }.getOrElse {
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
    }
    return formatter.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMillis))
}

actual fun parseIsoDateToEpochMillis(isoDate: String): Long {
    val raw = isoDate.trim()
    if (raw.isEmpty()) return 0L
    return runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
        .recoverCatching { Instant.parse(raw).toEpochMilli() }
        .recoverCatching { LocalDate.parse(raw.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        .getOrDefault(0L)
}
