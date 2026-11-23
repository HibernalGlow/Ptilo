package org.nsh07.pomodoro.ui.recall.sources

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.ptilo.core.domain.*

internal fun ShaftSearchFilterV3.toRecallParameters(): JsonObject = buildJsonObject {
    fun putValue(key: String, value: Any?) { if (value != null) put(key, JsonPrimitive(value.toString())) }
    putValue("sort", sort)
    putValue("target", searchTarget.name)
    putValue("min", bookmarkRange?.min)
    putValue("max", bookmarkRange?.max)
    putValue("users", keywordUsersBucket.name)
    putValue("tool", tool)
    putValue("genre", genre)
    putValue("lang", lang)
    putValue("duration", durationBucket?.name)
    putValue("start", startDate)
    putValue("end", endDate)
    putValue("ai", aiMode.name)
    putValue("r18", r18Mode.name)
    putValue("filterBookmarks", bookmarkFilter)
    putValue("includePotentialViolation", includePotentialViolationWorks)
    putValue("ratio", ratioPattern?.name)
    putValue("resolution", resolutionBucket?.name)
    putValue("illustType", contentType.name)
}

private fun JsonObject.value(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull
private inline fun <reified T : Enum<T>> JsonObject.enum(key: String): T? = enumValues<T>().firstOrNull { it.name == value(key) }

internal fun JsonObject.toRecallSearchFilter(): ShaftSearchFilterV3 {
    val min = value("min")?.toIntOrNull()
    val max = value("max")?.toIntOrNull()
    return ShaftSearchFilterV3(
        sort = value("sort") ?: ShaftSortType.POPULAR_DESC,
        searchTarget = enum<ShaftSearchTarget>("target") ?: ShaftSearchTarget.PartialMatchForTags,
        bookmarkRange = if (min == null && max == null) null else BookmarkRangeSpec(min, max),
        keywordUsersBucket = enum<KeywordUsersBucket>("users") ?: KeywordUsersBucket.None,
        tool = value("tool"), genre = value("genre")?.toIntOrNull(), lang = value("lang"),
        durationBucket = enum<DurationBucket>("duration"), startDate = value("start"), endDate = value("end"),
        aiMode = enum<ShaftAiMode>("ai") ?: ShaftAiMode.All,
        r18Mode = enum<ShaftR18Mode>("r18") ?: ShaftR18Mode.All,
        bookmarkFilter = value("filterBookmarks") == "true",
        includePotentialViolationWorks = value("includePotentialViolation") != "false",
        ratioPattern = enum<RatioPattern>("ratio"), resolutionBucket = enum<ResolutionBucket>("resolution"),
        contentType = enum<IllustContentType>("illustType") ?: IllustContentType.IllustAndMangaAndUgoira
    )
}
