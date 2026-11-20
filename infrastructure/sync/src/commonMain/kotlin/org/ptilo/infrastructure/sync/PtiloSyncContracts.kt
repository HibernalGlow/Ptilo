package org.ptilo.infrastructure.sync

/**
 * 跨平台同步凭据安全存储契约：
 * - 替换 NeriPlayer 的 Android-only EncryptedSharedPreferences 实现
 * - Android 端使用应用私有加密/受限存储；Desktop 端使用 ~/.ptilo/sync-credentials.properties（POSIX 0600 权限）
 */
interface PtiloSyncCredentialStore {
    fun load(): PtiloSyncCredentials
    fun save(credentials: PtiloSyncCredentials)
    fun clear()
}

/**
 * 跨平台后台同步调度器契约：
 * - Android 端通过 WorkManager / 后台任务调度
 * - Desktop 端通过 ScheduledExecutorService 执行 5 秒防抖 + 周期同步
 */
interface PtiloSyncScheduler {
    fun scheduleDebouncedSync(delaySeconds: Long = 5L)
    fun schedulePeriodicSync(intervalMinutes: Int)
    fun cancelPeriodicSync()
}

expect fun createDefaultSyncCredentialStore(): PtiloSyncCredentialStore
