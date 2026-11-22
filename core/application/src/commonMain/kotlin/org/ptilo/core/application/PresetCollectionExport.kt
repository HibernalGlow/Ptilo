package org.ptilo.core.application

import org.ptilo.core.domain.PresetRankRow

fun exportPresetRankingCsv(rows: List<PresetRankRow>): String = buildString {
    appendLine("rank,id,title,author_id,author,published_day,observed_day,bookmarks,views,bookmark_rate_pct,score,tags")
    rows.forEachIndexed { index, row ->
        val w = row.work
        val bookmarks = w.bookmarks
        val views = w.views
        val rate = if (bookmarks != null && views != null && views > 0) (bookmarks * 100.0 / views) else null
        val fields = listOf(
            (index + 1).toString(),
            w.id.toString(),
            csvEscape(w.title),
            w.authorId.toString(),
            csvEscape(w.author),
            w.publishedDay.orEmpty(),
            row.observedAt?.let { pixivPublicationDay(it).toString() }.orEmpty(),
            bookmarks?.toString().orEmpty(),
            views?.toString().orEmpty(),
            rate?.let { formatTwoDecimals(it) }.orEmpty(),
            row.score?.let { formatTwoDecimals(it) }.orEmpty(),
            csvEscape(w.tags.joinToString("|"))
        )
        appendLine(fields.joinToString(","))
    }
}

fun exportPresetRankingJson(rows: List<PresetRankRow>): String = buildString {
    appendLine("[")
    rows.forEachIndexed { index, row ->
        val w = row.work
        val bookmarks = w.bookmarks
        val views = w.views
        val rate = if (bookmarks != null && views != null && views > 0) {
            formatTwoDecimals(bookmarks * 100.0 / views)
        } else null
        val observed = row.observedAt?.let { pixivPublicationDay(it).toString() }
        val tagsJson = w.tags.joinToString(", ") { jsonString(it) }
        appendLine("  {")
        appendLine("    \"rank\": ${index + 1},")
        appendLine("    \"id\": ${w.id},")
        appendLine("    \"title\": ${jsonString(w.title)},")
        appendLine("    \"authorId\": ${w.authorId},")
        appendLine("    \"author\": ${jsonString(w.author)},")
        appendLine("    \"publishedDay\": ${w.publishedDay?.let(::jsonString) ?: "null"},")
        appendLine("    \"observedDay\": ${observed?.let(::jsonString) ?: "null"},")
        appendLine("    \"bookmarks\": ${bookmarks ?: "null"},")
        appendLine("    \"views\": ${views ?: "null"},")
        appendLine("    \"bookmarkRatePercent\": ${rate ?: "null"},")
        appendLine("    \"score\": ${row.score?.let(::formatTwoDecimals) ?: "null"},")
        appendLine("    \"tags\": [$tagsJson]")
        append("  }")
        if (index != rows.lastIndex) append(",")
        appendLine()
    }
    append("]")
}

private fun csvEscape(raw: String): String =
    if (raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${raw.replace("\"", "\"\"")}\"" else raw

private fun jsonString(raw: String): String = buildString {
    append('"')
    for (ch in raw) {
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch.code < 0x20) append("\\u${ch.code.toString(16).padStart(4, '0')}") else append(ch)
        }
    }
    append('"')
}

private fun formatTwoDecimals(value: Double): String {
    val scaled = kotlin.math.round(value * 100.0).toLong()
    val whole = scaled / 100
    val frac = kotlin.math.abs(scaled % 100)
    return "$whole.${frac.toString().padStart(2, '0')}"
}
