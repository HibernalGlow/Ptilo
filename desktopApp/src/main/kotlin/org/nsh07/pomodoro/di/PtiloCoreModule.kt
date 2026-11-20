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
    single<PtiloStorageProvider> { JvmPtiloStorageProvider() }
    single<AuthGateway> { OkHttpPixivAuthGateway() }
    single<PixivGateway> { PixivAppApiClient(get(), get()) }
    single<DownloadGateway> { PixivDownloadClient() }
    single<NetworkDiagnosticsGateway> { PixivDiagnosticsClient() }
    single<org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource> {
        org.nsh07.pomodoro.ui.FileShaftRecommendationCacheSource(java.io.File(System.getProperty("user.home"), ".ptilo/shaft-feed-cache"))
    }
    includes(ptiloSharedCoreModule(platformName = "desktop"))
}
