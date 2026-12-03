package org.ptilo.core.domain

import org.ptilo.core.contracts.NovelMergeSortMode
import org.ptilo.core.contracts.NovelSummaryDto

/**
 * 参与合并与排序的小说轻量描述符，可由 [PixivNovel]、[NovelSummaryDto] 或已下载任务构造。
 */
data class NovelMergeCandidate(
    val novelId: Long,
    val title: String,
    val authorId: Long = 0L,
    val authorName: String = "",
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val textLength: Int = 0,
    val totalBookmarks: Int = 0,
    val createDate: String = "",
    val tags: List<String> = emptyList(),
    val seriesOrderHint: Int? = null
)

fun PixivNovel.toMergeCandidate(seriesOrderHint: Int? = null): NovelMergeCandidate = NovelMergeCandidate(
    novelId = id,
    title = title,
    authorId = user.id,
    authorName = user.name,
    seriesId = seriesId,
    seriesTitle = seriesTitle,
    textLength = textLength,
    totalBookmarks = totalBookmarks,
    tags = tags.map { it.name },
    seriesOrderHint = seriesOrderHint
)

fun NovelSummaryDto.toMergeCandidate(seriesOrderHint: Int? = null): NovelMergeCandidate = NovelMergeCandidate(
    novelId = id,
    title = title,
    authorId = authorId,
    authorName = authorName,
    seriesId = seriesId,
    seriesTitle = seriesTitle,
    textLength = textLength,
    totalBookmarks = totalBookmarks,
    tags = tags,
    seriesOrderHint = seriesOrderHint
)

/**
 * 从小说标题中抽取的语义章节序号：
 * - [tier]: -1 = 序章/楔子/引子, 0 = 正文, 1 = 终章/尾声, 2 = 番外/后记/特典/IF
 * - [majorNumber]: 主序号（章/话/卷/Ch./Ep./Part/括号数字/罗马数字/上中下）
 * - [minorNumber]: 次序号（例如 "1-2" / "第3章(下)" / "2.5"）
 */
data class ChapterOrderKey(
    val tier: Int,
    val majorNumber: Double?,
    val minorNumber: Int = 0
) : Comparable<ChapterOrderKey> {
    override fun compareTo(other: ChapterOrderKey): Int {
        if (tier != other.tier) return tier.compareTo(other.tier)
        return when {
            majorNumber != null && other.majorNumber != null -> {
                val cmp = majorNumber.compareTo(other.majorNumber)
                if (cmp != 0) cmp else minorNumber.compareTo(other.minorNumber)
            }
            majorNumber != null -> -1
            other.majorNumber != null -> 1
            else -> minorNumber.compareTo(other.minorNumber)
        }
    }
}

/**
 * 跨系列小说合并的智能排序与自定义排序引擎。
 */
object NovelMergeSortEngine {

    private val prologueRegex = Regex(
        """(?i)(^|[\s【\[（(「『\-_·])(序章|序幕|序言|前言|楔子|引子|プロローグ|prologue|intro)($|[\s】\]）)」』\-_·:：])"""
    )
    private val epilogueRegex = Regex(
        """(?i)(^|[\s【\[（(「『\-_·])(终章|終章|尾声|尾聲|完结篇|完結編|エピローグ|epilogue)($|[\s】\]）)」』\-_·:：])"""
    )
    private val extraRegex = Regex(
        """(?i)(^|[\s【\[（(「『\-_·])(番外|外传|外傳|后记|後記|特典|闲话|閑話|幕间|幕間|if线|if線|extra|omake|bonus|sp)($|[\s】\]）)」』\-_·:：\d])"""
    )
    private val chineseChapterRegex = Regex(
        """第\s*([零〇一二两兩三四五六七八九十百千万萬\d]+(?:\.\d+)?)\s*[章話话回节節卷集篇部幕]"""
    )
    private val englishChapterRegex = Regex(
        """(?i)\b(?:ch(?:apter)?|ep(?:isode)?|part|vol(?:ume)?|act|stage|scene)\s*[.#:\-]?\s*(\d+(?:\.\d+)?)"""
    )
    private val bracketNumberRegex = Regex(
        """(?:^|[\s\-_·])(?:[#＃]|[\[【(（])(\d+(?:\.\d+)?)(?:[\]】)）]|(?=$|[\s\-_·]))"""
    )
    private val trailingOrLeadingNumberRegex = Regex(
        """(?:^(\d+(?:\.\d+)?)(?:[\s.\-_:：、]|$)|(?:[\s.\-_:：、])(\d+(?:\.\d+)?)$)"""
    )
    private val partSubOrderRegex = Regex(
        """(?i)(上篇|上卷|上册|上集|上\b|前篇|前編|前编|前\b|中篇|中卷|中册|中集|中\b|下篇|下卷|下册|下集|下\b|后篇|後編|后编|後篇|完结|完結)"""
    )
    private val romanNumeralRegex = Regex(
        """(?:^|[\s\-_·(（\[【])(X{0,2}(?:IX|IV|V?I{1,3}))(?:$|[\s\-_·)）\]】])"""
    )
    private val naturalTokenRegex = Regex("""(\d+)|(\D+)""")

