package org.nsh07.pomodoro.di

import org.koin.dsl.module
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.BookmarkStateRepository
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.plugins.host.PtiloPluginHost

/**
 * 跨平台共享 Koin 业务模块（并入 Tomato 现有 Android / Desktop Koin 装配链）：
 * - 存储通过 `PtiloStorageProvider` 解耦（Android/Desktop 共用 Room 仓储，Desktop 与 CLI/MCP 共用 `~/.ptilo/ptilo_room.db`）
 * - 网络严格保留双通道（API + 图片 CDN），直接复用 Shaft 上游源码
 * - 插件宿主按需加载 `.ptplugin`，不替代核心网络/存储/下载
 */
fun ptiloSharedCoreModule(platformName: String) = module {
    single<PlatformFileSystem> { defaultPlatformFileSystem() }

    single<AccountRepository> { get<PtiloStorageProvider>().accountRepository }
    single<TaskRepository> { get<PtiloStorageProvider>().taskRepository }
    single<SettingsRepository> { get<PtiloStorageProvider>().settingsRepository }
    single<HistoryRepository> { get<PtiloStorageProvider>().historyRepository }
    single<MuteRepository> { get<PtiloStorageProvider>().muteRepository }
    single<WatchLaterRepository> { get<PtiloStorageProvider>().watchLaterRepository }
    single<org.ptilo.core.domain.KeepRepository> { get<PtiloStorageProvider>().keepRepository }
    single<org.ptilo.core.domain.source.MultiSourceKeepRepository> { get<PtiloStorageProvider>().multiSourceKeepRepository }
    single<org.ptilo.core.domain.source.BooruDownloadTaskRepository> { get<PtiloStorageProvider>().booruDownloadTaskRepository }
    single<BookmarkStateRepository> { get<PtiloStorageProvider>().bookmarkStateRepository }
    single<org.ptilo.core.domain.RecommendationHistoryRepository> { get<PtiloStorageProvider>().recommendationHistoryRepository }
    single<org.ptilo.core.domain.FeedProgressRepository> { get<PtiloStorageProvider>().feedProgressRepository }
    single<org.ptilo.core.domain.statistics.StatisticsRepository> { get<PtiloStorageProvider>().statisticsRepository }
    single { org.ptilo.core.application.RecommendationHistoryUseCase(get(), get(), get()) }
    single { org.ptilo.core.application.statistics.StatisticsUseCases(get(), get(), get()) }

    single<org.ptilo.core.domain.PresetCollectionRepository> { get<PtiloStorageProvider>().presetCollectionRepository }
    single<org.ptilo.core.domain.mirror.BookmarkMirrorRepository> { get<PtiloStorageProvider>().bookmarkMirrorRepository }
    single {
        org.ptilo.core.application.mirror.BookmarkMirrorService(
            repository = get(),
            gateway = get<PixivGateway>() as org.ptilo.core.domain.mirror.BookmarkMirrorGateway,
            accountRepository = get(),
            settingsRepository = get()
        )
    }
    single {
        org.ptilo.core.application.PresetCollectorUseCases(get(), get<PixivGateway>() as org.ptilo.core.domain.PresetCollectionGateway, get(), get(), mute = get())
    }
    single { org.ptilo.core.application.PresetCollectionScheduler(get(), get(), get()) }

    single { AuthUseCases(get<AuthGateway>(), get(), get()) }
    single {
        PixivUseCases(
            pixivGateway = get<PixivGateway>(),
            accountRepository = get(),
            settingsRepository = get(),
            historyRepository = get(),
            muteRepository = get(),
            watchLaterRepository = get(),
            keepRepository = get(),
            downloadGateway = get<DownloadGateway>(),
            recommendationHistory = get()
        )
    }
    single { DownloadAndTaskUseCases(get<PixivGateway>(), get<DownloadGateway>(), get(), get(), get(), getOrNull()) }
    single { org.ptilo.core.application.PixivExtendedUseCases(get(), get(), get(), get()) }
    single<org.ptilo.core.domain.DownloadPolicyEngine> { org.ptilo.core.application.ShaftDownloadPolicyEngine(get()) }
    single<org.ptilo.core.domain.ExifMetadataWriter> { org.ptilo.core.application.NoOpExifMetadataWriter() }
    single { org.ptilo.core.application.PtiloP1UseCases(get(), get(), get(), get(), get()) }
    single { org.ptilo.core.application.ShaftCommunityUseCases(get(), get(), get()) }
    single { org.ptilo.core.application.FanboxUseCases(get(), get()) }
    single { SettingsUseCases(get(), get<NetworkDiagnosticsGateway>(), get()) }
    single {
        PtiloPluginHost(
            pixivUseCases = get(),
            platformName = platformName,
            fileSystem = get()
        )
    }
}
