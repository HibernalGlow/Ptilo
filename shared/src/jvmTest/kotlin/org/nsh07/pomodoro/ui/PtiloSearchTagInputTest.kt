package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PtiloSearchTagInputTest {

    @Test
    fun everySpaceSeparatedWordIsATagIncludingTheLastOne() {
        assertEquals(emptyList(), chipsFromSearchQuery(""))
        assertEquals(listOf("风景"), chipsFromSearchQuery("风景"))
        assertEquals(listOf("初音ミク"), chipsFromSearchQuery("初音ミク "))
        assertEquals(listOf("初音ミク", "镜音リン", "VOCALOID"), chipsFromSearchQuery("初音ミク 镜音リン VOCALOID"))
    }

    @Test
    fun repeatedSpacesDoNotProduceEmptyTags() {
        assertEquals(listOf("a", "b"), chipsFromSearchQuery("  a   b  "))
    }

    @Test
    fun typingWithoutSpaceOnlyUpdatesTheDraft() {
        val state = SearchTagInputState(listOf("a"), "b")
        assertEquals(SearchTagInputState(listOf("a"), "bc"), commitSearchTagDraft(state, "bc"))
    }

    @Test
    fun typingASpaceCommitsEveryWordIncludingTheLastOne() {
        val state = SearchTagInputState(emptyList(), "a b")
        val next = commitSearchTagDraft(state, "a b ")
        assertEquals(SearchTagInputState(listOf("a", "b"), ""), next)
        assertEquals("a b", buildSearchTagQuery(next.chips, next.draft))
    }

    @Test
    fun pastedMultiWordInputBecomesTagsAtOnce() {
        val next = commitSearchTagDraft(SearchTagInputState(emptyList(), ""), "a  b c")
        assertEquals(SearchTagInputState(listOf("a", "b", "c"), ""), next)
    }

    @Test
    fun duplicateTagsAreCommittedOnlyOnce() {
        val state = SearchTagInputState(listOf("a", "b"), "c")
        val next = commitSearchTagDraft(state, "b c ")
        assertEquals(listOf("a", "b", "c"), next.chips)
        assertEquals("", next.draft)
    }

    @Test
    fun submittingAutomaticallyTurnsTheLastWordIntoATag() {
        assertEquals(listOf("a", "b"), commitDraftIntoChips(listOf("a"), "b"))
        assertEquals(listOf("a", "b"), commitDraftIntoChips(listOf("a", "b"), " b "))
        assertEquals(listOf("a"), commitDraftIntoChips(listOf("a"), "   "))
        assertEquals(listOf("a"), commitDraftIntoChips(listOf("a"), "a"))
    }

    @Test
    fun removingATagKeepsOtherTagsAndTheDraft() {
        val state = SearchTagInputState(listOf("a", "b"), "c")
        val next = removeSearchTagChip(state, "a")
        assertEquals(listOf("b"), next.chips)
        assertEquals("c", next.draft)
        assertEquals("b c", buildSearchTagQuery(next.chips, next.draft))
    }

    @Test
    fun removingTheOnlyTagCollapsesTheQuery() {
        val next = removeSearchTagChip(SearchTagInputState(listOf("a"), ""), "a")
        assertEquals(SearchTagInputState(emptyList(), ""), next)
        assertEquals("", buildSearchTagQuery(next.chips, next.draft))
    }

    @Test
    fun buildAndSplitRoundTrip() {
        listOf("", "a", "a ", "a b", "a b ", "a  b").forEach { query ->
            val chips = chipsFromSearchQuery(query)
            assertEquals(chips, chipsFromSearchQuery(buildSearchTagQuery(chips, "")), query)
        }
    }
}
