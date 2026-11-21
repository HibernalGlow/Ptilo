package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal data class ParsedWebNovel(
    val text: String,
    val title: String? = null,
    val coverUrl: String? = null,
    val prevNovelId: Long? = null,
    val nextNovelId: Long? = null,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val images: Map<String, String> = emptyMap()
)

/**
 * 解析 Pixiv `/webview/v2/novel?id=...` 返回的 HTML 中内嵌的 `Object.defineProperty(window, 'pixiv', ...)` 对象。
 * 对齐原版 Shaft 的 `WebNovelParser.parsePixivObject`，并采用括号配对扫描避免正文内出现 `});` 时误截断。
 */
internal object WebNovelHtmlParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val markers = listOf(
        "Object.defineProperty(window, 'pixiv'",
        "Object.defineProperty(window, \"pixiv\""
    )

    fun parse(html: String): ParsedWebNovel? {
        val rawObject = extractPixivObjectJson(html) ?: return null
        val cleaned = stripTrailingCommas(rawObject)
        val root = runCatching { json.parseToJsonElement(cleaned).jsonObject }.getOrNull() ?: return null
        val novelObj = root["novel"]?.asJsonObjectOrNull() ?: root
        val text = novelObj["text"]?.jsonPrimitive?.content ?: return null
        val nav = novelObj["seriesNavigation"]?.asJsonObjectOrNull()
        return ParsedWebNovel(
            text = text,
            title = novelObj["title"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" },
            coverUrl = novelObj["coverUrl"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" },
            prevNovelId = nav?.get("prevNovel")?.asJsonObjectOrNull()?.get("id")?.asFlexibleLongOrNull(),
            nextNovelId = nav?.get("nextNovel")?.asJsonObjectOrNull()?.get("id")?.asFlexibleLongOrNull(),
            seriesId = novelObj["seriesId"]?.asFlexibleLongOrNull(),
            seriesTitle = novelObj["seriesTitle"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" },
            images = parseWebNovelImages(novelObj)
        )
    }

    internal fun extractPixivObjectJson(html: String): String? {
        val markerIdx = markers.firstNotNullOfOrNull { marker ->
            html.indexOf(marker).takeIf { it >= 0 }
        } ?: return null
        val valueIdx = html.indexOf("value:", markerIdx).takeIf { it >= 0 } ?: return null
        val openBrace = html.indexOf('{', valueIdx).takeIf { it >= 0 } ?: return null
        var depth = 0
        var inString = false
        var escaped = false
        var quoteChar = '"'
        for (i in openBrace until html.length) {
            val ch = html[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == quoteChar) {
                    inString = false
                }
            } else {
                when (ch) {
                    '"', '\'' -> {
                        inString = true
                        quoteChar = ch
                    }
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return html.substring(openBrace, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun stripTrailingCommas(input: String): String {
        val out = StringBuilder(input.length)
        var inString = false
        var escaped = false
        var quoteChar = '"'
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (inString) {
                out.append(ch)
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == quoteChar) {
                    inString = false
                }
                i++
                continue
            }
            if (ch == '"' || ch == '\'') {
                inString = true
                quoteChar = ch
                out.append(ch)
                i++
                continue
            }
            if (ch == ',') {
                var j = i + 1
                while (j < input.length && input[j].isWhitespace()) j++
                if (j < input.length && (input[j] == '}' || input[j] == ']')) {
                    i++
                    continue
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }

    private fun JsonElement.asJsonObjectOrNull(): JsonObject? = this as? JsonObject

    private fun JsonElement.asFlexibleLongOrNull(): Long? {
        val primitive = runCatching { jsonPrimitive }.getOrNull() ?: return null
        return primitive.longOrNull ?: primitive.content.toLongOrNull()
    }
}
