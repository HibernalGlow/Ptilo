package org.ptilo.core.domain.download

/**
 * `{page}` 如何变成数字串。两个开关都是全局的（存在 [DownloadConfig] 上而非每个桶），
 * 因为想要 `p01` 的用户是要处处都补零——同一图集里混用补零与不补零会失去意义。
 *
 * [padded] 用于让图库 / 文件管理器按字符串排序时 `_p10` 不会落在 `_p1` 和 `_p2` 之间。
 *
 * 移植自上游 `ceui.pixiv.download.template.PageNumbering`。
 */
data class PageNumbering(
    /** true = 页码从 1 开始；false = 从 0 开始。 */
    val indexFrom1: Boolean = true,

    /** true = 给 `{page}` 补前导零，让同一作品的页按文本正确排序。 */
    val padded: Boolean = false,
)
