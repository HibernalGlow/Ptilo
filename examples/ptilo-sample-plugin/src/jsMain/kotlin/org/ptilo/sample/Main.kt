package org.ptilo.sample

import app.cash.zipline.Zipline
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.ptilo.plugin.api.GenericPluginServices
import org.ptilo.plugin.api.HostCapabilities
import org.ptilo.plugin.api.HostLogService
import org.ptilo.plugin.api.HostStorageService
import org.ptilo.plugin.api.PluginActivationResult
import org.ptilo.plugin.api.PluginCoreService
import org.ptilo.plugin.api.PluginRuntimeInfo
import org.ptilo.plugins.api.PluginCommandResult
import org.ptilo.plugins.api.PluginCommandSpec
import org.ptilo.plugins.api.PluginIllustWork
import org.ptilo.plugins.api.PluginMcpToolResult
import org.ptilo.plugins.api.PluginMcpToolSpec
import org.ptilo.plugins.api.PluginSearchProviderSpec
import org.ptilo.plugins.api.PluginWorkActionResult
import org.ptilo.plugins.api.PluginWorkActionSpec
import org.ptilo.plugins.api.PluginWorkEvent
import org.ptilo.plugins.api.PtiloCommandService
import org.ptilo.plugins.api.PtiloEventListenerService
import org.ptilo.plugins.api.PtiloHostBridgeService
import org.ptilo.plugins.api.PtiloMcpToolContributionService
import org.ptilo.plugins.api.PtiloPluginServices
import org.ptilo.plugins.api.PtiloSearchProviderService
import org.ptilo.plugins.api.PtiloWorkActionService

private val zipline by lazy { Zipline.get() }
private val json = Json { ignoreUnknownKeys = true }

@Suppress("unused")
fun main() {
    val log = zipline.take<HostLogService>(GenericPluginServices.HOST_LOG)
    val storage = zipline.take<HostStorageService>(GenericPluginServices.HOST_STORAGE)
    val bridge = zipline.take<PtiloHostBridgeService>(PtiloPluginServices.HOST_BRIDGE)

    zipline.bind<PluginCoreService>(
        GenericPluginServices.PLUGIN_CORE,
        SampleCoreService(log, storage)
    )
    zipline.bind<PtiloCommandService>(
        PtiloPluginServices.COMMANDS,
        SampleCommandService(log, storage, bridge)
    )
    zipline.bind<PtiloSearchProviderService>(
        PtiloPluginServices.SEARCH,
        SampleSearchService()
    )
    zipline.bind<PtiloWorkActionService>(
        PtiloPluginServices.WORK_ACTIONS,
        SampleWorkActionService(storage)
    )
    zipline.bind<PtiloEventListenerService>(
        PtiloPluginServices.EVENTS,
        SampleEventListenerService(log, storage)
    )
    zipline.bind<PtiloMcpToolContributionService>(
        PtiloPluginServices.MCP_TOOLS,
        SampleMcpToolService(bridge, storage)
    )
}

private class SampleCoreService(
    private val log: HostLogService,
    private val storage: HostStorageService
) : PluginCoreService {
    override suspend fun getPluginInfo(): PluginRuntimeInfo = PluginRuntimeInfo(
        id = "org.ptilo.sample.tags",
        name = "Ptilo Sample Tag Helper",
        version = "1.0.0",
        description = "Zipline Kotlin/JS 示例插件",
        providedExtensions = listOf("commands", "search", "work_actions", "events", "mcp_tools")
    )

    override suspend fun onActivate(capabilities: HostCapabilities): PluginActivationResult {
        log.log("INFO", "SamplePlugin", "已激活于平台 ${capabilities.platform} (MCP=${capabilities.supportsMcp})")
        storage.putString("last_platform", capabilities.platform)
        return PluginActivationResult(accepted = true, message = "示例插件已就绪")
    }

    override suspend fun onDeactivate() {
        log.log("INFO", "SamplePlugin", "正在停用并释放插件状态")
    }
}

