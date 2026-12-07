package org.ptilo.infrastructure.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission
import java.util.Properties
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Desktop 端同步凭据存储：保存于 ~/.ptilo/sync-credentials.properties 并强制设置 POSIX 0600 权限。
 */
class DesktopSyncCredentialStore(
    private val file: File = org.ptilo.core.domain.FreyaDesktopStorage.configDirectory().resolve("sync-credentials.properties")
) : PtiloSyncCredentialStore {

    override fun load(): PtiloSyncCredentials {
        if (!file.exists()) return PtiloSyncCredentials()
        return runCatching {
            val props = Properties()
            file.inputStream().use { props.load(it) }
            PtiloSyncCredentials(
                webDavUsername = props.getProperty("webdav.username", ""),
                webDavPassword = props.getProperty("webdav.password", ""),
                readingSyncKey = props.getProperty("reading.key", ""),
                readingSyncAccountId = props.getProperty("reading.account", "0").toLongOrNull() ?: 0,
                readingSyncUrl = props.getProperty("reading.url", ""),
                readingSyncPath = props.getProperty("reading.path", ""),
                readingSyncRecommendations = props.getProperty("reading.recommendations", "true").toBoolean(),
                readingSyncCollections = props.getProperty("reading.collections", "true").toBoolean(),
                githubToken = props.getProperty("github.token", ""),
                aiTranslateApiKey = props.getProperty("ai.translate.api_key", "")
            )
        }.getOrDefault(PtiloSyncCredentials())
    }

    override fun save(credentials: PtiloSyncCredentials) {
        val target = file.absoluteFile.toPath()
        Files.createDirectories(target.parent)
        val props = Properties().apply {
            setProperty("webdav.username", credentials.webDavUsername.trim())
            setProperty("webdav.password", credentials.webDavPassword)
            setProperty("reading.key", credentials.readingSyncKey)
            setProperty("reading.account", credentials.readingSyncAccountId.toString())
            setProperty("reading.url", credentials.readingSyncUrl)
            setProperty("reading.path", credentials.readingSyncPath)
            setProperty("reading.recommendations", credentials.readingSyncRecommendations.toString())
            setProperty("reading.collections", credentials.readingSyncCollections.toString())
            setProperty("github.token", credentials.githubToken.trim())
            setProperty("ai.translate.api_key", credentials.aiTranslateApiKey.trim())
        }
        val temp = Files.createTempFile(target.parent, ".ptilo-credentials-", ".tmp")
        try {
            if (Files.getFileStore(temp).supportsFileAttributeView("posix")) {
                Files.setPosixFilePermissions(temp, setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE))
            }
            Files.newOutputStream(temp).use { props.store(it, "Ptilo Sync Credentials (Local Only - Never Export)") }
            try { Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
            catch (_: AtomicMoveNotSupportedException) { Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING) }
        } finally {
            Files.deleteIfExists(temp)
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
