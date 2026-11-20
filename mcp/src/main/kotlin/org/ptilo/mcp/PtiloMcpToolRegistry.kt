package org.ptilo.mcp

import kotlinx.coroutines.runBlocking
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.plugins.api.PluginMcpToolResult
import org.ptilo.plugins.host.PtiloPluginHost

/**
 * MCP Tool 契约描述（支持内置 Core 工具 + Zipline 插件动态注册工具）。
 */
data class McpToolSpec(
    val name: String,
    val cliEquivalent: String,
    val description: String,
    val pluginId: String? = null
)

class PtiloMcpToolRegistry(
    val authUseCases: AuthUseCases,
    val pixivUseCases: PixivUseCases,
    val downloadAndTaskUseCases: DownloadAndTaskUseCases,
    val settingsUseCases: SettingsUseCases,
    val pluginHost: PtiloPluginHost? = null
) {
    fun listBuiltInToolSpecs(): List<McpToolSpec> = listOf(
        McpToolSpec("auth_status", "ptilo auth status", "查看当前 Pixiv 登录状态与已保存账号数"),
        McpToolSpec("search_illustrations", "ptilo search illustrations", "按关键词、6 档排序、AI/R18/尺寸筛选搜索插画"),
        McpToolSpec("search_novels", "ptilo search novels", "按关键词与排序搜索 Pixiv 小说"),
        McpToolSpec("get_illustration", "ptilo illustration info", "获取指定插画的详细元数据"),
        McpToolSpec("add_bookmark", "ptilo bookmarks add", "收藏指定插画"),
        McpToolSpec("remove_bookmark", "ptilo bookmarks remove", "取消收藏指定插画"),
        McpToolSpec("download_illustration", "ptilo download illustration", "下载指定插画全部原图并返回本地文件路径与大小"),
        McpToolSpec("get_download_task", "ptilo tasks status", "查询下载任务状态与已写入文件"),
        McpToolSpec("read_novel", "ptilo novel read", "读取指定 Pixiv 小说正文与上下章信息"),
        McpToolSpec("export_novel", "ptilo novel export", "导出小说为本地 TXT/Markdown 文件"),
        McpToolSpec("export_ugoira", "ptilo ugoira export <illust_id> --format <gif|zip> -o <output_dir>", "导出指定动图为 GIF 动画或原始帧 ZIP 包"),
        McpToolSpec("list_mutes", "ptilo mute list", "列出所有已屏蔽的标签、画师和作品"),
        McpToolSpec("add_mute", "ptilo mute add --tag <tag> | --user <uid> | --work <id>", "添加标签、画师或特定作品至屏蔽规则"),
        McpToolSpec("remove_mute", "ptilo mute remove --tag <tag> | --user <uid> | --work <id>", "从屏蔽规则中移除指定标签、画师或作品"),
        McpToolSpec("get_following_users", "ptilo feed following-users", "获取当前登录账号关注的画师/创作者列表"),
        McpToolSpec("list_watch_later", "ptilo watchlater list", "列出本地稍后再看 (Watch Later) 队列中的全部作品"),
        McpToolSpec("add_watch_later", "ptilo watchlater add <work_id>", "将指定作品添加至本地稍后再看列表"),
        McpToolSpec("remove_watch_later", "ptilo watchlater remove <work_id>", "从本地稍后再看列表中移除指定作品")
    )

    fun listToolSpecs(): List<McpToolSpec> {
        val base = listBuiltInToolSpecs()
        val host = pluginHost ?: return base
        val dynamic = runBlocking {
            runCatching { host.listMcpTools() }.getOrDefault(emptyList())
        }.map { contributed ->
            McpToolSpec(
                name = contributed.spec.name,
                cliEquivalent = "ptilo plugin mcp-call ${contributed.pluginId} ${contributed.spec.name}",
                description = "[Plugin:${contributed.pluginId}] ${contributed.spec.description}",
                pluginId = contributed.pluginId
            )
        }
        return base + dynamic
    }

    suspend fun invokePluginTool(toolName: String, argumentsJson: String): PluginMcpToolResult {
        val host = pluginHost ?: return PluginMcpToolResult(ok = false, error = "未配置插件宿主")
        val target = host.listMcpTools().firstOrNull { it.spec.name == toolName }
            ?: return PluginMcpToolResult(ok = false, error = "未找到插件 MCP 工具: $toolName")
        return host.invokeMcpTool(target.pluginId, toolName, argumentsJson)
    }
}
