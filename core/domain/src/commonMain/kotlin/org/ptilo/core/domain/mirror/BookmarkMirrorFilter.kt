package org.ptilo.core.domain.mirror

data class BookmarkFilter(
    val shelfKey: String,
    val keyword: String = "",
    val tagNames: List<String> = emptyList(),
    val tagMatchAll: Boolean = true,
    val excludedTagNames: List<String> = emptyList(),
    val authorIds: List<Long> = emptyList(),
    val workTypes: List<String> = emptyList(),
    val orientations: List<Int> = emptyList(),
    val ai: AiFilter = AiFilter.ANY,
    val age: AgeFilter = AgeFilter.ANY,
    val pages: PageFilter = PageFilter.ANY,
    val validity: ValidityFilter = ValidityFilter.ANY,
    val minBookmarks: Int? = null,
    val maxBookmarks: Int? = null,
    val minTextLength: Int? = null,
    val maxTextLength: Int? = null,
    val createdFromMs: Long? = null,
    val createdToMs: Long? = null,
    val seriesOnly: Boolean = false,
    val sort: BookmarkSort = BookmarkSort.BOOKMARK_NEWEST,
    val randomSeed: Long = 1L
) {
    val hasAnyCondition: Boolean get() = activeConditionCount > 0

    val activeConditionCount: Int
        get() = listOf(
            keyword.isNotBlank(),
            tagNames.isNotEmpty(),
            excludedTagNames.isNotEmpty(),
            authorIds.isNotEmpty(),
            workTypes.isNotEmpty(),
            orientations.isNotEmpty(),
            ai != AiFilter.ANY,
            age != AgeFilter.ANY,
            pages != PageFilter.ANY,
            validity != ValidityFilter.ANY,
            minBookmarks != null || maxBookmarks != null,
            minTextLength != null || maxTextLength != null,
            createdFromMs != null || createdToMs != null,
            seriesOnly
        ).count { it }
}

enum class AiFilter { ANY, ONLY_AI, EXCLUDE_AI }

enum class AgeFilter { ANY, ALL_AGES, R18, R18G }

enum class PageFilter { ANY, SINGLE_PAGE, MULTI_PAGE }

enum class ValidityFilter { ANY, VALID_ONLY, INVALID_ONLY }

enum class BookmarkSort(
    val orderBy: String,
    val uniqueKey: Boolean = false,
    val requiresKnownRatio: Boolean = false
) {
    BOOKMARK_NEWEST("bookmarkSeq DESC", uniqueKey = true),
    BOOKMARK_OLDEST("bookmarkSeq ASC", uniqueKey = true),
    CREATED_NEWEST("createDateMs DESC"),
    CREATED_OLDEST("createDateMs ASC"),
    POPULAR_DESC("totalBookmarks DESC"),
    POPULAR_ASC("totalBookmarks ASC"),
    VIEWS_DESC("totalView DESC"),
    PAGES_DESC("pageCount DESC"),
    RATIO_TALLEST("aspectRatio ASC", requiresKnownRatio = true),
    RATIO_WIDEST("aspectRatio DESC", requiresKnownRatio = true),
    LENGTH_DESC("textLength DESC"),
    LENGTH_ASC("textLength ASC"),
    TITLE_ASC("title ASC"),
    RANDOM("");

    val isRandom: Boolean get() = this == RANDOM
}

data class MirrorSqlQuery(
    val sql: String,
    val args: List<Any?>
)

/**
 * 纯 Kotlin 的 [BookmarkFilter] → 参数化 SQL 构建器，移植自 Shaft `BookmarkMirrorQuery`。
 * 所有用户输入一律走 `?` 绑定，列名与排序子句均为白名单常量。
 */
object BookmarkMirrorQueryBuilder {

    const val TABLE_ROWS = "bookmark_mirror_table"
    const val TABLE_TAGS = "bookmark_mirror_tag_table"
    const val TABLE_STATES = "bookmark_mirror_state_table"

