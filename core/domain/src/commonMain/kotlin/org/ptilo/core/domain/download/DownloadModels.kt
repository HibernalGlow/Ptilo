package org.ptilo.core.domain.download

/**
 * 下载产物分类，与上游 `CeuiLiSA/Pixiv-Shaft` 的 `ceui.pixiv.download.model.Bucket` 一一对应。
 *
 * 分桶的意义：插画、动图、小说、小说合集、简介、备份、日志各自有不同的命名模板、
 * 存储位置和覆盖策略，用户能让它们各走各的目录。合并成一个「下载」桶就无法表达
 * 这种差异，这正是上游下载配置体系的核心设计。
 */
enum class Bucket {
    Illust,
    Ugoira,
    UgoiraZip,
    UgoiraGif,
    UgoiraMp4,
    Novel,

    /** 小说系列「合并下载」产出的合集文件（单系列全章节 / 某作者全系列）。 */
    NovelSeries,

    /** 下载插画 / 漫画时导出的简介 txt。 */
    Caption,
    Backup,
    Log,
    TempCache,
}

/** 作者元数据，对应上游 `ceui.pixiv.download.model.Author`。 */
data class Author(
    val id: Long,
    val name: String,
)

/** 模板条件块可用的作品标记，对应上游 `ceui.pixiv.download.model.Flag`。 */
enum class Flag {
    R18,
    AI,
    Original,
    Animated,

    /** 作品属于某个系列（小说连载等），供模板条件块 `[?Series:…]` 使用。 */
    Series,
}

/**
 * 相对路径，以路径段列表表示。对应上游 `ceui.pixiv.download.model.RelativePath`。
 *
 * 用段列表而非字符串，是为了在拼接前就能校验「单段内不得含路径分隔符」——模板变量
 * 渲染出的标题若带 `/`，会在 [TemplateContext] 中先被替换掉，避免越权写到上层目录。
 */
data class RelativePath(val segments: List<String>) {

    init {
        require(segments.isNotEmpty()) { "RelativePath must have at least one segment (the filename)" }
        require(segments.none { it.contains('/') || it.contains('\\') }) {
            "Individual segments must not contain path separators"
        }
    }

    val filename: String get() = segments.last()
    val directory: List<String> get() = segments.dropLast(1)

    fun joinTo(separator: String = "/"): String = segments.joinToString(separator)

    fun mapSegments(transform: (Int, String) -> String): RelativePath =
        RelativePath(segments.mapIndexed(transform))

    override fun toString(): String = joinTo()

    companion object {
        fun parse(raw: String): RelativePath {
            val parts = raw.split('/', '\\').filter { it.isNotEmpty() }
            require(parts.isNotEmpty()) { "RelativePath cannot be empty: '$raw'" }
            return RelativePath(parts)
        }
    }
}

/**
 * 一次渲染所需的作品元数据，对应上游 `ceui.pixiv.download.model.ItemMeta`。
 *
 * 与上游的差异：`createdAt` 使用 epoch 毫秒 `Long` 而非 `java.time.Instant`，以满足
 * KMP `commonMain` 无 JVM 时间 API 的约束。
 */
data class ItemMeta(
    val id: Long,
    val title: String,
    val author: Author,
    val createdAt: Long = 0L,
    val page: Int? = null,
    val totalPages: Int = 1,
    val width: Int? = null,
    val height: Int? = null,
    val flags: Set<Flag> = emptySet(),

    /** 所属系列标题；不在系列中（或来源拿不到）为 null。 */
    val seriesTitle: String? = null,

    /** 本篇在系列可见列表中的 1-based 位置。 */
    val seriesOrder: Int? = null,

    /** 系列篇数，用于 `{series_order}` 自动补零宽度。 */
    val seriesTotal: Int? = null,
) {
    fun has(flag: Flag): Boolean = flag in flags
    val isMultiPage: Boolean get() = totalPages > 1
}
