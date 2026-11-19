package org.nsh07.pomodoro.di

import org.koin.dsl.module
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.infrastructure.network.OkHttpPixivAuthGateway
import org.ptilo.infrastructure.network.PixivAppApiClient
import org.ptilo.infrastructure.network.PixivDiagnosticsClient
import org.ptilo.infrastructure.network.PixivDownloadClient
import org.ptilo.infrastructure.storage.SqliteAccountRepository
import org.ptilo.infrastructure.storage.SqliteHistoryRepository
import org.ptilo.infrastructure.storage.SqliteSettingsRepository
import org.ptilo.infrastructure.storage.SqliteTaskRepository

/**
 * 将 Ptilo 共享 Use Cases（与 CLI 共用同一套 SQLite WAL 存储与 Shaft 上游网络桥接）
 * 增量注册进 Tomato Desktop 的 Koin 容器，不重写 Tomato 原生 MD3E 底座。
 */
val ptiloCoreModule = module {
    single<AccountRepository> { SqliteAccountRepository() }
    single<TaskRepository> { SqliteTaskRepository() }
    single<SettingsRepository> { SqliteSettingsRepository() }
    single<HistoryRepository> { SqliteHistoryRepository() }

    single<AuthGateway> { OkHttpPixivAuthGateway() }
    single<PixivGateway> { PixivAppApiClient(get(), get()) }
    single<DownloadGateway> { PixivDownloadClient() }
    single<NetworkDiagnosticsGateway> { PixivDiagnosticsClient() }

    single { AuthUseCases(get(), get(), get()) }
    single { PixivUseCases(get(), get(), get(), get()) }
    single { DownloadAndTaskUseCases(get(), get(), get(), get()) }
    single { SettingsUseCases(get(), get()) }
}
