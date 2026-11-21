package org.ptilo.core.domain.download

/** A compiled Shaft template using Ptilo's platform-neutral inputs and outputs. */
expect class Template {
    val source: String

    fun render(meta: ItemMeta, ext: String, numbering: PageNumbering = PageNumbering()): RelativePath

    companion object {
        fun compile(source: String): Template
    }
}
