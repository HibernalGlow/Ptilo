package org.ptilo.core.domain.download

import org.ptilo.core.domain.DateGroupingMode
import org.ptilo.core.domain.DateGroupingSource
import org.ptilo.core.domain.DownloadSettings
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis

data class DownloadPathContext(
    val id: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val page: Int = 0,
    val totalPages: Int = 1,
    val width: Int? = null,
    val height: Int? = null,
    val isR18: Boolean = false,
    val isR18G: Boolean = false,
    val isAi: Boolean = false,
    val isOriginal: Boolean = false,
    val isAnimated: Boolean = false,
    val seriesTitle: String? = null,
    val tags: List<String> = emptyList(),
    val createdAtMillis: Long = 0L,
    val downloadedAtMillis: Long = currentTimeMillis(),
) {
    fun toItemMeta(): ItemMeta = ItemMeta(
        id = id,
        title = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "illust_$id" },
        author = Author(
            id = authorId,
            name = authorName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "author" },
        ),
        createdAt = createdAtMillis,
        page = page,
        totalPages = totalPages,
        width = width,
        height = height,
        flags = buildSet {
            if (isR18 || isR18G) add(Flag.R18)
            if (isAi) add(Flag.AI)
            if (isOriginal) add(Flag.Original)
            if (isAnimated) add(Flag.Animated)
            if (seriesTitle != null) add(Flag.Series)
        },
        seriesTitle = seriesTitle,
    )

    companion object {
        fun fromIllust(
            illust: PixivIllust,
            page: Int = 0,
            downloadedAtMillis: Long = currentTimeMillis(),
        ): DownloadPathContext {
            val tagNames = illust.tags.mapNotNull { it.name.trim().takeIf(String::isNotEmpty) }
            val isOriginalTag = tagNames.any {
                it.equals("オリジナル", ignoreCase = true) || it.equals("original", ignoreCase = true)
            }
            return DownloadPathContext(
                id = illust.id,
                title = illust.title,
                authorId = illust.user.id,
                authorName = illust.user.name,
                page = page,
                totalPages = illust.pageUrls.size.coerceAtLeast(illust.pageCount).coerceAtLeast(1),
                width = illust.width.takeIf { it > 0 },
                height = illust.height.takeIf { it > 0 },
                isR18 = illust.isR18,
                isR18G = illust.xRestrict >= 2 || tagNames.any { it.equals("R-18G", ignoreCase = true) },
                isAi = illust.isAi,
                isOriginal = isOriginalTag,
                isAnimated = illust.isUgoira,
                seriesTitle = illust.seriesTitle,
                tags = tagNames,
                createdAtMillis = parseIsoDateToEpochMillis(illust.createDate),
                downloadedAtMillis = downloadedAtMillis,
            )
        }
    }
}

data class DownloadPathPreview(
    val relativeDirectory: String,
    val fileName: String,
    val relativePath: String,
    val effectiveDirectoryTemplate: String,
    val effectiveFullTemplate: String,
)

enum class DirectoryTemplatePreset(
    val id: String,
    val displayName: String,
    val description: String,
    val template: String,
) {
    RECOMMENDED_AUTHOR_FIRST(
        id = "recommended_author_first",
        displayName = "按年月 · 作者优先（推荐）",
        description = "2026/11/作者_ID/AI/R-18/",
        template = "{downloaded:yyyy}/{downloaded:MM}/{author}_{author_id}/[?AI:AI/][?R18:R-18/]",
    ),
    DAILY_AUTHOR_FIRST(
        id = "daily_author_first",
        displayName = "按年月日 · 作者优先",
        description = "2026/11/22/作者_ID/AI/R-18/",
        template = "{downloaded:yyyy}/{downloaded:MM}/{downloaded:dd}/{author}_{author_id}/[?AI:AI/][?R18:R-18/]",
    ),
    YEARLY_AUTHOR_FIRST(
        id = "yearly_author_first",
        displayName = "按年份 · 作者优先",
        description = "2026/作者_ID/AI/R-18/",
        template = "{downloaded:yyyy}/{author}_{author_id}/[?AI:AI/][?R18:R-18/]",
    ),
    AUTHOR_ONLY(
        id = "author_only",
        displayName = "不按日期 · 作者优先",
        description = "作者_ID/AI/R-18/",
        template = "{author}_{author_id}/[?AI:AI/][?R18:R-18/]",
    ),
    WORK_FOLDER_PER_ILLUST(
        id = "work_folder_per_illust",
        displayName = "按年月 · 作者 · 作品独立文件夹",
        description = "2026/11/作者_ID/AI/R-18/标题_ID/",
        template = "{downloaded:yyyy}/{downloaded:MM}/{author}_{author_id}/[?AI:AI/][?R18:R-18/]{title}_{id}/",
    ),
}

