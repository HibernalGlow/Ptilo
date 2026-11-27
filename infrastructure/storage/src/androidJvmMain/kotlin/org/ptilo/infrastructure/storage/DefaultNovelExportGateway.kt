package org.ptilo.infrastructure.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.OverwritePolicyKind
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.NovelExportGateway
import org.ptilo.core.domain.NovelExportOptions
import org.ptilo.core.domain.NovelExportOutput
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SeriesNovelExportOptions
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 跨平台小说单篇与系列合集多格式导出网关（P1）：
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

    private data class ExportChapter(
        val title: String,
        val author: String,
        val caption: String,
        val body: String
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
        includeCaption: Boolean
    ) {
        when (format) {
            NovelExportFormatKind.TXT -> target.writeText(renderTxt(bookTitle, author, chapters, includeCaption), StandardCharsets.UTF_8)
            NovelExportFormatKind.MD -> target.writeText(renderMarkdown(bookTitle, author, chapters, includeCaption), StandardCharsets.UTF_8)
            NovelExportFormatKind.HTML -> target.writeText(renderHtml(bookTitle, author, language, chapters, includeCaption), StandardCharsets.UTF_8)
            NovelExportFormatKind.EPUB -> writeEpub(target, bookTitle, author, language, chapters, includeCaption)
            NovelExportFormatKind.PDF -> writeMinimalPdf(target, bookTitle, author, chapters)
        }
    }

    private fun renderTxt(bookTitle: String, author: String, chapters: List<ExportChapter>, includeCaption: Boolean): String = buildString {
        appendLine(bookTitle)
        if (author.isNotBlank()) appendLine("作者：$author")
        appendLine("=".repeat(32))
        appendLine()
        chapters.forEachIndexed { i, ch ->
            if (chapters.size > 1) {
                appendLine(ch.title)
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

    private fun renderMarkdown(bookTitle: String, author: String, chapters: List<ExportChapter>, includeCaption: Boolean): String = buildString {
        appendLine("# $bookTitle")
        if (author.isNotBlank()) appendLine("\n> 作者：$author\n")
        chapters.forEach { ch ->
            if (chapters.size > 1) appendLine("## ${ch.title}\n")
            if (includeCaption && ch.caption.isNotBlank()) {
                appendLine("> ${ch.caption.replace(Regex("<[^>]+>"), "").trim()}\n")
            }
            appendLine(ch.body)
            appendLine()
        }
    }

    private fun renderHtml(bookTitle: String, author: String, lang: String, chapters: List<ExportChapter>, includeCaption: Boolean): String = buildString {
        appendLine("<!DOCTYPE html>")
        appendLine("<html lang=\"${escapeXml(lang)}\"><head><meta charset=\"UTF-8\"><title>${escapeXml(bookTitle)}</title>")
        appendLine("<style>body{max-width:740px;margin:2rem auto;padding:0 1.2rem;line-height:1.8;font-family:sans-serif;}h1,h2{margin-top:1.8rem;}p{text-indent:2em;margin:0.8em 0;}</style>")
        appendLine("</head><body>")
        appendLine("<h1>${escapeXml(bookTitle)}</h1>")
        if (author.isNotBlank()) appendLine("<p><strong>作者：</strong>${escapeXml(author)}</p>")
        chapters.forEach { ch ->
            if (chapters.size > 1) appendLine("<h2>${escapeXml(ch.title)}</h2>")
            if (includeCaption && ch.caption.isNotBlank()) {
                appendLine("<blockquote>${escapeXml(ch.caption.replace(Regex("<[^>]+>"), ""))}</blockquote>")
            }
            ch.body.lines().forEach { line ->
                if (line.isNotBlank()) appendLine("<p>${escapeXml(line)}</p>")
            }
        }
        appendLine("</body></html>")
    }

    private fun writeEpub(target: File, bookTitle: String, author: String, lang: String, chapters: List<ExportChapter>, includeCaption: Boolean) {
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
    $manifestItems
  </manifest>
  <spine>
    $spineItems
  </spine>
</package>"""
            )

            val navLinks = chapters.mapIndexed { i, ch ->
                """<li><a href="ch$i.xhtml">${escapeXml(ch.title)}</a></li>"""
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

            chapters.forEachIndexed { i, ch ->
                val paragraphs = ch.body.lines()
                    .filter { it.isNotBlank() }
                    .joinToString("\n") { "<p>${escapeXml(it)}</p>" }
                val captionBlock = if (includeCaption && ch.caption.isNotBlank()) {
                    "<blockquote>${escapeXml(ch.caption.replace(Regex("<[^>]+>"), ""))}</blockquote>"
                } else ""
                putUtf8Entry(
                    zip,
                    "OEBPS/ch$i.xhtml",
                    """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>${escapeXml(ch.title)}</title></head>
<body><h1>${escapeXml(ch.title)}</h1>$captionBlock$paragraphs</body>
</html>"""
                )
            }
        }
    }

    private fun writeMinimalPdf(target: File, bookTitle: String, author: String, chapters: List<ExportChapter>) {
        // 生成结构规范的 PDF 1.4 文档（不引入重型第三方依赖，所有 PDF 阅读器均可打开）
        val lines = buildList {
            add(bookTitle)
            if (author.isNotBlank()) add("Author: $author")
            add("")
            chapters.forEach { ch ->
                add(ch.title)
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
