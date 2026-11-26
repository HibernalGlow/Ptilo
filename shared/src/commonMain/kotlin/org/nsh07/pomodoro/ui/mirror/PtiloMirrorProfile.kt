package org.nsh07.pomodoro.ui.mirror

import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorContentType

/**
 * 书架内容类型 → CMP 本地镜像界面的文案、排序与筛选维度配置，移植自 Shaft `LibraryProfile`。
 */
data class MirrorSortKeyGroup(
    val label: String,
    val sorts: List<BookmarkSort>
)

class PtiloMirrorProfile private constructor(
    val contentType: MirrorContentType,
    val publicShelfLabel: String,
    val privateShelfLabel: String,
    val searchHint: String,
    val emptyTitle: String,
    val emptyFilteredTitle: String,
    val unitLabel: String,
    val sorts: List<BookmarkSort>,
    val hasWorkFilters: Boolean,
    val yearSectionTitle: String,
    val tagHint: String
) {
    val isIllust: Boolean get() = contentType == MirrorContentType.ILLUST
    val isNovel: Boolean get() = contentType == MirrorContentType.NOVEL
    val isUser: Boolean get() = contentType == MirrorContentType.USER

    fun sortLabel(sort: BookmarkSort): String {
        if (isUser) {
            return when (sort) {
                BookmarkSort.BOOKMARK_NEWEST -> "最近关注"
                BookmarkSort.BOOKMARK_OLDEST -> "最早关注"
                BookmarkSort.CREATED_NEWEST -> "最近投稿"
                BookmarkSort.CREATED_OLDEST -> "最久未更"
                BookmarkSort.TITLE_ASC -> "昵称 A→Z"
                BookmarkSort.RANDOM -> "随机漫游"
                else -> "最近关注"
            }
        }
        return when (sort) {
            BookmarkSort.BOOKMARK_NEWEST -> "最近收藏"
            BookmarkSort.BOOKMARK_OLDEST -> "最早收藏"
            BookmarkSort.CREATED_NEWEST -> "最新发布"
            BookmarkSort.CREATED_OLDEST -> "最早发布"
            BookmarkSort.POPULAR_DESC -> "人气最高"
            BookmarkSort.POPULAR_ASC -> "人气最低"
            BookmarkSort.VIEWS_DESC -> "浏览最多"
            BookmarkSort.PAGES_DESC -> "页数最多"
            BookmarkSort.RATIO_TALLEST -> "最竖长"
            BookmarkSort.RATIO_WIDEST -> "最横宽"
            BookmarkSort.LENGTH_DESC -> "字数最多"
            BookmarkSort.LENGTH_ASC -> "字数最少"
            BookmarkSort.TITLE_ASC -> "标题 A→Z"
            BookmarkSort.RANDOM -> "随机漫游"
        }
    }

    fun sortDirectionLabel(sort: BookmarkSort): String = when (sort) {
        BookmarkSort.BOOKMARK_NEWEST, BookmarkSort.CREATED_NEWEST -> "从新到旧"
        BookmarkSort.BOOKMARK_OLDEST, BookmarkSort.CREATED_OLDEST -> "从旧到新"
        BookmarkSort.POPULAR_DESC, BookmarkSort.VIEWS_DESC, BookmarkSort.PAGES_DESC -> "从高到低"
        BookmarkSort.POPULAR_ASC -> "从低到高"
        BookmarkSort.RATIO_TALLEST -> "最竖长"
        BookmarkSort.RATIO_WIDEST -> "最横宽"
        BookmarkSort.LENGTH_DESC -> "从长到短"
        BookmarkSort.LENGTH_ASC -> "从短到长"
        BookmarkSort.TITLE_ASC, BookmarkSort.RANDOM -> sortLabel(sort)
    }

    val sortKeys: List<MirrorSortKeyGroup> by lazy {
        sorts.groupBy { sortKeyLabel(it) }.map { (label, group) -> MirrorSortKeyGroup(label, group) }
    }

    private fun sortKeyLabel(sort: BookmarkSort): String = when (sort) {
        BookmarkSort.BOOKMARK_NEWEST, BookmarkSort.BOOKMARK_OLDEST -> if (isUser) "关注顺序" else "收藏顺序"
        BookmarkSort.CREATED_NEWEST, BookmarkSort.CREATED_OLDEST -> if (isUser) "最近投稿" else "发布时间"
        BookmarkSort.POPULAR_DESC, BookmarkSort.POPULAR_ASC -> "人气"
        BookmarkSort.VIEWS_DESC -> "浏览量"
        BookmarkSort.PAGES_DESC -> "页数"
        BookmarkSort.RATIO_TALLEST, BookmarkSort.RATIO_WIDEST -> "宽高比"
        BookmarkSort.LENGTH_DESC, BookmarkSort.LENGTH_ASC -> "字数"
        BookmarkSort.TITLE_ASC -> if (isUser) "昵称" else "标题"
        BookmarkSort.RANDOM -> "随机"
    }

    companion object {
        private val WORK_SORTS_HEAD = listOf(
            BookmarkSort.BOOKMARK_NEWEST,
            BookmarkSort.BOOKMARK_OLDEST,
            BookmarkSort.CREATED_NEWEST,
            BookmarkSort.CREATED_OLDEST,
            BookmarkSort.POPULAR_DESC,
            BookmarkSort.POPULAR_ASC,
            BookmarkSort.VIEWS_DESC
        )

        private val ILLUST = PtiloMirrorProfile(
            contentType = MirrorContentType.ILLUST,
            publicShelfLabel = "公开收藏",
            privateShelfLabel = "悄悄收藏",
            searchHint = "搜索标题、画师、标签或作品/画师 ID...",
            emptyTitle = "本地镜像尚无插画收藏",
            emptyFilteredTitle = "没有符合筛选条件的收藏",
            unitLabel = "件",
            sorts = WORK_SORTS_HEAD + listOf(
                BookmarkSort.PAGES_DESC,
                BookmarkSort.RATIO_TALLEST,
                BookmarkSort.RATIO_WIDEST,
                BookmarkSort.TITLE_ASC,
                BookmarkSort.RANDOM
            ),
            hasWorkFilters = true,
            yearSectionTitle = "发布年份",
            tagHint = "点选包含标签，切换模式可排除标签"
        )

        private val NOVEL = PtiloMirrorProfile(
            contentType = MirrorContentType.NOVEL,
            publicShelfLabel = "公开收藏",
            privateShelfLabel = "悄悄收藏",
            searchHint = "搜索小说标题、作者、标签或 ID...",
            emptyTitle = "本地镜像尚无小说收藏",
            emptyFilteredTitle = "没有符合筛选条件的小说",
            unitLabel = "篇",
            sorts = WORK_SORTS_HEAD + listOf(
                BookmarkSort.LENGTH_DESC,
                BookmarkSort.LENGTH_ASC,
                BookmarkSort.TITLE_ASC,
                BookmarkSort.RANDOM
            ),
            hasWorkFilters = true,
            yearSectionTitle = "发布年份",
            tagHint = "点选包含标签，切换模式可排除标签"
        )

        private val USER = PtiloMirrorProfile(
            contentType = MirrorContentType.USER,
            publicShelfLabel = "公开关注",
            privateShelfLabel = "悄悄关注",
            searchHint = "搜索画师昵称、@账号、UID 或近期作品标签...",
            emptyTitle = "本地镜像尚无关注画师",
            emptyFilteredTitle = "没有符合条件的关注画师",
            unitLabel = "位",
            sorts = listOf(
                BookmarkSort.BOOKMARK_NEWEST,
                BookmarkSort.BOOKMARK_OLDEST,
                BookmarkSort.CREATED_NEWEST,
                BookmarkSort.CREATED_OLDEST,
                BookmarkSort.TITLE_ASC,
                BookmarkSort.RANDOM
            ),
            hasWorkFilters = false,
            yearSectionTitle = "最近投稿年份",
            tagHint = "基于关注画师近期预览作品的标签"
        )

        fun of(contentType: MirrorContentType): PtiloMirrorProfile = when (contentType) {
            MirrorContentType.ILLUST -> ILLUST
            MirrorContentType.NOVEL -> NOVEL
            MirrorContentType.USER -> USER
        }
    }
}

/** 计算给定公历年份的 [起, 止] epoch 毫秒区间（UTC 近似，与年份筛选闭区间兼容）。 */
fun mirrorYearEpochRange(year: Int): Pair<Long, Long> {
    fun daysFromCivil(y: Int, m: Int, d: Int): Long {
        val adjY = y.toLong() - if (m <= 2) 1L else 0L
        val era = (if (adjY >= 0L) adjY else adjY - 399L) / 400L
        val yoe = adjY - era * 400L
        val doy = (153L * (m.toLong() + if (m > 2) -3L else 9L) + 2L) / 5L + d.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146_097L + doe - 719_468L
    }
    val startMs = daysFromCivil(year, 1, 1) * 86_400_000L
    val endMs = daysFromCivil(year + 1, 1, 1) * 86_400_000L - 1L
    return startMs to endMs
}