    fun sort(
        items: List<NovelMergeCandidate>,
        mode: NovelMergeSortMode,
        customOrderIds: List<Long> = emptyList()
    ): List<NovelMergeCandidate> {
        if (items.size <= 1) return items
        return when (mode) {
            NovelMergeSortMode.CUSTOM -> sortByCustomOrder(items, customOrderIds)
            NovelMergeSortMode.SMART_AUTO -> sortSmartAuto(items)
            NovelMergeSortMode.SERIES_GROUP_THEN_CHAPTER -> sortBySeriesGroup(items)
            NovelMergeSortMode.AUTHOR_GROUP_THEN_SERIES -> sortByAuthorGroup(items)
            NovelMergeSortMode.TITLE_NATURAL_ASC -> items.sortedWith(naturalTitleComparator())
            NovelMergeSortMode.TITLE_NATURAL_DESC -> items.sortedWith(naturalTitleComparator().reversed())
            NovelMergeSortMode.PUBLISH_TIME_ASC -> items.sortedWith(publishTimeComparator())
            NovelMergeSortMode.PUBLISH_TIME_DESC -> items.sortedWith(publishTimeComparator().reversed())
            NovelMergeSortMode.BOOKMARKS_DESC -> items.sortedWith(
                compareByDescending<NovelMergeCandidate> { it.totalBookmarks }
                    .thenBy { it.novelId }
            )
            NovelMergeSortMode.WORD_COUNT_DESC -> items.sortedWith(
                compareByDescending<NovelMergeCandidate> { it.textLength }
                    .thenBy { it.novelId }
            )
            NovelMergeSortMode.WORD_COUNT_ASC -> items.sortedWith(
                compareBy<NovelMergeCandidate> { it.textLength }
                    .thenBy { it.novelId }
            )
        }
    }

    fun <T> sortByCandidate(
        items: List<T>,
        mode: NovelMergeSortMode,
        customOrderIds: List<Long> = emptyList(),
        toCandidate: (T) -> NovelMergeCandidate
    ): List<T> {
        if (items.size <= 1) return items
        val indexed = items.mapIndexed { idx, item -> item to toCandidate(item).let { it to idx } }
        val sortedCandidates = sort(indexed.map { it.second.first }, mode, customOrderIds)
        val bucketById = linkedMapOf<Long, ArrayDeque<T>>()
        indexed.forEach { (item, pair) ->
            bucketById.getOrPut(pair.first.novelId) { ArrayDeque() }.addLast(item)
        }
        return buildList(items.size) {
            sortedCandidates.forEach { candidate ->
                bucketById[candidate.novelId]?.removeFirstOrNull()?.let(::add)
            }
            bucketById.values.forEach { remaining ->
                while (remaining.isNotEmpty()) add(remaining.removeFirst())
            }
        }
    }

    fun suggestBookTitle(items: List<NovelMergeCandidate>): String {
        if (items.isEmpty()) return "小说合集"
        if (items.size == 1) return items.first().title.ifBlank { "小说 #${items.first().novelId}" }
        val seriesTitles = items.mapNotNull { it.seriesTitle?.trim()?.takeIf { s -> s.isNotEmpty() } }.distinct()
        if (seriesTitles.size == 1 && items.all { !it.seriesTitle.isNullOrBlank() }) {
            return "${seriesTitles.first()}（合集）"
        }
        val authors = items.map { it.authorName.trim() }.filter { it.isNotEmpty() }.distinct()
        return when {
            authors.size == 1 -> "${authors.first()} 小说合集（${items.size}篇）"
            seriesTitles.size > 1 -> "跨系列小说合集（${seriesTitles.size}系列 · ${items.size}篇）"
            else -> "自定义小说合集（${items.size}篇）"
        }
    }

