package org.nsh07.pomodoro.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.CursorFeedState
import org.nsh07.pomodoro.ui.novelfeed.NOVEL_SEARCH_MODE
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.novelfeed.compatibleNovelSort
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.shaftSearchKeyword
import org.ptilo.core.domain.withKeywordBucketFrom

/** The input, last submitted request, results and jobs belong to one search surface. */
internal class PtiloSearchSession(
    initialMode: Int,
    initialFilter: ShaftSearchFilterV3,
    private val scope: CoroutineScope,
    private val isCurrentAccount: () -> Boolean,
    private val searchIllusts: suspend (String, ShaftSearchFilterV3, String?) -> PtiloResponse<PagedResult<IllustSummaryDto>>,
    private val searchUsers: suspend (String) -> PtiloResponse<PagedResult<UserSummaryDto>>,
    val novelFeed: CursorFeedState<NovelFeedSource, NovelFeedEntry>,
    private val onSubmit: (query: String, word: String) -> Unit,
    private val onFirstPage: (presetId: String, page: SearchPresetFirstPage) -> Unit,
    private val prefetch: (List<String>) -> Unit,
    private val accountId: Long?,
    private val searchByArtists: (suspend (List<SearchArtistFilter>, String, ShaftSearchFilterV3, String?) -> PtiloResponse<PagedResult<IllustSummaryDto>>)? = null
) {
    private data class Request(
        val mode: Int,
        val word: String,
        val filter: ShaftSearchFilterV3,
        val artists: List<SearchArtistFilter> = emptyList()
    )

    var mode by mutableIntStateOf(initialMode)
    var query by mutableStateOf("")
        private set
    var filter by mutableStateOf(initialFilter)
        private set
    var artistFilters by mutableStateOf<List<SearchArtistFilter>>(emptyList())
        private set
    var novelSort by mutableStateOf(SearchSortType.DATE_DESC)
    var activePresetId by mutableStateOf<String?>(null)
    var novelSearch by mutableStateOf<NovelFeedSource.Search?>(null)
        private set
    var items by mutableStateOf(emptyList<IllustSummaryDto>())
        private set
    var userItems by mutableStateOf(emptyList<UserSummaryDto>())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var presetFirstPage by mutableStateOf<SearchPresetFirstPage?>(null)
        private set
    private var nextCursor by mutableStateOf<String?>(null)
    val hasMore get() = mode == 0 && nextCursor != null
    private var request: Request? = null
    private var job: Job? = null
    private var dormant = false

    fun updateQuery(value: String) {
        query = value
        activePresetId = null
        if (value.isBlank() && artistFilters.isEmpty()) {
            clearResults()
            request = null
            novelSearch = null
        }
    }

    fun setArtistFilters(artists: List<SearchArtistFilter>, autoSubmit: Boolean = true) {
        val deduped = artists.filter { it.userId > 0L }.distinctBy { it.userId }
        artistFilters = deduped
        activePresetId = null
        if (deduped.isNotEmpty() && mode != 0) mode = 0
        if (autoSubmit) {
            if (deduped.isNotEmpty() || query.isNotBlank()) submit(query)
            else {
                clearResults()
                request = null
            }
        }
    }

    fun addArtistFilter(artist: SearchArtistFilter, autoSubmit: Boolean = true) {
        if (artist.userId <= 0L) return
        val next = (artistFilters.filterNot { it.userId == artist.userId } + artist)
        setArtistFilters(next, autoSubmit = autoSubmit)
    }

    fun removeArtistFilter(userId: Long, autoSubmit: Boolean = true) {
        setArtistFilters(artistFilters.filterNot { it.userId == userId }, autoSubmit = autoSubmit)
    }

    fun clearArtistFilters(autoSubmit: Boolean = true) {
        setArtistFilters(emptyList(), autoSubmit = autoSubmit)
    }

    fun submit(value: String = query, filterOverride: ShaftSearchFilterV3? = null) {
        val trimmed = value.trim()
        val word = if (mode == 0) shaftSearchKeyword(trimmed) else trimmed
        if (mode == 0) filter = filterOverride ?: filter.withKeywordBucketFrom(trimmed)
        query = word
        clearResults()
        request = null
        novelSearch = null
        val scopedArtists = if (mode == 0) artistFilters else emptyList()
        if (word.isBlank() && scopedArtists.isEmpty()) return
        if (word.isNotBlank()) onSubmit(trimmed, word)
        if (mode == NOVEL_SEARCH_MODE) {
            val source = NovelFeedSource.Search(word, compatibleNovelSort(novelSort))
            novelSearch = source
            if (!dormant && accountId != null) novelFeed.load(source)
        } else {
            val submitted = Request(mode, word, filter, scopedArtists)
            request = submitted
            if (!dormant) load(submitted, presetId = activePresetId)
        }
    }

    fun loadMore() {
        val submitted = request?.takeIf { it.mode == 0 && mode == 0 && !loading && !dormant } ?: return
        val cursor = nextCursor ?: return
        load(submitted, cursor)
    }

    private fun load(submitted: Request, cursor: String? = null, presetId: String? = null) {
        job?.cancel()
        loading = true
        error = null
        job = scope.launch {
            try {
                if (!isCurrentAccount()) return@launch
                if (submitted.mode == 1) {
                    val response = searchUsers(submitted.word)
                    ensureActive()
                    if (!isCurrentAccount()) return@launch
                    if (response.ok) {
                        userItems = response.data?.items.orEmpty()
                        prefetch(userItems.map { it.avatarUrl })
                    } else error = response.error?.message ?: "搜索画师失败"
                } else {
                    val response = if (submitted.artists.isNotEmpty() && searchByArtists != null) {
                        searchByArtists.invoke(submitted.artists, submitted.word, submitted.filter, cursor)
                    } else {
                        searchIllusts(submitted.word, submitted.filter, cursor)
                    }
                    ensureActive()
                    if (!isCurrentAccount()) return@launch
                    if (response.ok) {
                        val incoming = response.data?.items.orEmpty()
                        items = if (cursor == null) incoming else (items + incoming).distinctBy { it.id }
                        nextCursor = response.data?.nextCursor?.takeIf { it.isNotBlank() && it != cursor }
                        prefetch(incoming.map { it.previewUrl })
                        if (cursor == null && response.data != null && submitted.artists.isEmpty()) {
                            val firstPage = SearchPresetFirstPage(accountId, submitted.word, submitted.filter, incoming)
                            presetFirstPage = firstPage
                            if (presetId != null) onFirstPage(presetId, firstPage)
                        }
                    } else error = response.error?.message ?: "搜索失败"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ensureActive()
                if (isCurrentAccount()) error = failure.message ?: "搜索失败"
            } finally {
                // A cancelled request must not clear the loading flag of its replacement.
                if (coroutineContext[Job]?.isCancelled == false) loading = false
            }
        }
    }

    /** Pop out a snapshot, not the controller or its in-flight jobs. */
    fun copyFrom(source: PtiloSearchSession) {
        require(source !== this)
        dormant = false
        clearResults()
        mode = source.mode
        query = source.query
        filter = source.filter
        artistFilters = source.artistFilters
        novelSort = source.novelSort
        activePresetId = source.activePresetId
        novelSearch = source.novelSearch
        request = source.request
        items = source.items
        userItems = source.userItems
        nextCursor = source.nextCursor
        error = source.error
        presetFirstPage = source.presetFirstPage
        novelFeed.copySnapshotFrom(source.novelFeed)
        if (source.loading && source.nextCursor == null) request?.let { load(it) }
    }

    fun updateIllust(work: IllustSummaryDto) {
        if (items.any { it.id == work.id }) items = items.map { if (it.id == work.id) work else it }
    }

    fun setDormant(value: Boolean) {
        if (dormant == value) return
        dormant = value
        if (value) clearResults()
        else {
            request?.let { load(it) }
            if (accountId != null) novelSearch?.let { novelFeed.load(it) }
        }
    }

    fun clearResults() {
        job?.cancel()
        job = null
        novelFeed.reset()
        loading = false
        error = null
        items = emptyList()
        userItems = emptyList()
        nextCursor = null
        presetFirstPage = null
    }
}

/** One main-tab session and one independent session per search workspace ID. */
internal class PtiloSearchSessions(private val createSession: () -> PtiloSearchSession) {
    val main = createSession()
    private val bubbles = mutableMapOf<String, PtiloSearchSession>()

    fun forWorkspace(workspaceId: String): PtiloSearchSession = bubbles.getOrPut(workspaceId, createSession)

    fun reconcile(workspaces: List<ArtistWorkspace>) {
        val searchWorkspaces = workspaces.filter { it.specialPanelKind == SpecialPanelKind.SEARCH }
            .associateBy { it.workspaceId }
        val iterator = bubbles.iterator()
        while (iterator.hasNext()) {
            val (id, session) = iterator.next()
            val workspace = searchWorkspaces[id]
            if (workspace == null) {
                session.clearResults()
                iterator.remove()
            } else session.setDormant(workspace.dormant)
        }
    }

    fun updateNovelBookmark(novelId: Long, isBookmarked: Boolean) {
        (sequenceOf(main) + bubbles.values.asSequence()).forEach { session ->
            session.novelFeed.updateItems { entry ->
                if (entry.novel.id == novelId) entry.copy(novel = entry.novel.copy(isBookmarked = isBookmarked)) else entry
            }
        }
    }

    fun clear() {
        main.clearResults()
        bubbles.values.forEach { it.clearResults() }
        bubbles.clear()
    }
}
