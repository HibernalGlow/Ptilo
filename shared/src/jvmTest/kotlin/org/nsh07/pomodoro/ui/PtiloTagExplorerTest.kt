package org.nsh07.pomodoro.ui

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PtiloTagExplorerTest {
    @Test
    fun searchMatchesBothNamespacesWithoutMergingIdenticalNames() {
        val saved = ExplorerTag("Blue Night")
        val official = ExplorerTag("Blue Night", 9)
        val tags = listOf(saved, official, ExplorerTag("Blue Hour", 1))
        assertEquals(listOf(saved, official), filterExplorerTags(tags, "  #night BLUE  "))
        assertEquals(tags, filterExplorerTags(tags, "   "))
        assertNotEquals(saved.key, official.key)
        assertEquals(saved.key, ExplorerTag("blue night").key)
    }

    @Test
    fun indexGroupsMultilingualInitialsAndDigits() {
        assertEquals(listOf("B", "0–9", "かな", "汉字", "한글", "其他"),
            listOf("blue", "2026", "カナ", "春", "밤", "★").map(::explorerIndexKey))
    }

    @Test
    fun capturedWorkMetadataCanBeRestoredWithoutQueryingPixiv() {
        val captured = TagRepresentative(25L, "封面", "sample", true, TagRepresentative.Origin.SAVED_FROM)
        assertEquals(captured, Json.decodeFromString<TagRepresentative>(Json.encodeToString(captured)))
    }
}
