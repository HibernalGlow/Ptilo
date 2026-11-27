package org.ptilo.mcp

import kotlinx.coroutines.runBlocking
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.application.pixivPublicationDay
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.*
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
        McpToolSpec(
            "search_illustrations",
            "ptilo search illustrations <keyword> [--type all|illust_and_ugoira|illust|ugoira|manga] [--target partial|exact|title] [--sort ...] [--ai ...] [--r18 ...] [--ratio ...] [--resolution ...] [--min-bookmarks N] [--start-date YYYY-MM-DD] [--end-date YYYY-MM-DD]",
            "按关键词、作品类别（含纯动图 ugoira）、匹配方式、6 档排序、画幅/清晰度/收藏数/日期及 AI/R18 筛选搜索插画（热度预览自动本地兜底）"
        ),
        McpToolSpec(
            "preset_rank",
            "ptilo preset rank --preset <id> [--type all|illust_and_ugoira|illust|ugoira|manga] [--filter-keyword <word>] [--ai ...] [--r18 ...] [--ratio ...] [--resolution ...] [--min-bookmarks N] [--hide-bookmarked]",
            "查询本地热度榜并在已有采集结果上进行临时二次筛选（不修改预设）"
        ),
        McpToolSpec("search_novels", "ptilo search novels", "按关键词与排序搜索 Pixiv 小说"),
        McpToolSpec("get_illustration", "ptilo illustration info", "获取指定插画的详细元数据"),
        McpToolSpec("add_bookmark", "ptilo bookmarks add", "收藏指定插画"),
        McpToolSpec("remove_bookmark", "ptilo bookmarks remove", "取消收藏指定插画"),
        McpToolSpec("list_bookmark_tags", "ptilo bookmarks tags [--type illust|novel] [--restrict public|private]", "列出收藏标签及其作品数量"),
        McpToolSpec("list_bookmarks_by_tag", "ptilo bookmarks list --tag <tag> [--type illust|novel] [--restrict public|private]", "按收藏标签筛选收藏作品"),
        McpToolSpec("rename_bookmark_tag", "ptilo bookmarks tag rename <old> <new> [--type illust|novel|all] [--restrict public|private] --yes", "批量重命名收藏标签，逐条覆盖作品标签（需 --yes 确认）"),
        McpToolSpec("delete_bookmark_tag", "ptilo bookmarks tag delete <tag> [--type illust|novel|all] [--restrict public|private] --yes", "批量删除收藏标签，逐条覆盖作品标签（需 --yes 确认）"),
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
        McpToolSpec("remove_watch_later", "ptilo watchlater remove <work_id>", "从本地稍后再看列表中移除指定作品"),
        McpToolSpec("list_keeps", "ptilo keep list", "分页获取本地留存 (Keep) 作品 ID 与加入时间"),
        McpToolSpec("add_keep", "ptilo keep add <artwork_id>", "将指定作品加入本地留存（幂等）"),
        McpToolSpec("remove_keep", "ptilo keep remove <artwork_id>", "将指定作品从本地留存移除"),
        McpToolSpec("check_keep", "ptilo keep status <artwork_id>", "查询指定作品的本地留存状态")
    )

    suspend fun searchIllustrations(
        query: String,
        contentType: IllustContentType = IllustContentType.IllustAndMangaAndUgoira,
        searchTarget: ShaftSearchTarget = ShaftSearchTarget.PartialMatchForTags,
        sort: String = ShaftSortType.POPULAR_DESC,
        aiMode: ShaftAiMode = ShaftAiMode.All,
        r18Mode: ShaftR18Mode = ShaftR18Mode.All,
        ratioPattern: RatioPattern? = null,
        resolutionBucket: ResolutionBucket? = null,
        minBookmarks: Int? = null,
        maxBookmarks: Int? = null,
        durationBucket: DurationBucket? = null,
        startDate: String? = null,
        endDate: String? = null,
        hideBookmarked: Boolean = false,
        limit: Int = 20,
        offset: Int = 0,
        cursor: String? = null
    ): PtiloResponse<PagedResult<IllustSummaryDto>> {
        val filter = ShaftSearchFilterV3(
            sort = ShaftSortType.sanitize(sort) ?: ShaftSortType.POPULAR_DESC,
            searchTarget = searchTarget,
            bookmarkRange = if (minBookmarks != null || maxBookmarks != null) BookmarkRangeSpec(minBookmarks, maxBookmarks) else null,
            durationBucket = durationBucket,
            startDate = startDate,
            endDate = endDate,
            aiMode = aiMode,
            bookmarkFilter = hideBookmarked,
            r18Mode = r18Mode,
            ratioPattern = ratioPattern,
            resolutionBucket = resolutionBucket,
            contentType = contentType
        )
        return pixivUseCases.searchIllustrationsV3(
            query = query,
            filter = filter,
            todayIso = pixivPublicationDay(currentTimeMillis()).toString(),
            limit = limit,
            offset = offset,
            cursor = cursor
        )
    }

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
