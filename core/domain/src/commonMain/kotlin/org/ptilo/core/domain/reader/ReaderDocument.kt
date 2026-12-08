package org.ptilo.core.domain.reader

/** All persisted positions are UTF-16 offsets in the untouched source, never page numbers. */
data class ReaderBlock(
    val start: Int,
    val end: Int,
    val kind: ReaderBlockKind,
    val text: String = "",
    val offsets: List<Int> = emptyList(),
    val spans: List<ReaderSpan> = emptyList(),
    val target: String = ""
) {
    fun sourceOffset(displayOffset: Int): Int = offsets.getOrElse(displayOffset.coerceAtLeast(0)) { end }
    fun displayOffset(sourceOffset: Int): Int = offsets.indexOfFirst { it >= sourceOffset }.let {
        if (it < 0) text.length else it.coerceAtMost(text.length)
    }
}
enum class ReaderBlockKind { TEXT, CHAPTER, PAGE_BREAK, IMAGE, JUMP, BLANK }
data class ReaderSpan(val start: Int, val end: Int, val kind: String, val value: String)
data class ReaderChapter(val title: String, val offset: Int)
data class ReaderImageMarker(val index: Int, val offset: Int, val target: String, val fraction: Float)
data class ReaderDocument(val source: String, val blocks: List<ReaderBlock>) {
    val pageStarts: List<Int> = listOf(0) + blocks.filter { it.kind == ReaderBlockKind.PAGE_BREAK }.map { it.end }
    val imageMarkers: List<ReaderImageMarker>
        get() {
            val total = source.length.coerceAtLeast(1)
            return blocks
                .asSequence()
                .filter { it.kind == ReaderBlockKind.IMAGE && it.target.isNotBlank() }
                .mapIndexed { index, block ->
                    ReaderImageMarker(
                        index = index,
                        offset = block.start,
                        target = block.target,
                        fraction = (block.start.toFloat() / total).coerceIn(0f, 1f)
                    )
                }
                .toList()
        }
    val outline: List<ReaderChapter> get() = buildList {
        val first = blocks.firstOrNull { it.kind !in listOf(ReaderBlockKind.BLANK, ReaderBlockKind.PAGE_BREAK) }
        if (first != null && first.kind != ReaderBlockKind.CHAPTER) add(ReaderChapter("开篇", first.start))
        blocks.forEachIndexed { index, block ->
            if (block.kind == ReaderBlockKind.CHAPTER) add(ReaderChapter(block.text, block.start))
            if (block.kind == ReaderBlockKind.PAGE_BREAK &&
                blocks.drop(index + 1).firstOrNull { it.kind != ReaderBlockKind.BLANK }?.kind != ReaderBlockKind.CHAPTER
            ) add(ReaderChapter("分页 ${pageStarts.indexOf(block.end) + 1}", block.end))
        }
    }
    fun jump(page: Int): Int? = pageStarts.getOrNull(page - 1)
    fun cloudPage(offset: Int): Int = pageStarts.indexOfLast { it <= offset }.coerceAtLeast(0) + 1
    fun blockAt(offset: Int): Int = blocks.indexOfLast { it.start <= offset }.coerceAtLeast(0)
    fun speech(from: Int, limit: Int = 1800): List<ReaderUtterance> = buildList {
        require(limit >= 2)
        blocks.filter { it.kind == ReaderBlockKind.TEXT || it.kind == ReaderBlockKind.CHAPTER }.forEach { block ->
            if (block.end <= from) return@forEach
            var at = block.displayOffset(from)
            while (at < block.text.length) {
                var end = (at + limit).coerceAtMost(block.text.length)
                if (end < block.text.length && block.text[end - 1].isHighSurrogate()) end--
                val boundary = block.text.substring(at, end).indexOfLast { it in "。！？.!?；;\n" }
                if (boundary >= limit / 2) end = at + boundary + 1
                val text = block.text.substring(at, end)
                if (text.isNotBlank()) add(ReaderUtterance(text, block.sourceOffset(at), block.sourceOffset(end)))
                at = end
            }
        }
    }
}
data class ReaderUtterance(val text: String, val start: Int, val end: Int)

