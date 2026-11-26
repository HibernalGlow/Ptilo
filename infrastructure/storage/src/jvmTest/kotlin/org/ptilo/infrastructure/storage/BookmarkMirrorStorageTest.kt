package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.ptilo.core.application.mirror.BookmarkMirrorMapper
import org.ptilo.core.domain.mirror.AgeFilter
import org.ptilo.core.domain.mirror.AiFilter
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorNovelPayload
import org.ptilo.core.domain.mirror.MirrorOrientation
import org.ptilo.core.domain.mirror.MirrorRestrict
import org.ptilo.core.domain.mirror.MirrorTagPayload
import org.ptilo.core.domain.mirror.MirrorUserPreviewPayload
import org.ptilo.core.domain.mirror.MirrorUserPreviewWork
import org.ptilo.core.domain.mirror.PageFilter
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookmarkMirrorStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `illust mirror supports reverse sort, multi-tag AND OR exclude, orientation, and facets`() = runBlocking {
        JvmPtiloStorageProvider(tempFolder.newFolder()).use { storage ->
            val repo = storage.bookmarkMirrorRepository
            val shelf = BookmarkShelf(1001L, MirrorContentType.ILLUST, MirrorRestrict.PUBLIC)

            val illusts = listOf(
                MirrorIllustPayload(
                    id = 101L,
                    title = "白面鸮 抚云间",
                    type = "illust",
                    authorId = 5001L,
                    authorName = "画师甲",
                    width = 1920,
                    height = 1080,
                    pageCount = 1,
                    totalBookmarks = 5200,
                    totalViews = 30000,
                    aiType = 1,
                    xRestrict = 0,
                    createDate = "2026-05-01T12:00:00+09:00",
                    tags = listOf(
                        MirrorTagPayload("オリジナル", "原创"),
                        MirrorTagPayload("女の子", "女孩子")
                    )
                ),
                MirrorIllustPayload(
                    id = 102L,
                    title = "漫画合集",
                    type = "manga",
                    authorId = 5002L,
                    authorName = "画师乙",
                    width = 1000,
                    height = 1600,
                    pageCount = 12,
                    totalBookmarks = 800,
                    totalViews = 9000,
                    aiType = 2,
                    xRestrict = 1,
                    createDate = "2024-11-20T08:00:00+09:00",
                    tags = listOf(
                        MirrorTagPayload("漫画", "漫画"),
                        MirrorTagPayload("女の子", "女孩子")
                    )
                )
            )

            val built = illusts.mapIndexed { idx, payload ->
                BookmarkMirrorMapper.fromIllust(shelf, payload, bookmarkSeq = -idx.toLong(), generation = 1, now = 1_700_000_000_000L)
            }
            repo.writePage(built.map { it.row }, built.flatMap { it.tags })

            // 倒序排列（最早收藏在前）
            val oldestFirst = repo.queryRows(
                BookmarkFilter(shelfKey = shelf.key, sort = BookmarkSort.BOOKMARK_OLDEST),
                limit = 20,
                offset = 0
            )
            assertEquals(listOf(102L, 101L), oldestFirst.map { it.targetId })

            // 译名关键词搜索 + 排除 AI + 横图 + 单页 + 全年龄
            val filtered = repo.queryRows(
                BookmarkFilter(
                    shelfKey = shelf.key,
                    keyword = "原创",
                    ai = AiFilter.EXCLUDE_AI,
                    age = AgeFilter.ALL_AGES,
                    pages = PageFilter.SINGLE_PAGE,
                    orientations = listOf(MirrorOrientation.LANDSCAPE)
                ),
                limit = 20,
                offset = 0
            )
            assertEquals(listOf(101L), filtered.map { it.targetId })

            // 标签 AND + 排除标签
            val tagExclude = repo.queryRows(
                BookmarkFilter(
                    shelfKey = shelf.key,
                    tagNames = listOf("女の子"),
                    excludedTagNames = listOf("漫画")
                ),
                limit = 20,
                offset = 0
            )
            assertEquals(listOf(101L), tagExclude.map { it.targetId })

            // 标签云与年份云
            val tagFacets = repo.queryTagFacets(BookmarkFilter(shelfKey = shelf.key), limit = 10)
            assertEquals("女の子", tagFacets.first().tagName)
            assertEquals(2, tagFacets.first().hitCount)

            val yearFacets = repo.queryYearFacets(shelf.key)
            assertEquals(listOf(2026, 2024), yearFacets.map { it.year })
        }
    }

    @Test
    fun `novel and following mirrors support length sort and work-tag search`() = runBlocking {
        JvmPtiloStorageProvider(tempFolder.newFolder()).use { storage ->
            val repo = storage.bookmarkMirrorRepository

            // 小说收藏镜像
            val novelShelf = BookmarkShelf(1001L, MirrorContentType.NOVEL, MirrorRestrict.PRIVATE)
            val novelRows = listOf(
                BookmarkMirrorMapper.fromNovel(
                    novelShelf,
                    MirrorNovelPayload(id = 201L, title = "短篇", textLength = 2500, totalBookmarks = 120, tags = listOf(MirrorTagPayload("SF"))),
                    bookmarkSeq = 0L,
                    generation = 1,
                    now = 1L
                ),
                BookmarkMirrorMapper.fromNovel(
                    novelShelf,
                    MirrorNovelPayload(id = 202L, title = "长篇史诗", textLength = 48000, totalBookmarks = 900, tags = listOf(MirrorTagPayload("SF"))),
                    bookmarkSeq = -1L,
                    generation = 1,
                    now = 1L
                )
            )
            repo.writePage(novelRows.map { it.row }, novelRows.flatMap { it.tags })

            val longestFirst = repo.queryRows(
                BookmarkFilter(shelfKey = novelShelf.key, sort = BookmarkSort.LENGTH_DESC, minTextLength = 10000),
                limit = 10,
                offset = 0
            )
            assertEquals(listOf(202L), longestFirst.map { it.targetId })

            // 关注画师本地镜像：按名字、@账号与近期作品标签搜索
            val userShelf = BookmarkShelf(1001L, MirrorContentType.USER, MirrorRestrict.PUBLIC)
            val userRow = BookmarkMirrorMapper.fromUserPreview(
                userShelf,
                MirrorUserPreviewPayload(
                    userId = 9001L,
                    name = "夜空画师",
                    account = "nightsky_art",
                    previewWorks = listOf(
                        MirrorUserPreviewWork(
                            id = 7001L,
                            title = "星空",
                            createDate = "2026-08-15T10:00:00+09:00",
                            tags = listOf(MirrorTagPayload("星空", "星空"), MirrorTagPayload("風景", "风景"))
                        )
                    )
                ),
                bookmarkSeq = 0L,
                generation = 1,
                now = 1L
            )
            repo.writePage(listOf(userRow.row), userRow.tags)

            val byAccount = repo.queryRows(BookmarkFilter(shelfKey = userShelf.key, keyword = "nightsky_art"), 10, 0)
            assertEquals(listOf(9001L), byAccount.map { it.targetId })

            val byWorkTag = repo.queryRows(BookmarkFilter(shelfKey = userShelf.key, keyword = "风景"), 10, 0)
            assertEquals(listOf(9001L), byWorkTag.map { it.targetId })

            val byTagFacet = repo.queryRows(BookmarkFilter(shelfKey = userShelf.key, tagNames = listOf("風景")), 10, 0)
            assertTrue(byTagFacet.size == 1 && byTagFacet.first().targetId == 9001L)
        }
    }
}
