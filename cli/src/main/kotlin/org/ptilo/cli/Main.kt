package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthLoginStartDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.BrowseHistoryDto
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.ExitCodes
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.infrastructure.network.OkHttpPixivAuthGateway
import org.ptilo.infrastructure.network.PixivAppApiClient
import org.ptilo.infrastructure.network.PixivDiagnosticsClient
import org.ptilo.infrastructure.network.PixivDownloadClient
import org.ptilo.infrastructure.storage.SqliteAccountRepository
import org.ptilo.infrastructure.storage.SqliteHistoryRepository
import org.ptilo.infrastructure.storage.SqliteSettingsRepository
import org.ptilo.infrastructure.storage.SqliteTaskRepository
import org.ptilo.mcp.PtiloMcpToolRegistry
import java.awt.Desktop
import java.io.File
import java.net.URI

data class CliRuntime(
    val jsonOutput: Boolean,
    val quiet: Boolean,
    val noInput: Boolean,
    val yes: Boolean,
    val auth: AuthUseCases,
    val pixiv: PixivUseCases,
    val download: DownloadAndTaskUseCases,
    val settings: SettingsUseCases,
    val mcp: PtiloMcpToolRegistry,
    val startedAtNanos: Long = System.nanoTime(),
    /** Output sink provided by Clikt so tests can capture stdout/stderr via `command.test(...)`. */
    val echo: (String, Boolean) -> Unit
) {
    fun <T> emit(response: PtiloResponse<T>, dataSerializer: KSerializer<T>, humanSummary: (T) -> String) {
        val elapsedMs = ((System.nanoTime() - startedAtNanos) / 1_000_000L).coerceAtLeast(1L)
        val effectiveResponse = if (response.meta == null || response.meta!!.durationMs <= 0L) {
            response.copy(
                meta = (response.meta ?: org.ptilo.core.contracts.PtiloMeta()).copy(durationMs = elapsedMs)
            )
        } else {
            response
        }
        if (jsonOutput) {
            val encoded = PtiloJson.instance.encodeToString(PtiloResponse.serializer(dataSerializer), effectiveResponse)
            echo(encoded, false)
        } else if (effectiveResponse.ok && effectiveResponse.data != null) {
            if (!quiet) echo(humanSummary(effectiveResponse.data!!), false)
        } else {
            val err = effectiveResponse.error
            echo("[${err?.code ?: ErrorCode.INTERNAL_ERROR}] ${err?.message ?: "未知错误"}", true)
        }
        val exitCode = if (effectiveResponse.ok) ExitCodes.SUCCESS else (effectiveResponse.error?.code?.exitCode ?: ExitCodes.INTERNAL_ERROR)
        if (exitCode != ExitCodes.SUCCESS) {
            throw ProgramResult(exitCode)
        }
    }
}

/**
 * 支持单次命令通过 `--account <uid>` 指定目标账号运行，不篡改全局默认活跃账号（适合多账号并发与 Agent 编排）。
 */
private class ScopedAccountRepository(
    private val delegate: AccountRepository,
    private val targetUserId: Long
) : AccountRepository by delegate {
    override fun getActiveAccount(): AccountSession? =
        delegate.getAllAccounts().firstOrNull { it.userId == targetUserId }
}

class PtiloRootCommand : CliktCommand(name = "ptilo") {
    override fun help(context: Context) = "Ptilo — Agent-First Pixiv CLI & Desktop Client (Tomato + Shaft Core)"

    private val json by option("--json", help = "以结构化 JSON Envelope 输出结果").flag(default = false)
    private val quiet by option("--quiet", "-q", help = "安静模式，不输出装饰文本").flag(default = false)
    private val noInput by option("--no-input", help = "禁止交互式等待输入（Agent 模式必备）").flag(default = false)
    private val yes by option("--yes", "-y", help = "自动确认变更或批量操作").flag(default = false)
    private val accountUid by option("--account", "-u", help = "指定本次命令使用的已保存 Pixiv 账号 UID（多账号隔离）").long()

