package org.ptilo.core.domain.download

/**
 * 编译后可复用的模板。通过 [compile] 构造——解析只做一次，渲染很廉价。
 *
 * 移植自上游 `ceui.pixiv.download.template.Template`。与上游的差异：去掉了对
 * `DownloadsRegistry.store.loadOrFallback().pageNumbering` 的全局单例依赖，改为显式
 * 传入 [PageNumbering]，以便在 KMP 核心层无平台单例依赖地复用。
 */
class Template private constructor(
    val source: String,
    private val nodes: List<TemplateNode>,
) {

    fun render(
        meta: ItemMeta,
        ext: String,
        numbering: PageNumbering = PageNumbering(),
    ): RelativePath {
        val out = StringBuilder(source.length + 32)
        val ctx = TemplateContext(meta, ext, numbering)
        nodes.forEach { it.render(ctx, out) }
        return RelativePath.parse(out.toString())
    }

    override fun toString(): String = "Template($source)"

    companion object {
        fun compile(source: String): Template {
            val parsed = TemplateParser(source).parseAll()
            return Template(source, parsed)
        }
    }
}
