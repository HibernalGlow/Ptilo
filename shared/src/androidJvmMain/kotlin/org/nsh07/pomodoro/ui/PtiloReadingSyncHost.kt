package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.quickreview.importedReviewRevision
import org.nsh07.pomodoro.ui.quickreview.importedRecommendationsRevision
import org.nsh07.pomodoro.ui.quickreview.invalidateReviewMarks
import org.nsh07.pomodoro.ui.quickreview.localReadingRevision
import org.nsh07.pomodoro.ui.quickreview.quickReviewTransaction
import org.nsh07.pomodoro.ui.reader.ReaderStore
import org.nsh07.pomodoro.ui.reader.importedReaderRevision
import org.nsh07.pomodoro.ui.reader.readerSyncRevision
import org.nsh07.pomodoro.ui.stats.PtiloStatsTracker
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.domain.RecommendationSyncArchive
import org.ptilo.core.domain.RecommendationSyncRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.sync.ReadingCloudSync
import org.ptilo.infrastructure.sync.ReadingMarks
import org.ptilo.infrastructure.sync.ReadingReviewState
import org.ptilo.infrastructure.sync.ReadingSyncLocal
import org.ptilo.infrastructure.sync.ReaderSyncArchive
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore

internal object PtiloReadingSyncRuntime {
    data class Status(val accountId: Long? = null, val text: String = "", val busy: Boolean = false, val error: Boolean = false)
    val status = MutableStateFlow(Status())
    val credentialsChanged = MutableStateFlow(0L)
    val requests = Channel<Long>(Channel.CONFLATED)

    fun refreshCredentials() { credentialsChanged.update { it + 1 } }
    fun request(accountId: Long) { requests.trySend(accountId) }
}

@Composable
internal fun PtiloPanelServices(accountId: Long?, settings: PtiloSettings, statistics: StatisticsUseCases) {
    LaunchedEffect(statistics) { PtiloStatsTracker.bind(statistics) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L); PtiloStatsTracker.recordHeartbeat(60_000L) } }
    PtiloReadingSyncHost(accountId, settings.syncWebDavUrl, settings.syncWebDavRemotePath)
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@Composable
private fun PtiloReadingSyncHost(accountId: Long?, url: String, path: String) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val repository = koinInject<RecommendationHistoryRepository>() as? RecommendationSyncRepository
    val accounts = koinInject<AccountRepository>()
    LaunchedEffect(lifecycle, accountId, url, path, repository, accounts) {
        PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status()
        if (accountId == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            PtiloReadingSyncRuntime.credentialsChanged.collectLatest { revision ->
                val credentials = createDefaultSyncCredentialStore().load()
                if (credentials.readingSyncAccountId != accountId) {
                    PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status()
                    return@collectLatest
                }
                if (credentials.readingSyncUrl != url || credentials.readingSyncPath != path) {
                    PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId,
                        "WebDAV 地址或路径已变更，请关闭后重新开启阅读同步", error = true)
                    return@collectLatest
                }
                val cloud = try { ReadingCloudSync(url, path, credentials, ReadingSyncLocalState(repository)) }
                catch (_: IllegalArgumentException) {
                    PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId, "请检查 HTTPS WebDAV 地址和恢复密钥", error = true)
                    return@collectLatest
                }
                coroutineScope session@{
                    val signals = Channel<Unit>(Channel.CONFLATED)
                    signals.trySend(Unit)
                    launch { while (isActive) { delay(5 * 60_000L); signals.trySend(Unit) } }
                    launch { for (requested in PtiloReadingSyncRuntime.requests) if (requested == accountId) signals.trySend(Unit) }
                    launch {
                        val historyChanges = if (credentials.readingSyncRecommendations) repository?.recommendationSyncChanges else null
                        merge(localReadingRevision, historyChanges ?: emptyFlow(), readerSyncRevision).filter { it == accountId }
                            .debounce(5_000L).collect { signals.trySend(Unit) }
                    }
                    for (signal in signals) {
                        PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId, "正在同步阅读记录…", busy = true)
                        try {
                            cloud.sync(accountId, credentials.readingSyncRecommendations) {
                                this@session.isActive && PtiloReadingSyncRuntime.credentialsChanged.value == revision &&
                                    accounts.getActiveAccount()?.userId == accountId
                            }
                            PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId, "阅读记录已同步")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId, e.readingSyncMessage(), error = true)
                        }
                    }
                }
            }
        }
    }
}

private fun Exception.readingSyncMessage(): String = when (this) {
    is org.ptilo.infrastructure.sync.ReadingSyncFailure -> message ?: "阅读同步未完成"
    else -> "阅读同步未完成，请检查 WebDAV 连接或文件；本机记录仍保留"
}

private class ReadingSyncLocalState(private val repository: RecommendationSyncRepository?) : ReadingSyncLocal {
    private var lastRecommendations: RecommendationSyncArchive? = null
    private val readerStore = ReaderStore()
    private var lastReader: ReaderSyncArchive? = null
    override suspend fun mergeMarks(accountId: Long, remote: ReadingMarks): ReadingMarks =
        quickReviewTransaction { it.mergeCloudMarks(accountId, remote) }.also { invalidateReviewMarks() }

    override suspend fun mergeReview(accountId: Long, remote: ReadingReviewState): ReadingReviewState =
        quickReviewTransaction { store ->
            val before = store.cloudReviewSnapshot(accountId)
            store.mergeCloudReview(accountId, remote).also { after ->
                if (before.batch != after.batch || before.preferences != after.preferences) importedReviewRevision.update { it + 1 }
            }
        }

    override suspend fun mergeRecommendations(accountId: Long, remote: RecommendationSyncArchive): RecommendationSyncArchive =
        requireNotNull(repository).mergeRecommendationArchive(accountId, remote, currentTimeMillis()).also {
            if (remote != RecommendationSyncArchive() && lastRecommendations != it) importedRecommendationsRevision.update { version -> version + 1 }
            lastRecommendations = it
        }

    override suspend fun mergeReader(accountId: Long, remote: ReaderSyncArchive): ReaderSyncArchive {
        val result = readerStore.capture(accountId).merge(remote)
        readerStore.apply(accountId, result)
        if (remote != ReaderSyncArchive() && lastReader != result) importedReaderRevision.update { it + 1 }
        lastReader = result
        return result
    }
}
