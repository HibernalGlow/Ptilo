package org.ptilo.core.application

import org.ptilo.core.domain.RecommendationBatchLookup
import kotlin.time.Instant

/** Calendar input is explicitly UTC, matching the history screen, not a platform-dependent timezone. */
fun parseRecommendationBatchLookup(input: String): RecommendationBatchLookup {
    val text = input.trim().removeSuffix(" UTC").trim()
    require(text.isNotEmpty()) { "请输入批次 ID 或时间" }
    if (text.startsWith('#')) return batchIdLookup(text.drop(1))

    if (text.all(Char::isDigit)) {
        if (text.length == 10 || text.length == 13) {
            val value = requireNotNull(text.toLongOrNull()) { "时间戳无效" }
            return if (text.length == 10) timeRange(value * 1000, 1000) else timeRange(value, 1)
        }
        require(text.length in 4..8) { "时间戳应为 10 位秒或 13 位毫秒；纯数字批次 ID 请加 #" }
    }

    if (UTC_CALENDAR.matches(text)) {
        val normalized = text.replace(' ', 'T')
        val (instantText, duration) = when (text.length) {
            10 -> "${normalized}T00:00:00Z" to 86_400_000L
            16 -> "${normalized}:00Z" to 60_000L
            else -> "${normalized}Z" to 1000L
        }
        return timeRange(parseInstant(instantText), duration)
    }
    if (UTC_INSTANT.matches(text)) {
        val normalized = text.replace(' ', 'T').removeSuffix("Z") + "Z"
        return timeRange(parseInstant(normalized), 1)
    }
    return batchIdLookup(text)
}

private fun batchIdLookup(value: String): RecommendationBatchLookup.IdPrefix {
    require(BATCH_ID.matches(value)) { "批次 ID 至少 4 位；时间格式为 yyyy-MM-dd HH:mm[:ss]（UTC）" }
    return RecommendationBatchLookup.IdPrefix(value)
}

private fun parseInstant(text: String): Long = try {
    Instant.parse(text).toEpochMilliseconds()
} catch (error: IllegalArgumentException) {
    throw IllegalArgumentException("UTC 日期或时间无效，请使用 yyyy-MM-dd HH:mm[:ss]", error)
}

private fun timeRange(start: Long, duration: Long): RecommendationBatchLookup.CreatedBetween {
    require(start <= Long.MAX_VALUE - duration) { "时间超出支持范围" }
    return RecommendationBatchLookup.CreatedBetween(start, start + duration)
}

private val BATCH_ID = Regex("[A-Za-z0-9_-]{4,128}")
private val UTC_CALENDAR = Regex("\\d{4}-\\d{2}-\\d{2}(?:[ T]\\d{2}:\\d{2}(?::\\d{2})?)?")
private val UTC_INSTANT = Regex("\\d{4}-\\d{2}-\\d{2}[ T].+")
