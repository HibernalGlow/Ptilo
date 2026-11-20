package org.ptilo.plugin.manager

import app.cash.zipline.Zipline
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.ptilo.plugin.api.HostCapabilities
import org.ptilo.plugin.api.HostHttpRequest
import org.ptilo.plugin.api.HostHttpResponse
import org.ptilo.plugin.api.HostHttpService
import org.ptilo.plugin.api.HostLogService
import org.ptilo.plugin.api.HostStorageService
import org.ptilo.plugin.api.InstalledPluginRecord
import org.ptilo.plugin.api.PluginLifecycleState
import org.ptilo.plugin.api.PluginManifest
import org.ptilo.plugin.api.PluginPermission
import org.ptilo.plugin.api.PluginVersionCompat
import org.ptilo.plugin.zipline.ZiplinePluginInstance

fun interface PluginPackageDownloader {
    suspend fun downloadToFile(url: String, destFile: File): Result<File>
}

fun interface PluginSignatureVerifier {
    fun verify(manifest: PluginManifest, packageBytes: ByteArray): Result<Unit>
}

interface PluginHostEnvironment {
    val hostId: String
    val hostVersion: String
    val platform: String
    val pluginsRootDir: File
    val supportsMcp: Boolean
    fun log(level: String, pluginId: String, tag: String, message: String)
    suspend fun executeHttp(pluginId: String, request: HostHttpRequest): HostHttpResponse
}

@Serializable
private data class PluginRegistryFile(
    val plugins: List<InstalledPluginRecord> = emptyList()
)

/**
 * 通用插件管理器（完全与 Ptilo/Pixiv 业务解耦，可独立复用于任何 CMP/Kotlin 项目）：
 * - `.ptplugin` 安全解压：Zip Slip 路径穿越防护 + ZIP Bomb 体积/条目上限校验 + SHA-256 校验 + 签名验证预留
 * - 支持本地包安装、GitHub Release / 直链安装、版本兼容校验、更新与失败回滚
 * - 更新新增权限时要求用户二次确认，确认前不自动启动
 * - 按需启动单插件隔离 Zipline 实例，支持启用/禁用/卸载与彻底释放资源
 */