    private const val LIKE_ESCAPE = '\\'
    private const val MAX_KEYWORD_TERMS = 8
    private val WHITESPACE = Regex("\\s+")

    fun rows(filter: BookmarkFilter, limit: Int, offset: Int): MirrorSqlQuery {
        val args = mutableListOf<Any?>()
        val where = buildWhere(filter, args)
        val sql = buildString {
            append("SELECT * FROM ").append(TABLE_ROWS)
            append(" WHERE ").append(where)
            append(" ORDER BY ").append(orderClause(filter))
            append(" LIMIT ? OFFSET ?")
        }
        args += limit
        args += offset
        return MirrorSqlQuery(sql, args)
    }

    fun count(filter: BookmarkFilter): MirrorSqlQuery {
        val args = mutableListOf<Any?>()
        val where = buildWhere(filter, args)
        return MirrorSqlQuery("SELECT COUNT(*) FROM $TABLE_ROWS WHERE $where", args)
    }

    fun tagFacets(filter: BookmarkFilter, limit: Int): MirrorSqlQuery {
        val args = mutableListOf<Any?>()
        args += filter.shelfKey
        val where = buildWhere(filter, args)
        val sql = "SELECT t.tagName AS tagName, MAX(t.displayName) AS displayName, " +
            "MAX(t.translatedName) AS translatedName, COUNT(*) AS hitCount " +
            "FROM $TABLE_TAGS t WHERE t.shelfKey = ? AND t.targetId IN " +
            "(SELECT targetId FROM $TABLE_ROWS WHERE $where) " +
            "GROUP BY t.tagName ORDER BY hitCount DESC, t.tagName ASC LIMIT ?"
        args += limit
        return MirrorSqlQuery(sql, args)
    }

    fun authorFacets(filter: BookmarkFilter, limit: Int): MirrorSqlQuery {
        val args = mutableListOf<Any?>()
        val where = buildWhere(filter, args)
        val sql = "SELECT authorId AS authorId, MAX(authorName) AS authorName, COUNT(*) AS hitCount " +
            "FROM $TABLE_ROWS WHERE $where AND authorId > 0 AND authorName != '' " +
            "GROUP BY authorId ORDER BY hitCount DESC, authorName ASC LIMIT ?"
        args += limit
        return MirrorSqlQuery(sql, args)
    }

    private fun orderClause(filter: BookmarkFilter): String {
        val primary = if (filter.sort.isRandom) {
            "(targetId * 2654435761 + ${filter.randomSeed}) % 1000000007"
        } else {
            filter.sort.orderBy
        }
        return if (filter.sort.uniqueKey) primary else "$primary, targetId DESC"
    }

    private fun buildWhere(filter: BookmarkFilter, args: MutableList<Any?>): String {
        val clauses = mutableListOf<String>()

        clauses += "shelfKey = ?"
        args += filter.shelfKey

        appendKeyword(filter, clauses, args)
        appendTags(filter, clauses, args)
        appendInList(clauses, args, "authorId", filter.authorIds)
        appendInList(clauses, args, "workType", filter.workTypes)
        appendInList(clauses, args, "orientation", filter.orientations)

        when (filter.ai) {
            AiFilter.ANY -> Unit
            AiFilter.ONLY_AI -> clauses += "aiType = 2"
            AiFilter.EXCLUDE_AI -> clauses += "aiType != 2"
        }

        when (filter.age) {
            AgeFilter.ANY -> Unit
            AgeFilter.ALL_AGES -> clauses += "xRestrict = 0"
            AgeFilter.R18 -> clauses += "xRestrict = 1"
            AgeFilter.R18G -> clauses += "xRestrict = 2"
        }

        when (filter.pages) {
            PageFilter.ANY -> Unit
            PageFilter.SINGLE_PAGE -> clauses += "pageCount <= 1"
            PageFilter.MULTI_PAGE -> clauses += "pageCount > 1"
        }

        when (filter.validity) {
            ValidityFilter.ANY -> Unit
            ValidityFilter.VALID_ONLY -> clauses += "isVisible = 1"
            ValidityFilter.INVALID_ONLY -> clauses += "isVisible = 0"
        }

        appendRange(clauses, args, "totalBookmarks", filter.minBookmarks, filter.maxBookmarks)
        appendRange(clauses, args, "textLength", filter.minTextLength, filter.maxTextLength)
        if (filter.createdFromMs != null || filter.createdToMs != null) {
            clauses += "createDateMs > 0"
        }
        appendRange(clauses, args, "createDateMs", filter.createdFromMs, filter.createdToMs)

        if (filter.seriesOnly) clauses += "seriesId > 0"
        if (filter.sort.requiresKnownRatio) clauses += "aspectRatio > 0"

        return clauses.joinToString(" AND ")
    }

