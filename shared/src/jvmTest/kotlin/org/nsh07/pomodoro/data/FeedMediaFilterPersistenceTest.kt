package org.nsh07.pomodoro.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.RoomPtiloStorageProvider
import org.ptilo.core.domain.FeedMediaFilter.NOVELS
import org.ptilo.core.domain.FeedMediaFilter.PICTURES
import org.ptilo.core.domain.FeedMediaSurface.FOLLOWING
import org.ptilo.core.domain.FeedMediaSurface.RECOMMENDATIONS
import org.ptilo.core.domain.FeedMediaFilterRepository
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedMediaFilterPersistenceTest {
    @Test
    fun restoresFiltersAfterReopeningDatabase() {
        val directory = Files.createTempDirectory("ptilo-feed-media-prefs").toFile()
        try {
            val path = directory.resolve("ptilo.db").absolutePath
            fun withRepository(block: (FeedMediaFilterRepository) -> Unit) {
                val database = Room.databaseBuilder<PtiloRoomDatabase>(name = path)
                    .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
                try {
                    block(RoomPtiloStorageProvider(database).feedMediaFilterRepository)
                } finally {
                    database.close()
                }
            }

            withRepository { repository ->
                repository.save(FOLLOWING, NOVELS)
                repository.save(RECOMMENDATIONS, PICTURES)
            }
            withRepository { repository ->
                assertEquals(NOVELS, repository.load(FOLLOWING))
                assertEquals(PICTURES, repository.load(RECOMMENDATIONS))
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}
