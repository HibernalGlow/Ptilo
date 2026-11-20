package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.NoOpCliktCommand
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse

@Serializable
data class CliPluginItem(
    val id: String,
    val name: String,
    val version: String,
    val enabled: Boolean,
    val state: String,
    val permissions: List<String>,
    val pendingNewPermissions: List<String>
)

@Serializable
data class CliPluginCommandItem(
    val pluginId: String,
    val commandId: String,
    val title: String,
    val description: String,
    val acceptsArgument: Boolean
)

class PluginCommand : NoOpCliktCommand(name = "plugin") {
    override fun help(context: Context) = "管理与调用 Zipline 插件（与桌面端共用 ~/.ptilo/plugins）"
}

class PluginListCommand : CliktCommand(name = "list") {
    private val runtime by requireObject<CliRuntime>()
    override fun help(context: Context) = "列出已安装的 .ptplugin 插件"
    override fun run() {
        val list = runtime.pluginHostProvider().listPlugins().map {
            CliPluginItem(
                id = it.manifest.id,
                name = it.manifest.name,
                version = it.manifest.version,
                enabled = it.enabled,
                state = it.state.name,
                permissions = it.approvedPermissions.map { p -> p.name },
                pendingNewPermissions = it.pendingNewPermissions.map { p -> p.name }
            )
        }
        runtime.emit(
            PtiloResponse.success(list, PtiloMeta(command = "plugin.list")),
            ListSerializer(CliPluginItem.serializer())
        ) { items ->
            if (items.isEmpty()) "尚未安装任何插件（目录: ~/.ptilo/plugins）"
            else items.joinToString("\n") { "${it.id} v${it.version} [${it.state}] (${it.name})" }
        }
    }
}

class PluginInstallCommand : CliktCommand(name = "install") {
    private val runtime by requireObject<CliRuntime>()
    private val source by argument(help = "本地 .ptplugin 文件路径或 https:// 下载地址")
    private val noApprove by option("--no-approve", help = "安装后暂不自动授予权限").flag(default = false)
    override fun help(context: Context) = "从本地 .ptplugin 文件或 URL 安装插件"
    override fun run() = runBlocking {
        val host = runtime.pluginHostProvider()
        val approve = runtime.yes || !noApprove
        val res = if (source.startsWith("http://") || source.startsWith("https://")) {
            host.installFromUrl(source, approvePermissions = approve)
        } else {
            host.installLocal(source, approvePermissions = approve)
        }
        val resp = res.fold(
            onSuccess = { rec ->
                PtiloResponse.success(
                    CliPluginItem(
                        id = rec.manifest.id,
                        name = rec.manifest.name,
                        version = rec.manifest.version,
                        enabled = rec.enabled,
                        state = rec.state.name,
                        permissions = rec.approvedPermissions.map { it.name },
                        pendingNewPermissions = rec.pendingNewPermissions.map { it.name }
                    ),
                    PtiloMeta(command = "plugin.install")
                )
            },
            onFailure = { err ->
                PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, err.message ?: "安装插件失败")
            }
        )
        runtime.emit(resp, CliPluginItem.serializer()) {
            "已安装插件 ${it.name} (${it.id} v${it.version}) · 状态: ${it.state}"
        }
    }
}

class PluginEnableCommand : CliktCommand(name = "enable") {
    private val runtime by requireObject<CliRuntime>()
    private val pluginId by argument(help = "插件 ID")
    override fun help(context: Context) = "启用已安装插件"
    override fun run() = runBlocking {
        val res = runtime.pluginHostProvider().setEnabled(pluginId, true)
        val resp = res.fold(
            onSuccess = { PtiloResponse.success(mapOf("id" to it.manifest.id, "state" to it.state.name), PtiloMeta("plugin.enable")) },
            onFailure = { PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, it.message ?: "启用失败") }
        )
        runtime.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "已启用插件 ${it["id"]}"
        }
    }
}

