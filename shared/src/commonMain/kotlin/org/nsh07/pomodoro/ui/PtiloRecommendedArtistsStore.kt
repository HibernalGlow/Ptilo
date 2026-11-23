package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.getRecommendedArtistsPage
import org.ptilo.core.application.toUserSummaryFromSnapshot
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.currentTimeMillis

/** 推荐画师的进程内快照；[works] 与 [previewCounts] 按画师 id 缓存。 */
internal data class RecommendedArtistsState(
    val accountId: Long? = null,
    val users: List<UserSummaryDto> = emptyList(),
    val works: Map<Long, List<IllustSummaryDto>> = emptyMap(),
    val previewCounts: Map<Long, Int> = emptyMap(),
    val failedArtists: Set<Long> = emptySet(),
    val inFlightArtists: Set<Long> = emptySet(),
    val cursor: String? = null,
    val batchId: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val updatedAt: Long = 0L,
    val restored: Boolean = false
)

/**
 * 推荐画师的列表、游标与作品预览状态。
 * 动态页持久化推荐历史；弹窗和气泡可以借用同账号缓存开场，之后各自分页。
 */
internal class RecommendedArtistsStore(
    initial: RecommendedArtistsState = RecommendedArtistsState(),
    private val persistHistory: Boolean = true
) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<RecommendedArtistsState> = _state.asStateFlow()

    fun reset() {
        _state.value = RecommendedArtistsState()
    }

    /** 切到「动态」：恢复历史缓存；仅在开关开启（或缓存为空）时刷新一页推荐画师。 */
    suspend fun enterFollowing(
        accountId: Long,
        pixiv: PixivUseCases,
        refreshOnEnter: Boolean = true
    ) {
        if (accountId <= 0L) return
        if (_state.value.accountId != accountId) {
            _state.value = RecommendedArtistsState(accountId = accountId)
        }
        restore(accountId, pixiv)
        if (refreshOnEnter || _state.value.users.isEmpty()) {
            refresh(accountId, pixiv)
        }
    }

    /** 供「更多」/气泡使用：缓存为空时补一次恢复与加载，已有数据则完全复用。 */
    suspend fun ensureLoaded(accountId: Long, pixiv: PixivUseCases) {
        if (accountId <= 0L) return
        if (_state.value.accountId != accountId) {
            _state.value = RecommendedArtistsState(accountId = accountId)
        }
        restore(accountId, pixiv)
        if (_state.value.users.isEmpty()) refresh(accountId, pixiv)
    }

    suspend fun refresh(accountId: Long, pixiv: PixivUseCases) {
        val current = _state.value
        if (current.accountId != accountId || current.loading) return
        _state.update { if (it.accountId == accountId) it.copy(loading = true, error = null) else it }
        try {
            val response = if (persistHistory) pixiv.getRecommendedArtistsPage() else pixiv.getRecommendedUsers()
            if (pixiv.accountRepository.getActiveAccount()?.userId != accountId) return
            val page = response.data
            if (!response.ok || page == null) {
                _state.update {
                    if (it.accountId == accountId) {
                        it.copy(loading = false, error = response.error?.message ?: "加载推荐画师失败")
                    } else it
                }
                return
            }
            val ids = page.items.mapTo(HashSet(page.items.size)) { it.id }
            _state.update { snapshot ->
                if (snapshot.accountId != accountId) return@update snapshot
                snapshot.copy(
                    users = page.items,
                    works = snapshot.works.filterKeys { it in ids },
                    previewCounts = snapshot.previewCounts.filterKeys { it in ids },
                    failedArtists = snapshot.failedArtists.filterTo(HashSet()) { it in ids },
                    cursor = page.nextCursor,
                    batchId = page.recommendationBatchId,
                    error = page.persistenceWarning,
                    updatedAt = currentTimeMillis(),
                    restored = true
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _state.update {
                if (it.accountId == accountId) it.copy(error = error.message ?: "加载推荐画师失败") else it
            }
        } finally {
            _state.update {
                if (it.accountId == accountId && it.loading) it.copy(loading = false) else it
            }
        }
    }

    suspend fun loadMore(accountId: Long, pixiv: PixivUseCases) {
        val current = _state.value
        val requestCursor = current.cursor ?: return
        if (current.accountId != accountId || current.loadingMore) return
        _state.update { if (it.accountId == accountId) it.copy(loadingMore = true, error = null) else it }
        try {
            val response = if (persistHistory) {
                pixiv.getRecommendedArtistsPage(cursor = requestCursor, batchId = current.batchId)
            } else pixiv.getRecommendedUsers(cursor = requestCursor, limit = 30)
            if (pixiv.accountRepository.getActiveAccount()?.userId != accountId) return
            val page = response.data
            if (!response.ok || page == null) {
                _state.update {
                    if (it.accountId == accountId) {
                        it.copy(error = response.error?.message ?: "加载更多画师失败")
                    } else it
                }
                return
            }
            _state.update { snapshot ->
                if (snapshot.accountId != accountId) return@update snapshot
                val items = page.items
                snapshot.copy(
                    users = (snapshot.users + items).distinctBy { it.id },
                    // 相同游标或空页说明已到末尾，避免自动加载反复请求同一页。
                    cursor = page.nextCursor?.takeIf { it != requestCursor && items.isNotEmpty() },
                    batchId = page.recommendationBatchId ?: snapshot.batchId,
                    error = page.persistenceWarning
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _state.update {
                if (it.accountId == accountId) it.copy(error = error.message ?: "加载更多画师失败") else it
            }
        } finally {
            _state.update {
                if (it.accountId == accountId && it.loadingMore) it.copy(loadingMore = false) else it
            }
        }
    }

    /** 加载某位画师的作品；已按更大数量加载过则直接复用缓存。 */
    suspend fun ensureWorks(
        accountId: Long,
        pixiv: PixivUseCases,
        artistId: Long,
        count: Int,
        force: Boolean = false
    ) {
        if (accountId <= 0L || artistId <= 0L || count <= 0) return
        var started = false
        _state.update { snapshot ->
            val allowed = snapshot.accountId == accountId &&
                artistId !in snapshot.inFlightArtists &&
                (force || artistId !in snapshot.works || (snapshot.previewCounts[artistId] ?: 0) < count)
            if (!allowed) snapshot else {
                started = true
                snapshot.copy(
                    inFlightArtists = snapshot.inFlightArtists + artistId,
                    failedArtists = snapshot.failedArtists - artistId
                )
            }
        }
        if (!started) return
        try {
            val response = pixiv.getUserIllustrations(artistId, limit = count)
            if (pixiv.accountRepository.getActiveAccount()?.userId != accountId) return
            _state.update { snapshot ->
                if (snapshot.accountId != accountId) return@update snapshot
                if (response.ok) {
                    snapshot.copy(
                        works = snapshot.works + (artistId to response.data?.items.orEmpty()),
                        previewCounts = snapshot.previewCounts + (artistId to count),
                        failedArtists = snapshot.failedArtists - artistId
                    )
                } else {
                    snapshot.copy(failedArtists = snapshot.failedArtists + artistId)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            _state.update {
                if (it.accountId == accountId) it.copy(inFlightArtists = it.inFlightArtists - artistId) else it
            }
        }
    }

    /** 用工作区里已有的 seed 数据兜底（例如气泡先于头像栏恢复时）。 */
    fun seed(accountId: Long, users: List<UserSummaryDto>, cursor: String?) {
        if (accountId <= 0L || users.isEmpty()) return
        _state.update { snapshot ->
            if (snapshot.accountId != accountId || snapshot.users.isNotEmpty()) snapshot
            else snapshot.copy(users = users, cursor = cursor, restored = true)
        }
    }

    private suspend fun restore(accountId: Long, pixiv: PixivUseCases) {
        val current = _state.value
        if (current.accountId != accountId || current.users.isNotEmpty() || current.restored) return
        val history = pixiv.recommendationHistory
        if (history == null) {
            _state.update { if (it.accountId == accountId) it.copy(restored = true) else it }
            return
        }
        val latest = try {
            history.repository.latestBatch(accountId, RecommendationHistoryUseCase.ARTIST)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (latest == null) {
            _state.update { if (it.accountId == accountId) it.copy(restored = true) else it }
            return
        }
        val users = try {
            buildList {
                var offset = 0
                while (offset < latest.itemCount) {
                    val page = history.listItems(accountId, latest.id, offset)
                    if (page.isEmpty()) break
                    addAll(page.map { it.snapshot.toUserSummaryFromSnapshot() })
                    offset += page.size
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList<UserSummaryDto>()
        }
        _state.update { snapshot ->
            if (snapshot.accountId != accountId || snapshot.users.isNotEmpty()) snapshot
            else snapshot.copy(
                users = users,
                cursor = latest.nextCursor,
                batchId = latest.id,
                restored = true
            )
        }
    }
}

internal val PtiloRecommendedArtistsStore = RecommendedArtistsStore()

internal fun RecommendedArtistsState.forWorkspace(accountId: Long?, users: List<UserSummaryDto>, cursor: String?): RecommendedArtistsState {
    if (this.accountId == accountId && this.users.isNotEmpty() &&
        (users.isEmpty() || (this.users == users && this.cursor == cursor))) {
        return copy(loading = false, loadingMore = false, inFlightArtists = emptySet(), failedArtists = emptySet(), error = null)
    }
    return RecommendedArtistsState(accountId = accountId, users = users, cursor = cursor, restored = users.isNotEmpty())
}

/** 读取推荐画师静态缓存；不在「动态」页时也保持同一份数据。 */
@Composable
internal fun rememberRecommendedArtistsState(
    accountId: Long?, store: RecommendedArtistsStore = PtiloRecommendedArtistsStore
): RecommendedArtistsState {
    val state by store.state.collectAsState()
    return remember(state, accountId) {
        if (state.accountId == accountId) state else RecommendedArtistsState(accountId = accountId)
    }
}
