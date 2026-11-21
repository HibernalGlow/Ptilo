package org.ptilo.plugins.host

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.plugin.api.HostHttpRequest
import org.ptilo.plugin.api.HostHttpResponse
import org.ptilo.plugin.api.InstalledPluginRecord
import org.ptilo.plugin.api.PluginPermission
import org.ptilo.plugin.manager.GenericPluginManager
import org.ptilo.plugin.manager.PluginHostEnvironment
import org.ptilo.plugin.manager.PluginPackageDownloader
import org.ptilo.plugin.zipline.ZiplinePluginInstance
import org.ptilo.plugins.api.PluginBridgeResult
import org.ptilo.plugins.api.PluginCommandResult
import org.ptilo.plugins.api.PluginCommandSpec
import org.ptilo.plugins.api.PluginFilterSpec
import org.ptilo.plugins.api.PluginIllustWork
import org.ptilo.plugins.api.PluginMcpToolResult
import org.ptilo.plugins.api.PluginMcpToolSpec
import org.ptilo.plugins.api.PluginSearchProviderSpec
import org.ptilo.plugins.api.PluginSorterSpec
import org.ptilo.plugins.api.PluginStatsContext
import org.ptilo.plugins.api.PluginStatsWidgetSpec
import org.ptilo.plugins.api.PluginUserProfile
import org.ptilo.plugins.api.PluginWorkActionResult
import org.ptilo.plugins.api.PluginWorkActionSpec
import org.ptilo.plugins.api.PluginWorkEvent
import org.ptilo.plugins.api.PtiloCommandService
import org.ptilo.plugins.api.PtiloEventListenerService
import org.ptilo.plugins.api.PtiloFilterSorterService
import org.ptilo.plugins.api.PtiloHostBridgeService
import org.ptilo.plugins.api.PtiloMcpToolContributionService
import org.ptilo.plugins.api.PtiloPluginServices
import org.ptilo.plugins.api.PtiloSearchProviderService
import org.ptilo.plugins.api.PtiloStatsWidgetService
import org.ptilo.plugins.api.PtiloWorkActionService

data class ContributedCommand(val pluginId: String, val spec: PluginCommandSpec)
data class ContributedSearchProvider(val pluginId: String, val spec: PluginSearchProviderSpec)
data class ContributedFilter(val pluginId: String, val spec: PluginFilterSpec)
data class ContributedSorter(val pluginId: String, val spec: PluginSorterSpec)
data class ContributedWorkAction(val pluginId: String, val spec: PluginWorkActionSpec)
data class ContributedMcpTool(val pluginId: String, val spec: PluginMcpToolSpec)
data class ContributedStatsWidget(val pluginId: String, val spec: PluginStatsWidgetSpec)

/**
 * Ptilo 专属插件宿主适配器：
 * - 将通用 `GenericPluginManager` 与 `PixivUseCases`、`PlatformFileSystem` 桥接；
 * - 统一管理 Desktop / Android / CLI / MCP 的插件目录（Desktop/CLI/MCP 共用 `~/.ptilo/plugins`）；
 * - 严格按权限表拦截宿主读写能力，绝不暴露 Token、Cookie 或 Repository；
 * - 聚合 9 类 Logic-only 扩展点供 Shared UI、CLI 与 MCP 消费。
 */
