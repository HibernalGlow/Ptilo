package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PtiloDetailComboTagSearchTest {

    @Test
    fun toggleComboSearchTag_addsAndRemovesPreservingOrder() {
        var selected = emptyList<String>()
        selected = toggleComboSearchTag(selected, "オリジナル")
        selected = toggleComboSearchTag(selected, "星空")
        selected = toggleComboSearchTag(selected, "女の子")
        assertEquals(listOf("オリジナル", "星空", "女の子"), selected)

        selected = toggleComboSearchTag(selected, "星空")
        assertEquals(listOf("オリジナル", "女の子"), selected)
    }

    @Test
    fun toggleComboSearchTag_ignoresBlankTags() {
        val initial = listOf("オリジナル")
        assertEquals(initial, toggleComboSearchTag(initial, "   "))
    }

    @Test
    fun buildComboSearchTagQuery_joinsDistinctTrimmedTagsWithSpaces() {
        val query = buildComboSearchTagQuery(listOf(" オリジナル ", "星空", "オリジナル", "", "女の子"))
        assertEquals("オリジナル 星空 女の子", query)
    }
}