class GenericPluginManager(
    private val environment: PluginHostEnvironment,
    private val downloader: PluginPackageDownloader,
    private val signatureVerifier: PluginSignatureVerifier = PluginSignatureVerifier { _, _ -> Result.success(Unit) },
    private val extraHostBindings: (PluginManifest, List<PluginPermission>, Zipline) -> Unit = { _, _, _ -> }
) {
    /** 插件安装根目录，供设置页展示与外部排查。 */
    val pluginsRootDir: File
        get() = environment.pluginsRootDir

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val registryMutex = Mutex()
    private val runningInstances = ConcurrentHashMap<String, ZiplinePluginInstance>()
    private val records = ConcurrentHashMap<String, InstalledPluginRecord>()

    private val registryFile: File
        get() = File(environment.pluginsRootDir, "registry.json")

    init {
        environment.pluginsRootDir.mkdirs()
        loadRegistryFromDisk()
    }

    fun listInstalled(): List<InstalledPluginRecord> =
        records.values.sortedBy { it.manifest.name.lowercase() }

    fun getInstalled(pluginId: String): InstalledPluginRecord? = records[pluginId]

    fun getRunningInstance(pluginId: String): ZiplinePluginInstance? =
        runningInstances[pluginId]?.takeIf { !it.isClosed }

    suspend fun installFromLocalFile(
        packageFile: File,
        approvePermissions: Boolean = true
    ): Result<InstalledPluginRecord> = registryMutex.withLock {
        runCatching {
            require(packageFile.exists() && packageFile.isFile) {
                "插件包不存在: ${packageFile.absolutePath}"
            }
            installPackageInternal(packageFile, approvePermissions)
        }
    }

    suspend fun installFromUrl(
        packageUrl: String,
        approvePermissions: Boolean = true
    ): Result<InstalledPluginRecord> {
        val tempFile = File.createTempFile("ptilo_plugin_dl_", ".ptplugin", environment.pluginsRootDir.apply { mkdirs() })
        return try {
            val dl = downloader.downloadToFile(packageUrl, tempFile)
            if (dl.isFailure) {
                return Result.failure(dl.exceptionOrNull() ?: IllegalStateException("下载插件包失败: $packageUrl"))
            }
            installFromLocalFile(tempFile, approvePermissions)
        } finally {
            tempFile.delete()
        }
    }

    suspend fun approvePendingPermissions(pluginId: String): Result<InstalledPluginRecord> = registryMutex.withLock {
        val current = records[pluginId]
            ?: return Result.failure(IllegalArgumentException("未找到插件: $pluginId"))
        val updated = current.copy(
            approvedPermissions = current.manifest.permissions.distinct(),
            pendingNewPermissions = emptyList(),
            enabled = true,
            state = if (runningInstances.containsKey(pluginId)) PluginLifecycleState.ACTIVE else PluginLifecycleState.ENABLED,
            updatedAt = System.currentTimeMillis()
        )
        records[pluginId] = updated
        saveRegistryToDisk()
        Result.success(updated)
    }

    suspend fun setEnabled(pluginId: String, enabled: Boolean): Result<InstalledPluginRecord> {
        if (!enabled) {
            stopPlugin(pluginId)
        }
        return registryMutex.withLock {
            val current = records[pluginId]
                ?: return@withLock Result.failure(IllegalArgumentException("未找到插件: $pluginId"))
            if (enabled && current.pendingNewPermissions.isNotEmpty()) {
                return@withLock Result.failure(
                    IllegalStateException("插件 $pluginId 更新后新增了权限 ${current.pendingNewPermissions}，请先确认权限")
                )
            }
            val updated = current.copy(
                enabled = enabled,
                state = if (enabled) PluginLifecycleState.ENABLED else PluginLifecycleState.DISABLED,
                updatedAt = System.currentTimeMillis()
            )
            records[pluginId] = updated
            saveRegistryToDisk()
            Result.success(updated)
        }
    }

    /**
     * 按需启动插件（不会无条件启动所有插件）。
     */
    suspend fun ensureStarted(pluginId: String): Result<ZiplinePluginInstance> {
        runningInstances[pluginId]?.takeIf { !it.isClosed }?.let { return Result.success(it) }

        val record = records[pluginId]
            ?: return Result.failure(IllegalArgumentException("未安装插件: $pluginId"))
        if (!record.enabled) {
            return Result.failure(IllegalStateException("插件 $pluginId 当前已禁用"))
        }
        if (record.pendingNewPermissions.isNotEmpty()) {
            return Result.failure(IllegalStateException("插件 $pluginId 等待新权限确认: ${record.pendingNewPermissions}"))
        }

        val approvedPerms = record.approvedPermissions
        val storageFile = File(environment.pluginsRootDir, "storage/${record.manifest.id}.json")
        val logSvc = object : HostLogService {
            override fun log(level: String, tag: String, message: String) {
                environment.log(level, record.manifest.id, tag, message)
            }
        }
        val storageSvc = ScopedJsonHostStorageService(
            file = storageFile,
            hasPermission = { PluginPermission.STORAGE_KV in approvedPerms }
        )
        val httpSvc = object : HostHttpService {
            override suspend fun execute(request: HostHttpRequest): HostHttpResponse {
                if (PluginPermission.NETWORK_READ !in approvedPerms) {
                    return HostHttpResponse(statusCode = 403, error = "插件未获授权 NETWORK_READ 权限")
                }
                return environment.executeHttp(record.manifest.id, request)
            }
        }

        val startRes = ZiplinePluginInstance.start(
            manifest = record.manifest,
            pluginDir = File(record.installDir),
            logService = logSvc,
            storageService = storageSvc,
            httpService = httpSvc,
            extraHostBindings = { zipline ->
                extraHostBindings(record.manifest, approvedPerms, zipline)
            }
        )

        val instance = startRes.getOrElse { err ->
            updateRecordState(pluginId, PluginLifecycleState.ERROR, err.message)
            return Result.failure(err)
        }

        val capabilities = HostCapabilities(
            hostId = environment.hostId,
            hostVersion = environment.hostVersion,
            platform = environment.platform,
            supportsNetwork = PluginPermission.NETWORK_READ in approvedPerms,
            supportsStorage = PluginPermission.STORAGE_KV in approvedPerms,
            supportsCommands = PluginPermission.COMMANDS in approvedPerms,
            supportsMcp = environment.supportsMcp && PluginPermission.MCP_TOOLS in approvedPerms,
            grantedPermissions = approvedPerms
        )

        val activation = instance.activate(capabilities).getOrElse { err ->
            instance.stopAndClose()
            updateRecordState(pluginId, PluginLifecycleState.ERROR, err.message)
            return Result.failure(err)
        }

        if (!activation.accepted) {
            instance.stopAndClose()
            val msg = activation.message.ifBlank { "插件拒绝激活" }
            updateRecordState(pluginId, PluginLifecycleState.ERROR, msg)
            return Result.failure(IllegalStateException(msg))
        }

        runningInstances[pluginId] = instance
        updateRecordState(pluginId, PluginLifecycleState.ACTIVE, null)
        return Result.success(instance)
    }

    suspend fun stopPlugin(pluginId: String) {
        val instance = runningInstances.remove(pluginId)
        if (instance != null) {
            instance.stopAndClose()
        }
        val rec = records[pluginId]
        if (rec != null && rec.state == PluginLifecycleState.ACTIVE) {
            updateRecordState(
                pluginId,
                if (rec.enabled) PluginLifecycleState.STOPPED else PluginLifecycleState.DISABLED,
                null
            )
        }
    }

    suspend fun stopAll() {
        val ids = runningInstances.keys.toList()
        ids.forEach { stopPlugin(it) }
    }

    suspend fun uninstall(pluginId: String, purgeStorage: Boolean = false): Result<Boolean> {
        stopPlugin(pluginId)
        return registryMutex.withLock {
            val removed = records.remove(pluginId) ?: return@withLock Result.success(false)
            File(removed.installDir).deleteRecursively()
            if (purgeStorage) {
                File(environment.pluginsRootDir, "storage/$pluginId.json").delete()
            }
            saveRegistryToDisk()
            Result.success(true)
        }
    }

    private suspend fun installPackageInternal(
        packageFile: File,
        approvePermissions: Boolean
    ): InstalledPluginRecord {
        val packageBytes = packageFile.readBytes()
        require(packageBytes.size <= MAX_ARCHIVE_BYTES) {
            "插件包大小超出安全上限 (${MAX_ARCHIVE_BYTES / (1024 * 1024)}MB)"
        }
        val sha256 = sha256Hex(packageBytes)

        val stagingDir = File(environment.pluginsRootDir, ".staging_${System.currentTimeMillis()}").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            extractArchiveSafely(packageFile, stagingDir)

            val manifestFile = File(stagingDir, "plugin.json")
            require(manifestFile.exists()) { "插件包缺少 plugin.json 元数据文件" }

            val manifest = json.decodeFromString(PluginManifest.serializer(), manifestFile.readText(Charsets.UTF_8))
            require(manifest.id.matches(Regex("^[a-zA-Z0-9._-]+$"))) {
                "非法的插件 ID: ${manifest.id}"
            }
            require(PluginVersionCompat.isHostCompatible(environment.hostVersion, manifest.minHostVersion)) {
                "插件 ${manifest.name} 需要宿主版本 >= ${manifest.minHostVersion}（当前 ${environment.hostVersion}）"
            }
            val ziplineManifest = File(stagingDir, manifest.ziplineManifestPath)
            require(ziplineManifest.exists()) {
                "插件包缺少 Zipline Manifest: ${manifest.ziplineManifestPath}"
            }

            signatureVerifier.verify(manifest, packageBytes).getOrThrow()

            val existing = records[manifest.id]
            val targetDir = File(environment.pluginsRootDir, "installed/${manifest.id}")
            val backupDir = File(environment.pluginsRootDir, ".backup_${manifest.id}_${System.currentTimeMillis()}")

            // 若已有旧版本，先停止实例并保留备份，失败时自动回滚
            if (runningInstances.containsKey(manifest.id)) {
                stopPlugin(manifest.id)
            }
            if (targetDir.exists()) {
                targetDir.copyRecursively(backupDir, overwrite = true)
            }

            try {
                targetDir.deleteRecursively()
                targetDir.parentFile?.mkdirs()
                check(stagingDir.renameTo(targetDir) || stagingDir.copyRecursively(targetDir, overwrite = true)) {
                    "无法将插件安装到目标目录: ${targetDir.absolutePath}"
                }

                val newPerms = manifest.permissions.distinct()
                val oldApproved = existing?.approvedPermissions.orEmpty()
                val addedPermissions = if (existing == null) emptyList() else newPerms.filterNot { it in oldApproved }

                val (enabled, approved, pending, state) = when {
                    addedPermissions.isNotEmpty() -> Quadruple(
                        false,
                        oldApproved,
                        addedPermissions,
                        PluginLifecycleState.PENDING_PERMISSION_APPROVAL
                    )
                    approvePermissions -> Quadruple(
                        true,
                        newPerms,
                        emptyList(),
                        PluginLifecycleState.ENABLED
                    )
                    else -> Quadruple(
                        false,
                        emptyList(),
                        newPerms,
                        PluginLifecycleState.PENDING_PERMISSION_APPROVAL
                    )
                }

                val now = System.currentTimeMillis()
                val record = InstalledPluginRecord(
                    manifest = manifest,
                    installDir = targetDir.absolutePath,
                    packageSha256 = sha256,
                    enabled = enabled,
                    approvedPermissions = approved,
                    pendingNewPermissions = pending,
                    state = state,
                    installedAt = existing?.installedAt ?: now,
                    updatedAt = now
                )
                records[manifest.id] = record
                saveRegistryToDisk()
                backupDir.deleteRecursively()
                return record
            } catch (e: Throwable) {
                // 回滚旧版本
                targetDir.deleteRecursively()
                if (backupDir.exists()) {
                    backupDir.copyRecursively(targetDir, overwrite = true)
                    backupDir.deleteRecursively()
                }
                throw e
            }
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun extractArchiveSafely(archiveFile: File, targetDir: File) {
        val canonicalBase = targetDir.canonicalPath + File.separator
        var entryCount = 0
        var totalExtractedBytes = 0L
        val buffer = ByteArray(16 * 1024)

        ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ENTRY_COUNT) {
                    "插件包条目数量超过安全上限 ($MAX_ENTRY_COUNT)"
                }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val outFile = File(targetDir, entry.name)
                require(outFile.canonicalPath.startsWith(canonicalBase)) {
                    "检测到非法路径穿越条目: ${entry.name}"
                }
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { fos ->
                    var entryBytes = 0L
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        entryBytes += read
                        totalExtractedBytes += read
                        require(entryBytes <= MAX_SINGLE_FILE_BYTES && totalExtractedBytes <= MAX_TOTAL_EXTRACTED_BYTES) {
                            "插件包解压体积超出 ZIP Bomb 防护上限"
                        }
                        fos.write(buffer, 0, read)
                    }
                }
                zis.closeEntry()
            }
        }
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun updateRecordState(pluginId: String, state: PluginLifecycleState, error: String?) {
        records.computeIfPresent(pluginId) { _, old ->
            old.copy(state = state, lastError = error, updatedAt = System.currentTimeMillis())
        }
        saveRegistryToDisk()
    }

    private fun loadRegistryFromDisk() {
        val file = registryFile
        if (!file.exists()) return
        runCatching {
            val loaded = json.decodeFromString(PluginRegistryFile.serializer(), file.readText(Charsets.UTF_8))
            loaded.plugins.forEach { rec ->
                records[rec.manifest.id] = rec.copy(
                    state = when {
                        rec.pendingNewPermissions.isNotEmpty() -> PluginLifecycleState.PENDING_PERMISSION_APPROVAL
                        rec.enabled -> PluginLifecycleState.ENABLED
                        else -> PluginLifecycleState.DISABLED
                    }
                )
            }
        }
    }

    private fun saveRegistryToDisk() {
        val file = registryFile
        file.parentFile?.mkdirs()
        val payload = json.encodeToString(PluginRegistryFile(records.values.sortedBy { it.manifest.id }))
        file.writeText(payload, Charsets.UTF_8)
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        private const val MAX_ARCHIVE_BYTES = 32 * 1024 * 1024
        private const val MAX_ENTRY_COUNT = 256
        private const val MAX_SINGLE_FILE_BYTES = 16 * 1024 * 1024L
        private const val MAX_TOTAL_EXTRACTED_BYTES = 32 * 1024 * 1024L
    }
}