    override fun run() {
        val baseAccountRepo = SqliteAccountRepository()
        val accountRepo: AccountRepository = accountUid?.let { uid ->
            if (baseAccountRepo.getAllAccounts().none { it.userId == uid }) {
                val errResp = PtiloResponse.failure<Map<String, String>>(ErrorCode.NOT_FOUND, "未找到指定账号 UID=$uid，请先运行 ptilo auth list 查看")
                if (json) {
                    echo(PtiloJson.instance.encodeToString(PtiloResponse.serializer(MapSerializer(String.serializer(), String.serializer())), errResp))
                } else {
                    echo("[NOT_FOUND] 未找到指定账号 UID=$uid", err = true)
                }
                throw ProgramResult(ExitCodes.NOT_FOUND)
            }
            ScopedAccountRepository(baseAccountRepo, uid)
        } ?: baseAccountRepo
        val taskRepo = SqliteTaskRepository()
        val settingsRepo = SqliteSettingsRepository()
        val historyRepo = SqliteHistoryRepository()

        val authGateway = OkHttpPixivAuthGateway()
        val apiGateway = PixivAppApiClient(accountRepo, authGateway)
        val downloadGateway = PixivDownloadClient()
        val diagnosticsGateway = PixivDiagnosticsClient()

        val authUseCases = AuthUseCases(authGateway, accountRepo, settingsRepo)
        val pixivUseCases = PixivUseCases(apiGateway, accountRepo, settingsRepo, historyRepo)
        val downloadUseCases = DownloadAndTaskUseCases(apiGateway, downloadGateway, taskRepo, settingsRepo)
        val settingsUseCases = SettingsUseCases(settingsRepo, diagnosticsGateway)
        val mcpRegistry = PtiloMcpToolRegistry(authUseCases, pixivUseCases, downloadUseCases, settingsUseCases)

        currentContext.findOrSetObject {
            CliRuntime(
                jsonOutput = json,
                quiet = quiet,
                noInput = noInput,
                yes = yes,
                auth = authUseCases,
                pixiv = pixivUseCases,
                download = downloadUseCases,
                settings = settingsUseCases,
                mcp = mcpRegistry,
                echo = { message, isError -> echo(message, err = isError) }
            )
        }
    }
}

// ==================== auth ====================
class AuthCommand : CliktCommand(name = "auth") {
    override fun help(context: Context) = "管理 Pixiv 账号认证与多账户切换"
    override fun run() = Unit
}

class AuthStatusCommand : CliktCommand(name = "status") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        rt.emit(rt.auth.status(), AuthStatusDto.serializer()) {
            if (it.authenticated) "已登录: ${it.activeAccount?.userName} (UID=${it.activeAccount?.userId}, 共 ${it.totalAccounts} 个账号)"
            else "未登录 (共 ${it.totalAccounts} 个已保存账号)"
        }
    }
}

class AuthLoginCommand : CliktCommand(name = "login") {
    override fun help(context: Context) = "支持交互式浏览器 PKCE 登录、--refresh-token 或 --code + --verifier 登录"
    private val rt by requireObject<CliRuntime>()
    private val refreshToken by option("--refresh-token", help = "使用已有 Refresh Token 登录")
    private val code by option("--code", help = "OAuth 回调链接或授权码")
    private val verifier by option("--verifier", help = "配合 --code 使用的 PKCE code_verifier")
    private val openBrowser by option("--open-browser", help = "自动唤起系统浏览器打开 Pixiv 登录页").flag(default = false)

