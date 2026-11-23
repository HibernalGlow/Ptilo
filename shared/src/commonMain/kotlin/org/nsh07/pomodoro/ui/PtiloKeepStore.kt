package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatformTools
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.addToKeep
import org.ptilo.core.application.getKeptArtworks
import org.ptilo.core.application.observeKeepStatus
import org.ptilo.core.application.removeFromKeep
import org.ptilo.core.application.toggleKeep
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.KeepEntryDto

/**
 * 跨平台本地「留存（Keep）」状态中心：
 * - 统一通过 Koin 中的 `PixivUseCases` 读写（GUI 不直接操作 DAO/SQLite）
 * - 与 Pixiv 官方收藏、稍后再看完全独立
 * - 仅持久化 `(artworkId, createdAt)`，作品展示信息按需从内存缓存/本地历史/详情接口解析
 */
object PtiloKeepStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _keptIds = MutableStateFlow<Set<Long>>(emptySet())
    val keptIds: StateFlow<Set<Long>> = _keptIds.asStateFlow()

    private val _entries = MutableStateFlow<List<KeepEntryDto>>(emptyList())
    val entries: StateFlow<List<KeepEntryDto>> = _entries.asStateFlow()

    private val _resolvedArtworks = MutableStateFlow<Map<Long, IllustSummaryDto>>(emptyMap())
    val resolvedArtworks: StateFlow<Map<Long, IllustSummaryDto>> = _resolvedArtworks.asStateFlow()

    private val _resolvingIds = MutableStateFlow<Set<Long>>(emptySet())
    val resolvingIds: StateFlow<Set<Long>> = _resolvingIds.asStateFlow()

    private fun useCases(): PixivUseCases? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivUseCases>() }.getOrNull()

    init {
        startObserving()
        reload()
    }

    private fun startObserving() {
        scope.launch {
            val uc = useCases() ?: return@launch
            runCatching {
                uc.observeKeepStatus().collectLatest { ids ->
                    _keptIds.value = ids
                }
            }
        }
    }

    fun reload(ascending: Boolean = false) {
        scope.launch {
            val uc = useCases() ?: return@launch
            runCatching {
                val resp = uc.getKeptArtworks(limit = 500, offset = 0, ascending = ascending)
                val list = resp.data?.items.orEmpty()
                _entries.value = list
                _keptIds.value = list.mapTo(LinkedHashSet(list.size)) { it.artworkId }
                seedFromHistory(uc, list.map { it.artworkId })
            }
        }
    }

    fun isKept(artworkId: Long): Boolean = _keptIds.value.contains(artworkId)

    fun cacheArtwork(illust: IllustSummaryDto) {
        if (illust.id <= 0L) return
        _resolvedArtworks.update { it + (illust.id to illust) }
    }

    fun add(illust: IllustSummaryDto) {
        cacheArtwork(illust)
        _keptIds.update { it + illust.id }
        scope.launch {
            val uc = useCases() ?: return@launch
            runCatching {
                uc.addToKeep(illust.id)
                reload()
            }
        }
    }

    fun remove(artworkId: Long) {
        _keptIds.update { it - artworkId }
        _entries.update { list -> list.filterNot { it.artworkId == artworkId } }
        scope.launch {
            val uc = useCases() ?: return@launch
            runCatching {
                uc.removeFromKeep(artworkId)
            }
        }
    }

    /**
     * 单击即时切换留存状态，无需弹窗或二次确认。
     * @return 切换后的预期状态（true = 已留存，false = 已取消留存）
     */
    fun toggle(illust: IllustSummaryDto): Boolean {
        cacheArtwork(illust)
        val nextKept = !isKept(illust.id)
        _keptIds.update { if (nextKept) it + illust.id else it - illust.id }
        if (!nextKept) {
            _entries.update { list -> list.filterNot { it.artworkId == illust.id } }
        }
        scope.launch {
            val uc = useCases() ?: return@launch
            runCatching {
                uc.toggleKeep(illust.id)
                reload()
            }
        }
        return nextKept
    }

    /**
     * 按需解析尚未加载元数据的留存作品（优先命中本地浏览历史，再回落详情接口）。
     */
    fun ensureResolved(artworkIds: List<Long>) {
        val missing = artworkIds.filter { id ->
            id > 0L && !_resolvedArtworks.value.containsKey(id) && !_resolvingIds.value.contains(id)
        }
        if (missing.isEmpty()) return
        scope.launch {
            val uc = useCases() ?: return@launch
            _resolvingIds.update { it + missing }
            try {
                seedFromHistory(uc, missing)
                val stillMissing = missing.filter { !_resolvedArtworks.value.containsKey(it) }
                for (id in stillMissing.take(30)) {
                    val info = runCatching { uc.getIllustrationInfo(id) }.getOrNull()?.data
                    if (info != null) {
                        _resolvedArtworks.update { it + (id to info) }
                    }
                }
            } finally {
                _resolvingIds.update { it - missing.toSet() }
            }
        }
    }

    private fun seedFromHistory(uc: PixivUseCases, targetIds: List<Long>) {
        if (targetIds.isEmpty()) return
        val idSet = targetIds.toSet()
        val history = runCatching { uc.historyRepository.listRecent(500) }.getOrDefault(emptyList())
        val matched = history.filter { it.workId in idSet && it.workType != "novel" }
        if (matched.isNotEmpty()) {
            _resolvedArtworks.update { current ->
                val next = current.toMutableMap()
                for (entry in matched) {
                    if (!next.containsKey(entry.workId)) {
                        next[entry.workId] = IllustSummaryDto(
                            id = entry.workId,
                            title = entry.title,
                            authorId = entry.authorId,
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
                next
            }
        }
    }
}