private class ScopedJsonHostStorageService(
    private val file: File,
    private val hasPermission: () -> Boolean
) : HostStorageService {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val lock = Any()

    private fun loadMap(): MutableMap<String, String> {
        if (!file.exists()) return mutableMapOf()
        return runCatching {
            json.decodeFromString<Map<String, String>>(file.readText(Charsets.UTF_8)).toMutableMap()
        }.getOrElse { mutableMapOf() }
    }

    private fun saveMap(map: Map<String, String>) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(map), Charsets.UTF_8)
    }

    override suspend fun getString(key: String): String? {
        if (!hasPermission()) return null
        return synchronized(lock) { loadMap()[key] }
    }

    override suspend fun putString(key: String, value: String): Boolean {
        if (!hasPermission()) return false
        synchronized(lock) {
            val map = loadMap()
            map[key] = value
            saveMap(map)
        }
        return true
    }

    override suspend fun remove(key: String): Boolean {
        if (!hasPermission()) return false
        return synchronized(lock) {
            val map = loadMap()
            val existed = map.remove(key) != null
            if (existed) saveMap(map)
            existed
        }
    }

    override suspend fun keys(): List<String> {
        if (!hasPermission()) return emptyList()
        return synchronized(lock) { loadMap().keys.toList() }
    }

    override suspend fun clear(): Boolean {
        if (!hasPermission()) return false
        synchronized(lock) {
            if (file.exists()) file.delete()
        }
        return true
    }
}
