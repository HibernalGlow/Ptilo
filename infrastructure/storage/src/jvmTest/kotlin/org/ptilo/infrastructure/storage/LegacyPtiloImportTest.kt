package org.ptilo.infrastructure.storage

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.sql.DriverManager
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LegacyPtiloImportTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun `legacy data is imported once and remains read only`() {
        val dir = files.newFolder()
        val legacy = seed(dir)
        val original = legacy.readBytes()
        JvmPtiloStorageProvider(dir).use { provider ->
            assertEquals(7, provider.accountRepository.getActiveAccount()?.userId?.toInt())
            assertEquals(22L, provider.historyRepository.listRecent().single().workId)
            assertEquals(true, provider.bookmarkStateRepository.get(7, 22))
            assertEquals(1234L, provider.statisticsRepository.listEvents(7).single().fileBytes)
            assertEquals(5678L, provider.statisticsRepository.listEvents(7).single().durationMs)
            assertTrue(provider.accountRepository.removeAccount(7))
        }
        JvmPtiloStorageProvider(dir).use { reopened ->
            assertTrue(reopened.accountRepository.getAllAccounts().isEmpty())
            assertNotNull(reopened.historyRepository.listRecent().singleOrNull())
        }
        assertTrue(original.contentEquals(legacy.readBytes()))
    }

    @Test fun `failed import is rolled back and repair can retry`() {
        val dir = files.newFolder()
        val legacy = seed(dir)
        legacy.sql("ALTER TABLE bookmark_states RENAME COLUMN bookmarked TO broken")
        assertFails { JvmPtiloStorageProvider(dir) }
        legacy.sql("ALTER TABLE bookmark_states RENAME COLUMN broken TO bookmarked")
        JvmPtiloStorageProvider(dir).use {
            assertEquals(7L, it.accountRepository.getActiveAccount()?.userId)
            assertEquals(true, it.bookmarkStateRepository.get(7, 22))
        }
        assertFalse(legacy.length() == 0L)
    }

    private fun seed(dir: File): File {
        PtiloDatabase.initialize(dir)
        return dir.resolve("ptilo.db").also {
            it.sql("INSERT INTO accounts VALUES(7,'name','account','avatar','test-access','test-refresh',99,1,1,3)")
            it.sql("INSERT INTO browse_history VALUES(22,'art',7,'name','cover','illust',21,'{}')")
            it.sql("INSERT INTO bookmark_states VALUES(7,22,1,21)")
            it.sql("INSERT INTO app_preferences VALUES('ptilo_settings_v2','{}',21)")
            it.sql("INSERT INTO behavior_events VALUES('ev1',7,'WORK_VIEW',22,'illust',7,'name','[]','UNKNOWN','',1,'',1234,5678,0,0,'s1',21)")
        }
    }

    private fun File.sql(sql: String) = DriverManager.getConnection("jdbc:sqlite:$absolutePath").use { connection ->
        connection.createStatement().use { it.execute(sql) }
    }
}