    fun summarizeAuthors(items: List<NovelMergeCandidate>): String {
        val authors = items.map { it.authorName.trim() }.filter { it.isNotEmpty() }.distinct()
        return when {
            authors.isEmpty() -> "未知作者"
            authors.size == 1 -> authors.first()
            authors.size <= 3 -> authors.joinToString("、")
            else -> "${authors.take(3).joinToString("、")} 等 ${authors.size} 位作者"
        }
    }

    fun extractChapterRank(rawTitle: String): ChapterOrderKey {
        val title = normalizeDigits(rawTitle).trim()
        val tier = when {
            prologueRegex.containsMatchIn(title) -> -1
            extraRegex.containsMatchIn(title) -> 2
            epilogueRegex.containsMatchIn(title) -> 1
            else -> 0
        }
        val subOrder = extractPartSubOrder(title)
        val major = extractMajorNumber(title)
        if (major == null && subOrder != 0 && tier == 0) {
            return ChapterOrderKey(tier = 0, majorNumber = subOrder.toDouble(), minorNumber = 0)
        }
        return ChapterOrderKey(tier = tier, majorNumber = major, minorNumber = subOrder)
    }

    fun naturalCompare(a: String, b: String): Int {
        val normA = normalizeDigits(a).trim().lowercase()
        val normB = normalizeDigits(b).trim().lowercase()
        val tokensA = naturalTokenRegex.findAll(normA).map { it.value }.toList()
        val tokensB = naturalTokenRegex.findAll(normB).map { it.value }.toList()
        val minLen = minOf(tokensA.size, tokensB.size)
        for (i in 0 until minLen) {
            val ta = tokensA[i]
            val tb = tokensB[i]
            val na = ta.toLongOrNull()
            val nb = tb.toLongOrNull()
            val cmp = if (na != null && nb != null) {
                na.compareTo(nb)
            } else {
                ta.compareTo(tb)
            }
            if (cmp != 0) return cmp
        }
        return tokensA.size.compareTo(tokensB.size)
    }

    private fun sortByCustomOrder(
        items: List<NovelMergeCandidate>,
        customOrderIds: List<Long>
    ): List<NovelMergeCandidate> {
        if (customOrderIds.isEmpty()) return items
        val orderMap = customOrderIds.withIndex().associate { it.value to it.index }
        return items.withIndex()
            .sortedWith(compareBy<IndexedValue<NovelMergeCandidate>> { orderMap[it.value.novelId] ?: Int.MAX_VALUE }
                .thenBy { it.index })
            .map { it.value }
    }

    private fun sortSmartAuto(items: List<NovelMergeCandidate>): List<NovelMergeCandidate> {
        val groups = items.groupBy { seriesGroupKey(it) }
        val orderedGroups = groups.entries.sortedWith(
            compareBy<Map.Entry<String?, List<NovelMergeCandidate>>> { it.key == null }
                .thenBy { entry -> entry.value.minOf { it.createDate.ifBlank { "9999-99-99" } } }
                .thenBy { entry -> entry.value.minOf { it.novelId } }
        )
        return orderedGroups.flatMap { (groupKey, groupItems) ->
            if (groupKey != null) {
                groupItems.sortedWith(chapterWithinSeriesComparator())
            } else {
                groupItems.sortedWith(chapterWithinSeriesComparator())
            }
        }
    }

    private fun sortBySeriesGroup(items: List<NovelMergeCandidate>): List<NovelMergeCandidate> {
        val groups = items.groupBy { seriesGroupKey(it) }
        val orderedGroups = groups.entries.sortedWith(
            compareBy<Map.Entry<String?, List<NovelMergeCandidate>>> { it.key == null }
                .thenComparator { a, b ->
                    val titleA = a.value.firstOrNull()?.seriesTitle.orEmpty()
                    val titleB = b.value.firstOrNull()?.seriesTitle.orEmpty()
                    naturalCompare(titleA, titleB)
                }
        )
        return orderedGroups.flatMap { (_, groupItems) ->
            groupItems.sortedWith(chapterWithinSeriesComparator())
        }
    }

    private fun sortByAuthorGroup(items: List<NovelMergeCandidate>): List<NovelMergeCandidate> {
        val byAuthor = items.groupBy { it.authorName.trim().lowercase().ifBlank { "id:${it.authorId}" } }
        return byAuthor.entries
            .sortedWith { a, b ->
                val nameA = a.value.firstOrNull()?.authorName.orEmpty()
                val nameB = b.value.firstOrNull()?.authorName.orEmpty()
                naturalCompare(nameA, nameB)
            }
            .flatMap { (_, authorItems) -> sortBySeriesGroup(authorItems) }
    }

