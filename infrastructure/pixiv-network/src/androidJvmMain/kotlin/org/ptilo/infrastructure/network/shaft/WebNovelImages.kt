package org.ptilo.infrastructure.network.shaft

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Keys include the marker type so uploaded and referenced illustrations cannot collide. */
internal fun parseWebNovelImages(novel: JsonObject): Map<String, String> = buildMap {
    val uploaded = novel["images"] as? JsonObject
    uploaded?.forEach { (id, value) ->
        val urls = (value as? JsonObject)?.get("urls") as? JsonObject
        val url = urls?.firstHttpUrl("1200x1200", "original", "480mw", "240mw", "128x128")
        if (url != null) put("uploadedimage:$id", url)
    }
    val illustrations = novel["illusts"] as? JsonObject
    illustrations?.forEach { (id, value) ->
        val illust = (value as? JsonObject)?.get("illust") as? JsonObject
        val urls = illust?.get("images") as? JsonObject
        val url = urls?.firstHttpUrl("medium", "large", "original", "small", "url")
        if (url != null) put("pixivimage:$id", url)
    }
}

private fun JsonObject.firstHttpUrl(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
    val value = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
    value?.takeIf {
        (it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)) &&
            it.substringAfter("://").substringBefore('/').isNotBlank() &&
            it.none { ch -> ch.isWhitespace() || ch.isISOControl() || ch == '\\' }
    }
}
