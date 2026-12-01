package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.ExitCodes
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.AccountRepository
import org.ptilo.infrastructure.network.OkHttpPixivAuthGateway
import org.ptilo.infrastructure.network.PixivAppApiClient
import org.ptilo.infrastructure.network.PixivDiagnosticsClient
import org.ptilo.infrastructure.network.PixivDownloadClient
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.mcp.PtiloMcpToolRegistry
import org.ptilo.plugins.host.PtiloPluginHost

class PtiloRootCommand(private val storage: () -> PtiloStorageProvider) : CliktCommand(name = "ptilo") {
    override fun help(context: Context) = "Ptilo — Agent-First Pixiv CLI & Desktop Client (Tomato + Shaft Core)"

    private val json by option("--json", help = "以结构化 JSON Envelope 输出结果").flag(default = false)
    private val quiet by option("--quiet", "-q", help = "安静模式，不输出装饰文本").flag(default = false)
    private val noInput by option("--no-input", help = "禁止交互式等待输入（Agent 模式必备）").flag(default = false)
    private val yes by option("--yes", "-y", help = "自动确认变更或批量操作").flag(default = false)
    private val accountUid by option("--account", "-u", help = "指定本次命令使用的已保存 Pixiv 账号 UID（多账号隔离）").long()

    override fun run() {
        val provider = storage()
        if (provider is AutoCloseable) currentContext.callOnClose(provider::close)
        val baseAccountRepo = provider.accountRepository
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
        val taskRepo = provider.taskRepository
        val settingsRepo = provider.settingsRepository
        val historyRepo = provider.historyRepository
        val muteRepo = provider.muteRepository
        val watchLaterRepo = provider.watchLaterRepository
        val keepRepo = provider.keepRepository

        val authGateway = OkHttpPixivAuthGateway()
        val apiGateway = PixivAppApiClient(accountRepo, authGateway)
        val downloadGateway = PixivDownloadClient()
        val diagnosticsGateway = PixivDiagnosticsClient()

        val authUseCases = AuthUseCases(authGateway, accountRepo, settingsRepo)
        val pixivUseCases = PixivUseCases(
            pixivGateway = apiGateway,
            accountRepository = accountRepo,
            settingsRepository = settingsRepo,
            historyRepository = historyRepo,
            muteRepository = muteRepo,
            watchLaterRepository = watchLaterRepo,
            keepRepository = keepRepo,
            downloadGateway = downloadGateway,
            recommendationHistory = org.ptilo.core.application.RecommendationHistoryUseCase(
                provider.recommendationHistoryRepository,
                accountRepo, settingsRepo
            )
        )
        val collector = org.ptilo.core.application.PresetCollectorUseCases(provider.presetCollectionRepository, apiGateway, accountRepo, settingsRepo, mute = muteRepo)
        val scheduler = org.ptilo.core.application.PresetCollectionScheduler(collector, settingsRepo, accountRepo)
        val downloadUseCases = DownloadAndTaskUseCases(apiGateway, downloadGateway, taskRepo, settingsRepo)
        val settingsUseCases = SettingsUseCases(settingsRepo, diagnosticsGateway, accountRepo)
        val pluginHostLazy = lazy {
            PtiloPluginHost(
                pixivUseCases = pixivUseCases,
                platformName = "cli"
            )
        }
        val mcpRegistry = PtiloMcpToolRegistry(
            authUseCases = authUseCases,
            pixivUseCases = pixivUseCases,
            downloadAndTaskUseCases = downloadUseCases,
            settingsUseCases = settingsUseCases,
            pluginHost = pluginHostLazy.value,
            localPoolRepository = provider.localCollectionPoolRepository
        )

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
                storage = provider,
                presetCollection = CliPresetCollection(collector, scheduler, accountRepo, settingsRepo),
                pluginHostProvider = { pluginHostLazy.value },
                echo = { message, isError -> echo(message, err = isError) }
            )
        }
    }
}

