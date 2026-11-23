package org.ptilo.infrastructure.sync

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Android 端同步凭据存储与 WorkManager 宿主桥接注册中心。
 * - 在 androidApp 启动时通过 `AndroidSyncHostBridge.init(context, scheduler)` 注入 Application Context 与 WorkManager 调度器。
 */
object AndroidSyncHostBridge {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var workManagerScheduler: PtiloSyncScheduler? = null

    fun init(context: Context, scheduler: PtiloSyncScheduler? = null) {
        appContext = context.applicationContext
        if (scheduler != null) {
            workManagerScheduler = scheduler
        }
    }

    internal fun contextOrNull(): Context? = appContext

    fun schedulerOrNull(): PtiloSyncScheduler? = workManagerScheduler
}

/**
 * Android 端应用私有凭据存储（MODE_PRIVATE，禁止随普通备份 JSON 导出）。
 */
class AndroidSyncCredentialStore(
    private val prefsProvider: () -> SharedPreferences? = {
        AndroidSyncHostBridge.contextOrNull()
            ?.getSharedPreferences("ptilo_sync_credentials_private", Context.MODE_PRIVATE)
    }
) : PtiloSyncCredentialStore {

    override fun load(): PtiloSyncCredentials {
        val prefs = prefsProvider() ?: return PtiloSyncCredentials()
        return PtiloSyncCredentials(
            webDavUsername = prefs.getString("webdav_username", "").orEmpty(),
            webDavPassword = prefs.getString("webdav_password", "").orEmpty(),
            readingSyncKey = prefs.getString("reading_sync_key", "").orEmpty(),
            readingSyncAccountId = prefs.getLong("reading_sync_account", 0),
            readingSyncUrl = prefs.getString("reading_sync_url", "").orEmpty(),
            readingSyncPath = prefs.getString("reading_sync_path", "").orEmpty(),
            readingSyncRecommendations = prefs.getBoolean("reading_sync_recommendations", true),
            readingSyncCollections = prefs.getBoolean("reading_sync_collections", true),
            githubToken = prefs.getString("github_token", "").orEmpty(),
            aiTranslateApiKey = prefs.getString("ai_translate_api_key", "").orEmpty()
        )
    }

    override fun save(credentials: PtiloSyncCredentials) {
        val prefs = prefsProvider() ?: return
        prefs.edit()
            .putString("webdav_username", credentials.webDavUsername.trim())
            .putString("webdav_password", credentials.webDavPassword)
            .putString("reading_sync_key", credentials.readingSyncKey)
            .putLong("reading_sync_account", credentials.readingSyncAccountId)
            .putString("reading_sync_url", credentials.readingSyncUrl)
            .putString("reading_sync_path", credentials.readingSyncPath)
            .putBoolean("reading_sync_recommendations", credentials.readingSyncRecommendations)
            .putBoolean("reading_sync_collections", credentials.readingSyncCollections)
            .putString("github_token", credentials.githubToken.trim())
            .putString("ai_translate_api_key", credentials.aiTranslateApiKey.trim())
            .apply()
    }

    override fun clear() {
        prefsProvider()?.edit()?.clear()?.apply()
    }
}

actual fun createDefaultSyncCredentialStore(): PtiloSyncCredentialStore = AndroidSyncCredentialStore()

/**
 * Android 端默认同步调度器：优先委派给 androidApp 注入的 WorkManager 调度器，
 * 在测试或未注册 WorkManager 时回退到协程防抖调度。
 */
class AndroidFallbackSyncScheduler(
    private val onRunSync: suspend () -> Unit
) : PtiloSyncScheduler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debounceJob: Job? = null

    override fun scheduleDebouncedSync(delaySeconds: Long) {
        AndroidSyncHostBridge.schedulerOrNull()?.let {
            it.scheduleDebouncedSync(delaySeconds)
            return
        }
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(delaySeconds.coerceAtLeast(1L) * 1000L)
            runCatching { onRunSync() }
        }
    }

    override fun schedulePeriodicSync(intervalMinutes: Int) {
        AndroidSyncHostBridge.schedulerOrNull()?.schedulePeriodicSync(intervalMinutes)
    }

    override fun cancelPeriodicSync() {
        debounceJob?.cancel()
        AndroidSyncHostBridge.schedulerOrNull()?.cancelPeriodicSync()
    }
}
