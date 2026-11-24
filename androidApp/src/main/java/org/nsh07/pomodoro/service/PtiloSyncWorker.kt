package org.nsh07.pomodoro.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.nsh07.pomodoro.ui.PtiloFavoriteTagStore
import org.nsh07.pomodoro.ui.PtiloMuteStore
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.infrastructure.sync.PtiloSyncCoordinator
import org.ptilo.infrastructure.sync.PtiloSyncScheduler
import java.util.concurrent.TimeUnit

/**
 * Android 端基于 WorkManager 的云同步后台 Worker：
 * 适配 Ptilo 本地仓储，在联网状态下静默执行 WebDAV / GitHub 双向同步。
 */
class PtiloSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val settingsRepository: SettingsRepository by inject()
    private val historyRepository: HistoryRepository by inject()
    private val watchLaterRepository: WatchLaterRepository? by lazy { runCatching { getKoin().get<WatchLaterRepository>() }.getOrNull() }
    private val muteRepository: MuteRepository? by lazy { runCatching { getKoin().get<MuteRepository>() }.getOrNull() }
    private val presetCollectionRepository: PresetCollectionSyncRepository? by lazy {
        runCatching { getKoin().get<PresetCollectionRepository>() as? PresetCollectionSyncRepository }.getOrNull()
    }

    override suspend fun doWork(): Result {
        val settings = settingsRepository.load()
        if (!settings.syncAutoEnabled) return Result.success()
        val coordinator = PtiloSyncCoordinator(
            settingsRepository = settingsRepository,
            historyRepository = historyRepository,
            watchLaterRepository = watchLaterRepository,
            muteRepository = muteRepository,
            accountRepository = getKoin().get<AccountRepository>(),
            favoriteTagStore = PtiloFavoriteTagStore,
            onMutesApplied = PtiloMuteStore::reloadAll,
            presetCollectionRepository = presetCollectionRepository
        )
        val (res, _) = coordinator.syncNow(settings)
        return if (res.ok) Result.success() else Result.retry()
    }
}

/**
 * Android 端 WorkManager 同步调度器实现（注册到 AndroidSyncHostBridge）。
 */
class AndroidWorkManagerSyncScheduler(
    private val context: Context
) : PtiloSyncScheduler {

    private val workManager: WorkManager get() = WorkManager.getInstance(context.applicationContext)

    private val networkConstraints: Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    override fun scheduleDebouncedSync(delaySeconds: Long) {
        val req = OneTimeWorkRequestBuilder<PtiloSyncWorker>()
            .setConstraints(networkConstraints)
            .setInitialDelay(delaySeconds.coerceAtLeast(1L), TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(UNIQUE_DEBOUNCED_WORK, ExistingWorkPolicy.REPLACE, req)
    }

    override fun schedulePeriodicSync(intervalMinutes: Int) {
        val safeMinutes = intervalMinutes.coerceIn(15, 720).toLong()
        val req = PeriodicWorkRequestBuilder<PtiloSyncWorker>(safeMinutes, TimeUnit.MINUTES)
            .setConstraints(networkConstraints)
            .build()
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }

    override fun cancelPeriodicSync() {
        workManager.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
        workManager.cancelUniqueWork(UNIQUE_DEBOUNCED_WORK)
    }

    companion object {
        private const val UNIQUE_DEBOUNCED_WORK = "ptilo_sync_debounced"
        private const val UNIQUE_PERIODIC_WORK = "ptilo_sync_periodic"
    }
}