    private fun appendKeyword(filter: BookmarkFilter, clauses: MutableList<String>, args: MutableList<Any?>) {
        val terms = filter.keyword.trim().lowercase()
            .split(WHITESPACE)
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_KEYWORD_TERMS)
        terms.forEach { term ->
            val asId = term.toLongOrNull()?.takeIf { it > 0L }
            if (asId != null) {
                clauses += "(searchText LIKE ? ESCAPE '$LIKE_ESCAPE' OR targetId = ? OR authorId = ?)"
                args += "%${escapeLike(term)}%"
                args += asId
                args += asId
            } else {
                clauses += "searchText LIKE ? ESCAPE '$LIKE_ESCAPE'"
                args += "%${escapeLike(term)}%"
            }
        }
    }

    private fun appendTags(filter: BookmarkFilter, clauses: MutableList<String>, args: MutableList<Any?>) {
        val include = filter.tagNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        if (include.isNotEmpty()) {
            val placeholders = include.joinToString(",") { "?" }
            if (filter.tagMatchAll) {
                clauses += "targetId IN (SELECT targetId FROM $TABLE_TAGS WHERE shelfKey = ? AND tagName IN ($placeholders) " +
                    "GROUP BY targetId HAVING COUNT(DISTINCT tagName) = ?)"
                args += filter.shelfKey
                args.addAll(include)
                args += include.size
            } else {
                clauses += "targetId IN (SELECT targetId FROM $TABLE_TAGS WHERE shelfKey = ? AND tagName IN ($placeholders))"
                args += filter.shelfKey
                args.addAll(include)
            }
        }
        val exclude = filter.excludedTagNames.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()
        if (exclude.isNotEmpty()) {
            val placeholders = exclude.joinToString(",") { "?" }
            clauses += "targetId NOT IN (SELECT targetId FROM $TABLE_TAGS WHERE shelfKey = ? AND tagName IN ($placeholders))"
            args += filter.shelfKey
            args.addAll(exclude)
        }
    }

    private fun appendInList(clauses: MutableList<String>, args: MutableList<Any?>, column: String, values: List<Any>) {
        if (values.isEmpty()) return
        val distinct = values.distinct()
        clauses += "$column IN (${distinct.joinToString(",") { "?" }})"
        args.addAll(distinct)
    }

    private fun appendRange(
        clauses: MutableList<String>,
        args: MutableList<Any?>,
        column: String,
        min: Number?,
        max: Number?
    ) {
        if (min != null) {
            clauses += "$column >= ?"
            args += min
        }
        if (max != null) {
            clauses += "$column <= ?"
            args += max
        }
    }

    private fun escapeLike(raw: String): String = buildString(raw.length + 4) {
        raw.forEach { ch ->
            if (ch == '%' || ch == '_' || ch == LIKE_ESCAPE) append(LIKE_ESCAPE)
            append(ch)
        }
    }
}
