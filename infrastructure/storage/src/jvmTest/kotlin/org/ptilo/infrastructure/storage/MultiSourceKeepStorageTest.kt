package org.ptilo.infrastructure.storage

import androidx.room3.Room
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.RoomPtiloStorageProvider
import org.nsh07.pomodoro.data.ptilo.buildPtiloRoomDatabase
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.SourceIds

class MultiSourceKeepStorageTest {

    @Test
    fun keepsPixivAndBooruItemsWithBackwardCompatibility() {
        val db = buildPtiloRoomDatabase(Room.inMemoryDatabaseBuilder<PtiloRoomDatabase>())
        try {
            val provider = RoomPtiloStorageProvider(db)
            val pixivKey = MediaKey.pixiv(1001L)
            val booruKey = MediaKey(SourceIds.BOORU_SAFEBOORU_DONMAI, "9001")

            // Legacy Pixiv keep is visible through MultiSourceKeepRepository
            assertTrue(provider.keepRepository.addKeep(1001L, createdAt = 100L))
            assertTrue(provider.multiSourceKeepRepository.isKept(pixivKey))

            // Adding a Booru keep does not interfere with Pixiv keep table
            assertTrue(
                provider.multiSourceKeepRepository.addKeep(
                    key = booruKey,
                    title = "ptilopsis",
                    previewUrl = "https://example.test/9001.jpg",
                    createdAt = 200L
                )
            )
            assertTrue(provider.multiSourceKeepRepository.isKept(booruKey))
            assertEquals(1, provider.keepRepository.countKeeps())
            assertEquals(1, provider.multiSourceKeepRepository.countKeeps(SourceIds.BOORU_SAFEBOORU_DONMAI))
            assertEquals(2, provider.multiSourceKeepRepository.countKeeps(null))

            val all = provider.multiSourceKeepRepository.listKeeps(sourceId = null, limit = 10)
            assertEquals(listOf(booruKey, pixivKey), all.map { it.key })

            assertFalse(provider.multiSourceKeepRepository.toggleKeep(booruKey))
            assertFalse(provider.multiSourceKeepRepository.isKept(booruKey))
            assertEquals(1, provider.multiSourceKeepRepository.countKeeps(null))
        } finally {
            db.close()
        }
    }
}
