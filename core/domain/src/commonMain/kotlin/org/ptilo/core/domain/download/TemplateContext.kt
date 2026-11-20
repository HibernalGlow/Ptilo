package org.ptilo.core.domain.download

/**
 * 渲染期变量与条件查表。`resolveVariable` 返回的值已剔除 `/` 与 `\`，保证最终路径
 * 里的目录分隔符只来自模板字面量，避免标题里的斜杠把文件写到上层目录。
 *
 * 移植自上游 `ceui.pixiv.download.template.TemplateContext`。
 *
 * 与上游的差异：上游用 `java.time.ZoneId` + `DateTimeFormatter` + `ConcurrentHashMap`，
 * 这些在 KMP `commonMain` 不可用。这里改为纯算术的 UTC 时间格式化（支持 yyyy/MM/dd/
 * HH/mm/ss 等常见 token），并以无锁的普通 Map 做 formatter 缓存。日期变量主要服务
 * 备份 / 日志文件名，UTC 与本地时区的差异对文件名可用性无实质影响。
 */
class TemplateContext(
    val meta: ItemMeta,
    val ext: String,
    private val numbering: PageNumbering = PageNumbering(),
) {

    fun resolveVariable(name: String, format: String?): String {
        val pageOffset = if (numbering.indexFrom1) 1 else 0
        val raw = when (name) {
            "id" -> meta.id.toString()
            "title" -> meta.title
            "page" -> pageNumber((meta.page ?: 0) + pageOffset, format)
            // 兼容别名：旧模板里直接写 {page1}（永远 1-based）。
            "page1" -> pageNumber((meta.page ?: 0) + 1, format)
            "pages" -> meta.totalPages.toString()
            "ext" -> ext
            "author" -> meta.author.name
            "author_id" -> meta.author.id.toString()
            // 系列变量：不在系列中 / 拿不到时渲染成空串，RelativePath.parse 会折叠空段。
            "series" -> meta.seriesTitle.orEmpty()
            "series_order" -> meta.seriesOrder?.let { orderNumber(it, format) }.orEmpty()
            "chapters" -> meta.seriesTotal?.toString().orEmpty()
            "w" -> meta.width?.toString().orEmpty()
            "h" -> meta.height?.toString().orEmpty()
            "created" -> formatEpoch(meta.createdAt, format ?: DEFAULT_DATE_FORMAT)
            else -> error("Unknown variable '{$name}'")
        }
        return scrubSeparators(raw)
    }

    fun evaluate(condition: Condition): Boolean = when (condition) {
        is Condition.Flag -> {
            val flag = Flag.entries.firstOrNull { it.name.equals(condition.name, ignoreCase = true) }
                ?: error("Unknown flag '${condition.name}' in condition")
            val present = meta.has(flag)
            if (condition.negated) !present else present
        }
        is Condition.PageGreaterThan -> {
            val result = meta.totalPages > condition.threshold
            if (condition.negated) !result else result
        }
    }

    private fun pageNumber(value: Int, format: String?): String =
        value.toString().padStart(explicitWidth(format) ?: autoWidth(), '0')

    private fun orderNumber(value: Int, format: String?): String =
        value.toString().padStart(explicitWidth(format) ?: seriesOrderAutoWidth(), '0')

    private fun seriesOrderAutoWidth(): Int {
        if (!numbering.padded) return 1
        val highest = maxOf(meta.seriesTotal ?: 1, meta.seriesOrder ?: 1)
        return maxOf(2, highest.toString().length)
    }

    /**
     * `{page:000}` —— 宽度就是零的个数。故意宽松：无法识别的 mask 回退到
     * [autoWidth]，而不是抛异常，避免把用户已持久化的旧模板整体打回默认值。
     */
    private fun explicitWidth(format: String?): Int? {
        if (format.isNullOrEmpty()) return null
        if (!isPageMask(format)) return null
        return format.length
    }

    /** 本作品最大页码所需位数，保证同一作品所有页共用同一宽度。下限 2。 */
    private fun autoWidth(): Int {
        if (!numbering.padded) return 1
        val highest = meta.totalPages - 1 + (if (numbering.indexFrom1) 1 else 0)
        return maxOf(2, highest.coerceAtLeast(1).toString().length)
    }

    private fun scrubSeparators(s: String): String =
        s.replace('/', '_').replace('\\', '_')

    companion object {
        private const val DEFAULT_DATE_FORMAT = "yyyyMMdd_HHmmss"
        const val MAX_PAGE_WIDTH = 6

        /** 合法的 `{page:…}` 宽度 mask：1..[MAX_PAGE_WIDTH] 个零。 */
        fun isPageMask(format: String): Boolean =
            format.isNotEmpty() && format.length <= MAX_PAGE_WIDTH && format.all { it == '0' }

        /**
         * 纯算术的 UTC 时间格式化，支持 yyyy/yy/MM/M/dd/d/HH/H/mm/m/ss/s 与字面量。
         * 不依赖任何 JVM / Android 时间 API，可在 `commonMain` 使用。
         */
        internal fun formatEpoch(epochMillis: Long, pattern: String): String {
            val totalSeconds = epochMillis / 1000
            val days = floorDiv(totalSeconds, 86_400)
            val secOfDay = ((totalSeconds % 86_400) + 86_400) % 86_400
            val hour = (secOfDay / 3_600).toInt()
            val minute = ((secOfDay % 3_600) / 60).toInt()
            val second = (secOfDay % 60).toInt()
            val (year, month, day) = civilFromDays(days)

            val out = StringBuilder(pattern.length + 8)
            var i = 0
            while (i < pattern.length) {
                when {
                    pattern.startsWith("yyyy", i) -> { out.append(pad4(year)); i += 4 }
                    pattern.startsWith("yy", i) -> { out.append(pad2(year % 100)); i += 2 }
                    pattern.startsWith("MM", i) -> { out.append(pad2(month)); i += 2 }
                    pattern.startsWith("dd", i) -> { out.append(pad2(day)); i += 2 }
                    pattern.startsWith("HH", i) -> { out.append(pad2(hour)); i += 2 }
                    pattern.startsWith("mm", i) -> { out.append(pad2(minute)); i += 2 }
                    pattern.startsWith("ss", i) -> { out.append(pad2(second)); i += 2 }
                    pattern[i] == 'M' -> { out.append(month); i += 1 }
                    pattern[i] == 'd' -> { out.append(day); i += 1 }
                    pattern[i] == 'H' -> { out.append(hour); i += 1 }
                    pattern[i] == 'm' -> { out.append(minute); i += 1 }
                    pattern[i] == 's' -> { out.append(second); i += 1 }
                    else -> { out.append(pattern[i]); i += 1 }
                }
            }
            return out.toString()
        }

        private fun pad2(v: Int): String = if (v < 10) "0$v" else v.toString()
        private fun pad4(v: Int): String = v.toString().padStart(4, '0')

        private fun floorDiv(a: Long, b: Long): Long {
            val q = a / b
            return if (a % b != 0L && (a xor b) < 0) q - 1 else q
        }

        /** Howard Hinnant 的 civil_from_days：把 1970-01-01 起的天数还原为年月日。 */
        private fun civilFromDays(daysSinceEpoch: Long): Triple<Int, Int, Int> {
            val z = daysSinceEpoch + 719_468
            val era = (if (z >= 0) z else z - 146_096) / 146_097
            val doe = z - era * 146_097
            val yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
            val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
            val year = (if (m <= 2) y + 1 else y).toInt()
            return Triple(year, m, d)
        }
    }
}