    override fun run() {
        when {
            !refreshToken.isNullOrBlank() -> {
                rt.emit(rt.auth.loginWithRefreshToken(refreshToken!!), AccountSummaryDto.serializer()) {
                    "登录成功: ${it.userName} (UID=${it.userId})"
                }
            }
            !code.isNullOrBlank() && !verifier.isNullOrBlank() -> {
                rt.emit(rt.auth.completePkceLogin(code!!, verifier!!), AccountSummaryDto.serializer()) {
                    "PKCE 登录成功: ${it.userName} (UID=${it.userId})"
                }
            }
            else -> {
                val startResp = rt.auth.startPkceLogin()
                val startData = startResp.data
                if (startData != null && (openBrowser || (!rt.noInput && !rt.jsonOutput))) {
                    runCatching {
                        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                            Desktop.getDesktop().browse(URI(startData.loginUrl))
                        }
                    }
                }
                // Agent / JSON / --no-input 模式：直接返回 URL 与 Verifier 供两步式脚本调用
                if (rt.noInput || rt.jsonOutput || startData == null) {
                    rt.emit(startResp, AuthLoginStartDto.serializer()) {
                        "请在浏览器打开以下链接登录，然后使用 --code 和 --verifier 完成登录：\nURL: ${it.loginUrl}\nVERIFIER: ${it.codeVerifier}"
                    }
                    return
                }
                // 交互式命令行登录：一步粘贴回调链接或 code 直接完成 OAuth 交换
                rt.echo("请在浏览器中完成 Pixiv 登录：\n${startData.loginUrl}\n", false)
                rt.echo("请粘贴回调链接 (pixiv://account/login?code=...) 或直接粘贴 code，留空取消：", false)
                val pasted = readlnOrNull()?.trim().orEmpty()
                if (pasted.isBlank()) {
                    rt.emit(
                        PtiloResponse.failure<AccountSummaryDto>(ErrorCode.INVALID_ARGUMENT, "已取消命令行登录"),
                        AccountSummaryDto.serializer()
                    ) { "" }
                    return
                }
                rt.emit(rt.auth.completePkceLogin(pasted, startData.codeVerifier), AccountSummaryDto.serializer()) {
                    "命令行 PKCE 登录成功: ${it.userName} (UID=${it.userId})"
                }
            }
        }
    }
}

class AuthListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        rt.emit(rt.auth.listAccounts(), ListSerializer(AccountSummaryDto.serializer())) { list ->
            if (list.isEmpty()) "无已保存账号"
            else list.joinToString("\n") { "${if (it.isActive) "*" else " "} ${it.userId} ${it.userName} (@${it.userAccount})" }
        }
    }
}

class AuthSwitchCommand : CliktCommand(name = "switch") {
    override fun help(context: Context) = "切换当前活跃 Pixiv 账号"
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "目标账号 UID").long()
    override fun run() {
        rt.emit(rt.auth.switchAccount(userId), AuthStatusDto.serializer()) {
            "已切换至账号: ${it.activeAccount?.userName} (UID=${it.activeAccount?.userId})"
        }
    }
}

class AuthRemoveCommand : CliktCommand(name = "remove") {
    override fun help(context: Context) = "移除已保存的 Pixiv 账号"
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "要移除的账号 UID").long()
    override fun run() {
        rt.emit(rt.auth.removeAccount(userId), AuthStatusDto.serializer()) {
            "已移除账号 UID=$userId (剩余 ${it.totalAccounts} 个账号)"
        }
    }
}

// ==================== search ====================
class SearchCommand : CliktCommand(name = "search") {
    override fun help(context: Context) = "搜索插画、小说或画师"
    override fun run() = Unit
}

class SearchIllustrationsCommand : CliktCommand(name = "illustrations") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "搜索关键词")
    private val sort by option("--sort", help = "排序 (DATE_DESC/DATE_ASC/POPULAR_DESC/POPULAR_MALE_DESC/POPULAR_FEMALE_DESC/BOOKMARK_DESC)")
    private val ai by option("--ai", help = "AI 过滤 (DO_NOT_FILTER/HIDE_AI/SHOW_ONLY_AI)")
    private val r18 by option("--r18", help = "R-18 过滤 (ALL/SAFE_ONLY/R18_ONLY)")
    private val size by option("--size", help = "尺寸过滤 (ALL/MEDIUM_OR_ABOVE/LARGE_ONLY/LANDSCAPE/PORTRAIT)")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val sortEnum = sort?.let { v -> SearchSortType.entries.find { it.name.equals(v, true) } }
        val aiEnum = ai?.let { v -> AiFilterMode.entries.find { it.name.equals(v, true) } }
        val r18Enum = r18?.let { v -> R18FilterMode.entries.find { it.name.equals(v, true) } }
        val sizeEnum = size?.let { v -> SearchSizeFilter.entries.find { it.name.equals(v, true) } }

        val resp = rt.pixiv.searchIllustrations(keyword, sortEnum, aiEnum, r18Enum, sizeEnum, limit, offset, cursor)
        rt.emit(resp, PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks} | ${it.pageCount}P" }
        }
    }
}

