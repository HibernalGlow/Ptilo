package org.ptilo.plugins.api

import app.cash.zipline.ZiplineService
import kotlinx.serialization.Serializable

/**
 * 面向插件的稳定只读作品 DTO（绝不包含宿主账号 Token、Cookie 或内部存储路径）。
 */
@Serializable
data class PluginIllustWork(
    val id: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val width: Int = 0,
    val height: Int = 0,
    val pageCount: Int = 1,
    val totalBookmarks: Int = 0,
    val totalViews: Int = 0,
    val isBookmarked: Boolean = false,
    val isAi: Boolean = false,
    val isR18: Boolean = false,
    val tags: List<String> = emptyList(),
    val previewUrl: String = ""
)

@Serializable
data class PluginUserProfile(
    val id: Long,
    val name: String,
    val account: String = "",
    val avatarUrl: String = "",
    val isFollowed: Boolean = false,
    val totalIllusts: Int = 0
)

@Serializable
data class PluginBridgeResult<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: String? = null,
    val unsupported: Boolean = false
)

/**
 * 宿主向 Ptilo 插件暴露的受权限控制桥接服务：
 * - 读操作需声明并获批 `HOST_READ`
 * - 写入操作（收藏/关注）需声明并获批 `HOST_WRITE`
 * - 绝不暴露账号 Token、数据库连接或 Repository 实例
 */
interface PtiloHostBridgeService : ZiplineService {
    suspend fun getIllust(illustId: Long): PluginBridgeResult<PluginIllustWork>
    suspend fun getUser(userId: Long): PluginBridgeResult<PluginUserProfile>
    suspend fun setIllustBookmark(illustId: Long, bookmarked: Boolean): PluginBridgeResult<Boolean>
    suspend fun setUserFollow(userId: Long, followed: Boolean): PluginBridgeResult<Boolean>
}

// 1. Commands
@Serializable
data class PluginCommandSpec(
    val id: String,
    val title: String,
    val description: String = "",
    val acceptsArgument: Boolean = false
)

@Serializable
data class PluginCommandResult(
    val ok: Boolean,
    val message: String = "",
    val outputJson: String = "{}"
)

interface PtiloCommandService : ZiplineService {
    suspend fun listCommands(): List<PluginCommandSpec>
    suspend fun executeCommand(commandId: String, argument: String = ""): PluginCommandResult
}

// 2 & 3. Search Providers & Query Transformers
@Serializable
data class PluginSearchProviderSpec(
    val id: String,
    val displayName: String,
    val description: String = ""
)

interface PtiloSearchProviderService : ZiplineService {
    suspend fun listSearchProviders(): List<PluginSearchProviderSpec>
    suspend fun transformQuery(rawQuery: String): String
    suspend fun search(providerId: String, query: String, limit: Int = 20): List<PluginIllustWork>
}

// 4 & 5. Filters & Sorters / Ranking
@Serializable
data class PluginFilterSpec(
    val id: String,
    val label: String,
    val description: String = ""
)

@Serializable
data class PluginSorterSpec(
    val id: String,
    val label: String,
    val description: String = ""
)

interface PtiloFilterSorterService : ZiplineService {
    suspend fun listFilters(): List<PluginFilterSpec>
    suspend fun listSorters(): List<PluginSorterSpec>
    suspend fun filterWorks(filterId: String, works: List<PluginIllustWork>): List<PluginIllustWork>
    suspend fun sortWorks(sorterId: String, works: List<PluginIllustWork>): List<PluginIllustWork>
}

// 6. Work Actions（Logic-only UI Extension：由共享 UI 渲染动作按钮，不传 Composable）
@Serializable
data class PluginWorkActionSpec(
    val id: String,
    val label: String,
    val description: String = "",
    val requiresWritePermission: Boolean = false
)

@Serializable
data class PluginWorkActionResult(
    val ok: Boolean,
    val message: String = "",
    val copyText: String? = null,
    val openUrl: String? = null
)

interface PtiloWorkActionService : ZiplineService {
    suspend fun listWorkActions(): List<PluginWorkActionSpec>
    suspend fun executeWorkAction(actionId: String, work: PluginIllustWork): PluginWorkActionResult
}

// 7. Events
@Serializable
data class PluginWorkEvent(
    val eventType: String, // "work_viewed" | "bookmark_changed" | "download_completed"
    val workId: Long,
    val title: String = "",
    val detail: String = ""
)

interface PtiloEventListenerService : ZiplineService {
    suspend fun onEvent(event: PluginWorkEvent)
}

// 9. MCP Tools
@Serializable
data class PluginMcpToolSpec(
    val name: String,
    val description: String,
    val inputSchemaJson: String = "{}"
)

@Serializable
data class PluginMcpToolResult(
    val ok: Boolean,
    val contentJson: String = "{}",
    val error: String? = null
)

interface PtiloMcpToolContributionService : ZiplineService {
    suspend fun listMcpTools(): List<PluginMcpToolSpec>
    suspend fun invokeMcpTool(toolName: String, argumentsJson: String): PluginMcpToolResult
}

// 10. Statistics Widgets（Logic-only UI Extension：由数据中心页面原生渲染）
@Serializable
data class PluginStatsContext(
    val accountId: Long = 0L,
    val range: String = "DAYS_30",
    val totalViews: Int = 0,
    val totalBookmarks: Int = 0,
    val totalDownloads: Int = 0,
    val topTags: List<String> = emptyList(),
    val topAuthors: List<String> = emptyList()
)

@Serializable
data class PluginStatsMetric(
    val label: String,
    val value: String,
    val hint: String = ""
)

@Serializable
data class PluginStatsBarItem(
    val label: String,
    val value: Float,
    val displayValue: String = ""
)

@Serializable
data class PluginStatsWidgetSpec(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val section: String = "overview",
    val kind: String = "metric_cards",
    val metrics: List<PluginStatsMetric> = emptyList(),
    val items: List<PluginStatsBarItem> = emptyList(),
    val note: String = ""
)

interface PtiloStatsWidgetService : ZiplineService {
    suspend fun listStatsWidgets(context: PluginStatsContext): List<PluginStatsWidgetSpec>
}

object PtiloPluginServices {
    const val HOST_BRIDGE = "ptilo.host.bridge"
    const val COMMANDS = "ptilo.ext.commands"
    const val SEARCH = "ptilo.ext.search"
    const val FILTER_SORTER = "ptilo.ext.filter_sorter"
    const val WORK_ACTIONS = "ptilo.ext.work_actions"
    const val EVENTS = "ptilo.ext.events"
    const val MCP_TOOLS = "ptilo.ext.mcp_tools"
    const val STATS_WIDGETS = "ptilo.ext.stats_widgets"
    const val ARTWORK_SOURCES = "ptilo.ext.artwork_sources"
}
