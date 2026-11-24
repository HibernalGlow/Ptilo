package ceui.lisa.http

/**
 * 跨平台 GitHub 加速代理桥接：为上游 ModelDownloadManager 提供 wrap 入口。
 */
object GithubProxy {

    @Volatile
    var customPrefix: String = ""

    @JvmStatic
    fun wrap(url: String): String {
        val prefix = customPrefix.trim().trimEnd('/')
        if (prefix.isEmpty()) return url
        return "$prefix/$url"
    }

    @JvmStatic
    fun isEnabled(): Boolean = customPrefix.isNotBlank()
}