class SearchNovelsCommand : CliktCommand(name = "novels") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "搜索关键词")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)
    private val cursor by option("--cursor")

    override fun run() = runBlocking {
        val resp = rt.pixiv.searchNovels(keyword, limit = limit, offset = offset, cursor = cursor)
        rt.emit(resp, PagedResult.serializer(NovelSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ${it.textLength}字" }
        }
    }
}

class SearchUsersCommand : CliktCommand(name = "users") {
    private val rt by requireObject<CliRuntime>()
    private val keyword by argument(help = "画师关键词")
    private val limit by option("--limit").int().default(20)
    private val offset by option("--offset").int().default(0)

    override fun run() = runBlocking {
        val resp = rt.pixiv.searchUsers(keyword, limit, offset)
        rt.emit(resp, PagedResult.serializer(UserSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "UID ${it.id} | ${it.name} (@${it.account})" }
        }
    }
}

class SearchTrendingCommand : CliktCommand(name = "trending") {
    override fun help(context: Context) = "获取 Pixiv 热门标签趋势"
    private val rt by requireObject<CliRuntime>()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getTrendingTags(), ListSerializer(TrendingTagDto.serializer())) { list ->
            list.joinToString("\n") { t -> t.translatedName?.let { "${t.tag} ($it)" } ?: t.tag }
        }
    }
}

// ==================== feed ====================
class FeedCommand : CliktCommand(name = "feed") {
    override fun help(context: Context) = "查看首页排行、推荐、关注动态与浏览历史"
    override fun run() = Unit
}

class FeedHomeCommand : CliktCommand(name = "home") {
    private val rt by requireObject<CliRuntime>()
    private val mode by option("--mode", help = "day/recommended/week/month/week_original/week_rookie").default("day")
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getHomeFeed(mode, limit, cursor), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks}" }
        }
    }
}

class FeedFollowingCommand : CliktCommand(name = "following") {
    private val rt by requireObject<CliRuntime>()
    private val restrict by option("--restrict", help = "all/public/private").default("all")
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getFollowingFeed(restrict, limit, cursor), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks}" }
        }
    }
}

class FeedHistoryCommand : CliktCommand(name = "history") {
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(30)
    override fun run() {
        rt.emit(rt.pixiv.getBrowseHistory(limit), ListSerializer(BrowseHistoryDto.serializer())) { list ->
            if (list.isEmpty()) "暂无浏览历史"
            else list.joinToString("\n") { "[${it.workType}] #${it.workId} | ${it.title} | by ${it.authorName}" }
        }
    }
}

// ==================== user ====================
class UserCommand : CliktCommand(name = "user") {
    override fun help(context: Context) = "查看画师主页、作品、收藏及关注/取关"
    override fun run() = Unit
}

class UserInfoCommand : CliktCommand(name = "info") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getUserProfile(userId), UserDetailDto.serializer()) {
            "UID ${it.id} | ${it.name} (@${it.account}) | 插画 ${it.totalIllusts} | 关注 ${it.totalFollowUsers} | ${if (it.isFollowed) "已关注" else "未关注"}"
        }
    }
}

class UserWorksCommand : CliktCommand(name = "works") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val limit by option("--limit").int().default(20)
    private val cursor by option("--cursor")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getUserIllustrations(userId, limit, cursor), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | ♥${it.totalBookmarks} | ${it.pageCount}P" }
        }
    }
}

class UserBookmarksCommand : CliktCommand(name = "bookmarks") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val limit by option("--limit").int().default(20)
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getUserBookmarks(userId, limit), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName}" }
        }
    }
}

class UserFollowCommand : CliktCommand(name = "follow") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val restrict by option("--restrict", help = "public/private").default("public")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.followUser(userId, restrict), MapSerializer(String.serializer(), String.serializer())) {
            "已关注画师 UID=$userId ($restrict)"
        }
    }
}

