package org.ptilo.infrastructure.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BookmarkSyncStateParserTest {
    private fun parse(body: String) = parseBookmarkSyncState(Json.parseToJsonElement(body).jsonObject)

    @Test
    fun onlyRegisteredTagsArePreserved() {
        val state = parse("""{"bookmark_detail":{"is_bookmarked":true,"restrict":"private","tags":[{"name":"existing","is_registered":true},{"name":"suggested","is_registered":false}]}}""")
        assertEquals("private", state.restrict)
        assertEquals(listOf("existing"), state.registeredTags)
        assertEquals(emptyList<String>(), parse("""{"bookmark_detail":{"is_bookmarked":true,"restrict":"public","tags":[]}}""").registeredTags)
    }

    @Test
    fun rejectsIncompleteOrUnbookmarkedSnapshots() {
        val inputs = listOf(
            "{}",
            """{"bookmark_detail":{"is_bookmarked":false,"restrict":"public","tags":[]}}""",
            """{"bookmark_detail":{"is_bookmarked":true,"tags":[]}}""",
            """{"bookmark_detail":{"is_bookmarked":true,"restrict":"public"}}""",
            """{"bookmark_detail":{"is_bookmarked":true,"restrict":"public","tags":[{"name":"missing status"}]}}"""
        )
        inputs.forEach { body -> assertThrows(Exception::class.java) { parse(body) } }
    }
}