object ReaderParser {
    private val tags = Regex("""\[\[(rb|jumpuri):([^>\n]+)>([^]\n]+)]]|\[(chapter|jump|pixivimage|uploadedimage):([^]\n]+)]|\[newpage]""")
    fun parse(source: String, local: Boolean = false): ReaderDocument {
        val blocks = mutableListOf<ReaderBlock>()
        var at = 0
        // Do not normalize CRLF or BOM away: every offset refers to the original file.
        source.split('\n').forEach { line ->
            val clean = line.trimEnd('\r')
            val start = at
            if (local) {
                val heading = clean.trim().matches(Regex("""(?:第.{1,30}[章节卷部篇].*|Chapter\s+\d+.*)""", RegexOption.IGNORE_CASE))
                appendText(blocks, clean, start, if (heading) ReaderBlockKind.CHAPTER else ReaderBlockKind.TEXT)
            } else {
                var cursor = 0
                tags.findAll(clean).filter(::valid).forEach { match ->
                    if (match.range.first > cursor) appendText(blocks, clean.substring(cursor, match.range.first), start + cursor)
                    val tagStart = start + match.range.first
                    val tagEnd = start + match.range.last + 1
                    val inline = match.groupValues[1]
                    val type = match.groupValues[4]
                    val value = match.groupValues[5]
                    when {
                        inline.isNotEmpty() -> {
                            val text = match.groupValues[2]
                            val textStart = tagStart + match.value.indexOf(':') + 1
                            blocks += ReaderBlock(tagStart, tagEnd, ReaderBlockKind.TEXT, text,
                                (text.indices.map { textStart + it } + tagEnd),
                                listOf(ReaderSpan(0, text.length, inline, match.groupValues[3])))
                        }
                        type == "chapter" -> blocks.add(ReaderBlock(tagStart, tagEnd, ReaderBlockKind.CHAPTER, value,
                            value.indices.map { tagStart + 9 + it } + tagEnd))
                        type == "jump" -> blocks.add(ReaderBlock(tagStart, tagEnd, ReaderBlockKind.JUMP, target = value))
                        type == "pixivimage" || type == "uploadedimage" -> blocks.add(ReaderBlock(tagStart, tagEnd,
                            ReaderBlockKind.IMAGE, target = "$type:$value"))
                        else -> blocks.add(ReaderBlock(tagStart, tagEnd, ReaderBlockKind.PAGE_BREAK))
                    }
                    cursor = match.range.last + 1
                }
                if (cursor < clean.length) appendText(blocks, clean.substring(cursor), start + cursor)
                if (clean.isEmpty()) blocks.add(ReaderBlock(start, start, ReaderBlockKind.BLANK))
            }
            at += line.length + 1
        }
        // Merge inline fragments on the same source line, retaining exact source maps.
        val merged = mutableListOf<ReaderBlock>()
        blocks.forEach { next ->
            val previous = merged.lastOrNull()
            if (next.kind == ReaderBlockKind.TEXT && previous?.kind == ReaderBlockKind.TEXT && previous.end == next.start) {
                merged[merged.lastIndex] = previous.copy(end = next.end, text = previous.text + next.text,
                    offsets = previous.offsets.dropLast(1) + next.offsets,
                    spans = previous.spans + next.spans.map { it.copy(start = it.start + previous.text.length, end = it.end + previous.text.length) })
            } else merged.add(next)
        }
        return ReaderDocument(source, merged)
    }
    /** freepiv rule reference (rules only, no code reused): malformed markers stay literal. */
    private fun positive(s: String) = s.isNotEmpty() && s.all { it in '0'..'9' } && (s.toLongOrNull() ?: 0L) > 0L
    private fun valid(match: MatchResult): Boolean {
        val g = match.groupValues
        if (g[1].isNotEmpty()) return g[2].isNotBlank() && g[3].isNotBlank()
        return when (g[4]) {
            "jump" -> positive(g[5])
            "pixivimage" -> g[5].split('-').let { p -> p.size in 1..2 && p.all(::positive) }
            "chapter", "uploadedimage" -> g[5].isNotBlank()
            else -> true
        }
    }
    private fun appendText(out: MutableList<ReaderBlock>, text: String, start: Int, kind: ReaderBlockKind = ReaderBlockKind.TEXT) {
        if (text.isEmpty()) {
            out += ReaderBlock(start, start, ReaderBlockKind.BLANK)
        } else out += ReaderBlock(start, start + text.length, kind, text, (0..text.length).map { start + it })
    }
}
