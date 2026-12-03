package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import org.nsh07.pomodoro.ui.comic.ComicReaderStore
import org.nsh07.pomodoro.ui.comic.comicReaderSyncRevision
import org.nsh07.pomodoro.ui.reader.ReaderStore
import org.nsh07.pomodoro.ui.reader.importedReaderRevision
import org.nsh07.pomodoro.ui.reader.readerSyncRevision
import org.nsh07.pomodoro.ui.stats.PtiloStatsTracker
import org.nsh07.pomodoro.ui.stats.StatisticsSyncAdapter
import org.nsh07.pomodoro.ui.stats.importedStatisticsRevision
import org.ptilo.core.application.statistics.StatisticsUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.domain.RecommendationSyncArchive
import org.ptilo.core.domain.RecommendationSyncRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.statistics.StatisticsRepository
import org.ptilo.infrastructure.sync.ComicReaderSyncArchive
import org.ptilo.infrastructure.sync.ReadingCloudSync
import org.ptilo.infrastructure.sync.ReadingMarks
import org.ptilo.infrastructure.sync.ReadingReviewState
import org.ptilo.infrastructure.sync.ReadingSyncLocal
import org.ptilo.infrastructure.sync.ReaderSyncArchive
import org.ptilo.infrastructure.sync.StatisticsSyncArchive
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore

val importedFeedProgressRevision = MutableStateFlow(0L)

internal object PtiloReadingSyncRuntime {
    data class Status(val accountId: Long? = null, val text: String = "", val busy: Boolean = false, val error: Boolean = false)
    val status = MutableStateFlow(Status())
    val credentialsChanged = MutableStateFlow(0L)
    val requests = Channel<Long>(Channel.CONFLATED)

    fun refreshCredentials() { credentialsChanged.update { it + 1 } }
    fun request(accountId: Long) { requests.trySend(accountId) }
}

internal data class PtiloQuickSyncController(
    val isSyncing: Boolean,
    val triggerSync: () -> Unit
)

