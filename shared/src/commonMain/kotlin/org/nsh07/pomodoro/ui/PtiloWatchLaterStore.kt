package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatformTools
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.IllustPreviewPages
import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.currentTimeMillis

/**
 * 跨平台稍后再看状态中心（Android 走 Room 3 KMP，Desktop 走 `~/.ptilo/ptilo.db`）：
 * 通过 Koin 中的 `WatchLaterRepository` 持久化，不直接耦合 JDBC。
 */
object PtiloWatchLaterStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _items = MutableStateFlow<List<IllustSummaryDto>>(emptyList())
    val items: StateFlow<List<IllustSummaryDto>> = _items.asStateFlow()

    private fun repo(): WatchLaterRepository? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<WatchLaterRepository>() }.getOrNull()

    init {
        reloadAll()
    }

    fun reloadAll() {
        scope.launch {
            val r = repo() ?: return@launch
            runCatching {
                _items.value = r.listWatchLater(limit = 200, offset = 0).map { entry ->
                    IllustSummaryDto(
                        id = entry.workId,
                        title = entry.title,
                        authorId = 0L,
                        authorName = entry.authorName,
                        width = 0,
                        height = 0,
                        pageCount = entry.previewPages.count,
                        totalBookmarks = 0,
                        totalViews = 0,
                        isBookmarked = false,
                        isAi = false,
                        isR18 = false,
                        tags = emptyList(),
                        previewUrl = entry.coverUrl,
                        pageUrls = entry.previewPages.urls
                    )
                }
            }
        }
    }

    fun isSaved(illustId: Long): Boolean = _items.value.any { it.id == illustId }

    fun add(illust: IllustSummaryDto) {
        _items.value = listOf(illust) + _items.value.filterNot { it.id == illust.id }
        scope.launch {
            runCatching {
                repo()?.addWatchLater(
                    WatchLaterEntry(
                        workId = illust.id,
                        workType = "illust",
                        title = illust.title,
                        authorName = illust.authorName,
                        coverUrl = illust.previewUrl,
                        addedAt = currentTimeMillis(),
                        previewPages = IllustPreviewPages(illust.pageCount, illust.pageUrls)
                    )
                )
            }
        }
    }

    fun remove(illustId: Long) {
        _items.value = _items.value.filterNot { it.id == illustId }
        scope.launch { runCatching { repo()?.removeWatchLater(illustId, "illust") } }
    }

    fun toggle(illust: IllustSummaryDto) {
        if (isSaved(illust.id)) remove(illust.id) else add(illust)
    }

    fun clearAll() {
        _items.value = emptyList()
        scope.launch { runCatching { repo()?.clearAll() } }
    }
}
