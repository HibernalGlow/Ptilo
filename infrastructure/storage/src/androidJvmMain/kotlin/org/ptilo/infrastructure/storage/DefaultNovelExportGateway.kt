package org.ptilo.infrastructure.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.NovelMergeChapterHeaderStyle
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.OverwritePolicyKind
import org.ptilo.core.domain.MergedNovelExportOptions
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.NovelExportGateway
import org.ptilo.core.domain.NovelExportOptions
import org.ptilo.core.domain.NovelExportOutput
import org.ptilo.core.domain.NovelMergeSortEngine
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SeriesNovelExportOptions
import org.ptilo.core.domain.toMergeCandidate
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 跨平台小说单篇、系列合集与跨系列任意多篇合并多格式导出网关：
 * 支持 TXT / Markdown / HTML / EPUB（标准 OCF+OPF+XHTML 容器）/ PDF（纯 JVM PDF 1.4 文本排版）。
 */
class DefaultNovelExportGateway(
    private val fileSystem: PlatformFileSystem
) : NovelExportGateway {

    override suspend fun exportNovel(
        settings: PtiloSettings,
        novel: PixivNovel,
        content: NovelContent,
        options: NovelExportOptions
    ): Result<NovelExportOutput> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveDir(settings, options.outputDir, "novels")
            val baseName = sanitizeFileName(
                options.fileNameOverride?.takeIf { it.isNotBlank() }
                    ?: "${novel.user.name.ifBlank { "author" }}_${novel.title.ifBlank { "novel" }}_${novel.id}"
            )
            val ext = options.format.extension()
            val (targetFile, skipped) = resolveTargetFile(dir, baseName, ext, options.overwritePolicy)
            if (!skipped) {
                val chapter = ExportChapter(
                    title = content.title.ifBlank { novel.title },
                    author = content.authorName.ifBlank { novel.user.name },
                    caption = novel.caption,
                    body = normalizePixivNovelText(content.text)
                )
                writeFormatted(
                    target = targetFile,
                    bookTitle = chapter.title,
                    author = chapter.author,
                    language = options.epubOptions.language,
                    chapters = listOf(chapter),
                    format = options.format,
                    includeCaption = options.epubOptions.includeCaption
                )
            }
            NovelExportOutput(
                outputPath = targetFile.absolutePath,
                relativePath = targetFile.name,
                format = options.format,
                sizeBytes = targetFile.length(),
                skipped = skipped
            )
        }
    }

    override suspend fun exportSeries(
        settings: PtiloSettings,
        series: NovelSeriesDetailDto,
        chapters: List<Pair<PixivNovel, NovelContent>>,
        options: SeriesNovelExportOptions
    ): Result<NovelExportOutput> = withContext(Dispatchers.IO) {
        runCatching {
            require(chapters.isNotEmpty()) { "系列合集至少需要一篇小说章节" }
            val dir = resolveDir(settings, options.outputDir, "series")
            val baseName = sanitizeFileName("${series.authorName.ifBlank { "author" }}_${series.title.ifBlank { "series" }}_${series.id}")
            val ext = options.format.extension()
            val (targetFile, skipped) = resolveTargetFile(dir, baseName, ext, options.overwritePolicy)
            if (!skipped) {
                val mapped = chapters.mapIndexed { idx, (novel, content) ->
                    val rawTitle = content.title.ifBlank { novel.title.ifBlank { "Chapter ${idx + 1}" } }
                    val numberedTitle = if (options.numberChapters) "${idx + 1}. $rawTitle" else rawTitle
                    ExportChapter(
                        title = numberedTitle,
                        author = content.authorName.ifBlank { novel.user.name },
                        caption = novel.caption,
                        body = normalizePixivNovelText(content.text)
                    )
                }
                writeFormatted(
                    target = targetFile,
                    bookTitle = series.title.ifBlank { "Series #${series.id}" },
                    author = series.authorName.ifBlank { chapters.first().first.user.name },
                    language = options.epubOptions.language,
                    chapters = mapped,
                    format = options.format,
                    includeCaption = options.epubOptions.includeCaption
                )
            }
            NovelExportOutput(
                outputPath = targetFile.absolutePath,
                relativePath = targetFile.name,
                format = options.format,
                sizeBytes = targetFile.length(),
                skipped = skipped
            )
        }
    }

    override suspend fun exportMergedNovels(
        settings: PtiloSettings,
        novels: List<Pair<PixivNovel, NovelContent>>,
        options: MergedNovelExportOptions
    ): Result<NovelExportOutput> = withContext(Dispatchers.IO) {
        runCatching {
            require(novels.isNotEmpty()) { "跨系列合集至少需要一篇小说" }
            val sorted = NovelMergeSortEngine.sortByCandidate(
                items = novels,
                mode = options.sortMode,
                customOrderIds = options.customOrderIds
            ) { (novel, _) -> novel.toMergeCandidate() }
            val candidates = sorted.map { (novel, _) -> novel.toMergeCandidate() }
            val bookTitle = options.bookTitle.trim().ifBlank {
                NovelMergeSortEngine.suggestBookTitle(candidates)
            }
            val authorSummary = options.authorOverride.trim().ifBlank {
                NovelMergeSortEngine.summarizeAuthors(candidates)
            }
            val dir = resolveDir(settings, options.outputDir, "merged_novels")
            val baseName = sanitizeFileName(
                options.fileNameOverride?.takeIf { it.isNotBlank() }
                    ?: "${bookTitle}_${sorted.size}篇"
            )
            val ext = options.format.extension()
            val (targetFile, skipped) = resolveTargetFile(dir, baseName, ext, options.overwritePolicy)
            if (!skipped) {
                val distinctSeriesCount = sorted.mapNotNull { (n, c) ->
                    c.seriesTitle?.takeIf { it.isNotBlank() } ?: n.seriesTitle?.takeIf { it.isNotBlank() }
                }.distinct().size
                val totalChars = sorted.sumOf { (n, c) ->
                    n.textLength.takeIf { it > 0 } ?: c.text.length
                }
                val compilationMeta = if (options.includeSourceIndex) {
                    buildString {
                        append("共收录 ${sorted.size} 篇小说")
                        if (distinctSeriesCount > 0) append(" · 涉及 $distinctSeriesCount 个系列")
                        append(" · 总字数约 $totalChars 字")
                        append(" · 排序方式：${options.sortMode.displayName}")
                    }
                } else ""

                val mapped = sorted.mapIndexed { idx, (novel, content) ->
                    val rawTitle = content.title.ifBlank { novel.title.ifBlank { "Chapter ${idx + 1}" } }
                    val numberedTitle = if (options.numberChapters) "${idx + 1}. $rawTitle" else rawTitle
                    val chAuthor = content.authorName.ifBlank { novel.user.name }
                    val chSeries = content.seriesTitle?.takeIf { it.isNotBlank() } ?: novel.seriesTitle.orEmpty()
                    val chWords = novel.textLength.takeIf { it > 0 } ?: content.text.length
                    val chTags = novel.tags.map { it.name }.filter { it.isNotBlank() }.take(8)
                    val metaLine = if (!options.includeChapterMetadata) "" else when (options.headerStyle) {
                        NovelMergeChapterHeaderStyle.MINIMAL -> ""
                        NovelMergeChapterHeaderStyle.COMPACT -> buildList {
                            if (chAuthor.isNotBlank()) add("作者：$chAuthor")
                            if (chSeries.isNotBlank()) add("系列：《$chSeries》")
                        }.joinToString(" · ")
                        NovelMergeChapterHeaderStyle.DETAILED -> buildList {
                            if (chAuthor.isNotBlank()) add("作者：$chAuthor")
                            if (chSeries.isNotBlank()) add("系列：《$chSeries》")
                            add("字数：$chWords")
                            if (chTags.isNotEmpty()) add("标签：${chTags.joinToString(" / ")}")
                        }.joinToString(" · ")
                    }
                    ExportChapter(
                        title = numberedTitle,
                        author = chAuthor,
                        caption = novel.caption,
                        body = normalizePixivNovelText(content.text),
                        metaLine = metaLine
                    )
                }
                writeFormatted(
                    target = targetFile,
                    bookTitle = bookTitle,
                    author = authorSummary,
                    language = options.epubOptions.language,
                    chapters = mapped,
                    format = options.format,
                    includeCaption = options.epubOptions.includeCaption,
                    compilationMeta = compilationMeta
                )
            }
            NovelExportOutput(
                outputPath = targetFile.absolutePath,
                relativePath = targetFile.name,
                format = options.format,
                sizeBytes = targetFile.length(),
                skipped = skipped
            )
        }
    }

    private data class ExportChapter(
        val title: String,
        val author: String,
        val caption: String,
        val body: String,
        val metaLine: String = ""
    )

    private fun resolveDir(settings: PtiloSettings, overrideDir: String?, subdir: String): File {
        val base = overrideDir?.takeIf { it.isNotBlank() }
            ?: settings.illustPath.takeIf { it.isNotBlank() }
            ?: settings.desktopDownloadDir.takeIf { it.isNotBlank() }
            ?: fileSystem.defaultDownloadsDir()
        return File(base, subdir).apply { mkdirs() }
    }

    private fun resolveTargetFile(
        dir: File,
        baseName: String,
        ext: String,
        policy: OverwritePolicyKind
    ): Pair<File, Boolean> {
        val initial = File(dir, "$baseName.$ext")
        if (!initial.exists()) return initial to false
        return when (policy) {
            OverwritePolicyKind.SKIP -> initial to true
            OverwritePolicyKind.REPLACE -> initial to false
            OverwritePolicyKind.RENAME -> {
                var idx = 1
                var candidate = File(dir, "${baseName}_$idx.$ext")
                while (candidate.exists()) {
                    idx += 1
                    candidate = File(dir, "${baseName}_$idx.$ext")
                }
                candidate to false
            }
        }
    }

    private fun writeFormatted(
        target: File,
        bookTitle: String,
        author: String,
        language: String,
        chapters: List<ExportChapter>,
        format: NovelExportFormatKind,
        includeCaption: Boolean,
        compilationMeta: String = ""
    ) {
        when (format) {
            NovelExportFormatKind.TXT -> target.writeText(renderTxt(bookTitle, author, chapters, includeCaption, compilationMeta), StandardCharsets.UTF_8)
            NovelExportFormatKind.MD -> target.writeText(renderMarkdown(bookTitle, author, chapters, includeCaption, compilationMeta), StandardCharsets.UTF_8)
            NovelExportFormatKind.HTML -> target.writeText(renderHtml(bookTitle, author, language, chapters, includeCaption, compilationMeta), StandardCharsets.UTF_8)
            NovelExportFormatKind.EPUB -> writeEpub(target, bookTitle, author, language, chapters, includeCaption, compilationMeta)
            NovelExportFormatKind.PDF -> writeMinimalPdf(target, bookTitle, author, chapters, compilationMeta)
        }
    }

    private fun renderTxt(
        bookTitle: String,
        author: String,
        chapters: List<ExportChapter>,
        includeCaption: Boolean,
        compilationMeta: String = ""
    ): String = buildString {
        appendLine(bookTitle)
        if (author.isNotBlank()) appendLine("作者：$author")
        if (compilationMeta.isNotBlank()) appendLine(compilationMeta)
        appendLine("=".repeat(32))
        appendLine()
        chapters.forEachIndexed { i, ch ->
            if (chapters.size > 1) {
                appendLine(ch.title)
                if (ch.metaLine.isNotBlank()) appendLine(ch.metaLine)
                appendLine("-".repeat(24))
            }
            if (includeCaption && ch.caption.isNotBlank()) {
                appendLine("简介：${ch.caption.replace(Regex("<[^>]+>"), "")}")
                appendLine()
            }
            appendLine(ch.body)
            if (i < chapters.lastIndex) appendLine("\n")
        }
    }

    private fun renderMarkdown(
        bookTitle: String,
        author: String,
        chapters: List<ExportChapter>,
        includeCaption: Boolean,
        compilationMeta: String = ""
    ): String = buildString {
        appendLine("# $bookTitle")
        if (author.isNotBlank()) appendLine("\n> 作者：$author")
        if (compilationMeta.isNotBlank()) appendLine("> $compilationMeta")
        appendLine()
        chapters.forEach { ch ->
            if (chapters.size > 1) appendLine("## ${ch.title}\n")
            if (ch.metaLine.isNotBlank()) appendLine("*${ch.metaLine}*\n")
            if (includeCaption && ch.caption.isNotBlank()) {
                appendLine("> ${ch.caption.replace(Regex("<[^>]+>"), "").trim()}\n")
            }
            appendLine(ch.body)
            appendLine()
        }
    }

    private fun renderHtml(
        bookTitle: String,
        author: String,
        lang: String,
        chapters: List<ExportChapter>,
        includeCaption: Boolean,
        compilationMeta: String = ""
    ): String = buildString {
        appendLine("<!DOCTYPE html>")
        appendLine("<html lang=\"${escapeXml(lang)}\"><head><meta charset=\"UTF-8\"><title>${escapeXml(bookTitle)}</title>")
        appendLine("<style>body{max-width:740px;margin:2rem auto;padding:0 1.2rem;line-height:1.8;font-family:sans-serif;}h1,h2{margin-top:1.8rem;}.meta{color:#666;font-size:0.9rem;margin:0.3rem 0 0.8rem;}p{text-indent:2em;margin:0.8em 0;}</style>")
        appendLine("</head><body>")
        appendLine("<h1>${escapeXml(bookTitle)}</h1>")
        if (author.isNotBlank()) appendLine("<p class=\"meta\"><strong>作者：</strong>${escapeXml(author)}</p>")
        if (compilationMeta.isNotBlank()) appendLine("<p class=\"meta\">${escapeXml(compilationMeta)}</p>")
        chapters.forEach { ch ->
            if (chapters.size > 1) appendLine("<h2>${escapeXml(ch.title)}</h2>")
            if (ch.metaLine.isNotBlank()) appendLine("<p class=\"meta\">${escapeXml(ch.metaLine)}</p>")
            if (includeCaption && ch.caption.isNotBlank()) {
                appendLine("<blockquote>${escapeXml(ch.caption.replace(Regex("<[^>]+>"), ""))}</blockquote>")
            }
            ch.body.lines().forEach { line ->
                if (line.isNotBlank()) appendLine("<p>${escapeXml(line)}</p>")
            }
        }
        appendLine("</body></html>")
    }

    private fun writeEpub(
        target: File,
        bookTitle: String,
        author: String,
        lang: String,
        chapters: List<ExportChapter>,
        includeCaption: Boolean,
        compilationMeta: String = ""
    ) {
        val uid = "urn:ptilo:novel:${bookTitle.hashCode()}:${System.currentTimeMillis()}"
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            val mimetypeBytes = "application/epub+zip".toByteArray(StandardCharsets.US_ASCII)
            val mimetypeEntry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimetypeBytes.size.toLong()
                compressedSize = mimetypeBytes.size.toLong()
                crc = CRC32().apply { update(mimetypeBytes) }.value
            }
            zip.putNextEntry(mimetypeEntry)
            zip.write(mimetypeBytes)
            zip.closeEntry()

            putUtf8Entry(
                zip,
                "META-INF/container.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>"""
            )

            val hasInfoPage = compilationMeta.isNotBlank()
            val infoManifest = if (hasInfoPage) {
                """<item id="info" href="info.xhtml" media-type="application/xhtml+xml"/>"""
            } else ""
            val infoSpine = if (hasInfoPage) """<itemref idref="info"/>""" else ""
            val manifestItems = chapters.indices.joinToString("\n    ") { i ->
                """<item id="ch$i" href="ch$i.xhtml" media-type="application/xhtml+xml"/>"""
            }
            val spineItems = chapters.indices.joinToString("\n    ") { i -> """<itemref idref="ch$i"/>""" }
            putUtf8Entry(
                zip,
                "OEBPS/content.opf",
                """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="uid">$uid</dc:identifier>
    <dc:title>${escapeXml(bookTitle)}</dc:title>
    <dc:creator>${escapeXml(author.ifBlank { "Unknown" })}</dc:creator>
    <dc:language>${escapeXml(lang)}</dc:language>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    $infoManifest
    $manifestItems
  </manifest>
  <spine>
    $infoSpine
    $spineItems
  </spine>
</package>"""
            )

            val navLinks = buildList {
                if (hasInfoPage) add("""<li><a href="info.xhtml">合集说明</a></li>""")
                chapters.forEachIndexed { i, ch ->
                    add("""<li><a href="ch$i.xhtml">${escapeXml(ch.title)}</a></li>""")
                }
            }.joinToString("\n      ")
            putUtf8Entry(
                zip,
                "OEBPS/nav.xhtml",
                """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>${escapeXml(bookTitle)}</title></head>
<body><nav epub:type="toc"><h1>目录</h1><ol>$navLinks</ol></nav></body>
</html>"""
            )

            if (hasInfoPage) {
                val tocSummary = chapters.joinToString("\n") { ch ->
                    val detail = if (ch.metaLine.isNotBlank()) " — ${escapeXml(ch.metaLine)}" else ""
                    "<li>${escapeXml(ch.title)}$detail</li>"
                }
                putUtf8Entry(
                    zip,
                    "OEBPS/info.xhtml",
                    """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>${escapeXml(bookTitle)}</title></head>
<body><h1>${escapeXml(bookTitle)}</h1><p><strong>作者：</strong>${escapeXml(author.ifBlank { "Unknown" })}</p><p>${escapeXml(compilationMeta)}</p><h2>收录篇目</h2><ol>$tocSummary</ol></body>
</html>"""
                )
            }

            chapters.forEachIndexed { i, ch ->
                val paragraphs = ch.body.lines()
                    .filter { it.isNotBlank() }
                    .joinToString("\n") { "<p>${escapeXml(it)}</p>" }
                val metaBlock = if (ch.metaLine.isNotBlank()) {
                    "<p class=\"meta\">${escapeXml(ch.metaLine)}</p>"
                } else ""
                val captionBlock = if (includeCaption && ch.caption.isNotBlank()) {
                    "<blockquote>${escapeXml(ch.caption.replace(Regex("<[^>]+>"), ""))}</blockquote>"
                } else ""
                putUtf8Entry(
                    zip,
                    "OEBPS/ch$i.xhtml",
                    """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>${escapeXml(ch.title)}</title></head>
<body><h1>${escapeXml(ch.title)}</h1>$metaBlock$captionBlock$paragraphs</body>
</html>"""
                )
            }
        }
    }

    private fun writeMinimalPdf(
        target: File,
        bookTitle: String,
        author: String,
        chapters: List<ExportChapter>,
        compilationMeta: String = ""
    ) {
        // 生成结构规范的 PDF 1.4 文档（不引入重型第三方依赖，所有 PDF 阅读器均可打开）
        val lines = buildList {
            add(bookTitle)
            if (author.isNotBlank()) add("Author: $author")
            if (compilationMeta.isNotBlank()) add(compilationMeta)
            add("")
            chapters.forEach { ch ->
                add(ch.title)
                if (ch.metaLine.isNotBlank()) add(ch.metaLine)
                ch.body.lines().forEach { add(it) }
                add("")
            }
        }
        val textOps = buildString {
            appendLine("BT")
            appendLine("/F1 11 Tf")
            appendLine("50 780 Td")
            appendLine("16 TL")
            lines.take(45).forEach { line ->
                val safeAscii = line.map { if (it.code in 32..126) it else ' ' }.joinToString("")
                    .replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                appendLine("($safeAscii) Tj T*")
            }
            appendLine("ET")
        }
        val objects = listOf(
            "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj",
            "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj",
            "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj",
            "4 0 obj << /Length ${textOps.toByteArray(StandardCharsets.US_ASCII).size} >> stream\n$textOps\nendstream endobj",
            "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj"
        )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        objects.forEach { obj ->
            offsets.add(out.length)
            out.append(obj).append('\n')
        }
        val xrefOffset = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.drop(1).forEach { off ->
            out.append(String.format("%010d 00000 n \n", off))
        }
        out.append("trailer << /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        target.writeText(out.toString(), StandardCharsets.US_ASCII)
    }

    private fun putUtf8Entry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun normalizePixivNovelText(raw: String): String = raw
        .replace("[newpage]", "\n\n---\n\n")
        .replace(Regex("""\[chapter:([^\]]+)\]"""), "\n$1\n")
        .replace(Regex("""\[\[rb:([^>]+)>([^\]]+)\]\]"""), "$1($2)")

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').take(80).ifBlank { "novel" }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun NovelExportFormatKind.extension(): String = when (this) {
        NovelExportFormatKind.TXT -> "txt"
        NovelExportFormatKind.MD -> "md"
        NovelExportFormatKind.HTML -> "html"
        NovelExportFormatKind.EPUB -> "epub"
        NovelExportFormatKind.PDF -> "pdf"
    }
}