class PtiloPluginHost(
    private val pixivUseCases: PixivUseCases,
    private val platformName: String = "desktop",
    private val fileSystem: PlatformFileSystem = defaultPlatformFileSystem(),
    hostVersion: String = "2.0.1",
    downloader: PluginPackageDownloader = DefaultPluginPackageDownloader()
) {
    val manager: GenericPluginManager = GenericPluginManager(
        environment = object : PluginHostEnvironment {
            override val hostId: String = "ptilo"
            override val hostVersion: String = hostVersion
            override val platform: String = platformName
            override val pluginsRootDir: File = File(fileSystem.defaultPluginsDir())
            override val supportsMcp: Boolean = true

            override fun log(level: String, pluginId: String, tag: String, message: String) {
                println("[$level][$pluginId][$tag] $message")
            }

            override suspend fun executeHttp(pluginId: String, request: HostHttpRequest): HostHttpResponse =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val conn = (URL(request.url).openConnection() as HttpURLConnection).apply {
                            requestMethod = request.method.uppercase()
                            connectTimeout = 10_000
                            readTimeout = 15_000
                            request.headers.forEach { (k, v) -> setRequestProperty(k, v) }
                        }
                        val code = conn.responseCode
                        val stream = if (code in 200..399) conn.inputStream else conn.errorStream
                        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        HostHttpResponse(statusCode = code, body = body)
                    }.getOrElse { err ->
                        HostHttpResponse(statusCode = 0, error = err.message ?: "HTTP 请求失败")
                    }
                }
        },
        downloader = downloader,
        extraHostBindings = { _, approvedPermissions, zipline ->
            zipline.bind<PtiloHostBridgeService>(
                PtiloPluginServices.HOST_BRIDGE,
                PermissionGuardedHostBridge(pixivUseCases, approvedPermissions)
            )
        }
    )

    fun listPlugins(): List<InstalledPluginRecord> = manager.listInstalled()

    suspend fun installLocal(path: String, approvePermissions: Boolean = true): Result<InstalledPluginRecord> =
        manager.installFromLocalFile(File(path), approvePermissions)

    suspend fun installFromUrl(url: String, approvePermissions: Boolean = true): Result<InstalledPluginRecord> =
        manager.installFromUrl(url, approvePermissions)

    suspend fun setEnabled(pluginId: String, enabled: Boolean): Result<InstalledPluginRecord> =
        manager.setEnabled(pluginId, enabled)

    suspend fun approvePermissions(pluginId: String): Result<InstalledPluginRecord> =
        manager.approvePendingPermissions(pluginId)

    suspend fun uninstall(pluginId: String, purgeStorage: Boolean = false): Result<Boolean> =
        manager.uninstall(pluginId, purgeStorage)

    suspend fun startPlugin(pluginId: String): Result<ZiplinePluginInstance> =
        manager.ensureStarted(pluginId)

    suspend fun stopPlugin(pluginId: String) = manager.stopPlugin(pluginId)

    suspend fun stopAll() = manager.stopAll()

    private suspend fun activeEnabledInstances(): List<ZiplinePluginInstance> {
        return manager.listInstalled()
            .filter { it.enabled && it.pendingNewPermissions.isEmpty() }
            .mapNotNull { rec -> manager.ensureStarted(rec.manifest.id).getOrNull() }
    }

    suspend fun listAllCommands(): List<ContributedCommand> =
        activeEnabledInstances()
            .filter { PluginPermission.COMMANDS in it.manifest.permissions }
            .flatMap { inst ->
                val svc = inst.takeTracked { take<PtiloCommandService>(PtiloPluginServices.COMMANDS) }.getOrNull()
                    ?: return@flatMap emptyList()
                inst.runSafely { svc.listCommands() }.getOrDefault(emptyList())
                    .map { ContributedCommand(inst.manifest.id, it) }
            }

    suspend fun executeCommand(pluginId: String, commandId: String, argument: String = ""): PluginCommandResult {
        val inst = manager.ensureStarted(pluginId).getOrElse {
            return PluginCommandResult(ok = false, message = it.message ?: "启动插件失败")
        }
        if (PluginPermission.COMMANDS !in inst.manifest.permissions) {
            return PluginCommandResult(ok = false, message = "插件 $pluginId 未声明 COMMANDS 权限")
        }
        val svc = inst.takeTracked { take<PtiloCommandService>(PtiloPluginServices.COMMANDS) }.getOrElse {
            return PluginCommandResult(ok = false, message = "插件未实现命令扩展点")
        }
        return inst.runSafely { svc.executeCommand(commandId, argument) }
            .getOrElse { PluginCommandResult(ok = false, message = it.message ?: "命令执行失败") }
    }

    suspend fun listWorkActions(): List<ContributedWorkAction> =
        activeEnabledInstances().flatMap { inst ->
            val svc = inst.takeTracked { take<PtiloWorkActionService>(PtiloPluginServices.WORK_ACTIONS) }.getOrNull()
                ?: return@flatMap emptyList()
            inst.runSafely { svc.listWorkActions() }.getOrDefault(emptyList())
                .map { ContributedWorkAction(inst.manifest.id, it) }
        }

    suspend fun executeWorkAction(pluginId: String, actionId: String, work: IllustSummaryDto): PluginWorkActionResult {
        val inst = manager.ensureStarted(pluginId).getOrElse {
            return PluginWorkActionResult(ok = false, message = it.message ?: "启动插件失败")
        }
        val svc = inst.takeTracked { take<PtiloWorkActionService>(PtiloPluginServices.WORK_ACTIONS) }.getOrElse {
            return PluginWorkActionResult(ok = false, message = "插件未实现作品动作扩展点")
        }
        return inst.runSafely { svc.executeWorkAction(actionId, work.toPluginWork()) }
            .getOrElse { PluginWorkActionResult(ok = false, message = it.message ?: "执行动作失败") }
    }

    suspend fun listSearchProviders(): List<ContributedSearchProvider> =
        activeEnabledInstances()
            .filter { PluginPermission.SEARCH_EXTENSION in it.manifest.permissions }
            .flatMap { inst ->
                val svc = inst.takeTracked { take<PtiloSearchProviderService>(PtiloPluginServices.SEARCH) }.getOrNull()
                    ?: return@flatMap emptyList()
                inst.runSafely { svc.listSearchProviders() }.getOrDefault(emptyList())
                    .map { ContributedSearchProvider(inst.manifest.id, it) }
            }

    suspend fun transformSearchQuery(rawQuery: String): String {
        var current = rawQuery
        for (inst in activeEnabledInstances()) {
            if (PluginPermission.SEARCH_EXTENSION !in inst.manifest.permissions) continue
            val svc = inst.takeTracked { take<PtiloSearchProviderService>(PtiloPluginServices.SEARCH) }.getOrNull() ?: continue
            current = inst.runSafely { svc.transformQuery(current) }.getOrDefault(current)
        }
        return current
    }

    suspend fun listFiltersAndSorters(): Pair<List<ContributedFilter>, List<ContributedSorter>> {
        val filters = mutableListOf<ContributedFilter>()
        val sorters = mutableListOf<ContributedSorter>()
        for (inst in activeEnabledInstances()) {
            if (PluginPermission.SEARCH_EXTENSION !in inst.manifest.permissions) continue
            val svc = inst.takeTracked { take<PtiloFilterSorterService>(PtiloPluginServices.FILTER_SORTER) }.getOrNull() ?: continue
            inst.runSafely { svc.listFilters() }.getOrDefault(emptyList())
                .forEach { filters.add(ContributedFilter(inst.manifest.id, it)) }
            inst.runSafely { svc.listSorters() }.getOrDefault(emptyList())
                .forEach { sorters.add(ContributedSorter(inst.manifest.id, it)) }
        }
        return filters to sorters
    }

    suspend fun listMcpTools(): List<ContributedMcpTool> =
        activeEnabledInstances()
            .filter { PluginPermission.MCP_TOOLS in it.manifest.permissions }
            .flatMap { inst ->
                val svc = inst.takeTracked { take<PtiloMcpToolContributionService>(PtiloPluginServices.MCP_TOOLS) }.getOrNull()
                    ?: return@flatMap emptyList()
                inst.runSafely { svc.listMcpTools() }.getOrDefault(emptyList())
                    .map { ContributedMcpTool(inst.manifest.id, it) }
            }

    suspend fun invokeMcpTool(pluginId: String, toolName: String, argumentsJson: String): PluginMcpToolResult {
        val inst = manager.ensureStarted(pluginId).getOrElse {
            return PluginMcpToolResult(ok = false, error = it.message ?: "启动插件失败")
        }
        if (PluginPermission.MCP_TOOLS !in inst.manifest.permissions) {
            return PluginMcpToolResult(ok = false, error = "插件 $pluginId 未获授权 MCP_TOOLS 权限")
        }
        val svc = inst.takeTracked { take<PtiloMcpToolContributionService>(PtiloPluginServices.MCP_TOOLS) }.getOrElse {
            return PluginMcpToolResult(ok = false, error = "插件未实现 MCP 工具扩展点")
        }
        return inst.runSafely { svc.invokeMcpTool(toolName, argumentsJson) }
            .getOrElse { PluginMcpToolResult(ok = false, error = it.message ?: "MCP 工具调用失败") }
    }

    suspend fun dispatchEvent(event: PluginWorkEvent) {
        for (inst in activeEnabledInstances()) {
            if (PluginPermission.EVENTS !in inst.manifest.permissions) continue
            val svc = inst.takeTracked { take<PtiloEventListenerService>(PtiloPluginServices.EVENTS) }.getOrNull() ?: continue
            inst.runSafely { svc.onEvent(event) }
        }
    }

    suspend fun listStatsWidgets(context: PluginStatsContext): List<ContributedStatsWidget> =
        activeEnabledInstances().flatMap { inst ->
            val svc = inst.takeTracked { take<PtiloStatsWidgetService>(PtiloPluginServices.STATS_WIDGETS) }.getOrNull()
                ?: return@flatMap emptyList()
            inst.runSafely { svc.listStatsWidgets(context) }.getOrDefault(emptyList())
                .map { ContributedStatsWidget(inst.manifest.id, it) }
        }
}

