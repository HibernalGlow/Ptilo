package org.ptilo.core.domain.download

/**
 * Ptilo 下载设置 → 相对路径的桥接层。
 *
 * 上游 Shaft 的模板引擎支持变量、条件块、页码补零、系列变量、非法字符清理与损坏模板
 * 兜底；Ptilo 的 `PtiloSettings.fileNameTemplate` 直接复用这套语法。本对象负责把
 * 扁平的设置参数组装成 [ItemMeta]，通过 Shaft 渲染保存路径。
 *
 * 约定：模板若已含扩展名（如 `.{ext}` 或 `.gif`），结果原样保留；否则追加 `.{ext}`，
 * 以兼容 Ptilo 旧默认模板 `{id}_{title}_p{page}`（不含 `{ext}`）。
 */
object DownloadNaming {

    fun renderIllustPath(
        template: String,
        id: Long,
        title: String,
        pageIndex: Int,
        totalPages: Int,
        ext: String,
        authorName: String = "",
        authorId: Long = 0L,
        isR18: Boolean = false,
        isAi: Boolean = false,
        pageIndexFrom1: Boolean = true,
        padPageNumber: Boolean = false,
    ): String {
        val flags = buildSet {
            if (isR18) add(Flag.R18)
            if (isAi) add(Flag.AI)
        }
        val meta = ItemMeta(
            id = id,
            title = title,
            author = Author(id = authorId, name = authorName),
            page = pageIndex,
            totalPages = totalPages,
            flags = flags,
        )
        return planIllustDownloadPath(
            template = template,
            meta = meta,
            extension = ext,
            numbering = PageNumbering(indexFrom1 = pageIndexFrom1, padded = padPageNumber),
        ).relativePath
    }

    fun renderNovelPath(
        template: String,
        id: Long,
        title: String,
        authorName: String = "",
        authorId: Long = 0L,
        ext: String = "txt",
    ): String {
        val meta = ItemMeta(
            id = id,
            title = title,
            author = Author(id = authorId, name = authorName),
            totalPages = 1,
        )
        val rendered = SafeTemplateRender.render(
            source = template,
            bucket = Bucket.Novel,
            meta = meta,
            ext = ext,
            numbering = PageNumbering(),
        ).joinTo("/")
        val hasExt = ext.isNotEmpty() && rendered.endsWith(".$ext", ignoreCase = true)
        return if (hasExt) rendered else "$rendered.$ext"
    }

    fun renderUgoiraPath(
        template: String,
        id: Long,
        title: String,
        authorName: String = "",
        authorId: Long = 0L,
        ext: String = "gif",
    ): String {
        val bucket = when (ext.lowercase()) {
            "zip" -> Bucket.UgoiraZip
            "mp4" -> Bucket.UgoiraMp4
            else -> Bucket.UgoiraGif
        }
        val meta = ItemMeta(
            id = id,
            title = title,
            author = Author(id = authorId, name = authorName),
            totalPages = 1,
            flags = setOf(Flag.Animated),
        )
        val rendered = SafeTemplateRender.render(
            source = template,
            bucket = bucket,
            meta = meta,
            ext = ext,
            numbering = PageNumbering(),
        ).joinTo("/")
        val hasExt = ext.isNotEmpty() && rendered.endsWith(".$ext", ignoreCase = true)
        return if (hasExt) rendered else "$rendered.$ext"
    }
}