class UserUnfollowCommand : CliktCommand(name = "unfollow") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.unfollowUser(userId), MapSerializer(String.serializer(), String.serializer())) {
            "已取消关注画师 UID=$userId"
        }
    }
}

// ==================== illustration ====================
class IllustrationCommand : CliktCommand(name = "illustration") {
    override fun help(context: Context) = "查询插画详情、相关作品与评论"
    override fun run() = Unit
}

class IllustrationInfoCommand : CliktCommand(name = "info") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getIllustrationInfo(illustId), IllustSummaryDto.serializer()) {
            "#${it.id} ${it.title} — ${it.authorName} (${it.width}x${it.height}, ${it.pageCount}P, ♥${it.totalBookmarks})"
        }
    }
}

class IllustrationRelatedCommand : CliktCommand(name = "related") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val limit by option("--limit").int().default(12)
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getRelatedIllustrations(illustId, limit), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName} | ♥${it.totalBookmarks}" }
        }
    }
}

class IllustrationCommentsCommand : CliktCommand(name = "comments") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.getIllustComments(illustId), ListSerializer(IllustCommentDto.serializer())) { list ->
            if (list.isEmpty()) "暂无评论"
            else list.joinToString("\n") { "${it.userName}: ${it.comment}" }
        }
    }
}

class IllustrationCommentAddCommand : CliktCommand(name = "comment") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val text by argument(help = "评论内容")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.postIllustComment(illustId, text), MapSerializer(String.serializer(), String.serializer())) {
            "已对作品 #$illustId 发表评论"
        }
    }
}

// ==================== bookmarks ====================
class BookmarksCommand : CliktCommand(name = "bookmarks") {
    override fun help(context: Context) = "管理 Pixiv 收藏"
    override fun run() = Unit
}

class BookmarksListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(20)
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.listBookmarks(limit), PagedResult.serializer(IllustSummaryDto.serializer())) { page ->
            page.items.joinToString("\n") { "#${it.id} | ${it.title} | by ${it.authorName}" }
        }
    }
}

class BookmarksAddCommand : CliktCommand(name = "add") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val restrict by option("--restrict").default("public")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.addBookmark(illustId, restrict), MapSerializer(String.serializer(), String.serializer())) {
            "已收藏插画 #$illustId ($restrict)"
        }
    }
}

class BookmarksRemoveCommand : CliktCommand(name = "remove") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.removeBookmark(illustId), MapSerializer(String.serializer(), String.serializer())) {
            "已取消收藏插画 #$illustId"
        }
    }
}

// ==================== download ====================
class DownloadCommand : CliktCommand(name = "download") {
    override fun help(context: Context) = "下载插画、画师作品或小说（共享持久化任务队列）"
    override fun run() = Unit
}

class DownloadIllustrationCommand : CliktCommand(name = "illustration") {
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "插画 ID").long()
    private val outputDir by option("--output", "-o", help = "保存目录")
    private val queueOnly by option("--queue-only", help = "仅写入队列返回 taskId，不立即执行").flag(default = false)

    override fun run() = runBlocking {
        val resp = rt.download.downloadIllustration(illustId, outputDir, executeNow = !queueOnly)
        rt.emit(resp, DownloadTaskDto.serializer()) { task ->
            "任务 ${task.taskId} [${task.state}] -> ${task.files.joinToString { "${it.path} (${it.sizeBytes}B)" }}"
        }
    }
}

class DownloadUserCommand : CliktCommand(name = "user") {
    private val rt by requireObject<CliRuntime>()
    private val userId by argument(help = "画师 UID").long()
    private val all by option("--all", help = "批量下载画师作品").flag(default = false)
    private val limit by option("--limit").int().default(20)
    private val outputDir by option("--output", "-o", help = "保存目录")

    override fun run() = runBlocking {
        if (all && !rt.yes && rt.noInput) {
            rt.emit(
                PtiloResponse.failure<PagedResult<DownloadTaskDto>>(
                    code = ErrorCode.CONFIRMATION_REQUIRED,
                    message = "批量下载在 --no-input 模式下需要显式传入 --yes 确认"
                ),
                PagedResult.serializer(DownloadTaskDto.serializer())
            ) { "" }
            return@runBlocking
        }
        val resp = rt.download.downloadUserIllustrations(userId, limit, outputDir)
        rt.emit(resp, PagedResult.serializer(DownloadTaskDto.serializer())) { page ->
            "已处理 ${page.count} 个作品下载任务"
        }
    }
}

