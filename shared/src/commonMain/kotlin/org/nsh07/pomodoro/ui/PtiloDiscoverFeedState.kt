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
    val items = mutableStateOf<List<IllustSummaryDto>>(emptyList())
    val nextCursor = mutableStateOf<String?>(null)
    val loading = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    private val cache = mutableMapOf<String, CachedFeed>()
    private var generation = 0L
    private var accountId = pixiv.accountRepository.getActiveAccount()?.userId

    fun resetAccount() {
        generation++
        accountId = pixiv.accountRepository.getActiveAccount()?.userId
        cache.clear()
        items.value = emptyList()
        nextCursor.value = null
        loading.value = false
        error.value = null
    }

    fun load(
        channel: DiscoverChannel = this.channel.value,
        period: RankingPeriod = this.period.value,
        append: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        val account = pixiv.accountRepository.getActiveAccount()?.userId
        if (account != accountId) resetAccount()
        val key = if (channel == DiscoverChannel.RANKING) "${channel.name}:${period.apiMode}" else channel.name
        if (append && loading.value) return
        val previous = cache[key]
        if (append && previous?.nextCursor == null) return
        val changedChannel = channel != this.channel.value || period != this.period.value
        this.channel.value = channel
        this.period.value = period
        error.value = null
        val requestGeneration = ++generation
        if (!append && !forceRefresh && previous != null) {
            show(previous)
            return
        }
        if (changedChannel) {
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
                        val latest = history.listBatches(account).firstOrNull { it.recommendationType == "illust" }
                        if (latest != null) {
                            val restored = history.listItems(account, latest.id).map { it.snapshot }
                            if (isCurrent(account, requestGeneration)) {
                                // Only the first local chunk is in memory; don't skip saved items to replay a remote cursor.
                                val cached = CachedFeed(restored, if (restored.size < latest.itemCount) LOCAL_CURSOR else latest.nextCursor,
                                                                    latest.id, restored.size, latest.itemCount, latest.nextCursor)
                                cache[key] = cached
                                show(cached)
                            }
                            return@launch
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
                    DiscoverChannel.FOLLOWING -> pixiv.getFollowingFeed(limit = 40, cursor = cursor)
                    DiscoverChannel.RECOMMENDED -> pixiv.getHomeFeed(mode = "recommended", limit = 40, cursor = cursor, recommendationBatchId = previous?.batchId)
                    DiscoverChannel.RANKING -> pixiv.getHomeFeed(mode = period.apiMode, limit = 40, cursor = cursor)
                    DiscoverChannel.NEW_ILLUSTS -> pixiv.getNewIllusts(limit = 40, cursor = cursor)
                    DiscoverChannel.MYPIXIV -> pixiv.getNiceFriendIllusts(limit = 40, cursor = cursor)
                }
                if (!isCurrent(account, requestGeneration)) return@launch
                if (response.ok) {
                    val data = response.data!!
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