fun buildPtiloCli(storage: () -> PtiloStorageProvider = { JvmPtiloStorageProvider() }): CliktCommand = PtiloRootCommand(storage).subcommands(
    PresetCommand().subcommands(PresetListCommand(), PresetCollectCommand(), PresetRankCommand()),
    PoolCommand().subcommands(PoolListCommand(), PoolCreateCommand(), PoolDeleteCommand(), PoolCollectCommand(), PoolQueryCommand()),
    AuthCommand().subcommands(AuthStatusCommand(), AuthLoginCommand(), AuthListCommand(), AuthSwitchCommand(), AuthRemoveCommand(), AuthCopyTokenCommand()),
    FeedCommand().subcommands(
        FeedHomeCommand(),
        FeedFollowingCommand(),
        FeedFollowingUsersCommand(),
        FeedHistoryCommand(),
        FeedNewCommand(),
        FeedMyPixivCommand(),
        FeedSpotlightCommand(),
        FeedNotificationsCommand()
    ),
    SearchCommand().subcommands(SearchIllustrationsCommand(), SearchNovelsCommand(), SearchUsersCommand(), SearchTrendingCommand()),
    UserCommand().subcommands(UserInfoCommand(), UserWorksCommand(), UserBookmarksCommand(), UserFollowCommand(), UserUnfollowCommand()),
    IllustrationCommand().subcommands(IllustrationInfoCommand(), IllustrationRelatedCommand(), IllustrationCommentsCommand(), IllustrationCommentAddCommand()),
    BookmarksCommand().subcommands(
        BookmarksListCommand(),
        BookmarksTagsCommand(),
        BookmarksTagCommand().subcommands(BookmarksTagRenameCommand(), BookmarksTagDeleteCommand(), BookmarksTagSyncFavoritesCommand()),
        BookmarksAddCommand(),
        BookmarksRemoveCommand()
    ),
    DownloadCommand().subcommands(
        DownloadIllustrationCommand(), DownloadUserCommand(), DownloadNovelCommand(), DownloadCaptionCommand()
    ),
    NovelCommand().subcommands(
        NovelReadCommand(),
        NovelExportCommand(),
        NovelRecommendedCommand(),
        NovelNewCommand(),
        NovelRankingCommand(),
        NovelFollowingCommand()
    ),
    SettingsCommand().subcommands(
        SettingsGetCommand(),
        SettingsSetCommand(),
        SettingsExportCommand(),
        SettingsImportCommand(),
        SettingsDiagnosticsCommand(),
        SettingsDirectTestCommand()
    ),
    SettingsDirectTestCommand(),
    AiCommand().subcommands(AiTestCommand(), AiDownloadCommand(), AiUpscaleCommand(), AiMattingCommand()),
    AiTestDirectCommand(),
    TasksCommand().subcommands(TasksListCommand(), TasksStatusCommand(), TasksCancelCommand(), TasksRetryCommand()),
    UgoiraCommand().subcommands(UgoiraExportCommand(), UgoiraVerifyCommand()),
    MuteCommand().subcommands(MuteListCommand(), MuteAddCommand(), MuteRemoveCommand()),
    WatchLaterCommand().subcommands(WatchLaterListCommand(), WatchLaterAddCommand(), WatchLaterRemoveCommand()),
    KeepCommand().subcommands(KeepListCommand(), KeepAddCommand(), KeepRemoveCommand(), KeepToggleCommand(), KeepStatusCommand()),
    SyncCommand(),
    McpCommand().subcommands(McpToolsCommand()),
    PluginCommand().subcommands(
        PluginListCommand(),
        PluginInstallCommand(),
        PluginEnableCommand(),
        PluginDisableCommand(),
        PluginApproveCommand(),
        PluginUninstallCommand(),
        PluginCommandsListCommand(),
        PluginRunCommand()
    )
)

fun main(args: Array<String>) = buildPtiloCli().main(args)
