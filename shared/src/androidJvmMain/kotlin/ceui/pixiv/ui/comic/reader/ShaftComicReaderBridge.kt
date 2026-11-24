package ceui.pixiv.ui.comic.reader

/**
 * 跨平台最小契约桥接：让直接从 `upstream/pixiv-shaft` 同步进来的
 * [ComicStatsTracker] 与 [ComicPagePrefetcher] 零改动在 Android + Desktop 上运行。
 */
fun interface ComicStatsRepository {
    fun flushSession(
        illustId: Long,
        currentPage: Int,
        totalPages: Int,
        durationMs: Long,
        flips: Int,
        completed: Boolean
    )
}

object ComicReaderV3ViewModel {
    data class ComicPage(
        val index: Int,
        val previewUrl: String,
        val originalUrl: String
    )
}
