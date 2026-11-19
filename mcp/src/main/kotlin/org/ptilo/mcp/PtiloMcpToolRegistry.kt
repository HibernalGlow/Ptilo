package org.ptilo.mcp

import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases

/**
 * MCP Tool 契约描述（第一阶段保留模块与 Schema 边界；后续直接接入官方 Kotlin MCP SDK STDIO Server）。
 */
data class McpToolSpec(
    val name: String,
    val cliEquivalent: String,
    val description: String
)

class PtiloMcpToolRegistry(
    val authUseCases: AuthUseCases,
    val pixivUseCases: PixivUseCases,
    val downloadAndTaskUseCases: DownloadAndTaskUseCases,
    val settingsUseCases: SettingsUseCases
) {
    fun listToolSpecs(): List<McpToolSpec> = listOf(
        McpToolSpec("auth_status", "ptilo auth status", "查看当前 Pixiv 登录状态与已保存账号数"),
        McpToolSpec("search_illustrations", "ptilo search illustrations", "按关键词、6 档排序、AI/R18/尺寸筛选搜索插画"),
        McpToolSpec("search_novels", "ptilo search novels", "按关键词与排序搜索 Pixiv 小说"),
        McpToolSpec("get_illustration", "ptilo illustration info", "获取指定插画的详细元数据"),
        McpToolSpec("add_bookmark", "ptilo bookmarks add", "收藏指定插画"),
        McpToolSpec("remove_bookmark", "ptilo bookmarks remove", "取消收藏指定插画"),
        McpToolSpec("download_illustration", "ptilo download illustration", "下载指定插画全部原图并返回本地文件路径与大小"),
        McpToolSpec("get_download_task", "ptilo tasks status", "查询下载任务状态与已写入文件"),
        McpToolSpec("read_novel", "ptilo novel read", "读取指定 Pixiv 小说正文与上下章信息"),
        McpToolSpec("export_novel", "ptilo novel export", "导出小说为本地 TXT/Markdown 文件")
    )
}
