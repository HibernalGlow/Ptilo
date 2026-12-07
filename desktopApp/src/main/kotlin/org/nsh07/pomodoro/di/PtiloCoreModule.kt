package org.nsh07.pomodoro.di

import org.koin.dsl.module
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PixivGateway
import org.ptilo.infrastructure.network.OkHttpPixivAuthGateway
import org.ptilo.infrastructure.network.PixivAppApiClient
import org.ptilo.infrastructure.network.PixivDiagnosticsClient
import org.ptilo.infrastructure.network.PixivDownloadClient
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import org.ptilo.infrastructure.storage.PtiloStorageProvider

/**
 * Desktop 薄入口 Koin 装配：
 * 直接复用 `shared` 中的 `ptiloSharedCoreModule(platformName = "desktop")`，
 * 存储保持与 CLI/MCP 共享 `~/.ptilo/ptilo.db`（sqlite-jdbc WAL），网络保持双通道。
 */
val ptiloCoreModule = module {
    single<PtiloStorageProvider> { RustFirstPtiloStorageProvider(JvmPtiloStorageProvider()) }
    single<AuthGateway> { RustFirstAuthGateway(OkHttpPixivAuthGateway()) }
    single<PixivGateway> { RustFirstPixivGateway(PixivAppApiClient(get(), get())) }
    single<org.ptilo.core.domain.PixivExtendedGateway> { org.ptilo.infrastructure.network.shaft.ShaftExtendedAdapter(get(), get()) }
    single<org.ptilo.core.domain.ShaftCommunityGateway> {
        org.ptilo.infrastructure.network.shaft.ShaftCommunityAdapter(
            accountRepository = get(),
            localStoreDir = org.ptilo.core.domain.FreyaDesktopStorage.libraryDirectory().resolve("community")
        )
    }
    single<org.ptilo.core.domain.FanboxGateway> { org.ptilo.infrastructure.network.shaft.ShaftFanboxAdapter() }
    single<DownloadGateway> { RustFirstDownloadGateway(PixivDownloadClient()) }
    single<org.ptilo.core.domain.NovelExportGateway> { org.ptilo.infrastructure.storage.DefaultNovelExportGateway(get()) }
    single<org.ptilo.core.domain.UgoiraClipEngine> { org.ptilo.infrastructure.storage.DefaultUgoiraClipEngine(get()) }
    single<org.ptilo.core.domain.SnapshotArchiveRepository> {
        org.ptilo.infrastructure.storage.FileSnapshotArchiveRepository(org.ptilo.core.domain.FreyaDesktopStorage.libraryDirectory().resolve("snapshots"))
    }
    single<NetworkDiagnosticsGateway> { RustFirstNetworkDiagnosticsGateway(PixivDiagnosticsClient()) }
    single<org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource> {
        org.nsh07.pomodoro.ui.FileShaftRecommendationCacheSource(org.ptilo.core.domain.FreyaDesktopStorage.libraryDirectory().resolve("shaft-feed-cache"))
    }
    includes(ptiloSharedCoreModule(platformName = "desktop"))
}
