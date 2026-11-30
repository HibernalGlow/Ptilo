package org.nsh07.pomodoro.ui.reader

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.ptilo.core.domain.reader.ReaderBlock
import org.ptilo.core.domain.reader.ReaderBlockKind
import org.ptilo.core.domain.reader.ReaderDocument

internal data class ReaderPiece(val block: ReaderBlock, val from: Int = 0, val to: Int = block.text.length, val height: Float = 0f) {
    val text get() = block.text.substring(from, to)
    val start get() = if (block.text.isEmpty()) block.start else block.sourceOffset(from)
    val end get() = if (block.text.isEmpty()) block.end else block.sourceOffset(to)
    val ruby get() = block.spans.filter { it.kind == "rb" && it.start >= from && it.start < to }
}
internal data class ReaderLayout(val pieces: List<ReaderPiece>, val pages: List<List<ReaderPiece>>) {
    fun pieceAt(offset: Int) = pieces.indexOfLast { it.start <= offset }.coerceAtLeast(0)
    fun pageAt(offset: Int) = pages.indexOfLast { it.firstOrNull()?.start?.let { start -> start <= offset } == true }.coerceAtLeast(0)
}

/** Uses actual Compose font metrics, not estimated character counts. Explicit newpages force a boundary. */
internal suspend fun measureReaderLayout(
    document: ReaderDocument,
    measurer: TextMeasurer,
    style: TextStyle,
    width: Int,
    height: Int,
    paragraphGap: Float,
    density: Float
): ReaderLayout {
    val all = mutableListOf<ReaderPiece>()
    val pages = mutableListOf<List<ReaderPiece>>()
    var page = mutableListOf<ReaderPiece>()
    var used = 0f
    val pageHeight = height.toFloat().coerceAtLeast(80f)
    fun finish() { if (page.isNotEmpty()) { pages += page; page = mutableListOf(); used = 0f } }
    fun add(piece: ReaderPiece, contentHeight: Float) {
        val gapBefore = if (page.isEmpty()) 0f else paragraphGap
        if (page.isNotEmpty() && used + gapBefore + contentHeight > pageHeight) finish()
        val effectiveGap = if (page.isEmpty()) 0f else paragraphGap
        page += piece; all += piece; used += effectiveGap + contentHeight
    }
    for (block in document.blocks) {
        currentCoroutineContext().ensureActive()
        if (block.kind == ReaderBlockKind.PAGE_BREAK) { finish(); continue }
        if (block.kind == ReaderBlockKind.TEXT || block.kind == ReaderBlockKind.CHAPTER) {
            var chunkStart = 0
            while (chunkStart < block.text.length) {
                currentCoroutineContext().ensureActive()
                var chunkEnd = (chunkStart + 4096).coerceAtMost(block.text.length)
                if (chunkEnd < block.text.length && block.text[chunkEnd - 1].isHighSurrogate()) chunkEnd--
                val text = block.text.substring(chunkStart, chunkEnd)
                val blockStyle = readerPieceStyle(style, block.kind, chunkStart)
                val measured = measurer.measure(text, blockStyle, constraints = Constraints(maxWidth = width.coerceAtLeast(1)))
                var firstLine = 0
                while (firstLine < measured.lineCount) {
                    val firstLineH = measured.getLineBottom(firstLine) - measured.getLineTop(firstLine)
                    val rubyHeight = if (block.spans.any { it.kind == "rb" && it.start >= chunkStart + measured.getLineStart(firstLine) && it.start < chunkEnd }) 22f * density else 0f
                    val gapBefore = if (page.isEmpty()) 0f else paragraphGap
                    if (page.isNotEmpty() && used + gapBefore + firstLineH + rubyHeight > pageHeight) finish()
                    val effectiveGap = if (page.isEmpty()) 0f else paragraphGap
                    val available = (pageHeight - used - effectiveGap - rubyHeight).coerceAtLeast(firstLineH)
                    var lastLine = firstLine
                    while (lastLine + 1 < measured.lineCount && measured.getLineBottom(lastLine + 1) - measured.getLineTop(firstLine) <= available) lastLine++
                    val from = chunkStart + measured.getLineStart(firstLine)
                    val to = chunkStart + measured.getLineEnd(lastLine, visibleEnd = false)
                    val contentH = measured.getLineBottom(lastLine) - measured.getLineTop(firstLine) + rubyHeight
                    add(ReaderPiece(block, from, to, contentH), contentH)
                    firstLine = lastLine + 1
                    if (firstLine < measured.lineCount) finish()
                }
                chunkStart = chunkEnd
            }
        } else {
            val h = when (block.kind) {
                ReaderBlockKind.IMAGE -> (240f * density).coerceAtMost(pageHeight)
                ReaderBlockKind.JUMP -> 52f * density
                else -> paragraphGap.coerceAtLeast(8f * density)
            }
            add(ReaderPiece(block, height = h), h)
        }
    }
    finish()
    return ReaderLayout(all, pages.ifEmpty { listOf(emptyList()) })
}
internal fun readerPieceStyle(style: TextStyle, kind: ReaderBlockKind, from: Int): TextStyle = when (kind) {
    ReaderBlockKind.CHAPTER -> style.copy(fontSize = style.fontSize * 1.2f, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textIndent = TextIndent.None)
    else -> if (from == 0) style else style.copy(textIndent = TextIndent.None)
}
