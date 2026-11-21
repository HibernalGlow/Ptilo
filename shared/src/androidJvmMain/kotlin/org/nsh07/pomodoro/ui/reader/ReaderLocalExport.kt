package org.nsh07.pomodoro.ui.reader

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.defaultPlatformFileSystem

internal actual fun exportReaderLocal(content: NovelReadDto, format: String, outputDir: String?): String {
    require(format in listOf("txt", "html", "epub")) { "不支持的格式：$format" }
    val fs = defaultPlatformFileSystem()
    val directory = fs.ensureDirectory(outputDir?.takeIf { it.isNotBlank() } ?: fs.defaultNovelsDir())
    val title = content.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(140).ifBlank { "novel" }
    val path = fs.joinPath(directory, "$title.$format")
    val xhtml = """<?xml version="1.0" encoding="UTF-8"?>
        |<html xmlns="http://www.w3.org/1999/xhtml"><head><title>${xml(content.title)}</title>
        |<meta charset="UTF-8"/><style>body{max-width:42em;margin:2em auto;padding:1em;line-height:1.7}p{white-space:pre-wrap}</style></head>
        |<body><h1>${xml(content.title)}</h1>${content.text.split('\n').joinToString("\n") { "<p>${xml(it)}</p>" }}</body></html>
    """.trimMargin()
    if (format == "txt") fs.writeText(path, content.text)
    else if (format == "html") fs.writeText(path, xhtml)
    else {
        val temporary = "$path.tmp"
        try {
            ZipOutputStream(File(temporary).outputStream()).use { zip ->
                val mime = "application/epub+zip".toByteArray()
                zip.putNextEntry(ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED; size = mime.size.toLong(); compressedSize = size
                    crc = CRC32().apply { update(mime) }.value
                }); zip.write(mime); zip.closeEntry()
                fun entry(name: String, value: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray(Charsets.UTF_8)); zip.closeEntry()
                }
                entry("META-INF/container.xml", """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
                entry("OEBPS/book.opf", """<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">urn:ptilo:${readerStorageKey(content.text)}</dc:identifier><dc:title>${xml(content.title)}</dc:title><dc:language>und</dc:language><meta property="dcterms:modified">${java.time.Instant.now().toString().substringBefore('.')}Z</meta></metadata><manifest><item id="body" href="body.xhtml" media-type="application/xhtml+xml"/><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/></manifest><spine><itemref idref="body"/></spine></package>""")
                entry("OEBPS/body.xhtml", xhtml)
                entry("OEBPS/nav.xhtml", """<?xml version="1.0"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>目录</title></head><body><nav epub:type="toc"><ol><li><a href="body.xhtml">${xml(content.title)}</a></li></ol></nav></body></html>""")
            }
            java.nio.file.Files.move(File(temporary).toPath(), File(path).toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally { File(temporary).delete() }
    }
    return path
}
private fun xml(text: String): String = text.filter { it == '\n' || it == '\r' || it == '\t' || it >= ' ' }
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
