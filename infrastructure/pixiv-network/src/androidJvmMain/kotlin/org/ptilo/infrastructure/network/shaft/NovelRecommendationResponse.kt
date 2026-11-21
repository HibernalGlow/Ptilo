package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.ptilo.core.domain.NovelRecommendations
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivNovel

/** The Shaft recommendation response includes a second, independent list on its first page. */
internal fun parseNovelRecommendations(
    response: JsonObject,
    firstPage: Boolean,
    parseNovel: (JsonObject) -> PixivNovel
): NovelRecommendations {
    fun novels(key: String) = (response[key] as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonObject)?.let(parseNovel) }
    val next = (response["next_url"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    return NovelRecommendations(
        PagedItems(novels("novels"), next),
        if (firstPage) novels("ranking_novels") else emptyList()
    )
}