@Composable
internal fun rememberPtiloQuickSyncController(
    accountId: Long?,
    settings: PtiloSettings,
    onSettingsUpdated: (PtiloSettings) -> Unit,
    onShowMessage: (String) -> Unit
): PtiloQuickSyncController {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val settingsRepository = koinInject<org.ptilo.core.domain.SettingsRepository>()
    val historyRepository = koinInject<org.ptilo.core.domain.HistoryRepository>()
    val muteRepository = koinInject<org.ptilo.core.domain.MuteRepository>()
    val watchLaterRepository = koinInject<org.ptilo.core.domain.WatchLaterRepository>()
    val accountRepository = koinInject<AccountRepository>()
    val collectionRepository = koinInject<org.ptilo.core.domain.PresetCollectionRepository>()
        as? org.ptilo.core.domain.PresetCollectionSyncRepository
    val credentialStore = androidx.compose.runtime.remember { createDefaultSyncCredentialStore() }
    val coordinator = androidx.compose.runtime.remember(
        settingsRepository, historyRepository, muteRepository, watchLaterRepository, credentialStore, accountRepository, collectionRepository
    ) {
        org.ptilo.infrastructure.sync.PtiloSyncCoordinator(
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            muteRepository = muteRepository,
            watchLaterRepository = watchLaterRepository,
            favoriteTagStore = PtiloFavoriteTagStore,
            comicReaderSyncBridge = ComicReaderStore(),
            gestureCommandsSyncBridge = org.nsh07.pomodoro.ui.gesture.PtiloGestureSyncBridge,
            onMutesApplied = PtiloMuteStore::reloadAll,
            accountRepository = accountRepository,
            presetCollectionRepository = collectionRepository,
            credentialStore = credentialStore
        )
    }
    var cloudBusy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val readingStatus by PtiloReadingSyncRuntime.status.collectAsState()
    val readingBusy = readingStatus.busy && readingStatus.accountId == accountId
    val isSyncing = cloudBusy || readingBusy
    val latestSettings by androidx.compose.runtime.rememberUpdatedState(settings)
    val latestAccountId by androidx.compose.runtime.rememberUpdatedState(accountId)

    return PtiloQuickSyncController(
        isSyncing = isSyncing,
        triggerSync = {
            if (isSyncing) {
                onShowMessage("正在同步中…")
            } else {
                val curSettings = latestSettings
                val curAccountId = latestAccountId
                val hasCloudSync = curSettings.syncProvider != org.ptilo.core.domain.SyncProviderType.NONE
                val hasReadingSync = curAccountId != null && credentialStore.load().readingSyncAccountId == curAccountId
                if (!hasCloudSync && !hasReadingSync) {
                    onShowMessage("请先在「设置 → 同步」中配置同步服务")
                } else {
                    if (hasReadingSync && curAccountId != null) {
                        PtiloReadingSyncRuntime.request(curAccountId)
                    }
                    if (hasCloudSync) {
                        cloudBusy = true
                        onShowMessage("正在同步云端数据…")
                        scope.launch {
                            try {
                                val (res, updated) = coordinator.syncNow(curSettings)
                                onSettingsUpdated(updated)
                                onShowMessage(res.message)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                onShowMessage("同步失败：${e.message ?: "请检查网络或配置"}")
                            } finally {
                                cloudBusy = false
                            }
                        }
                    } else {
                        onShowMessage("已触发阅读与采集同步…")
                    }
                }
            }
        }
    )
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
    val collectionRepository = koinInject<PresetCollectionRepository>() as? PresetCollectionSyncRepository
    val feedProgressRepository = koinInject<FeedProgressRepository>()
    val accounts = koinInject<AccountRepository>()
    val statisticsRepository = koinInject<StatisticsRepository>()
    LaunchedEffect(lifecycle, accountId, url, path, repository, collectionRepository, feedProgressRepository, accounts, statisticsRepository) {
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
                val cloud = try { ReadingCloudSync(url, path, credentials, ReadingSyncLocalState(repository, collectionRepository, feedProgressRepository, statisticsRepository)) }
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
                        val collectionChanges = if (credentials.readingSyncCollections) collectionRepository?.presetCollectionSyncChanges else null
                        val feedProgressChanges = if (credentials.readingSyncFeedProgress) feedProgressRepository.feedProgressChanges else null
                        merge(localReadingRevision, historyChanges ?: emptyFlow(), collectionChanges ?: emptyFlow(), readerSyncRevision, comicReaderSyncRevision, feedProgressChanges ?: emptyFlow()).filter { it == accountId }
                            .debounce(5_000L).collect { signals.trySend(Unit) }
                    }
                    for (signal in signals) {
                        PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId, "正在同步阅读与采集记录…", busy = true)
                        try {
                            val delta = cloud.sync(accountId, credentials.readingSyncRecommendations, credentials.readingSyncCollections, credentials.readingSyncFeedProgress) {
                                this@session.isActive && PtiloReadingSyncRuntime.credentialsChanged.value == revision &&
                                    accounts.getActiveAccount()?.userId == accountId
                            }
                            PtiloReadingSyncRuntime.status.value = PtiloReadingSyncRuntime.Status(accountId, delta.statusText())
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

private fun org.ptilo.infrastructure.sync.MergeDelta.statusText(): String = when {
    isEmpty -> "阅读记录已同步"
    remoteWins == 0 -> "阅读记录已同步 · 本机覆盖 $localWins 项"
    localWins == 0 -> "阅读记录已同步 · 云端并入 $remoteWins 项"
    else -> "阅读记录已同步 · 本机覆盖 $localWins 项 · 云端并入 $remoteWins 项"
}

private class ReadingSyncLocalState(
    private val repository: RecommendationSyncRepository?,
    private val collectionRepository: PresetCollectionSyncRepository?,
    private val feedProgressRepository: FeedProgressRepository?,
    statisticsRepository: StatisticsRepository
) : ReadingSyncLocal {
    private var lastRecommendations: RecommendationSyncArchive? = null
    private var lastCollections: PresetCollectionSyncArchive? = null
    private var lastFeedProgress: FeedProgressSyncArchive? = null
    private val readerStore = ReaderStore()
    private var lastReader: ReaderSyncArchive? = null
    private val comicReaderStore = ComicReaderStore()
    private val statisticsAdapter = StatisticsSyncAdapter(statisticsRepository)
    private var lastStatistics: StatisticsSyncArchive? = null
    private var pendingDelta = org.ptilo.infrastructure.sync.MergeDelta()

    override suspend fun mergeMarks(accountId: Long, remote: ReadingMarks): ReadingMarks =
        quickReviewTransaction { store ->
            store.mergeCloudMarks(accountId, remote) { pendingDelta += it }
        }.also { invalidateReviewMarks() }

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

    override suspend fun mergeComicReader(accountId: Long, remote: ComicReaderSyncArchive): ComicReaderSyncArchive {
        val result = comicReaderStore.capture(accountId).merge(remote)
        comicReaderStore.apply(accountId, result)
        return result
    }

    override suspend fun mergeStatistics(accountId: Long, remote: StatisticsSyncArchive): StatisticsSyncArchive {
        val result = statisticsAdapter.mergeArchive(accountId, remote, currentTimeMillis())
        if (remote != StatisticsSyncArchive() && lastStatistics != result) importedStatisticsRevision.update { it + 1 }
        lastStatistics = result
        return result
    }

    override suspend fun mergeCollections(accountId: Long, remote: PresetCollectionSyncArchive): PresetCollectionSyncArchive {
        val merge = collectionRepository?.mergeCollectionArchiveWithDelta(accountId, remote, currentTimeMillis())
            ?: return remote
        pendingDelta += org.ptilo.infrastructure.sync.MergeDelta(
            localWins = merge.delta.localWins,
            remoteWins = merge.delta.remoteWins
        )
        if (remote != PresetCollectionSyncArchive() && lastCollections != merge.archive) {
            importedCollectionsRevision.update { version -> version + 1 }
        }
        lastCollections = merge.archive
        return merge.archive
    }

    override suspend fun mergeFeedProgress(accountId: Long, remote: FeedProgressSyncArchive): FeedProgressSyncArchive {
        val result = feedProgressRepository?.mergeSyncArchive(accountId, remote, currentTimeMillis()) ?: remote
        if (remote != FeedProgressSyncArchive() && lastFeedProgress != result) {
            importedFeedProgressRevision.update { it + 1 }
        }
        lastFeedProgress = result
        return result
    }

    override fun takeMergeDelta(): org.ptilo.infrastructure.sync.MergeDelta {
        val delta = pendingDelta
        pendingDelta = org.ptilo.infrastructure.sync.MergeDelta()
        return delta
    }
}