private class PermissionGuardedHostBridge(
    private val pixivUseCases: PixivUseCases,
    private val approvedPermissions: List<PluginPermission>
) : PtiloHostBridgeService {

    override suspend fun getIllust(illustId: Long): PluginBridgeResult<PluginIllustWork> {
        if (PluginPermission.HOST_READ !in approvedPermissions) {
            return PluginBridgeResult(ok = false, error = "缺少 HOST_READ 权限", unsupported = true)
        }
        val res = pixivUseCases.getIllustrationDetail(illustId)
        val dto = res.data ?: return PluginBridgeResult(ok = false, error = res.error?.message ?: "未找到作品")
        val summary = dto.summary
        return PluginBridgeResult(
            ok = true,
            data = PluginIllustWork(
                id = summary.id,
                title = summary.title,
                authorId = summary.authorId,
                authorName = summary.authorName,
                width = summary.width,
                height = summary.height,
                pageCount = summary.pageCount,
                totalBookmarks = summary.totalBookmarks,
                totalViews = summary.totalViews,
                isBookmarked = summary.isBookmarked,
                isAi = summary.isAi,
                isR18 = summary.isR18,
                tags = summary.tags,
                previewUrl = summary.previewUrl
            )
        )
    }

    override suspend fun getUser(userId: Long): PluginBridgeResult<PluginUserProfile> {
        if (PluginPermission.HOST_READ !in approvedPermissions) {
            return PluginBridgeResult(ok = false, error = "缺少 HOST_READ 权限", unsupported = true)
        }
        val res = pixivUseCases.getUserProfile(userId)
        val dto = res.data ?: return PluginBridgeResult(ok = false, error = res.error?.message ?: "未找到画师")
        return PluginBridgeResult(
            ok = true,
            data = PluginUserProfile(
                id = dto.id,
                name = dto.name,
                account = dto.account,
                avatarUrl = dto.avatarUrl,
                isFollowed = dto.isFollowed,
                totalIllusts = dto.totalIllusts
            )
        )
    }

    override suspend fun setIllustBookmark(illustId: Long, bookmarked: Boolean): PluginBridgeResult<Boolean> {
        if (PluginPermission.HOST_WRITE !in approvedPermissions) {
            return PluginBridgeResult(ok = false, error = "缺少 HOST_WRITE 写入权限", unsupported = true)
        }
        val res = if (bookmarked) pixivUseCases.addBookmark(illustId) else pixivUseCases.removeBookmark(illustId)
        return PluginBridgeResult(ok = res.ok, data = res.ok, error = res.error?.message)
    }

    override suspend fun setUserFollow(userId: Long, followed: Boolean): PluginBridgeResult<Boolean> {
        if (PluginPermission.HOST_WRITE !in approvedPermissions) {
            return PluginBridgeResult(ok = false, error = "缺少 HOST_WRITE 写入权限", unsupported = true)
        }
        val res = if (followed) pixivUseCases.followUser(userId) else pixivUseCases.unfollowUser(userId)
        return PluginBridgeResult(ok = res.ok, data = res.ok, error = res.error?.message)
    }
}

private class DefaultPluginPackageDownloader : PluginPackageDownloader {
    override suspend fun downloadToFile(url: String, destFile: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Ptilo-PluginManager/2.0")
            }
            conn.inputStream.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            }
            destFile
        }
    }
}

private fun IllustSummaryDto.toPluginWork(): PluginIllustWork = PluginIllustWork(
    id = id,
    title = title,
    authorId = authorId,
    authorName = authorName,
    width = width,
    height = height,
    pageCount = pageCount,
    totalBookmarks = totalBookmarks,
    totalViews = totalViews,
    isBookmarked = isBookmarked,
    isAi = isAi,
    isR18 = isR18,
    tags = tags,
    previewUrl = previewUrl
)
