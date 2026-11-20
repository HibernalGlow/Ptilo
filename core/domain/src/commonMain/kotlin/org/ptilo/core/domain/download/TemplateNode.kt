package org.ptilo.core.domain.download

/**
 * 模板 `[?...:...]` 条件块支持的判断。闭集——新增能力应加变体而不是字符串匹配。
 *
 * 移植自上游 `ceui.pixiv.download.template.Condition`。
 */
sealed interface Condition {
    data class Flag(val name: String, val negated: Boolean = false) : Condition
    data class PageGreaterThan(val threshold: Int, val negated: Boolean = false) : Condition

    companion object {
        fun parse(raw: String): Condition {
            val trimmed = raw.trim()
            val negated = trimmed.startsWith("!")
            val body = if (negated) trimmed.removePrefix("!").trim() else trimmed
            if (body.startsWith("p>")) {
                val n = body.removePrefix("p>").trim().toIntOrNull()
                    ?: error("Invalid condition: '$raw'")
                return PageGreaterThan(n, negated)
            }
            require(body.isNotEmpty()) { "Empty condition: '$raw'" }
            return Flag(body, negated)
        }
    }
}

/**
 * 编译后模板的 AST（解释器模式）：每个节点知道自己如何对 [TemplateContext] 渲染。
 *
 * 移植自上游 `ceui.pixiv.download.template.TemplateNode`。
 */
sealed interface TemplateNode {

    fun render(ctx: TemplateContext, out: StringBuilder)

    data class Literal(val text: String) : TemplateNode {
        override fun render(ctx: TemplateContext, out: StringBuilder) {
            out.append(text)
        }
    }

    data class Variable(val name: String, val format: String? = null) : TemplateNode {
        override fun render(ctx: TemplateContext, out: StringBuilder) {
            out.append(ctx.resolveVariable(name, format))
        }
    }

    data class Conditional(val condition: Condition, val body: List<TemplateNode>) : TemplateNode {
        override fun render(ctx: TemplateContext, out: StringBuilder) {
            if (ctx.evaluate(condition)) {
                body.forEach { it.render(ctx, out) }
            }
        }
    }
}
