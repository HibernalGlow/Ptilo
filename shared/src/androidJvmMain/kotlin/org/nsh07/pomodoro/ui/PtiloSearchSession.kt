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
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
import org.nsh07.pomodoro.ui.workspace.SpecialPanelKind
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.SourceIds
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
    private val searchByArtists: (suspend (List<SearchArtistFilter>, String, ShaftSearchFilterV3, String?) -> PtiloResponse<PagedResult<IllustSummaryDto>>)? = null,
    private val searchForSource: (suspend (sourceId: String, word: String, filter: ShaftSearchFilterV3, cursor: String?, mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter) -> Pair<PtiloResponse<PagedResult<PtiloArtworkItem>>, List<String>>)? = null,
    private val onSubmitForSource: ((query: String, word: String, sourceId: String) -> Unit)? = null
) {
    private data class Request(
        val mode: Int,
        val word: String,
        val filter: ShaftSearchFilterV3,
        val artists: List<SearchArtistFilter> = emptyList(),
        val sourceId: String = SourceIds.PIXIV,
        val mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter = org.ptilo.core.domain.source.ArtworkMediaFilter.ALL
    )

    var mode by mutableIntStateOf(initialMode)
    var activeSourceId by mutableStateOf(SourceIds.PIXIV)
        private set
    var mediaFilter by mutableStateOf(org.ptilo.core.domain.source.ArtworkMediaFilter.ALL)
        private set
    var searchWarnings by mutableStateOf<List<String>>(emptyList())
        private set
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
    var artworkItems by mutableStateOf(emptyList<PtiloArtworkItem>())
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

    fun selectSource(nextSourceId: String, autoSubmit: Boolean = true) {
        if (activeSourceId == nextSourceId && artworkItems.isNotEmpty()) return
        activeSourceId = nextSourceId
        searchWarnings = emptyList()
        if (nextSourceId != SourceIds.PIXIV && mode != 0) {
            mode = 0
        }
        if (autoSubmit) {
            if (query.isNotBlank() || nextSourceId != SourceIds.PIXIV) {
                submit(query)
            } else {
                clearResults()
                request = null
            }
        }
    }

    fun selectMediaFilter(next: org.ptilo.core.domain.source.ArtworkMediaFilter, autoSubmit: Boolean = true) {
        if (mediaFilter == next) return
        mediaFilter = next
        if (autoSubmit && (query.isNotBlank() || activeSourceId != SourceIds.PIXIV || artistFilters.isNotEmpty())) {
            submit(query)
        }
    }

    fun updateQuery(value: String) {
        query = value
        activePresetId = null
        if (value.isBlank() && artistFilters.isEmpty() && activeSourceId == SourceIds.PIXIV) {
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
        val isExternalSource = activeSourceId != SourceIds.PIXIV
        val word = if (mode == 0 && !isExternalSource) shaftSearchKeyword(trimmed) else trimmed
        if (mode == 0) filter = filterOverride ?: filter.withKeywordBucketFrom(trimmed)
        query = word
        clearResults()
        request = null
        novelSearch = null
        val scopedArtists = if (mode == 0 && !isExternalSource) artistFilters else emptyList()
        if (word.isBlank() && scopedArtists.isEmpty() && !isExternalSource) return
        if (word.isNotBlank()) {
            onSubmit(trimmed, word)
            onSubmitForSource?.invoke(trimmed, word, activeSourceId)
        }
        if (mode == NOVEL_SEARCH_MODE && !isExternalSource) {
            val source = NovelFeedSource.Search(word, compatibleNovelSort(novelSort))
            novelSearch = source
            if (!dormant && accountId != null) novelFeed.load(source)
        } else {
            val submitted = Request(
                mode = if (isExternalSource) 0 else mode,
                word = word,
                filter = filter,
                artists = scopedArtists,
                sourceId = activeSourceId,
                mediaFilter = mediaFilter
            )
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
                if (submitted.sourceId == SourceIds.PIXIV && !isCurrentAccount()) return@launch
                if (submitted.mode == 1 && submitted.sourceId == SourceIds.PIXIV) {
                    val response = searchUsers(submitted.word)
                    ensureActive()
                    if (!isCurrentAccount()) return@launch
                    if (response.ok) {
                        userItems = response.data?.items.orEmpty()
                        prefetch(userItems.map { it.avatarUrl })
                    } else error = response.error?.message ?: "搜索画师失败"
                } else {
                    val (response, warnings) = if (submitted.artists.isNotEmpty() && searchByArtists != null && submitted.sourceId == SourceIds.PIXIV) {
                        val raw = searchByArtists.invoke(submitted.artists, submitted.word, submitted.filter, cursor)
                        raw.toArtworkPageResponse() to emptyList()
                    } else if (searchForSource != null) {
                        searchForSource.invoke(submitted.sourceId, submitted.word, submitted.filter, cursor, submitted.mediaFilter)
                    } else {
                        searchIllusts(submitted.word, submitted.filter, cursor).toArtworkPageResponse() to emptyList()
                    }
                    ensureActive()
                    if (submitted.sourceId == SourceIds.PIXIV && !isCurrentAccount()) return@launch
                    if (cursor == null) {
                        searchWarnings = warnings
                    } else if (warnings.isNotEmpty()) {
                        searchWarnings = (searchWarnings + warnings).distinct()
                    }
                    if (response.ok) {
                        val incoming = response.data?.items.orEmpty()
                        val merged = if (cursor == null) incoming else (artworkItems + incoming).distinctBy { it.canonicalKey }
                        artworkItems = merged
                        items = merged.map { it.toIllustSummaryDto() }
                        nextCursor = response.data?.nextCursor?.takeIf { it.isNotBlank() && it != cursor }
                        prefetch(incoming.map { it.previewUrl })
                        if (cursor == null && response.data != null && submitted.artists.isEmpty() && submitted.sourceId == SourceIds.PIXIV) {
                            val firstPage = SearchPresetFirstPage(accountId, submitted.word, submitted.filter, items)
                            presetFirstPage = firstPage
                            if (presetId != null) onFirstPage(presetId, firstPage)
                        }
                    } else error = response.error?.message ?: "搜索失败"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ensureActive()
                if (submitted.sourceId != SourceIds.PIXIV || isCurrentAccount()) {
                    error = failure.message ?: "搜索失败"
                }
            } finally {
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
        activeSourceId = source.activeSourceId
        mediaFilter = source.mediaFilter
        searchWarnings = source.searchWarnings
        query = source.query
        filter = source.filter
        artistFilters = source.artistFilters
        novelSort = source.novelSort
        activePresetId = source.activePresetId
        novelSearch = source.novelSearch
        request = source.request
        artworkItems = source.artworkItems
        items = source.items
        userItems = source.userItems
        nextCursor = source.nextCursor
        error = source.error
        presetFirstPage = source.presetFirstPage
        novelFeed.copySnapshotFrom(source.novelFeed)
        if (source.loading && source.nextCursor == null) request?.let { load(it) }
    }

    fun updateArtwork(item: PtiloArtworkItem) {
        if (artworkItems.any { it.key == item.key }) {
            val updated = artworkItems.map { if (it.key == item.key) item else it }
            artworkItems = updated
            items = updated.map { it.toIllustSummaryDto() }
        }
    }

    fun updateIllust(work: IllustSummaryDto) {
        if (items.any { it.id == work.id }) {
            items = items.map { if (it.id == work.id) work else it }
            artworkItems = artworkItems.map {
                if (it.isPixiv && it.pixivMeta?.illustId == work.id) work.toPtiloArtworkItem() else it
            }
        }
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
        searchWarnings = emptyList()
        artworkItems = emptyList()
        items = emptyList()
        userItems = emptyList()
        nextCursor = null
        presetFirstPage = null
    }

    private fun PtiloResponse<PagedResult<IllustSummaryDto>>.toArtworkPageResponse(): PtiloResponse<PagedResult<PtiloArtworkItem>> {
        val page = data
        return if (ok && page != null) {
            PtiloResponse.success(
                PagedResult(
                    items = page.items.map { it.toPtiloArtworkItem() },
                    nextCursor = page.nextCursor,
                    count = page.count
                )
            )
        } else {
            PtiloResponse.failure(error?.code ?: ErrorCode.NETWORK_ERROR, error?.message ?: "搜索失败")
        }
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
