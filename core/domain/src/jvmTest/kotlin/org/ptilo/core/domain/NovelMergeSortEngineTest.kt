package org.ptilo.core.domain

import org.ptilo.core.contracts.NovelMergeSortMode
import kotlin.test.Test
import kotlin.test.assertEquals

class NovelMergeSortEngineTest {

    @Test
    fun smartAutoOrdersPrologueChaptersEpilogueAndExtraWithinSeriesAndGroupsCrossSeries() {
        val items = listOf(
            NovelMergeCandidate(novelId = 104, title = "番外：雨夜茶会", authorName = "A", seriesId = 10, seriesTitle = "星夜物语"),
            NovelMergeCandidate(novelId = 103, title = "第十二章 拂晓", authorName = "A", seriesId = 10, seriesTitle = "星夜物语"),
            NovelMergeCandidate(novelId = 102, title = "第2章 启程", authorName = "A", seriesId = 10, seriesTitle = "星夜物语"),
            NovelMergeCandidate(novelId = 101, title = "序章 梦境", authorName = "A", seriesId = 10, seriesTitle = "星夜物语"),
            NovelMergeCandidate(novelId = 105, title = "终章 归途", authorName = "A", seriesId = 10, seriesTitle = "星夜物语"),
            NovelMergeCandidate(novelId = 202, title = "Ch.10 尾声前夜", authorName = "B", seriesId = 20, seriesTitle = "白塔日志"),
            NovelMergeCandidate(novelId = 201, title = "Ch.2 初次巡检", authorName = "B", seriesId = 20, seriesTitle = "白塔日志"),
            NovelMergeCandidate(novelId = 301, title = "独立短篇（下）", authorName = "C", seriesId = null, seriesTitle = null),
            NovelMergeCandidate(novelId = 300, title = "独立短篇（上）", authorName = "C", seriesId = null, seriesTitle = null)
        )

        val sorted = NovelMergeSortEngine.sort(items, NovelMergeSortMode.SMART_AUTO)
        assertEquals(
            listOf(101L, 102L, 103L, 105L, 104L, 201L, 202L, 300L, 301L),
            sorted.map { it.novelId }
        )
    }

    @Test
    fun customOrderPreservesUserManualSequenceAndAppendsUnlistedItems() {
        val items = listOf(
            NovelMergeCandidate(novelId = 1, title = "A"),
            NovelMergeCandidate(novelId = 2, title = "B"),
            NovelMergeCandidate(novelId = 3, title = "C"),
            NovelMergeCandidate(novelId = 4, title = "D")
        )
        val sorted = NovelMergeSortEngine.sort(
            items = items,
            mode = NovelMergeSortMode.CUSTOM,
            customOrderIds = listOf(3L, 1L, 4L)
        )
        assertEquals(listOf(3L, 1L, 4L, 2L), sorted.map { it.novelId })
    }

    @Test
    fun naturalTitleAndAuthorGroupingAndWordCountModesWork() {
        val items = listOf(
            NovelMergeCandidate(novelId = 1, title = "Episode 10", authorName = "Zed", textLength = 1200, totalBookmarks = 50),
            NovelMergeCandidate(novelId = 2, title = "Episode 2", authorName = "Amy", textLength = 5000, totalBookmarks = 300),
            NovelMergeCandidate(novelId = 3, title = "Episode 1", authorName = "Amy", textLength = 3000, totalBookmarks = 120)
        )

        assertEquals(
            listOf(3L, 2L, 1L),
            NovelMergeSortEngine.sort(items, NovelMergeSortMode.TITLE_NATURAL_ASC).map { it.novelId }
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            NovelMergeSortEngine.sort(items, NovelMergeSortMode.BOOKMARKS_DESC).map { it.novelId }
        )
        assertEquals(
            listOf(1L, 3L, 2L),
            NovelMergeSortEngine.sort(items, NovelMergeSortMode.WORD_COUNT_ASC).map { it.novelId }
        )
        assertEquals(
            listOf(3L, 2L, 1L),
            NovelMergeSortEngine.sort(items, NovelMergeSortMode.AUTHOR_GROUP_THEN_SERIES).map { it.novelId }
        )
    }

    @Test
    fun suggestsSensibleTitleAndAuthorSummaryForCrossSeriesAnthology() {
        val items = listOf(
            NovelMergeCandidate(novelId = 1, title = "甲", authorName = "作者甲", seriesId = 1, seriesTitle = "系列一"),
            NovelMergeCandidate(novelId = 2, title = "乙", authorName = "作者乙", seriesId = 2, seriesTitle = "系列二")
        )
        assertEquals("跨系列小说合集（2系列 · 2篇）", NovelMergeSortEngine.suggestBookTitle(items))
        assertEquals("作者甲、作者乙", NovelMergeSortEngine.summarizeAuthors(items))
    }
}
