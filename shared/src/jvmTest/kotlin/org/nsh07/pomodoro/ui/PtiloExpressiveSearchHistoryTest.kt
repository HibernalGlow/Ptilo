package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloExpressiveSearchHistoryTest {

    @Test
    fun deduplicatesPinnedFromRecentAndPreservesOrder() {
        val entries = buildSearchHistoryEntries(
            pinnedSearches = listOf("フィリオプシス", "アークナイツ"),
            searchHistory = listOf("サン", "アークナイツ", "白面鸮"),
            query = ""
        )

        assertEquals(
            listOf("フィリオプシス", "アークナイツ", "サン", "白面鸮"),
            entries.map { it.term }
        )
        assertTrue(entries[0].pinned)
        assertTrue(entries[1].pinned)
        assertFalse(entries[2].pinned)
        assertFalse(entries[3].pinned)
    }

    @Test
    fun floatsMatchingEntriesToFrontWithinEachGroup() {
        val entries = buildSearchHistoryEntries(
            pinnedSearches = listOf("白面鸮", "アークナイツ"),
            searchHistory = listOf("风景", "アークナイツ 10000users入り", "サン"),
            query = "アーク"
        )

        assertEquals("アークナイツ", entries[0].term)
        assertTrue(entries[0].matchesQuery)
        assertEquals("白面鸮", entries[1].term)
        assertFalse(entries[1].matchesQuery)

        assertEquals("アークナイツ 10000users入り", entries[2].term)
        assertTrue(entries[2].matchesQuery)
        assertEquals("风景", entries[3].term)
        assertFalse(entries[3].matchesQuery)
    }

    @Test
    fun respectsMaxRecentCap() {
        val recent = (1..25).map { "tag-$it" }
        val entries = buildSearchHistoryEntries(
            pinnedSearches = emptyList(),
            searchHistory = recent,
            query = "",
            maxRecent = 10
        )

        assertEquals(10, entries.size)
        assertEquals("tag-1", entries.first().term)
        assertEquals("tag-10", entries.last().term)
    }

    @Test
    fun filtersScopedEntriesByVisibleProvidersAndAttachesBadgesForMultiSource() {
        val entries = buildScopedSearchHistoryEntries(
            pinnedByProvider = mapOf(
                org.ptilo.core.contracts.SourceIds.PIXIV to listOf("白面鸮"),
                "booru.danbooru" to listOf("ptilopsis"),
                "booru.yandere" to listOf("hidden_pin")
            ),
            historyByProvider = mapOf(
                org.ptilo.core.contracts.SourceIds.PIXIV to listOf("明日方舟"),
                "booru.danbooru" to listOf("arknights"),
                "booru.yandere" to listOf("hidden_term")
            ),
            visibleProviderIds = setOf(org.ptilo.core.contracts.SourceIds.PIXIV, "booru.danbooru"),
            providerLabels = mapOf(
                org.ptilo.core.contracts.SourceIds.PIXIV to "Pixiv",
                "booru.danbooru" to "Danbooru",
                "booru.yandere" to "Yande.re"
            ),
            query = ""
        )

        assertEquals(listOf("白面鸮", "ptilopsis", "明日方舟", "arknights"), entries.map { it.term })
        assertEquals(listOf("Pixiv", "Danbooru", "Pixiv", "Danbooru"), entries.map { it.providerLabel })
    }
}
