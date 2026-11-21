package org.ptilo.core.domain.download

import ceui.pixiv.download.model.Author as ShaftAuthor
import ceui.pixiv.download.model.Flag as ShaftFlag
import ceui.pixiv.download.model.ItemMeta as ShaftItemMeta
import ceui.pixiv.download.sanitize.FsSanitizer as ShaftFsSanitizer
import ceui.pixiv.download.template.PageNumbering as ShaftPageNumbering
import ceui.pixiv.download.template.Template as ShaftTemplate
import java.time.Instant

actual class Template private constructor(private val shaft: ShaftTemplate) {
    actual val source: String get() = shaft.source

    actual fun render(meta: ItemMeta, ext: String, numbering: PageNumbering): RelativePath {
        val pageNumbering = ShaftPageNumbering(numbering.indexFrom1, numbering.padded)
        return RelativePath(shaft.render(meta.toShaft(), ext, pageNumbering).segments)
    }

    override fun toString(): String = shaft.toString()

    actual companion object {
        actual fun compile(source: String): Template = Template(ShaftTemplate.compile(source))
    }
}

internal actual fun cleanShaftPathSegment(raw: String, preserveExtension: Boolean): String =
    ShaftFsSanitizer.cleanSegment(raw, preserveExtension)

internal fun ItemMeta.toShaft() = ShaftItemMeta(
    id = id,
    title = title,
    author = ShaftAuthor(author.id, author.name),
    createdAt = Instant.ofEpochMilli(createdAt),
    page = page,
    totalPages = totalPages,
    width = width,
    height = height,
    flags = flags.mapTo(mutableSetOf()) { ShaftFlag.valueOf(it.name) },
    seriesTitle = seriesTitle,
    seriesOrder = seriesOrder,
    seriesTotal = seriesTotal,
)
