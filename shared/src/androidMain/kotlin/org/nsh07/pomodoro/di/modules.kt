/*
 * Copyright (c) 2026 Nishant Mishra
 *
 * This file is part of Tomato - a minimalist pomodoro timer for Android.
 *
 * Tomato is free software: you can redistribute it and/or modify it under the terms of the GNU
 * General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Tomato is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General
 * Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with Tomato.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package org.nsh07.pomodoro.di

import android.content.Context
import androidx.room3.Room
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.plugin.module.dsl.create
import org.koin.plugin.module.dsl.single
import org.koin.plugin.module.dsl.viewModel
import org.nsh07.pomodoro.BuildKonfig
import org.nsh07.pomodoro.data.AndroidBackupRestoreManager
import org.nsh07.pomodoro.data.AppDatabase
import org.nsh07.pomodoro.data.AppTopicRepository
import org.nsh07.pomodoro.data.BackupRestoreManager
import org.nsh07.pomodoro.data.MIGRATION_2_3
import org.nsh07.pomodoro.data.SeedDefaultTopicCallback
import org.nsh07.pomodoro.data.TopicRepository
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.RoomPtiloStorageProvider
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.viewModel.BackupRestoreViewModel
import org.nsh07.pomodoro.ui.settingsScreen.viewModel.SettingsViewModel
import org.nsh07.pomodoro.ui.statsScreen.viewModel.StatsViewModel
import org.nsh07.pomodoro.ui.timerScreen.viewModel.TimerViewModel
import org.ptilo.core.domain.AndroidPlatformPaths
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.PixivGateway
import org.ptilo.infrastructure.network.OkHttpPixivAuthGateway
import org.ptilo.infrastructure.network.PixivAppApiClient
import org.ptilo.infrastructure.network.PixivDiagnosticsClient
import org.ptilo.infrastructure.network.PixivDownloadClient
import org.ptilo.infrastructure.storage.PtiloStorageProvider

val dbModule = module {
    single<AppDatabase> { create(::createDatabase) }
    single { get<AppDatabase>().preferenceDao() }
    single { get<AppDatabase>().statDao() }
    single { get<AppDatabase>().topicDao() }
    single { get<AppDatabase>().systemDao() }

    // 复用 Tomato Room 3 KMP，独立 Ptilo 数据库边界
    single<PtiloRoomDatabase> { create(::createPtiloDatabase) }
    single<PtiloStorageProvider> { RoomPtiloStorageProvider(get()) }
}

val viewModels = module {
    viewModel<BackupRestoreViewModel>()
    viewModel<TimerViewModel>()
    viewModel<SettingsViewModel>()
    viewModel<StatsViewModel>()
}

val androidModule = module {
    single<AndroidBackupRestoreManager>() bind BackupRestoreManager::class
    single<AppTopicRepository>() bind TopicRepository::class

    // Ptilo 双通道网络（API + 图片 CDN）直接复用 Shaft 上游实现
    single<AuthGateway> { OkHttpPixivAuthGateway() }
    single<PixivGateway> { PixivAppApiClient(get(), get()) }
    single<DownloadGateway> { PixivDownloadClient() }
    single<NetworkDiagnosticsGateway> { PixivDiagnosticsClient() }
    single<org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource> {
        org.nsh07.pomodoro.ui.FileShaftRecommendationCacheSource(java.io.File(get<Context>().noBackupFilesDir, "feed_cache"))
    }
    includes(ptiloSharedCoreModule(platformName = "android"))
}

private fun createPtiloDatabase(context: Context): PtiloRoomDatabase {
    AndroidPlatformPaths.appFilesDir = context.applicationContext.filesDir.absolutePath
    return Room
        .databaseBuilder(
            context.applicationContext,
            PtiloRoomDatabase::class.java,
            "ptilo_room.db"
        )
        .addMigrations(
            org.nsh07.pomodoro.data.ptilo.PTILO_MIGRATION_1_2,
            org.nsh07.pomodoro.data.ptilo.PTILO_MIGRATION_2_3,
            org.nsh07.pomodoro.data.ptilo.PTILO_MIGRATION_3_4,
            org.nsh07.pomodoro.data.ptilo.PTILO_MIGRATION_4_5
        )
        .build()
}

private fun createDatabase(context: Context): AppDatabase {
    return Room
        .databaseBuilder(
            context,
            AppDatabase::class.java,
            BuildKonfig.DATABASE_NAME
        )
        .addMigrations(MIGRATION_2_3)
        .addCallback(SeedDefaultTopicCallback)
        .build()
}
