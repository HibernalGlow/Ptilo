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
    fun overlappingMuteTakesPrecedenceWithoutChangingTheBookmarkCategory() {
        val saved = ExplorerTag("Blue Night")
        val muted = saved.copy(isMuted = true)
        val official = ExplorerTag("Blue Night", 9)

        assertEquals(TagHighlightKind.FAVORITE, saved.highlight)
        assertEquals(TagHighlightKind.BLOCKED, muted.highlight)
        assertEquals(TagHighlightKind.NORMAL, official.highlight)
        assertEquals(saved.key, muted.key)
        assertNotEquals(official.key, muted.key)
    }

    @Test
    fun originalTagsUseTheSamePreferencePrecedenceInDetailsAndCards() {
        val favorite = setOf("sky", "moon")
        val muted = setOf("moon")
        val originals = listOf("Street", "Sky", "Moon")
        val highlights = originals.associateWith { tagHighlightKind(normalizeTagKey(it), muted, favorite) }

        assertEquals(mapOf("Street" to TagHighlightKind.NORMAL, "Sky" to TagHighlightKind.FAVORITE,
            "Moon" to TagHighlightKind.BLOCKED), highlights)
        assertEquals(highlights, classifyAndSortCardTags(originals, muted, favorite).associate { it.name to it.kind })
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