object DownloadPathPlanner {

    private val downloadedVarRegex = Regex("""\{downloaded(?::([^}]+))?\}""")
    private val createdVarRegex = Regex("""\{created(?::([^}]+))?\}""")
    private val tagsVarRegex = Regex("""\{tags\}""")
    private val r18gConditionRegex = Regex("""\[\?(!?)R18G:([^\]]*)\]""")

    fun resolveRoot(
        settings: PtiloSettings,
        overrideDir: String? = null,
        fileSystem: PlatformFileSystem,
    ): String {
        val base = overrideDir?.takeIf { it.isNotBlank() }
            ?: settings.illustPath.takeIf { it.isNotBlank() }
            ?: settings.desktopDownloadDir.takeIf { it.isNotBlank() }
            ?: fileSystem.defaultDownloadsDir()
        return fileSystem.ensureDirectory(base)
    }

    fun resolveRoot(
        settings: DownloadSettings,
        overrideDir: String? = null,
        fileSystem: PlatformFileSystem,
    ): String {
        val base = overrideDir?.takeIf { it.isNotBlank() }
            ?: settings.illustPath.takeIf { it.isNotBlank() }
            ?: settings.desktopDownloadDir.takeIf { it.isNotBlank() }
            ?: fileSystem.defaultDownloadsDir()
        return fileSystem.ensureDirectory(base)
    }

    fun effectiveDirectoryTemplate(settings: DownloadSettings): String {
        if (settings.directoryTemplate.isNotBlank()) {
            return settings.directoryTemplate.trim().trim('/')
        }
        val parts = mutableListOf<String>()
        if (settings.dateGroupingMode != DateGroupingMode.NONE) {
            val varName = settings.dateGroupingSource.variableName
            val dateExpr = settings.dateGroupingMode.pattern.replace("{date:", "{$varName:")
            parts.add(dateExpr)
        }
        if (settings.saveForSeparateAuthorStatus != 0) {
            parts.add("{author}_{author_id}")
        }
        if (settings.AIDivideSave) {
            parts.add("[?AI:AI/]")
        }
        if (settings.r18DivideSave) {
            parts.add("[?R18:R-18/]")
        }
        if (settings.createIllustSubfolder) {
            parts.add("{title}_{id}")
        }
        return parts.joinToString("/").replace(Regex("/+"), "/").trim('/')
    }

    fun effectiveFullTemplate(settings: DownloadSettings): String {
        val dir = effectiveDirectoryTemplate(settings)
        val file = settings.fileNameTemplate.trim().trimStart('/').ifBlank { "{id}_{title}_p{page}" }
        return if (dir.isBlank()) file else "$dir/$file"
    }

    fun resolveCondition(conditionName: String, context: DownloadPathContext): Boolean {
        val trimmed = conditionName.trim()
        val negated = trimmed.startsWith("!")
        val name = if (negated) trimmed.substring(1).trim() else trimmed
        val matched = when (name.uppercase()) {
            "AI" -> context.isAi
            "R18" -> context.isR18
            "R18G" -> context.isR18G
            "ORIGINAL" -> context.isOriginal
            "ANIMATED" -> context.isAnimated
            "SERIES" -> context.seriesTitle != null
            else -> false
        }
        return if (negated) !matched else matched
    }

    fun resolveDirectory(
        settings: DownloadSettings,
        context: DownloadPathContext,
    ): String {
        val dirTemplate = effectiveDirectoryTemplate(settings)
        if (dirTemplate.isBlank()) return ""
        val sentinelTemplate = "$dirTemplate/__ptilo_dir_probe__"
        val preprocessed = preprocessTemplate(sentinelTemplate, context)
        val rendered = planIllustDownloadPath(
            template = preprocessed,
            meta = context.toItemMeta(),
            extension = "tmp",
            numbering = PageNumbering(settings.downloadPageIndexFrom1, settings.downloadPadPageNumber),
            overwrite = OverwritePolicy.Replace,
        ).relativePath
        val lastSlash = rendered.lastIndexOf('/')
        return if (lastSlash > 0) rendered.substring(0, lastSlash) else ""
    }

