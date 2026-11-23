package org.nsh07.pomodoro.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.nsh07.pomodoro.data.ptilo.buildPtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.PtiloRoomDatabase
import org.nsh07.pomodoro.data.ptilo.RoomPtiloStorageProvider
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*
import java.nio.file.Files
import kotlin.test.*

class RecommendationRoomTest {
    private val directory = Files.createTempDirectory("ptilo-room-recommendations").toFile()
    private val path get() = directory.resolve("ptilo.db").absolutePath
    private var database: PtiloRoomDatabase? = null

    @AfterTest fun cleanup() { database?.close(); directory.deleteRecursively() }

    private fun open(): RoomPtiloStorageProvider {
        database = buildPtiloRoomDatabase(
            Room.databaseBuilder<PtiloRoomDatabase>(name = path)
                .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO)
        )
        return RoomPtiloStorageProvider(database!!)
    }

    @Test fun `cloud recommendation history keeps order and durable account scoped deletions`() = runBlocking {
        val repository = open().recommendationHistoryRepository
        val sync = repository as RecommendationSyncRepository
        val now = currentTimeMillis()
        val cloud = RecommendationSyncArchive(listOf(SyncedRecommendationBatch("cloud", "illust", now, now, listOf(9, 3, 6))))
        assertEquals(cloud, sync.mergeRecommendationArchive(42, cloud, now))
        assertNull(repository.getBatch(42, "cloud")?.nextCursor)
        assertEquals(listOf(9L, 3L, 6L), repository.listItems(42, "cloud").map { it.artworkId })
        assertTrue(repository.listItems(42, "cloud").all { it.snapshot.previewUrl.isEmpty() })
        assertTrue(repository.listItems(43, "cloud").isEmpty())
        repository.deleteBatch(42, "cloud")
        database!!.close()
        val reopened = open().recommendationHistoryRepository
        val result = (reopened as RecommendationSyncRepository).mergeRecommendationArchive(42, cloud, now)
        assertEquals(setOf("cloud"), result.deleted)
        assertTrue(result.batches.isEmpty())
        assertTrue(reopened.listItems(42, "cloud").isEmpty())
    }

    @Test fun `cloud retention does not remove older local snapshots or export local cursor`() = runBlocking {
        val repository = open().recommendationHistoryRepository
        val sync = repository as RecommendationSyncRepository
        val now = currentTimeMillis()
        val old = now - 31L * 86_400_000
        repository.createBatch(RecommendationBatch("old", 42, "illust", old, old, old, RecommendationStatus.COMPLETE, null), listOf(card(2)))
        repository.createBatch(RecommendationBatch("new", 42, "illust", now, now, now, RecommendationStatus.PARTIAL, "private-cursor"), listOf(card(7), card(1)))
        val exported = sync.mergeRecommendationArchive(42, RecommendationSyncArchive(), now)
        assertEquals(listOf(SyncedRecommendationBatch("new", "illust", now, now, listOf(7, 1))), exported.batches)
        assertNotNull(repository.getBatch(42, "old"))
        assertEquals("private-cursor", repository.getBatch(42, "new")?.nextCursor)
    }

    @Test fun `Room uses common transactional repository for append replay account isolation and reopen`() = runBlocking {
        var provider = open()
        var repo = provider.recommendationHistoryRepository
        val batch = RecommendationBatch("batch", 1, "illust", 100, 100, 100, RecommendationStatus.PARTIAL, "page-2")
        repo.createBatch(batch, listOf(card(8), card(5), card(8)))
        repo.appendPage(1, "batch", "page-2", listOf(card(5), card(3)), null, 200)
        repo.appendPage(1, "batch", "page-2", listOf(card(99)), "wrong", 300)
        assertEquals(listOf(8L, 5L, 3L), repo.listItems(1, "batch").map { it.artworkId })
        assertEquals(RecommendationStatus.COMPLETE, repo.getBatch(1, "batch")?.status)
        assertEquals(2, repo.getBatch(1, "batch")?.pageCount)
        assertTrue(repo.listItems(2, "batch").isEmpty())
        repo.clear(2)
        database!!.close()
        provider = open()
        repo = provider.recommendationHistoryRepository
        assertEquals(listOf(8L, 5L, 3L), repo.listItems(1, "batch").map { it.artworkId })
        assertEquals(listOf(0, 1, 2), repo.listItems(1, "batch").map { it.position })
        repo.clear(1)
        assertTrue(repo.listBatches(1).isEmpty())
        // A foreign-key/child-row leak would prevent reusing this id and position.
        repo.createBatch(batch, listOf(card(1)))
        assertEquals(listOf(1L), repo.listItems(1, "batch").map { it.artworkId })
    }

    @Test fun `migration from actual v1 table shapes preserves every existing application table`() = runBlocking {
        val driver = BundledSQLiteDriver()
        driver.open(path).use { connection ->
            V1_SCHEMA.forEach { connection.execSQL(it) }
            connection.execSQL("INSERT INTO ptilo_accounts VALUES(42,'name','account','avatar','access','refresh',900,1,1,123)")
            connection.execSQL("INSERT INTO ptilo_browse_history VALUES(9,'visited',7,'author','cover','illust',99)")
            connection.execSQL("INSERT INTO ptilo_watch_later VALUES(8,'illust','later','author','cover',99)")
            connection.execSQL("INSERT INTO ptilo_preferences VALUES('ptilo_settings_v2','{}',99)")
            connection.execSQL("INSERT INTO ptilo_muted_tags VALUES('tag',99)")
            connection.execSQL("INSERT INTO ptilo_muted_users VALUES(7,'muted',99)")
            connection.execSQL("INSERT INTO ptilo_muted_works VALUES(6,'illust','muted work',99)")
            connection.execSQL("INSERT INTO ptilo_download_tasks VALUES('task',5,'download','author','illust','url','dest','jpg',0,100,'QUEUED',NULL,99,NULL)")
            connection.execSQL("PRAGMA user_version=1")
        }
        val provider = open()
        // Opening/reading Room executes migration and its generated full-schema validation.
        assertEquals(42L, provider.accountRepository.getActiveAccount()?.userId)
        assertEquals("visited", provider.historyRepository.listRecent().single().title)
        assertEquals("later", provider.watchLaterRepository.listWatchLater().single().title)
        assertTrue(provider.muteRepository.isTagMuted("tag"))
        assertTrue(provider.muteRepository.isUserMuted(7))
        assertTrue(provider.muteRepository.isWorkMuted(6, "illust"))
        assertEquals("download", provider.taskRepository.getTask("task")?.title)
        assertEquals(PtiloSettings(), provider.settingsRepository.load())
        val repo = provider.recommendationHistoryRepository
        repo.createBatch(RecommendationBatch("migrated", 42, "illust", 100, 100, 100, RecommendationStatus.PARTIAL, "expired"), listOf(card(7)))
        database!!.close()
        val restarted = open()
        assertEquals("expired", restarted.recommendationHistoryRepository.getBatch(42, "migrated")?.nextCursor)
        assertEquals("Title 7", restarted.recommendationHistoryRepository.listItems(42, "migrated").single().snapshot.title)
        restarted.recommendationHistoryRepository.clear(42)
        assertEquals(1, restarted.historyRepository.listRecent().size)
        assertEquals(1, restarted.watchLaterRepository.listWatchLater().size)
    }

    @Test fun `browse history distinguishes novels and illustrations with the same id`() {
        val history = open().historyRepository
        history.recordVisit(BrowseHistoryEntry(9, "Illustration", 7, "Artist", "", "illust"))
        history.recordVisit(BrowseHistoryEntry(9, "Novel", 7, "Author", "", "novel"))
        database!!.close()
        assertEquals(
            mapOf("illust" to "Illustration", "novel" to "Novel"),
            open().historyRepository.listRecent().associate { it.workType to it.title }
        )
    }

    @Test fun `Room import deduplication survives history cleanup and database reopen`() = runBlocking {
        val repo = open().recommendationHistoryRepository
        val batch = RecommendationBatch("import", 42, "manga", 100, 100, null, RecommendationStatus.COMPLETE, null, source = "shaft-first-page")
        assertNotNull(repo.createBatch(batch, listOf(card(1)), "legacy-key"))
        repo.clear(42)
        database!!.close()
        assertNull(open().recommendationHistoryRepository.createBatch(batch, listOf(card(1)), "legacy-key"))
    }

    @Test fun `Room locates persisted batches by ID and time with account isolation and paging`() = runBlocking {
        var repo = open().recommendationHistoryRepository
        repeat(4) { index ->
            repo.createBatch(RecommendationBatch("a1b2-$index", 42, "illust", 100 + index.toLong(), 100, 100, RecommendationStatus.COMPLETE, null), listOf(card(index.toLong())))
        }
        repo.createBatch(RecommendationBatch("a1b2-foreign", 43, "illust", 101, 101, 101, RecommendationStatus.COMPLETE, null), emptyList())
        assertEquals(listOf("a1b2-3", "a1b2-2"), repo.searchBatches(42, RecommendationBatchLookup.IdPrefix("A1B2"), 2).map { it.id })
        assertEquals(listOf("a1b2-1", "a1b2-0"), repo.searchBatches(42, RecommendationBatchLookup.IdPrefix("a1b2"), 2, 2).map { it.id })
        assertEquals(listOf("a1b2-2", "a1b2-1"), repo.searchBatches(42, RecommendationBatchLookup.CreatedBetween(101, 103)).map { it.id })
        assertTrue(repo.searchBatches(43, RecommendationBatchLookup.IdPrefix("a1b2-0")).isEmpty())
        database!!.close()
        repo = open().recommendationHistoryRepository
        assertEquals(listOf("a1b2-0"), repo.searchBatches(42, RecommendationBatchLookup.CreatedBetween(100, 101)).map { it.id })
    }

    @Test fun `bookmark state survives reopen and stays isolated per account`() = runBlocking {
        var repository = open().bookmarkStateRepository
        repository.set(42, 1001, true)
        repository.set(42, 1002, false)
        repository.set(43, 1001, false)
        assertEquals(true, repository.get(42, 1001))
        assertEquals(false, repository.get(42, 1002))
        assertEquals(false, repository.get(43, 1001))
        assertNull(repository.get(42, 9999))
        assertEquals(mapOf(1001L to true, 1002L to false), repository.list(42))

        database!!.close()
        repository = open().bookmarkStateRepository
        assertEquals(true, repository.get(42, 1001))
        assertTrue(repository.remove(42, 1001))
        assertNull(repository.get(42, 1001))
        assertEquals(mapOf(1002L to false), repository.list(42))
        repository.clearAccount(42)
        assertTrue(repository.list(42).isEmpty())
        assertEquals(false, repository.get(43, 1001))
    }

    @Test fun `preview pages survive local history and watch later reloads`() = runBlocking {
        val pages = IllustPreviewPages(3, listOf("p0", "p1", "p2"))
        val provider = open()
        provider.historyRepository.recordVisit(BrowseHistoryEntry(1, "Title", 2, "Artist", "cover", "illust", previewPages = pages))
        provider.watchLaterRepository.addWatchLater(WatchLaterEntry(1, coverUrl = "cover", previewPages = pages))
        database!!.close()

        val reopened = open()
        assertEquals(pages, reopened.historyRepository.listRecent().single().previewPages)
        assertEquals(pages, reopened.watchLaterRepository.listWatchLater().single().previewPages)
    }

    private fun card(id: Long) = IllustSummaryDto(id, "Title $id", 7, "Author", 800, 600, 1, 0, 0, false, false, false, emptyList(), "url")

    companion object {
        // Physical Room v1 schema audited from the original PtiloRoomDatabase entities, not a destructive migration.
        private val V1_SCHEMA = listOf(
            "CREATE TABLE ptilo_accounts(userId INTEGER NOT NULL PRIMARY KEY,userName TEXT NOT NULL,userAccount TEXT NOT NULL,avatarUrl TEXT NOT NULL,accessToken TEXT NOT NULL,refreshToken TEXT NOT NULL,expiresAt INTEGER NOT NULL,isPremium INTEGER NOT NULL,isActive INTEGER NOT NULL,updatedAt INTEGER NOT NULL)",
            "CREATE TABLE ptilo_download_tasks(taskId TEXT NOT NULL PRIMARY KEY,workId INTEGER NOT NULL,title TEXT NOT NULL,authorName TEXT NOT NULL,workType TEXT NOT NULL,sourceUrl TEXT NOT NULL,destFilePath TEXT NOT NULL,format TEXT NOT NULL,downloadedBytes INTEGER NOT NULL,totalBytes INTEGER NOT NULL,state TEXT NOT NULL,errorMessage TEXT,createdAt INTEGER NOT NULL,completedAt INTEGER)",
            "CREATE TABLE ptilo_preferences(prefKey TEXT NOT NULL PRIMARY KEY,prefValue TEXT NOT NULL,updatedAt INTEGER NOT NULL)",
            "CREATE TABLE ptilo_browse_history(workId INTEGER NOT NULL PRIMARY KEY,title TEXT NOT NULL,authorId INTEGER NOT NULL,authorName TEXT NOT NULL,coverUrl TEXT NOT NULL,workType TEXT NOT NULL,visitedAt INTEGER NOT NULL)",
            "CREATE TABLE ptilo_muted_tags(tagName TEXT NOT NULL PRIMARY KEY,createdAt INTEGER NOT NULL)",
            "CREATE TABLE ptilo_muted_users(userId INTEGER NOT NULL PRIMARY KEY,userName TEXT NOT NULL,createdAt INTEGER NOT NULL)",
            "CREATE TABLE ptilo_muted_works(workId INTEGER NOT NULL,workType TEXT NOT NULL,title TEXT NOT NULL,createdAt INTEGER NOT NULL,PRIMARY KEY(workId,workType))",
            "CREATE TABLE ptilo_watch_later(workId INTEGER NOT NULL,workType TEXT NOT NULL,title TEXT NOT NULL,authorName TEXT NOT NULL,coverUrl TEXT NOT NULL,addedAt INTEGER NOT NULL,PRIMARY KEY(workId,workType))"
        )
    }
}
