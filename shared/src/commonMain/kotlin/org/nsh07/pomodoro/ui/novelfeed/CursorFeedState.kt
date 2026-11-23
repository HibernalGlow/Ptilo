package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

data class FeedPage<T>(
    val items: List<T>,
    val nextCursor: String? = null,
    val rankingPreview: List<T> = emptyList(),
    val persistenceWarning: String? = null
)

data class FeedSnapshot<T>(
    val items: List<T> = emptyList(),
    val nextCursor: String? = null,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val rankingPreview: List<T> = emptyList(),
    val persistenceWarning: String? = null
)

/** A cursor belongs to one immutable source and account, never to the currently selected tab. */
class CursorFeedState<S, T>(
    private val scope: CoroutineScope,
    private val currentAccount: () -> Long?,
    private val identity: (T) -> Long,
    private val fetch: suspend (S, String?) -> FeedPage<T>
) {
    var snapshot by mutableStateOf(FeedSnapshot<T>())
        private set
    var source: S? = null
        private set
    private var account: Long? = currentAccount()
    private var generation = 0L
    private var job: Job? = null
    private var failedAppend = false
    private val consumedCursors = mutableSetOf<String>()

    fun reset() {
        generation++
        job?.cancel()
        job = null
        source = null
        account = currentAccount()
        consumedCursors.clear()
        failedAppend = false
        snapshot = FeedSnapshot()
    }

    internal fun copySnapshotFrom(other: CursorFeedState<S, T>) {
        reset()
        val source = other.source ?: return
        if (account != other.account) return
        this.source = source
        snapshot = other.snapshot.copy(loading = false)
        consumedCursors.addAll(other.consumedCursors)
        failedAppend = other.failedAppend
        if (other.snapshot.loading && !snapshot.loaded) load(source)
    }

    fun load(source: S, append: Boolean = false) {
        val account = currentAccount()
        val sameSource = this.source == source && this.account == account
        if (append && (!sameSource || snapshot.loading || snapshot.nextCursor == null)) return
        val request = ++generation
        job?.cancel()
        if (!sameSource) snapshot = FeedSnapshot()
        this.source = source
        this.account = account
        val cursor = snapshot.nextCursor.takeIf { append }
        if (!append) consumedCursors.clear()
        failedAppend = append
        snapshot = snapshot.copy(loading = true, error = null)
        job = scope.launch {
            try {
                val page = fetch(source, cursor)
                // Some legacy use cases wrap CancellationException in a failure response.
                coroutineContext.ensureActive()
                if (!isCurrent(request, account)) return@launch
                if (cursor != null) consumedCursors += cursor
                val next = page.nextCursor?.takeIf { it.isNotBlank() && it !in consumedCursors }
                val merged = (if (append) snapshot.items + page.items else page.items).distinctBy(identity)
                snapshot = FeedSnapshot(
                    items = merged,
                    nextCursor = next,
                    loaded = true,
                    rankingPreview = if (append) snapshot.rankingPreview else page.rankingPreview.distinctBy(identity),
                    persistenceWarning = page.persistenceWarning
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (isCurrent(request, account)) {
                    snapshot = snapshot.copy(loading = false, error = failure.message ?: "加载失败，请重试")
                }
            } finally {
                if (generation == request) {
                    if (currentAccount() != account) reset()
                    else snapshot = snapshot.copy(loading = false)
                }
            }
        }
    }

    fun loadIfNeeded(source: S) {
        val account = currentAccount()
        val sameSource = this.source == source && this.account == account
        if (sameSource && (snapshot.loaded || snapshot.loading || snapshot.error != null)) return
        load(source)
    }

    fun updateItems(transform: (T) -> T) {
        if (snapshot.items.isEmpty() && snapshot.rankingPreview.isEmpty()) return
        snapshot = snapshot.copy(
            items = snapshot.items.map(transform),
            rankingPreview = snapshot.rankingPreview.map(transform)
        )
    }

    fun retry() { source?.let { load(it, append = failedAppend) } }
    fun refresh() { source?.let { load(it) } }
    fun loadMore() { source?.let { load(it, append = true) } }

    private fun isCurrent(request: Long, account: Long?) =
        generation == request && this.account == account && currentAccount() == account
}
