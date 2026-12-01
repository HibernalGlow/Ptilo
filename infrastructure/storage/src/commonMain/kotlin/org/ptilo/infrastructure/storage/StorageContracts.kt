package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.BookmarkStateRepository
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.KeepRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.statistics.StatisticsRepository

/**
 * 统一的跨平台存储工厂契约（Android 与 JVM 都使用 Room + BundledSQLiteDriver + WAL）。
 */
interface PtiloStorageProvider {
    val accountRepository: AccountRepository
    val taskRepository: TaskRepository
    val settingsRepository: SettingsRepository
    val feedMediaFilterRepository: FeedMediaFilterRepository
    val historyRepository: HistoryRepository
    val muteRepository: MuteRepository
    val watchLaterRepository: WatchLaterRepository
    val keepRepository: KeepRepository
    val multiSourceKeepRepository: org.ptilo.core.domain.source.MultiSourceKeepRepository
    val booruDownloadTaskRepository: org.ptilo.core.domain.source.BooruDownloadTaskRepository
    val bookmarkStateRepository: BookmarkStateRepository
    val recommendationHistoryRepository: org.ptilo.core.domain.RecommendationHistoryRepository
    val presetCollectionRepository: org.ptilo.core.domain.PresetCollectionRepository
    val localCollectionPoolRepository: org.ptilo.core.domain.source.LocalCollectionPoolRepository
    val statisticsRepository: StatisticsRepository
    val feedProgressRepository: org.ptilo.core.domain.FeedProgressRepository
    val bookmarkMirrorRepository: org.ptilo.core.domain.mirror.BookmarkMirrorRepository
}
