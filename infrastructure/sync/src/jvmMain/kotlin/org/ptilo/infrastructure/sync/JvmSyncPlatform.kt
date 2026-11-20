package org.ptilo.infrastructure.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.Properties
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Desktop 端同步凭据存储：保存于 ~/.ptilo/sync-credentials.properties 并强制设置 POSIX 0600 权限。
 */
class DesktopSyncCredentialStore(
    private val file: File = File(File(System.getProperty("user.home"), ".ptilo"), "sync-credentials.properties")
) : PtiloSyncCredentialStore {

    override fun load(): PtiloSyncCredentials {
        if (!file.exists()) return PtiloSyncCredentials()
        return runCatching {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            PtiloSyncCredentials(
                webDavUsername = props.getProperty("webdav.username", ""),
                webDavPassword = props.getProperty("webdav.password", ""),
                githubToken = props.getProperty("github.token", ""),
                aiTranslateApiKey = props.getProperty("ai.translate.api_key", "")
            )
        }.getOrDefault(PtiloSyncCredentials())
    }

    override fun save(credentials: PtiloSyncCredentials) {
        file.parentFile?.mkdirs()
        val props = Properties().apply {
            setProperty("webdav.username", credentials.webDavUsername.trim())
            setProperty("webdav.password", credentials.webDavPassword)
            setProperty("github.token", credentials.githubToken.trim())
            setProperty("ai.translate.api_key", credentials.aiTranslateApiKey.trim())
        }
        file.outputStream().use { props.store(it, "Ptilo Sync Credentials (Local Only - Never Export)") }
        runCatching {
            Files.setPosixFilePermissions(
                file.toPath(),
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            )
        }
    }

    override fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }
}

actual fun createDefaultSyncCredentialStore(): PtiloSyncCredentialStore = DesktopSyncCredentialStore()

/**
 * Desktop 端后台同步调度器：
 * - 变更后 5 秒防抖触发同步（参考 NeriPlayer 调度策略）
 * - 支持可配置间隔的后台周期同步（默认每 60 分钟）
 */
class DesktopPtiloSyncScheduler(
    private val onRunSync: suspend () -> Unit
) : PtiloSyncScheduler {

    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "ptilo-desktop-sync").apply { isDaemon = true }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var debouncedFuture: ScheduledFuture<*>? = null
    private var periodicFuture: ScheduledFuture<*>? = null

    @Synchronized
    override fun scheduleDebouncedSync(delaySeconds: Long) {
        debouncedFuture?.cancel(false)
        debouncedFuture = executor.schedule(
            { scope.launch { runCatching { onRunSync() } } },
            delaySeconds.coerceAtLeast(1L),
            TimeUnit.SECONDS
        )
    }

    @Synchronized
    override fun schedulePeriodicSync(intervalMinutes: Int) {
        periodicFuture?.cancel(false)
        val safeMinutes = intervalMinutes.coerceIn(15, 720).toLong()
        periodicFuture = executor.scheduleAtFixedRate(
            { scope.launch { runCatching { onRunSync() } } },
            safeMinutes,
            safeMinutes,
            TimeUnit.MINUTES
        )
    }

    @Synchronized
    override fun cancelPeriodicSync() {
        periodicFuture?.cancel(false)
        periodicFuture = null
        debouncedFuture?.cancel(false)
        debouncedFuture = null
    }
}