class DownloadNovelCommand : CliktCommand(name = "novel") {
    private val rt by requireObject<CliRuntime>()
    private val novelId by argument(help = "小说 ID").long()
    private val format by option("--format").default("txt")
    private val outputDir by option("--output", "-o")

    override fun run() = runBlocking {
        rt.emit(rt.pixiv.exportNovel(novelId, format, outputDir), FileOutputInfo.serializer()) {
            "已导出小说: ${it.path} (${it.format}, ${it.sizeBytes} bytes)"
        }
    }
}

// ==================== novel ====================
class NovelCommand : CliktCommand(name = "novel") {
    override fun help(context: Context) = "阅读与导出 Pixiv 小说"
    override fun run() = Unit
}

class NovelReadCommand : CliktCommand(name = "read") {
    private val rt by requireObject<CliRuntime>()
    private val novelId by argument(help = "小说 ID").long()
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.readNovel(novelId), NovelReadDto.serializer()) {
            "${it.title} — ${it.authorName}\n\n${it.text}"
        }
    }
}

class NovelExportCommand : CliktCommand(name = "export") {
    private val rt by requireObject<CliRuntime>()
    private val novelId by argument(help = "小说 ID").long()
    private val format by option("--format").default("txt")
    private val outputDir by option("--output", "-o")
    override fun run() = runBlocking {
        rt.emit(rt.pixiv.exportNovel(novelId, format, outputDir), FileOutputInfo.serializer()) {
            "已导出: ${it.path} (${it.sizeBytes} bytes)"
        }
    }
}

// ==================== settings ====================
class SettingsCommand : CliktCommand(name = "settings") {
    override fun help(context: Context) = "读取、修改、导入/导出 Shaft 兼容设置及网络诊断"
    override fun run() = Unit
}

class SettingsGetCommand : CliktCommand(name = "get") {
    private val rt by requireObject<CliRuntime>()
    private val key by argument(help = "配置键，例如 network.imageHostMode")
    override fun run() {
        rt.emit(rt.settings.get(key), MapSerializer(String.serializer(), String.serializer())) {
            "${it["key"]} = ${it["value"]}"
        }
    }
}

class SettingsSetCommand : CliktCommand(name = "set") {
    private val rt by requireObject<CliRuntime>()
    private val key by argument(help = "配置键")
    private val value by argument(help = "配置值")
    override fun run() {
        rt.emit(rt.settings.set(key, value), MapSerializer(String.serializer(), String.serializer())) {
            "已更新 ${it["key"]} = ${it["value"]}"
        }
    }
}

class SettingsExportCommand : CliktCommand(name = "export") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        rt.emit(rt.settings.exportJson(), MapSerializer(String.serializer(), String.serializer())) {
            it["json"].orEmpty()
        }
    }
}

class SettingsImportCommand : CliktCommand(name = "import") {
    private val rt by requireObject<CliRuntime>()
    private val filePath by argument(help = "Shaft Settings JSON 文件路径")
    override fun run() {
        val file = File(filePath)
        if (!file.exists()) {
            rt.emit(
                PtiloResponse.failure<Map<String, Int>>(ErrorCode.NOT_FOUND, "文件不存在: $filePath"),
                MapSerializer(String.serializer(), Int.serializer())
            ) { "" }
            return
        }
        rt.emit(rt.settings.importJson(file.readText()), MapSerializer(String.serializer(), Int.serializer())) {
            "导入完成：保留扩展字段 ${it["preservedUnknownFields"]} 个，剔除敏感凭据 ${it["strippedSensitiveKeys"]} 个"
        }
    }
}

class SettingsDiagnosticsCommand : CliktCommand(name = "diagnostics") {
    private val rt by requireObject<CliRuntime>()
    override fun run() = runBlocking {
        rt.emit(rt.settings.runDiagnostics(), DiagnosticReportDto.serializer()) { report ->
            report.items.joinToString("\n") { "${if (it.success) "[OK]" else "[FAIL]"} ${it.name}: ${it.message}" }
        }
    }
}

