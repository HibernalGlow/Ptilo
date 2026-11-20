package org.ptilo.core.domain.reader

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class ReaderSearchHit(val start: Int, val end: Int, val preview: String)
data class ReaderSearchResult(val hits: List<ReaderSearchHit> = emptyList(), val error: String? = null, val truncated: Boolean = false)

object ReaderSearch {
    /** Regex runs against individual bounded paragraphs; reject known explosive constructs. */
    suspend fun find(document: ReaderDocument, query: String, regex: Boolean, matchCase: Boolean = false): ReaderSearchResult {
        if (query.isEmpty()) return ReaderSearchResult()
        if (query.length > 256) return ReaderSearchResult(error = "搜索表达式最多 256 字符")
        if (regex && unsafe(query)) return ReaderSearchResult(error = "为避免阻塞，请勿使用嵌套重复、回溯引用或环视表达式")
        val expression = try {
            Regex(if (regex) query else Regex.escape(query), if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE))
        } catch (error: IllegalArgumentException) {
            return ReaderSearchResult(error = "无效正则表达式：${error.message}")
        }
        val hits = mutableListOf<ReaderSearchHit>()
        document.blocks.filter { it.kind == ReaderBlockKind.TEXT || it.kind == ReaderBlockKind.CHAPTER }.forEach { block ->
            currentCoroutineContext().ensureActive()
            // An adversarial regex must never be handed an unbounded multi-megabyte paragraph.
            if (regex && block.text.length > 8192) return ReaderSearchResult(error = "正则搜索要求单段不超过 8192 字；请使用普通搜索")
            expression.findAll(block.text).forEach { match ->
                currentCoroutineContext().ensureActive()
                if (match.value.isNotEmpty()) {
                    hits += ReaderSearchHit(block.sourceOffset(match.range.first), block.sourceOffset(match.range.last + 1),
                        block.text.substring((match.range.first - 24).coerceAtLeast(0), (match.range.last + 49).coerceAtMost(block.text.length)))
                    if (hits.size == 5000) return ReaderSearchResult(hits, truncated = true)
                }
            }
        }
        return ReaderSearchResult(hits)
    }
    private fun unsafe(query: String): Boolean {
        // Deliberately a conservative subset, not a claim to make arbitrary backtracking regex safe.
        if (query.contains("(?") || Regex("""\\[1-9]""").containsMatchIn(query)) return true
        var escaped = false
        var inClass = false
        var groupDepth = 0
        var unbounded = 0
        query.forEach { char ->
            if (escaped) { escaped = false; return@forEach }
            if (char == '\\') { escaped = true; return@forEach }
            if (char == '[') inClass = true
            if (char == ']') inClass = false
            if (inClass) return@forEach
            if (char == '(') groupDepth++
            if (char == ')') groupDepth--
            if (char == '*' || char == '+' || char == '{') {
                if (groupDepth > 0) return true
                unbounded++
            }
            if (char == '|' && groupDepth > 0) return true
        }
        return unbounded > 1
    }
}
