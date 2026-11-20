package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.WatchLaterRepository

/**
 * 统一的跨平台存储工厂契约（Android 使用原生 SQLiteOpenHelper WAL，JVM 使用 sqlite-jdbc WAL）。
 */
interface PtiloStorageProvider {
    val accountRepository: AccountRepository
    val taskRepository: TaskRepository
    val settingsRepository: SettingsRepository
    val historyRepository: HistoryRepository
    val muteRepository: MuteRepository
    val watchLaterRepository: WatchLaterRepository
    val recommendationHistoryRepository: org.ptilo.core.domain.RecommendationHistoryRepository
}
