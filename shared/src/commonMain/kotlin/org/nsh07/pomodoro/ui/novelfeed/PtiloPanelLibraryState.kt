package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.LibrarySubTab
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import kotlin.coroutines.coroutineContext

/** Picture side of the peer library, extracted to keep the main panel below its physical-line limit. */
class PtiloPanelLibraryState(
    private val scope: CoroutineScope,
    private val pixiv: PixivUseCases,
    private val historyItems: () -> List<IllustSummaryDto>,
    private val prefetch: (List<IllustSummaryDto>) -> Unit
) {
    val bookmarks = mutableStateOf<List<IllustSummaryDto>>(emptyList())
    val history = mutableStateOf<List<IllustSummaryDto>>(emptyList())
    val loading = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    private var bookmarksLoaded = false
    private var generation = 0L
    private var job: Job? = null

    fun reset() {
        generation++
        job?.cancel()
        bookmarks.value = emptyList()
        history.value = emptyList()
        bookmarksLoaded = false
        loading.value = false
        error.value = null
    }

    fun load(tab: LibrarySubTab, forceRefresh: Boolean) {
        if (tab == LibrarySubTab.HISTORY) {
            history.value = historyItems()
            prefetch(history.value)
            return
        }
        if (tab == LibrarySubTab.WATCH_LATER || tab == LibrarySubTab.KEEP || (!forceRefresh && bookmarksLoaded)) return
        job?.cancel()
        val request = ++generation
        val account = pixiv.accountRepository.getActiveAccount()?.userId
        loading.value = true
        error.value = null
        job = scope.launch {
            try {
                val response = pixiv.listBookmarks(limit = 40)
                coroutineContext.ensureActive()
                if (generation != request || pixiv.accountRepository.getActiveAccount()?.userId != account) return@launch
                if (response.ok) {
                    bookmarks.value = response.data?.items.orEmpty().distinctBy { it.id }
                    bookmarksLoaded = true
                    prefetch(bookmarks.value)
                } else error.value = response.error?.message ?: "加载收藏夹失败"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { if (generation == request) error.value = failure.message ?: "加载收藏夹失败" }
            finally { if (generation == request) loading.value = false }
        }
    }
}
