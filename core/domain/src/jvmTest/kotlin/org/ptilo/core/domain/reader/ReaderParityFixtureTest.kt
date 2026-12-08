package org.ptilo.core.domain.reader

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Shared with venire_novel_core's Rust tests so both readers keep identical behaviour. */
class ReaderParityFixtureTest {
    private fun fixture(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "migration/contracts/novel_reader/parity_cases.json")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        fail("parity_cases.json not found above ${File("").absolutePath}")
    }

    @Test
    fun sharedParityFixtureMatchesRustCore() = runBlocking {
        val root = Json.parseToJsonElement(fixture().readText()).jsonObject
        val cases = root.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.isNotEmpty())
        for (case in cases) {
            val name = case.str("name")
            val document = ReaderParser.parse(case.str("source"), local = case.bool("local"))
            when (val kind = case.str("kind")) {
                "document" -> {
                    val want = case.getValue("expected_outline").jsonArray.map { it.jsonPrimitive.content }
                    assertEquals(want, document.outline.map { it.title }, "$name: outline")
                    assertEquals(case.getValue("expected_pages").jsonPrimitive.int, document.pageStarts.size, "$name: pages")
                }
                "search", "search_error" -> {
                    val result = ReaderSearch.find(document, case.str("query"), regex = case.bool("regex"), matchCase = case.bool("match_case"))
                    if (kind == "search") {
                        assertNull(result.error, "$name: ${result.error}")
                        assertEquals(case.getValue("expected_hits").jsonPrimitive.int, result.hits.size, "$name: hits")
                    } else {
                        assertNotNull(result.error, "$name: expected error")
                    }
                }
                else -> fail("$name: unknown kind $kind")
            }
        }
    }

    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.bool(key: String) = getValue(key).jsonPrimitive.boolean
}
