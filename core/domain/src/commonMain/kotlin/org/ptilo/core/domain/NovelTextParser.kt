package org.ptilo.core.domain


/**
 * Pixiv 小说标记语法解析与本地 TXT 转换工具。
 * 支持 [newpage], [chapter:xxx], [jump:xxx], [pixivimage:xxx], [uploadedimage:xxx], [[rb:kanji > ruby]] 等语法。
 */
object NovelTextParser {

    private val chapterRegex = Regex("""\[chapter:(.+?)]""")
    private val jumpRegex = Regex("""\[jump:(\d+)]""")
    private val pixivImageRegex = Regex("""\[pixivimage:(\d+)(?:-(\d+))?]""")
    private val uploadedImageRegex = Regex("""\[uploadedimage:(\d+)]""")
    private val rubyRegex = Regex("""\[\[rb:(.+?)\s*>\s*(.+?)]]""")
    private val altRubyRegex = Regex("""\[rb:(.+?),(.*?)]""")
    private const val NEWPAGE_TAG = "[newpage]"

    private val singleQuotesRegex = Regex("""['‘’]""")
    private val digitRegex = Regex("""\d""")

    /**
     * 清理章节标题中可能包含的多余直弯单引号（Pixiv 导出常见问题）。
     */
    fun cleanChapterTitle(raw: String): String {
        val s = raw.trim()
        return if (digitRegex.containsMatchIn(s)) {
            s.replace(singleQuotesRegex, "").trim()
        } else {
            s
        }
    }

