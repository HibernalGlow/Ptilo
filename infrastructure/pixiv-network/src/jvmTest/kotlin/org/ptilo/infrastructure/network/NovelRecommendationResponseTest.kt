package org.ptilo.infrastructure.network

import org.ptilo.infrastructure.network.shaft.*

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.ptilo.core.domain.PixivNovel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NovelRecommendationResponseTest {
    @Test
    fun firstPageSeparatesRankingFromRecommendations() {
        val response = Json.parseToJsonElement(
            """{
                "novels": [{"id": 11}, {"id": 12}],
                "ranking_novels": [{"id": 21}, {"id": 22}],
                "next_url": "https://app-api.pixiv.net/v1/novel/recommended?offset=2"
            }"""
        ).jsonObject

        val first = parseNovelRecommendations(response, firstPage = true, ::novel)
        assertEquals(listOf(11L, 12L), first.page.items.map { it.id })
        assertEquals(listOf(21L, 22L), first.rankingPreview.map { it.id })
        assertEquals("https://app-api.pixiv.net/v1/novel/recommended?offset=2", first.page.nextCursor)

        val append = parseNovelRecommendations(response, firstPage = false, ::novel)
        assertEquals(first.page, append.page)
        assertTrue(append.rankingPreview.isEmpty())
    }

    @Test
    fun optionalRankingAndNullCursorAreAccepted() {
        val response = Json.parseToJsonElement("""{"novels": [{"id": 11}], "next_url": null}""").jsonObject
        val first = parseNovelRecommendations(response, firstPage = true, ::novel)
        assertEquals(listOf(11L), first.page.items.map { it.id })
        assertTrue(first.rankingPreview.isEmpty())
        assertNull(first.page.nextCursor)
    }

    private fun novel(json: JsonObject): PixivNovel = PixivNovel(id = json.getValue("id").jsonPrimitive.long)
}