// ==================== tasks ====================
class TasksCommand : CliktCommand(name = "tasks") {
    override fun help(context: Context) = "查询与管理 GUI/CLI 共享下载任务"
    override fun run() = Unit
}

class TasksListCommand : CliktCommand(name = "list") {
    private val rt by requireObject<CliRuntime>()
    private val limit by option("--limit").int().default(50)
    private val offset by option("--offset").int().default(0)
    override fun run() {
        rt.emit(rt.download.listTasks(limit, offset), PagedResult.serializer(DownloadTaskDto.serializer())) { page ->
            if (page.items.isEmpty()) "当前无任务"
            else page.items.joinToString("\n") { "${it.taskId} | [${it.state}] | #${it.workId} ${it.title} (${it.downloadedBytes}/${it.totalBytes}B)" }
        }
    }
}

class TasksStatusCommand : CliktCommand(name = "status") {
    private val rt by requireObject<CliRuntime>()
    private val taskId by argument(help = "任务 ID")
    override fun run() {
        rt.emit(rt.download.getTaskStatus(taskId), DownloadTaskDto.serializer()) {
            "${it.taskId} [${it.state}] #${it.workId} ${it.title} (${it.downloadedBytes}/${it.totalBytes}B)"
        }
    }
}

class TasksCancelCommand : CliktCommand(name = "cancel") {
    private val rt by requireObject<CliRuntime>()
    private val taskId by argument(help = "任务 ID")
    override fun run() {
        rt.emit(rt.download.cancelTask(taskId), DownloadTaskDto.serializer()) {
            "任务 ${it.taskId} 状态已更新为 ${it.state}"
        }
    }
}

// ==================== mcp ====================
class McpCommand : CliktCommand(name = "mcp") {
    override fun help(context: Context) = "MCP Server 适配层（复用核心 Use Cases）"
    override fun run() = Unit
}

class McpToolsCommand : CliktCommand(name = "tools") {
    private val rt by requireObject<CliRuntime>()
    override fun run() {
        val specs = rt.mcp.listToolSpecs().associate { it.name to "${it.cliEquivalent} — ${it.description}" }
        rt.emit(PtiloResponse.success(specs), MapSerializer(String.serializer(), String.serializer())) { map ->
            map.entries.joinToString("\n") { "${it.key}: ${it.value}" }
        }
    }
}

fun buildPtiloCli(): CliktCommand = PtiloRootCommand().subcommands(
    AuthCommand().subcommands(AuthStatusCommand(), AuthLoginCommand(), AuthListCommand(), AuthSwitchCommand(), AuthRemoveCommand()),
    FeedCommand().subcommands(FeedHomeCommand(), FeedFollowingCommand(), FeedHistoryCommand()),
    SearchCommand().subcommands(SearchIllustrationsCommand(), SearchNovelsCommand(), SearchUsersCommand(), SearchTrendingCommand()),
    UserCommand().subcommands(UserInfoCommand(), UserWorksCommand(), UserBookmarksCommand(), UserFollowCommand(), UserUnfollowCommand()),
    IllustrationCommand().subcommands(IllustrationInfoCommand(), IllustrationRelatedCommand(), IllustrationCommentsCommand(), IllustrationCommentAddCommand()),
    BookmarksCommand().subcommands(BookmarksListCommand(), BookmarksAddCommand(), BookmarksRemoveCommand()),
    DownloadCommand().subcommands(DownloadIllustrationCommand(), DownloadUserCommand(), DownloadNovelCommand()),
    NovelCommand().subcommands(NovelReadCommand(), NovelExportCommand()),
    SettingsCommand().subcommands(
        SettingsGetCommand(),
        SettingsSetCommand(),
        SettingsExportCommand(),
        SettingsImportCommand(),
        SettingsDiagnosticsCommand()
    ),
    TasksCommand().subcommands(TasksListCommand(), TasksStatusCommand(), TasksCancelCommand()),
    McpCommand().subcommands(McpToolsCommand())
)

fun main(args: Array<String>) = buildPtiloCli().main(args)
