package org.ptilo.rpc

import kotlinx.coroutines.runBlocking
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.infrastructure.network.OkHttpPixivAuthGateway
import org.ptilo.infrastructure.network.PixivAppApiClient
import org.ptilo.infrastructure.network.PixivDiagnosticsClient
import org.ptilo.infrastructure.network.PixivDownloadClient
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import org.ptilo.infrastructure.storage.PtiloStorageProvider

fun createJvmPtiloRpcRuntime(
    storage: PtiloStorageProvider = JvmPtiloStorageProvider(),
    platformLabel: String = "desktop-jvm"
): Pair<PtiloRpcRuntime, PtiloStorageProvider> {
    val accountRepo = storage.accountRepository
    val settingsRepo = storage.settingsRepository
    val authGateway = OkHttpPixivAuthGateway()
    val apiGateway = PixivAppApiClient(accountRepo, authGateway)
    val downloadGateway = PixivDownloadClient()
    val diagnosticsGateway = PixivDiagnosticsClient()

    val authUseCases = AuthUseCases(authGateway, accountRepo, settingsRepo)
    val pixivUseCases = PixivUseCases(
        pixivGateway = apiGateway,
        accountRepository = accountRepo,
        settingsRepository = settingsRepo,
        historyRepository = storage.historyRepository,
        muteRepository = storage.muteRepository,
        watchLaterRepository = storage.watchLaterRepository,
        keepRepository = storage.keepRepository,
        downloadGateway = downloadGateway,
        recommendationHistory = RecommendationHistoryUseCase(
            storage.recommendationHistoryRepository,
            accountRepo,
            settingsRepo
        )
    )
    val downloadUseCases = DownloadAndTaskUseCases(apiGateway, downloadGateway, storage.taskRepository, settingsRepo)
    val settingsUseCases = SettingsUseCases(settingsRepo, diagnosticsGateway, accountRepo)

    return PtiloRpcRuntime(
        auth = authUseCases,
        pixiv = pixivUseCases,
        download = downloadUseCases,
        settings = settingsUseCases,
        platformLabel = platformLabel
    ) to storage
}

/**
 * 桌面端独立 NDJSON Daemon 入口（通过 stdin/stdout 与 Flutter 通信，无端口占用、随宿主进程退出自动回收）。
 */
fun main() {
    val (runtime, storage) = createJvmPtiloRpcRuntime()
    val session = PtiloRpcSession(runtime)
    Runtime.getRuntime().addShutdownHook(Thread {
        runCatching { session.close() }
        if (storage is AutoCloseable) runCatching { storage.close() }
    })
    runBlocking {
        session.serveStream(System.`in`, System.out)
    }
}
