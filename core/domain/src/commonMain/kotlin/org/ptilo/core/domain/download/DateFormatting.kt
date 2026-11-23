package org.ptilo.core.domain.download

expect fun formatEpochMillis(epochMillis: Long, pattern: String): String

expect fun parseIsoDateToEpochMillis(isoDate: String): Long
