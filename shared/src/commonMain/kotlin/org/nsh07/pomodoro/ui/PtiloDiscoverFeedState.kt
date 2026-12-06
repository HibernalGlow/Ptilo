package org.nsh07.pomodoro.ui

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheAdapter
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource

/** Per-screen state only. Requests capture account, channel and batch before suspension. */
class PtiloDiscoverFeedState(
    initialChannel: DiscoverChannel,
    initialPeriod: RankingPeriod,
    private val scope: CoroutineScope,
    private val pixiv: PixivUseCases,
    private val shaftSource: ShaftRecommendationCacheSource,
    private val prefetch: (List<IllustSummaryDto>) -> Unit
) {
    val channel = mutableStateOf(initialChannel)
    val period = mutableStateOf(initialPeriod)
    val date = mutableStateOf<String?>(null)
    val restrict = mutableStateOf("all")
    val items = mutableStateOf<List<IllustSummaryDto>>(emptyList())
    val nextCursor = mutableStateOf<String?>(null)
    val loading = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    private val cache = mutableMapOf<String, CachedFeed>()
    private val insertedRelatedSources = mutableSetOf<Long>()
    private var generation = 0L
    private var accountId = pixiv.accountRepository.getActiveAccount()?.userId

    fun resetAccount() {
        generation++
        accountId = pixiv.accountRepository.getActiveAccount()?.userId
        cache.clear()
        insertedRelatedSources.clear()
        items.value = emptyList()
        nextCursor.value = null
        loading.value = false
        error.value = null
    }

    fun load(
        channel: DiscoverChannel = this.channel.value,
        period: RankingPeriod = this.period.value,
        append: Boolean = false,
        forceRefresh: Boolean = false,
        date: String? = this.date.value,
        restrict: String = this.restrict.value
    ) {
        val account = pixiv.accountRepository.getActiveAccount()?.userId
        if (account != accountId) resetAccount()
        val key = when (channel) {
            DiscoverChannel.RANKING -> "${channel.name}:${period.apiMode}:${date.orEmpty()}"
            DiscoverChannel.FOLLOWING -> "${channel.name}:$restrict"
            else -> channel.name
        }
        if (append && loading.value) return
        val previous = cache[key]
        if (append && previous?.nextCursor == null) return
        val changedParam = channel != this.channel.value ||
            period != this.period.value ||
            date != this.date.value ||
            restrict != this.restrict.value
        this.channel.value = channel
        this.period.value = period
        this.date.value = date
        this.restrict.value = restrict
        error.value = null
        val requestGeneration = ++generation
        if (!append && !forceRefresh && previous != null &&
            (channel != DiscoverChannel.RECOMMENDED || previous.items.isNotEmpty() || previous.nextCursor != null)) {
            show(previous)
            return
        }
        if (changedParam) {
            items.value = emptyList()
            nextCursor.value = null
        }
        loading.value = true
        val cursor = if (append) previous?.nextCursor else null
        scope.launch {
            try {
                val history = pixiv.recommendationHistory
                if (!append && !forceRefresh && channel == DiscoverChannel.RECOMMENDED && account != null && history != null) {
                    try {
                        val adapter = ShaftRecommendationCacheAdapter(history.repository)
                        shaftSource.read(account).forEach { (name, text) ->
                            adapter.decode(name, text)?.let { adapter.import(it, account) }
                        }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { /* Legacy caches are optional; the history database is independent. */ }
                    try {
                        history.prune(account)
                        val latest = history.repository.latestBatch(account, "illust")
                        if (latest != null) {
                            val restored = history.listItems(account, latest.id).map { it.snapshot }
                            if (restored.isNotEmpty() || latest.nextCursor != null) {
                                if (!isCurrent(account, requestGeneration)) return@launch
                                // Only the first local chunk is in memory; don't skip saved items to replay a remote cursor.
                                val cached = CachedFeed(
                                    restored, if (restored.size < latest.itemCount) LOCAL_CURSOR else latest.nextCursor,
                                    latest.id, restored.size, latest.itemCount, latest.nextCursor
                                )
                                cache[key] = cached
                                show(cached)
                                return@launch
                            }
                        }
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (failure: Exception) {
                        if (isCurrent(account, requestGeneration)) error.value = "本地推荐恢复失败：${failure.message}"
                    }
                }
                // A restored batch is read locally to its end before any explicit remote continuation.
                if (append && previous != null && previous.localOffset < previous.localCount && account != null && history != null) {
                    val local = history.listItems(account, previous.batchId!!, previous.localOffset).map { it.snapshot }
                    val offset = previous.localOffset + local.size
                    val cached = previous.copy(items = previous.items + local, localOffset = offset,
                        nextCursor = if (offset < previous.localCount) LOCAL_CURSOR else previous.remoteCursor)
                    if (isCurrent(account, requestGeneration)) { cache[key] = cached; show(cached) }
                    return@launch
                }
                val response = when (channel) {
                    DiscoverChannel.FOLLOWING -> pixiv.getFollowingFeed(restrict = restrict, limit = 40, cursor = cursor)
                    DiscoverChannel.RECOMMENDED -> pixiv.getHomeFeed(mode = "recommended", limit = 40, cursor = cursor, recommendationBatchId = previous?.batchId.takeIf { append })
                    DiscoverChannel.RANKING -> pixiv.getRankingFeed(mode = period.apiMode, date = date, limit = 40, cursor = cursor)
                    DiscoverChannel.NEW_ILLUSTS -> pixiv.getNewIllusts(limit = 40, cursor = cursor)
                    DiscoverChannel.MYPIXIV -> pixiv.getNiceFriendIllusts(limit = 40, cursor = cursor)
                }
                if (!isCurrent(account, requestGeneration)) return@launch
                if (response.ok) {
                    val data = response.data!!
                    if (!append && channel == DiscoverChannel.RECOMMENDED) insertedRelatedSources.clear()
                    val merged = if (append) (previous!!.items + data.items).distinctBy { it.id } else data.items.distinctBy { it.id }
                    val cached = CachedFeed(merged, data.nextCursor, data.recommendationBatchId)
                    cache[key] = cached
                    show(cached)
                    error.value = data.persistenceWarning
                } else error.value = response.error?.message ?: "加载失败"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (isCurrent(account, requestGeneration)) error.value = failure.message ?: "加载失败"
            } finally {
                if (isCurrent(account, requestGeneration)) loading.value = false
            }
        }
    }

    /**
     * 收藏推荐流中的作品后，拉取相关推荐并原地插入到该作品正下方（原后续作品顺延后移），
     * 同时原子更新当前推荐历史批次的顺序与快照。
     */
    fun insertRelatedAfterBookmark(
        sourceIllust: IllustSummaryDto,
        enabled: Boolean,
        limit: Int = 8,
        onInserted: (Int) -> Unit = {}
    ) {
        if (!enabled) return
        val key = DiscoverChannel.RECOMMENDED.name
        val initialFeed = cache[key] ?: return
        if (initialFeed.items.none { it.id == sourceIllust.id }) return
        if (!insertedRelatedSources.add(sourceIllust.id)) return

        val account = pixiv.accountRepository.getActiveAccount()?.userId
        val targetBatchId = initialFeed.batchId
        scope.launch {
            try {
                val resp = pixiv.getRelatedIllustrations(sourceIllust.id, limit = limit)
                if (!resp.ok) {
                    insertedRelatedSources.remove(sourceIllust.id)
                    return@launch
                }
                if (account != pixiv.accountRepository.getActiveAccount()?.userId) return@launch
                val latestFeed = cache[key] ?: return@launch
                if (latestFeed.batchId != targetBatchId) return@launch
                val anchorIdx = latestFeed.items.indexOfFirst { it.id == sourceIllust.id }
                if (anchorIdx < 0) return@launch

                val existingIds = latestFeed.items.mapTo(HashSet(latestFeed.items.size)) { it.id }
                val sourceTitle = sourceIllust.title.ifBlank { "#${sourceIllust.id}" }
                val fresh = resp.data?.items.orEmpty()
                    .distinctBy { it.id }
                    .filter { it.id !in existingIds }
                    .take(limit)
                    .map { rel ->
                        rel.copy(
                            recommendedFromIllustId = sourceIllust.id,
                            recommendedFromTitle = sourceTitle
                        )
                    }
                if (fresh.isEmpty()) return@launch

                val updatedItems = buildList(latestFeed.items.size + fresh.size) {
                    addAll(latestFeed.items.subList(0, anchorIdx + 1))
                    addAll(fresh)
                    addAll(latestFeed.items.subList(anchorIdx + 1, latestFeed.items.size))
                }
                val updatedFeed = latestFeed.copy(
                    items = updatedItems,
                    localOffset = if (latestFeed.localCount > 0) latestFeed.localOffset + fresh.size else latestFeed.localOffset,
                    localCount = if (latestFeed.localCount > 0) latestFeed.localCount + fresh.size else latestFeed.localCount
                )
                cache[key] = updatedFeed
                if (channel.value == DiscoverChannel.RECOMMENDED) {
                    items.value = updatedItems
                    prefetch(fresh)
                }

                val history = pixiv.recommendationHistory
                if (account != null && targetBatchId != null && history != null) {
                    runCatching {
                        history.insertRelatedAfter(account, targetBatchId, sourceIllust.id, fresh)
                    }
                }
                onInserted(fresh.size)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                insertedRelatedSources.remove(sourceIllust.id)
            }
        }
    }

    private fun isCurrent(account: Long?, request: Long) =
        request == generation && account == pixiv.accountRepository.getActiveAccount()?.userId

    private fun show(feed: CachedFeed) {
        items.value = feed.items
        nextCursor.value = if (feed.localOffset < feed.localCount) LOCAL_CURSOR else feed.nextCursor ?: feed.remoteCursor
        loading.value = false
        prefetch(feed.items)
    }

    companion object { private const val LOCAL_CURSOR = "ptilo:local-history" }
}
