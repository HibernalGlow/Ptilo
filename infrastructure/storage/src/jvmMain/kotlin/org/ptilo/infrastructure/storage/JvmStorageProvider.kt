package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.BookmarkStateRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.statistics.StatisticsRepository
import java.io.File

class JvmPtiloStorageProvider(
    directory: File? = null
) : PtiloStorageProvider {

    init {
        if (directory != null) {
            PtiloDatabase.initialize(directory)
        }
    }

    override val recommendationHistoryRepository = SqlRecommendationHistoryRepository(JdbcRecommendationHistoryStore())
    override val accountRepository: AccountRepository = SqliteAccountRepository()
    override val taskRepository: TaskRepository = SqliteTaskRepository()
    override val settingsRepository: SettingsRepository = SqliteSettingsRepository()
    override val feedMediaFilterRepository = StoredFeedMediaFilters(SqlitePreferences::read, SqlitePreferences::write)
    override val historyRepository: HistoryRepository = SqliteHistoryRepository()
    override val muteRepository: MuteRepository = SqliteMuteRepository()
    override val watchLaterRepository: WatchLaterRepository = SqliteWatchLaterRepository()
    override val bookmarkStateRepository: BookmarkStateRepository = SqliteBookmarkStateRepository()
    override val statisticsRepository: StatisticsRepository = SqliteStatisticsRepository()
}
