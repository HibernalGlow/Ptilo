package org.ptilo.infrastructure.config

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetSpan

private val widgetBoardJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

private val widgetBoardsMapSerializer = MapSerializer(
    String.serializer(),
    WidgetBoardLayout.serializer()
)

internal fun readWidgetBoards(extensions: JsonObject): Map<String, WidgetBoardLayout> {
    val raw = extensions["widgetBoards"] ?: return emptyMap()
    val decoded = runCatching {
        widgetBoardJson.decodeFromJsonElement(widgetBoardsMapSerializer, raw)
    }.getOrNull() ?: return emptyMap()

    return decoded.mapNotNull { (boardId, layout) ->
        val cleanBoardId = boardId.trim()
        if (cleanBoardId.isEmpty()) return@mapNotNull null
        val seen = HashSet<String>()
        val cleanItems = layout.items.mapNotNull { item ->
            val cleanId = item.id.trim()
            if (cleanId.isEmpty() || !seen.add(cleanId)) return@mapNotNull null
            item.copy(
                id = cleanId,
                cols = item.cols.coerceIn(WidgetSpan.MIN_COLS, WidgetSpan.MAX_COLS),
                rows = item.rows.coerceIn(WidgetSpan.MIN_ROWS, WidgetSpan.MAX_ROWS)
            )
        }
        cleanBoardId to WidgetBoardLayout(cleanItems)
    }.toMap()
}

internal fun JsonObjectBuilder.putWidgetBoards(boards: Map<String, WidgetBoardLayout>) {
    if (boards.isEmpty()) return
    put("widgetBoards", widgetBoardJson.encodeToJsonElement(widgetBoardsMapSerializer, boards))
}
