package org.ptilo.core.domain

import kotlinx.serialization.Serializable

@Serializable
enum class ImageHostMode(val ordinalValue: Int, val displayName: String) {
    PIXIV(0, "官方原生 (i.pximg.net)"),
    PIXIV_CAT(1, "pixiv.cat 镜像"),
    PIXIV_RE(2, "pixiv.re 镜像"),
    PIXIV_NL(3, "pixiv.nl 镜像"),
    CUSTOM(4, "自定义反代");

    companion object {
        fun fromOrdinal(ordinal: Int): ImageHostMode =
            entries.find { it.ordinalValue == ordinal } ?: PIXIV
    }
}

@Serializable
enum class ProxyType(val displayName: String) {
    DIRECT("直连 (无代理)"),
    SYSTEM("跟随系统代理"),
    HTTP("HTTP 代理"),
    SOCKS5("SOCKS5 代理")
}

@Serializable
enum class SearchSortType(val apiValue: String, val displayName: String) {
    DATE_DESC("date_desc", "最新优先"),
    DATE_ASC("date_asc", "最早优先"),
    POPULAR_DESC("popular_desc", "综合热门"),
    POPULAR_MALE_DESC("popular_male_desc", "男性向热门"),
    POPULAR_FEMALE_DESC("popular_female_desc", "女性向热门"),
    BOOKMARK_DESC("popular_desc", "高收藏优先")
}

@Serializable
enum class AiFilterMode(val displayName: String) {
    DO_NOT_FILTER("全部作品"),
    HIDE_AI("隐藏 AI 作品"),
    SHOW_ONLY_AI("仅看 AI 作品")
}

@Serializable
enum class R18FilterMode(val displayName: String) {
    ALL("全部年龄"),
    SAFE_ONLY("仅全年龄"),
    R18_ONLY("仅 R-18")
}

@Serializable
enum class SearchSizeFilter(val displayName: String) {
    ALL("全部尺寸"),
    MEDIUM_OR_ABOVE("中图及以上 (>=1000px)"),
    LARGE_ONLY("大图 (>=2000px)"),
    LANDSCAPE("横图"),
    PORTRAIT("竖图")
}

@Serializable
enum class DownloadTaskState {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Serializable
data class PtiloSettings(
    // Shaft 兼容网络字段
    val directConnect: Boolean = false,
    val useSecureDns: Boolean = true,
    val imageHostMode: ImageHostMode = ImageHostMode.PIXIV,
    val customImageHost: String = "",
    val appApiProxy: String = "",
    val githubProxy: String = "",
    val imageReadTimeout: Int = 15,

    // 搜索与筛选偏好
    val searchSortType: SearchSortType = SearchSortType.DATE_DESC,
    val aiFilter: AiFilterMode = AiFilterMode.DO_NOT_FILTER,
    val r18Filter: R18FilterMode = R18FilterMode.ALL,
    val searchSizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    val starIllustMinimum: Int = 0,

    // 小说偏好
    val novelFontSize: Int = 18,
    val novelLineSpacing: Float = 1.6f,

    // 下载偏好
    val downloadConcurrentTasks: Int = 3,
    val fileNameTemplate: String = "{id}_{title}_p{page}",

    // 桌面与 CLI 专属命名空间
    val desktopDownloadDir: String = "",
    val desktopProxyType: ProxyType = ProxyType.SYSTEM,
    val desktopProxyHost: String = "127.0.0.1",
    val desktopProxyPort: Int = 7890,
    val allowInsecureNoSniImageTls: Boolean = false,

    // Tomato Expressive 外观、侧栏与多语言持久化
    val appTheme: String = "auto",
    val seedColorArgb: Long = 0xFF6B5CE7L,
    val blackTheme: Boolean = false,
    val useSidebarNavigation: Boolean = false,
    val appLanguage: String = "zh"
)

@Serializable
data class AccountSession(
    val userId: Long,
    val userName: String,
    val userAccount: String,
    val avatarUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long,
    val isPremium: Boolean = false,
    val isActive: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class PixivUser(
    val id: Long = 0L,
    val name: String = "",
    val account: String = "",
    val avatarUrl: String = "",
    val isFollowed: Boolean = false,
    val isPremium: Boolean = false
)

@Serializable
data class PixivTag(
    val name: String = "",
    val translatedName: String? = null
)

@Serializable
data class PixivIllust(
    val id: Long = 0L,
    val title: String = "",
    val type: String = "illust",
    val caption: String = "",
    val user: PixivUser = PixivUser(),
    val tags: List<PixivTag> = emptyList(),
    val previewUrl: String = "",
    val largeUrl: String = "",
    val pageUrls: List<String> = emptyList(),
    val width: Int = 0,
    val height: Int = 0,
    val pageCount: Int = 1,
    val totalBookmarks: Int = 0,
    val totalViews: Int = 0,
    val isBookmarked: Boolean = false,
    val xRestrict: Int = 0,
    val illustAiType: Int = 0
) {
    val isAi: Boolean get() = illustAiType == 2
    val isR18: Boolean get() = xRestrict > 0
}

@Serializable
data class PixivNovel(
    val id: Long = 0L,
    val title: String = "",
    val caption: String = "",
    val user: PixivUser = PixivUser(),
    val tags: List<PixivTag> = emptyList(),
    val textLength: Int = 0,
    val totalBookmarks: Int = 0,
    val isBookmarked: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null
)

@Serializable
data class NovelContent(
    val novelId: Long,
    val title: String,
    val authorName: String,
    val text: String,
    val prevNovelId: Long? = null,
    val nextNovelId: Long? = null
)

@Serializable
data class DownloadTask(
    val taskId: String,
    val workId: Long,
    val title: String,
    val authorName: String,
    val workType: String = "illust",
    val sourceUrl: String,
    val destFilePath: String,
    val format: String = "jpg",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val state: DownloadTaskState = DownloadTaskState.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
)

@Serializable
data class BrowseHistoryEntry(
    val workId: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val coverUrl: String,
    val workType: String,
    val visitedAt: Long = System.currentTimeMillis()
)

@Serializable
data class PagedItems<T>(
    val items: List<T>,
    val nextCursor: String? = null
)