    private fun seriesGroupKey(item: NovelMergeCandidate): String? {
        val sid = item.seriesId?.takeIf { it > 0L }
        if (sid != null) return "sid:$sid"
        val stitle = item.seriesTitle?.trim()?.takeIf { it.isNotEmpty() }
        if (stitle != null) return "stitle:${stitle.lowercase()}"
        return null
    }

    private fun chapterWithinSeriesComparator(): Comparator<NovelMergeCandidate> = Comparator { a, b ->
        val hintA = a.seriesOrderHint
        val hintB = b.seriesOrderHint
        if (hintA != null && hintB != null && hintA != hintB) {
            return@Comparator hintA.compareTo(hintB)
        }
        val rankA = extractChapterRank(a.title)
        val rankB = extractChapterRank(b.title)
        val rankCmp = rankA.compareTo(rankB)
        if (rankCmp != 0) return@Comparator rankCmp
        val timeCmp = publishTimeComparator().compare(a, b)
        if (timeCmp != 0) return@Comparator timeCmp
        naturalCompare(a.title, b.title)
    }

    private fun naturalTitleComparator(): Comparator<NovelMergeCandidate> = Comparator { a, b ->
        val cmp = naturalCompare(a.title, b.title)
        if (cmp != 0) cmp else a.novelId.compareTo(b.novelId)
    }

    private fun publishTimeComparator(): Comparator<NovelMergeCandidate> = Comparator { a, b ->
        val dateA = a.createDate.trim()
        val dateB = b.createDate.trim()
        if (dateA.isNotEmpty() && dateB.isNotEmpty() && dateA != dateB) {
            dateA.compareTo(dateB)
        } else {
            a.novelId.compareTo(b.novelId)
        }
    }

    private fun extractMajorNumber(title: String): Double? {
        chineseChapterRegex.find(title)?.groupValues?.getOrNull(1)?.let { token ->
            parseChineseOrArabicNumber(token)?.let { return it }
        }
        englishChapterRegex.find(title)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }
        bracketNumberRegex.find(title)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }
        trailingOrLeadingNumberRegex.find(title)?.let { m ->
            val raw = m.groupValues.getOrNull(1)?.takeIf { it.isNotEmpty() }
                ?: m.groupValues.getOrNull(2)?.takeIf { it.isNotEmpty() }
            raw?.toDoubleOrNull()?.let { return it }
        }
        romanNumeralRegex.find(title)?.groupValues?.getOrNull(1)?.let { roman ->
            parseRomanNumeral(roman)?.let { return it.toDouble() }
        }
        return null
    }

    private fun extractPartSubOrder(title: String): Int {
        val m = partSubOrderRegex.find(title)?.value ?: return 0
        return when {
            m.startsWith("上") || m.startsWith("前") -> 1
            m.startsWith("中") -> 2
            m.startsWith("下") || m.startsWith("后") || m.startsWith("後") -> 3
            m.startsWith("完") -> 4
            else -> 0
        }
    }

    private fun normalizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '０'..'９') append(('0'.code + (ch.code - '０'.code)).toChar())
            else append(ch)
        }
    }

    private fun parseChineseOrArabicNumber(token: String): Double? {
        token.toDoubleOrNull()?.let { return it }
        val digitMap = mapOf(
            '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '兩' to 2,
            '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        val unitMap = mapOf('十' to 10, '百' to 100, '千' to 1000, '万' to 10000, '萬' to 10000)
        var total = 0
        var section = 0
        var number = 0
        var matched = false
        for (ch in token) {
            val d = digitMap[ch]
            if (d != null) {
                number = d
                matched = true
                continue
            }
            val u = unitMap[ch]
            if (u != null) {
                matched = true
                if (u == 10000) {
                    section = (section + number) * u
                    total += section
                    section = 0
                    number = 0
                } else {
                    val effective = if (number == 0 && u == 10) 1 else number
                    section += effective * u
                    number = 0
                }
            }
        }
        return if (matched) (total + section + number).toDouble() else null
    }

    private fun parseRomanNumeral(raw: String): Int? {
        val s = raw.uppercase()
        if (s.isEmpty()) return null
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10)
        var sum = 0
        var prev = 0
        for (ch in s.reversed()) {
            val v = values[ch] ?: return null
            if (v < prev) sum -= v else sum += v
            prev = v
        }
        return sum.takeIf { it in 1..29 }
    }
}