    fun resolveFileName(
        settings: DownloadSettings,
        context: DownloadPathContext,
        extension: String,
        overwrite: OverwritePolicy = settings.downloadOverwritePolicy,
        exists: (String) -> Boolean = { false },
    ): IllustDownloadPath {
        val fileTemplate = settings.fileNameTemplate.trim().trimStart('/').ifBlank { "{id}_{title}_p{page}" }
        val preprocessed = preprocessTemplate(fileTemplate, context)
        return planIllustDownloadPath(
            template = preprocessed,
            meta = context.toItemMeta(),
            extension = extension,
            numbering = PageNumbering(settings.downloadPageIndexFrom1, settings.downloadPadPageNumber),
            overwrite = overwrite,
            exists = exists,
        )
    }

    fun plan(
        settings: DownloadSettings,
        context: DownloadPathContext,
        extension: String,
        overwrite: OverwritePolicy = settings.downloadOverwritePolicy,
        exists: (String) -> Boolean = { false },
    ): IllustDownloadPath {
        val fullTemplate = effectiveFullTemplate(settings)
        val preprocessed = preprocessTemplate(fullTemplate, context)
        return planIllustDownloadPath(
            template = preprocessed,
            meta = context.toItemMeta(),
            extension = extension,
            numbering = PageNumbering(settings.downloadPageIndexFrom1, settings.downloadPadPageNumber),
            overwrite = overwrite,
            exists = exists,
        )
    }

    fun preview(
        settings: DownloadSettings,
        sampleContext: DownloadPathContext = defaultSampleContext(),
        extension: String = "jpg",
    ): DownloadPathPreview {
        val dirTpl = effectiveDirectoryTemplate(settings)
        val fullTpl = effectiveFullTemplate(settings)
        val planned = plan(settings, sampleContext, extension, OverwritePolicy.Replace)
        val rel = planned.relativePath
        val lastSlash = rel.lastIndexOf('/')
        val relDir = if (lastSlash > 0) rel.substring(0, lastSlash) else ""
        val fileName = if (lastSlash >= 0) rel.substring(lastSlash + 1) else rel
        return DownloadPathPreview(
            relativeDirectory = relDir,
            fileName = fileName,
            relativePath = rel,
            effectiveDirectoryTemplate = dirTpl,
            effectiveFullTemplate = fullTpl,
        )
    }

    fun defaultSampleContext(): DownloadPathContext = DownloadPathContext(
        id = 123456L,
        title = "示例作品",
        authorId = 7890L,
        authorName = "示例画师",
        page = 0,
        totalPages = 3,
        width = 1920,
        height = 1080,
        isR18 = true,
        isR18G = false,
        isAi = true,
        isOriginal = true,
        isAnimated = false,
        tags = listOf("オリジナル", "風景", "AIイラスト"),
        createdAtMillis = parseIsoDateToEpochMillis("2026-10-15T12:00:00+09:00"),
        downloadedAtMillis = currentTimeMillis(),
    )

    internal fun preprocessTemplate(template: String, context: DownloadPathContext): String {
        var out = template
        out = r18gConditionRegex.replace(out) { match ->
            val negated = match.groupValues[1] == "!"
            val body = match.groupValues[2]
            val active = if (negated) !context.isR18G else context.isR18G
            if (active) body else ""
        }
        out = downloadedVarRegex.replace(out) { match ->
            val pattern = match.groupValues[1].takeIf { it.isNotBlank() } ?: "yyyy-MM-dd"
            scrubSegment(formatEpochMillis(context.downloadedAtMillis, pattern))
        }
        out = createdVarRegex.replace(out) { match ->
            val pattern = match.groupValues[1].takeIf { it.isNotBlank() } ?: "yyyyMMdd_HHmmss"
            val ts = context.createdAtMillis.takeIf { it > 0L } ?: context.downloadedAtMillis
            scrubSegment(formatEpochMillis(ts, pattern))
        }
        out = tagsVarRegex.replace(out) {
            val joined = context.tags.take(5).joinToString("_")
            scrubSegment(joined)
        }
        return out.replace(Regex("/+"), "/").trimStart('/')
    }

    private fun scrubSegment(raw: String): String =
        raw.replace('/', '_').replace('\\', '_').replace(Regex("[*?\"<>|:]"), "_")
}
