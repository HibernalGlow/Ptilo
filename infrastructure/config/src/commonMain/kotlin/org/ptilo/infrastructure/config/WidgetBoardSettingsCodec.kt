package org.ptilo.infrastructure.config

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetSpan

private val widgetBoardJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
    prettyPrint = true
}

private val widgetBoardsMapSerializer = MapSerializer(
    String.serializer(),
    WidgetBoardLayout.serializer()
)

private fun sanitizeWidgetBoards(decoded: Map<String, WidgetBoardLayout>): Map<String, WidgetBoardLayout> {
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

private fun decodeWidgetBoardsElement(raw: JsonElement): Map<String, WidgetBoardLayout>? {
    if (raw !is JsonObject) return null
    val decoded = runCatching {
        widgetBoardJson.decodeFromJsonElement(widgetBoardsMapSerializer, raw)
    }.getOrNull() ?: return null
    return sanitizeWidgetBoards(decoded)
}

internal fun readWidgetBoards(extensions: JsonObject): Map<String, WidgetBoardLayout> {
    val raw = extensions["widgetBoards"] ?: return emptyMap()
    return decodeWidgetBoardsElement(raw) ?: emptyMap()
}

internal fun JsonObjectBuilder.putWidgetBoards(boards: Map<String, WidgetBoardLayout>) {
    if (boards.isEmpty()) return
    put("widgetBoards", widgetBoardJson.encodeToJsonElement(widgetBoardsMapSerializer, boards))
}

/**
 * 独立的小组件面板布局 JSON 导出/恢复编解码器：
 * - 导出格式：`{ "format": "ptilo-widget-boards", "schemaVersion": 1, "widgetBoards": { ... } }`
 * - 导入兼容：
 *   1. 独立小组件布局 JSON（顶层含 `widgetBoards` 对象）
 *   2. 完整 Ptilo 设置 JSON（`ptiloExtensions.widgetBoards` 或历史 `ptiloDesktop.widgetBoards`）
 *   3. 裸 `Map<boardId, WidgetBoardLayout>` 对象（每个 value 含 `items` 数组）
 */
object WidgetBoardJsonCodec {
    const val FORMAT = "ptilo-widget-boards"
    const val SCHEMA_VERSION = 1

    fun exportToJson(boards: Map<String, WidgetBoardLayout>): String {
        val clean = sanitizeWidgetBoards(boards)
        val payload = buildJsonObject {
            put("format", FORMAT)
            put("schemaVersion", SCHEMA_VERSION)
            put("widgetBoards", widgetBoardJson.encodeToJsonElement(widgetBoardsMapSerializer, clean))
        }
        return widgetBoardJson.encodeToString(JsonObject.serializer(), payload)
    }

    /**
     * 解析成功返回清洗后的 `Map<String, WidgetBoardLayout>`；JSON 非法或不包含小组件布局段则返回 null。
     */
    fun importFromJson(rawJson: String): Map<String, WidgetBoardLayout>? {
        val root = runCatching { widgetBoardJson.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return null

        // 1. 独立小组件布局 JSON 或 PtiloSyncEnvelope 顶层 widgetBoards
        root["widgetBoards"]?.let { el ->
            return decodeWidgetBoardsElement(el)
        }

        // 2. 完整 Ptilo 设置 JSON（ptiloExtensions / ptiloDesktop）
        val ext = (root["ptiloExtensions"] as? JsonObject)
            ?: (root["ptiloDesktop"] as? JsonObject)
        if (ext != null) {
            val extBoards = ext["widgetBoards"] ?: return null
            return decodeWidgetBoardsElement(extBoards)
        }

        // 3. 裸 Map<boardId, WidgetBoardLayout>：要求非空且所有值均为包含 items 的 JsonObject
        if (root.isNotEmpty() && root.values.all { it is JsonObject && "items" in it }) {
            return decodeWidgetBoardsElement(root)
        }

        return null
    }
}