    /**
     * 将带有 Pixiv 标记的原始正文转换为干净、适合阅读的纯文本。
     * @param renderRubyAsParentheses 是否将注音转换为 "汉字(注音)" 格式，默认 true；为 false 时仅保留汉字。
     */
    fun toPlainText(rawText: String, renderRubyAsParentheses: Boolean = true): String {
        if (rawText.isBlank()) return ""
        val sb = StringBuilder(rawText.length)
        val lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split('\n')

        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed == NEWPAGE_TAG -> {
                    sb.append("\n--------------------\n\n")
                }
                chapterRegex.containsMatchIn(trimmed) -> {
                    val m = chapterRegex.find(trimmed)
                    val title = cleanChapterTitle(m?.groupValues?.getOrNull(1).orEmpty())
                    sb.append("\n【").append(title).append("】\n\n")
                }
                jumpRegex.matchEntire(trimmed) != null -> {
                    val target = jumpRegex.matchEntire(trimmed)!!.groupValues[1]
                    sb.append("[跳转至第 ").append(target).append(" 页]\n")
                }
                pixivImageRegex.containsMatchIn(trimmed) -> {
                    val m = pixivImageRegex.find(trimmed)!!
                    val id = m.groupValues[1]
                    val page = m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { "-p$it" }.orEmpty()
                    sb.append("[插画: pixiv #").append(id).append(page).append("]\n")
                }
                uploadedImageRegex.containsMatchIn(trimmed) -> {
                    val m = uploadedImageRegex.find(trimmed)!!
                    sb.append("[插画: image #").append(m.groupValues[1]).append("]\n")
                }
                else -> {
                    var processed = line
                    processed = rubyRegex.replace(processed) { match ->
                        val kanji = match.groupValues[1]
                        val ruby = match.groupValues[2]
                        if (renderRubyAsParentheses) "$kanji($ruby)" else kanji
                    }
                    processed = altRubyRegex.replace(processed) { match ->
                        val kanji = match.groupValues[1]
                        val ruby = match.groupValues[2]
                        if (renderRubyAsParentheses) "$kanji($ruby)" else kanji
                    }
                    sb.append(processed).append('\n')
                }
            }
        }
        return sb.toString().trimEnd()
    }

    /**
     * 将带有 Pixiv 标记的原始正文转换为 Markdown 格式。
     */
    fun toMarkdown(rawText: String, title: String = "", author: String = ""): String {
        val sb = StringBuilder()
        if (title.isNotBlank()) {
            sb.append("# ").append(title).append("\n\n")
        }
        if (author.isNotBlank()) {
            sb.append("> 作者：").append(author).append("\n\n")
        }

        val lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed == NEWPAGE_TAG -> {
                    sb.append("\n---\n\n")
                }
                chapterRegex.containsMatchIn(trimmed) -> {
                    val m = chapterRegex.find(trimmed)
                    val chTitle = cleanChapterTitle(m?.groupValues?.getOrNull(1).orEmpty())
                    sb.append("\n## ").append(chTitle).append("\n\n")
                }
                jumpRegex.matchEntire(trimmed) != null -> {
                    val target = jumpRegex.matchEntire(trimmed)!!.groupValues[1]
                    sb.append("\n*⏩ [跳转至第 ").append(target).append(" 页](#page-").append(target).append(")*\n\n")
                }
                pixivImageRegex.containsMatchIn(trimmed) -> {
                    val m = pixivImageRegex.find(trimmed)!!
                    sb.append("\n![Pixiv Illust](https://pixiv.re/").append(m.groupValues[1]).append(".jpg)\n\n")
                }
                uploadedImageRegex.containsMatchIn(trimmed) -> {
                    sb.append("\n> [图片 #").append(uploadedImageRegex.find(trimmed)!!.groupValues[1]).append("]\n\n")
                }
                else -> {
                    var processed = line
                    processed = rubyRegex.replace(processed) { match ->
                        "<ruby>${match.groupValues[1]}<rt>${match.groupValues[2]}</rt></ruby>"
                    }
                    processed = altRubyRegex.replace(processed) { match ->
                        "<ruby>${match.groupValues[1]}<rt>${match.groupValues[2]}</rt></ruby>"
                    }
                    sb.append(processed).append("\n\n")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    /**
     * 将文本按章节切分。若文本不含 [chapter:]，则尝试以 [newpage] 或整篇作为单章。
     */
    fun splitChapters(rawText: String): List<ParsedNovelChapter> {
        val lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val chapters = mutableListOf<ParsedNovelChapter>()
        var currentTitle = "序章 / 前言"
        val currentLines = mutableListOf<String>()
        var pageCount = 1

        for (line in lines) {
            val trimmed = line.trim()
            if (chapterRegex.containsMatchIn(trimmed)) {
                if (currentLines.isNotEmpty()) {
                    chapters.add(
                        ParsedNovelChapter(
                            title = currentTitle,
                            text = toPlainText(currentLines.joinToString("\n")),
                            pageIndex = pageCount
                        )
                    )
                    currentLines.clear()
                }
                val m = chapterRegex.find(trimmed)
                currentTitle = cleanChapterTitle(m?.groupValues?.getOrNull(1).orEmpty())
            } else {
                if (trimmed == NEWPAGE_TAG) {
                    pageCount++
                }
                currentLines.add(line)
            }
        }

        if (currentLines.isNotEmpty() || chapters.isEmpty()) {
            chapters.add(
                ParsedNovelChapter(
                    title = if (chapters.isEmpty() && currentTitle == "序章 / 前言") "正文" else currentTitle,
                    text = toPlainText(currentLines.joinToString("\n")),
                    pageIndex = pageCount
                )
            )
        }

        return chapters
    }

    /**
     * 解析整篇小说文本为结构化文档。
     */
    fun parseText(rawText: String, title: String = "", author: String = ""): ParsedNovelDocument {
        val chapters = splitChapters(rawText)
        val plainText = toPlainText(rawText)
        return ParsedNovelDocument(
            title = title,
            author = author,
            chapters = chapters,
            rawText = rawText,
            plainText = plainText
        )
    }

    /**
     * 通过跨平台文件系统从本地 TXT 路径解析小说。
     */
    fun parseFilePath(
        path: String,
        fileSystem: PlatformFileSystem = defaultPlatformFileSystem(),
        fallbackTitle: String? = null
    ): ParsedNovelDocument {
        require(fileSystem.exists(path)) { "文件不存在: $path" }
        val rawText = fileSystem.readText(path)
        val baseName = fileSystem.fileName(path).substringBeforeLast('.')
        val inferredTitle = fallbackTitle ?: baseName
        return parseText(rawText, title = inferredTitle)
    }
}
