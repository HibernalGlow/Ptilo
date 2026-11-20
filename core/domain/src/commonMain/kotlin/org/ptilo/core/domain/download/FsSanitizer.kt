package org.ptilo.core.domain.download

/**
 * 项目内唯一的文件系统路径段清理规则。
 *
 * 职责：
 *   - 用 `_` 替换非法字符（控制字符 + Windows/Linux 保留集）
 *   - 去掉每个段首尾的空白与点
 *   - 每个段按 UTF-8 字节数封顶 [MAX_SEGMENT_BYTES]，在末段（文件名）保留扩展名
 *   - 清空后的段用 [FALLBACK_SEGMENT] 兜底
 *
 * 在模板渲染之后应用，绝不与其他临时清理逻辑并行。
 *
 * 移植自上游 `ceui.pixiv.download.sanitize.FsSanitizer`。与上游的差异：用
 * `Char.code` 判断 UTF-16 代理对并按 code point 截断，替代 JVM 专有的
 * `Character.toChars` / `String.codePointAt`，以便在 `commonMain` 运行。
 */
object FsSanitizer {

    const val MAX_SEGMENT_BYTES = 200
    const val FALLBACK_SEGMENT = "_"

    private val ILLEGAL = Regex("[\\p{Cntrl}\\\\/:*?\"<>|]")

    fun clean(path: RelativePath): RelativePath =
        path.mapSegments { idx, seg -> cleanSegment(seg, preserveExtension = idx == path.segments.lastIndex) }

    fun cleanSegment(raw: String, preserveExtension: Boolean = false): String {
        // 先替换非法字符，再去掉首尾空白和点。Windows 拒绝尾随点/空格；ext4 上虽合法但
        // 不可见且易混淆，统一去掉。
        val scrubbed = ILLEGAL.replace(raw, "_").trim { it.isWhitespace() || it == '.' }
        if (scrubbed.isEmpty()) return FALLBACK_SEGMENT
        return capBytes(scrubbed, preserveExtension)
    }

    private fun capBytes(s: String, preserveExtension: Boolean): String {
        if (s.encodeToByteArray().size <= MAX_SEGMENT_BYTES) return s

        val dot = if (preserveExtension) s.lastIndexOf('.') else -1
        val rawExt = if (dot in 1 until s.length) s.substring(dot) else ""
        val stem = if (rawExt.isNotEmpty()) s.substring(0, dot) else s
        // 自定义模板可能产出比整个预算还长的扩展名。保留它的同时给主名预留至少 1 字节。
        val ext = if (rawExt.isNotEmpty()) truncateToBytes(rawExt, MAX_SEGMENT_BYTES - 1) else ""

        val extBytes = ext.encodeToByteArray().size
        val budget = (MAX_SEGMENT_BYTES - extBytes).coerceAtLeast(1)
        return truncateToBytes(stem, budget) + ext
    }

    private fun truncateToBytes(s: String, maxBytes: Int): String {
        val out = StringBuilder()
        var used = 0
        var index = 0
        while (index < s.length) {
            val code = s[index].code
            val highSurrogate = code in 0xD800..0xDBFF
            val nextLowSurrogate = index + 1 < s.length && s[index + 1].code in 0xDC00..0xDFFF
            val charCount = if (highSurrogate && nextLowSurrogate) 2 else 1
            val token = s.substring(index, index + charCount)
            val size = token.encodeToByteArray().size
            if (used + size > maxBytes) break
            out.append(token)
            used += size
            index += charCount
        }
        return out.toString().ifEmpty { FALLBACK_SEGMENT }
    }
}