class PluginDisableCommand : CliktCommand(name = "disable") {
    private val runtime by requireObject<CliRuntime>()
    private val pluginId by argument(help = "插件 ID")
    override fun help(context: Context) = "停用并释放插件运行时"
    override fun run() = runBlocking {
        val res = runtime.pluginHostProvider().setEnabled(pluginId, false)
        val resp = res.fold(
            onSuccess = { PtiloResponse.success(mapOf("id" to it.manifest.id, "state" to it.state.name), PtiloMeta("plugin.disable")) },
            onFailure = { PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, it.message ?: "停用失败") }
        )
        runtime.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "已停用插件 ${it["id"]}"
        }
    }
}

class PluginApproveCommand : CliktCommand(name = "approve") {
    private val runtime by requireObject<CliRuntime>()
    private val pluginId by argument(help = "插件 ID")
    override fun help(context: Context) = "确认更新后插件请求的新增权限"
    override fun run() = runBlocking {
        val res = runtime.pluginHostProvider().approvePermissions(pluginId)
        val resp = res.fold(
            onSuccess = { PtiloResponse.success(mapOf("id" to it.manifest.id, "state" to it.state.name), PtiloMeta("plugin.approve")) },
            onFailure = { PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, it.message ?: "权限确认失败") }
        )
        runtime.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "已确认插件 ${it["id"]} 权限"
        }
    }
}

class PluginUninstallCommand : CliktCommand(name = "uninstall") {
    private val runtime by requireObject<CliRuntime>()
    private val pluginId by argument(help = "插件 ID")
    private val purge by option("--purge", help = "同时清理插件独立存储").flag(default = false)
    override fun help(context: Context) = "卸载插件并清理资源"
    override fun run() = runBlocking {
        val res = runtime.pluginHostProvider().uninstall(pluginId, purgeStorage = purge)
        val ok = res.getOrDefault(false)
        val resp = if (ok) {
            PtiloResponse.success(mapOf("id" to pluginId, "uninstalled" to "true"), PtiloMeta("plugin.uninstall"))
        } else {
            PtiloResponse.failure(ErrorCode.NOT_FOUND, "未找到插件: $pluginId")
        }
        runtime.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "已卸载插件 $pluginId"
        }
    }
}

class PluginCommandsListCommand : CliktCommand(name = "commands") {
    private val runtime by requireObject<CliRuntime>()
    override fun help(context: Context) = "列出所有已启用插件注册的命令"
    override fun run() = runBlocking {
        val host = runtime.pluginHostProvider()
        val list = host.listAllCommands().map {
            CliPluginCommandItem(
                pluginId = it.pluginId,
                commandId = it.spec.id,
                title = it.spec.title,
                description = it.spec.description,
                acceptsArgument = it.spec.acceptsArgument
            )
        }
        host.stopAll()
        runtime.emit(
            PtiloResponse.success(list, PtiloMeta("plugin.commands")),
            ListSerializer(CliPluginCommandItem.serializer())
        ) { items ->
            if (items.isEmpty()) "暂无插件命令"
            else items.joinToString("\n") { "${it.pluginId} :: ${it.commandId} — ${it.title}" }
        }
    }
}

class PluginRunCommand : CliktCommand(name = "run") {
    private val runtime by requireObject<CliRuntime>()
    private val pluginId by argument(help = "插件 ID")
    private val commandId by argument(help = "命令 ID")
    private val arg by argument(help = "可选命令参数").default("")
    override fun help(context: Context) = "调用指定插件的命令扩展点"
    override fun run() = runBlocking {
        val host = runtime.pluginHostProvider()
        val result = host.executeCommand(pluginId, commandId, arg)
        host.stopPlugin(pluginId)
        val resp = if (result.ok) {
            PtiloResponse.success(
                mapOf("pluginId" to pluginId, "commandId" to commandId, "message" to result.message, "output" to result.outputJson),
                PtiloMeta("plugin.run")
            )
        } else {
            PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, result.message)
        }
        runtime.emit(resp, MapSerializer(String.serializer(), String.serializer())) {
            "${it["message"]} (${it["output"]})"
        }
    }
}