private class SampleCommandService(
    private val log: HostLogService,
    private val storage: HostStorageService,
    private val bridge: PtiloHostBridgeService
) : PtiloCommandService {
    override suspend fun listCommands(): List<PluginCommandSpec> = listOf(
        PluginCommandSpec("ping", "插件连通性自检", "验证 Zipline Runtime 与隔离 KV 存储"),
        PluginCommandSpec("inspect-illust", "读取作品摘要", "通过受控 HostBridge 读取作品标题与作者", acceptsArgument = true)
    )

    override suspend fun executeCommand(commandId: String, argument: String): PluginCommandResult {
        return when (commandId) {
            "ping" -> {
                val count = (storage.getString("ping_count")?.toIntOrNull() ?: 0) + 1
                storage.putString("ping_count", count.toString())
                log.log("INFO", "SampleCommand", "ping #$count")
                PluginCommandResult(
                    ok = true,
                    message = "pong #$count",
                    outputJson = """{"pong":true,"count":$count}"""
                )
            }
            "inspect-illust" -> {
                val id = argument.trim().toLongOrNull()
                    ?: return PluginCommandResult(ok = false, message = "请提供有效的作品 ID")
                val res = bridge.getIllust(id)
                if (!res.ok || res.data == null) {
                    PluginCommandResult(ok = false, message = res.error ?: "读取失败")
                } else {
                    PluginCommandResult(
                        ok = true,
                        message = "${res.data!!.title} · ${res.data!!.authorName}",
                        outputJson = json.encodeToString(res.data)
                    )
                }
            }
            else -> PluginCommandResult(ok = false, message = "未知命令: $commandId")
        }
    }
}

private class SampleSearchService : PtiloSearchProviderService {
    override suspend fun listSearchProviders(): List<PluginSearchProviderSpec> = listOf(
        PluginSearchProviderSpec("sample-curated", "示例高赞关键词增强", "自动补充 1000users入り 修饰")
    )

    override suspend fun transformQuery(rawQuery: String): String {
        val trimmed = rawQuery.trim()
        return if (trimmed.isNotBlank() && !trimmed.contains("users入り") && trimmed.startsWith("#")) {
            "${trimmed.removePrefix("#")} 1000users入り"
        } else {
            trimmed
        }
    }

    override suspend fun search(providerId: String, query: String, limit: Int): List<PluginIllustWork> = emptyList()
}

private class SampleWorkActionService(
    private val storage: HostStorageService
) : PtiloWorkActionService {
    override suspend fun listWorkActions(): List<PluginWorkActionSpec> = listOf(
        PluginWorkActionSpec("copy-tag-summary", "复制作品标签摘要", "将作品 ID、标题与标签拼接为可复制文本")
    )

    override suspend fun executeWorkAction(actionId: String, work: PluginIllustWork): PluginWorkActionResult {
        if (actionId != "copy-tag-summary") {
            return PluginWorkActionResult(ok = false, message = "不支持的动作: $actionId")
        }
        val text = "#${work.id} ${work.title} (${work.authorName}) | ${work.tags.joinToString(", ")}"
        storage.putString("last_copied_work", work.id.toString())
        return PluginWorkActionResult(ok = true, message = "已生成标签摘要", copyText = text)
    }
}

private class SampleEventListenerService(
    private val log: HostLogService,
    private val storage: HostStorageService
) : PtiloEventListenerService {
    override suspend fun onEvent(event: PluginWorkEvent) {
        log.log("DEBUG", "SampleEvent", "${event.eventType} #${event.workId}")
        storage.putString("last_event", "${event.eventType}:${event.workId}")
    }
}

private class SampleMcpToolService(
    private val bridge: PtiloHostBridgeService,
    private val storage: HostStorageService
) : PtiloMcpToolContributionService {
    override suspend fun listMcpTools(): List<PluginMcpToolSpec> = listOf(
        PluginMcpToolSpec(
            name = "plugin.sample.illust_tags",
            description = "通过示例插件读取指定插画的标签列表（受 HOST_READ 权限保护）",
            inputSchemaJson = """{"type":"object","properties":{"illustId":{"type":"integer"}},"required":["illustId"]}"""
        )
    )

    override suspend fun invokeMcpTool(toolName: String, argumentsJson: String): PluginMcpToolResult {
        if (toolName != "plugin.sample.illust_tags") {
            return PluginMcpToolResult(ok = false, error = "未知工具: $toolName")
        }
        val obj = runCatching { json.parseToJsonElement(argumentsJson).jsonObject }.getOrNull()
        val illustId = obj?.get("illustId")?.jsonPrimitive?.longOrNull
            ?: return PluginMcpToolResult(ok = false, error = "缺少 illustId 参数")
        val res = bridge.getIllust(illustId)
        val work = res.data ?: return PluginMcpToolResult(ok = false, error = res.error ?: "读取作品失败")
        storage.putString("last_mcp_illust", illustId.toString())
        return PluginMcpToolResult(
            ok = true,
            contentJson = """{"illustId":${work.id},"title":${json.encodeToString(work.title)},"tags":${json.encodeToString(work.tags)}}"""
        )
    }
}
