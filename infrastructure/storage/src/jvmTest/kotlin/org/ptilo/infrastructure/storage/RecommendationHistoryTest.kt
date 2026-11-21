package org.ptilo.infrastructure.storage

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.sql.DriverManager
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.*

class RecommendationHistoryTest {
    private val directory = Files.createTempDirectory("ptilo-recommendations").toFile()
    private lateinit var provider: JvmPtiloStorageProvider
    private lateinit var repository: RecommendationHistoryRepository
    private lateinit var pixiv: PixivUseCases
    private var fetch: (String?) -> PagedItems<PixivIllust> = { PagedItems(listOf(illust(1), illust(2)), "page-2") }

    @Before fun setup() {
        provider = JvmPtiloStorageProvider(directory)
        repository = provider.recommendationHistoryRepository
        activate(1)
        val gateway = Proxy.newProxyInstance(PixivGateway::class.java.classLoader, arrayOf(PixivGateway::class.java)) { _, method, args ->
            check(method.name == "getRecommendedIllusts") { "Unexpected API: ${method.name}" }
            fetch(args[1] as String?)
        } as PixivGateway
        pixiv = PixivUseCases(gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
            recommendationHistory = RecommendationHistoryUseCase(repository, provider.accountRepository, provider.settingsRepository))
    }

    @After fun cleanup() { directory.deleteRecursively() }

    @Test fun `first successful refresh creates one batch and second page appends in order`() = runBlocking {
        val first = pixiv.getHomeFeed(mode = "recommended")
        assertTrue(first.ok)
        val batchId = assertNotNull(first.data?.recommendationBatchId)
        assertEquals(1, repository.listBatches(1).size)
        assertEquals(listOf(1L, 2L), ids(batchId))
        fetch = { PagedItems(listOf(illust(2), illust(3)), null) }
        val second = pixiv.getHomeFeed(mode = "recommended", cursor = "page-2", recommendationBatchId = batchId)
        assertTrue(second.ok)
        assertEquals(batchId, second.data?.recommendationBatchId)
        val saved = repository.listItems(1, batchId)
        assertEquals(listOf(1L, 2L, 3L), saved.map { it.artworkId })
        assertEquals(listOf(0, 1, 2), saved.map { it.position })
        assertEquals(listOf(0, 0, 1), saved.map { it.pageIndex })
        assertEquals(RecommendationStatus.COMPLETE, repository.getBatch(1, batchId)?.status)
    }

    @Test fun `active refresh never overwrites an earlier batch`() = runBlocking {
        val old = refresh()
        fetch = { PagedItems(listOf(illust(9)), null) }
        val fresh = refresh()
        assertNotEquals(old, fresh)
        assertEquals(2, repository.listBatches(1).size)
        assertEquals(listOf(1L, 2L), ids(old))
        assertEquals(listOf(9L), ids(fresh))
    }

    @Test fun `duplicate items and replayed cursor never rewrite snapshots or regress metadata`() = runBlocking {
        fetch = { PagedItems(listOf(illust(1), illust(1), illust(2)), "page-2") }
        val id = refresh()
        repository.appendPage(1, id, "page-2", listOf(card(2).copy(title = "changed"), card(3)), "page-3", 200)
        val before = repository.getBatch(1, id)
        repository.appendPage(1, id, "page-2", listOf(card(4)), "wrong", 300)
        assertEquals(listOf(1L, 2L, 3L), ids(id))
        assertEquals("Title 2", repository.listItems(1, id)[1].snapshot.title)
        assertEquals(before, repository.getBatch(1, id))
    }

    @Test fun `failed refresh and failed next page preserve persisted data`() = runBlocking {
        val id = refresh()
        val before = repository.getBatch(1, id)
        fetch = { error("offline or expired cursor") }
        assertFalse(pixiv.getHomeFeed(mode = "recommended").ok)
        assertFalse(pixiv.getHomeFeed(mode = "recommended", cursor = "page-2", recommendationBatchId = id).ok)
        assertEquals(before, repository.getBatch(1, id))
        assertEquals(listOf(1L, 2L), ids(id))
        assertEquals(1, repository.listBatches(1).size)
    }

    @Test fun `restart restores cards without using network or a valid cursor`() = runBlocking {
        val id = refresh()
        repository.appendPage(1, id, "page-2", listOf(card(3)), "expired", 300)
        PtiloDatabase.initialize(directory)
        val restarted = JvmPtiloStorageProvider(directory).recommendationHistoryRepository
        assertEquals(listOf(1L, 2L, 3L), restarted.listItems(1, id).map { it.artworkId })
        assertEquals("expired", restarted.getBatch(1, id)?.nextCursor)
        assertEquals(card(1), restarted.listItems(1, id).first().snapshot)
    }

    @Test fun `accounts are isolated on list read append delete and clear`() = runBlocking {
        val a = refresh()
        activate(2)
        val b = refresh()
        assertEquals(listOf(a), repository.listBatches(1).map { it.id })
        assertEquals(listOf(b), repository.listBatches(2).map { it.id })
        assertNull(repository.getBatch(2, a))
        assertTrue(repository.listItems(2, a).isEmpty())
        assertNull(repository.appendPage(2, a, "page-2", listOf(card(3)), null, 500))
        repository.deleteBatch(2, a)
        repository.clear(2)
        assertNotNull(repository.getBatch(1, a))
        assertTrue(repository.listBatches(2).isEmpty())
    }

    @Test fun `switching accounts while fetching discards response instead of exposing it to another account`() = runBlocking {
        fetch = { activate(2); PagedItems(listOf(illust(8)), null) }
        assertFalse(pixiv.getHomeFeed(mode = "recommended").ok)
        assertTrue(repository.listBatches(1).isEmpty())
        assertTrue(repository.listBatches(2).isEmpty())
    }

    @Test fun `refresh during old pagination keeps the old result in its original batch`() = runBlocking {
        val old = refresh()
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        fetch = { cursor ->
            if (cursor != null) { started.countDown(); check(finish.await(10, TimeUnit.SECONDS)); PagedItems(listOf(illust(3)), null) }
            else PagedItems(listOf(illust(9)), "new-page-2")
        }
        val pending = async(Dispatchers.Default) { pixiv.getHomeFeed(mode = "recommended", cursor = "page-2", recommendationBatchId = old) }
        assertTrue(started.await(10, TimeUnit.SECONDS))
        val fresh = refresh()
        finish.countDown()
        assertTrue(pending.await().ok)
        assertEquals(listOf(1L, 2L, 3L), ids(old))
        assertEquals(listOf(9L), ids(fresh))
    }

    @Test fun `concurrent repeated page commits are idempotent across independent connections`() = runBlocking {
        val id = refresh()
        coroutineScope {
            List(8) { async(Dispatchers.Default) {
                SqlRecommendationHistoryRepository(JdbcRecommendationHistoryStore()).appendPage(1, id, "page-2", listOf(card(3), card(4)), null, 500)
            } }.awaitAll()
        }
        assertEquals(listOf(1L, 2L, 3L, 4L), ids(id))
        assertEquals(2, repository.getBatch(1, id)?.pageCount)
    }

    @Test fun `failed transaction rolls back every item and the batch cursor`() = runBlocking {
        val id = refresh()
        val failingStore = object : RecommendationHistoryStore {
            private val real = JdbcRecommendationHistoryStore()
            override suspend fun <T> read(block: suspend RecommendationHistoryConnection.() -> T) = real.read(block)
            override suspend fun <T> write(block: suspend RecommendationHistoryConnection.() -> T) = real.write {
                val original = this
                block(object : RecommendationHistoryConnection by original {
                    var inserted = false
                    override suspend fun execute(sql: String, vararg args: String?) {
                        original.execute(sql, *args)
                        if (sql.startsWith("INSERT INTO recommendation_items")) {
                            if (inserted) error("simulated process failure mid-page")
                            inserted = true
                        }
                    }
                })
            }
        }
        assertFails { SqlRecommendationHistoryRepository(failingStore).appendPage(1, id, "page-2", listOf(card(3), card(4)), null, 500) }
        assertEquals(listOf(1L, 2L), ids(id))
        assertEquals("page-2", repository.getBatch(1, id)?.nextCursor)
        assertEquals(1, repository.getBatch(1, id)?.pageCount)
    }

    @Test fun `deleting a batch during pagination never resurrects it`() = runBlocking {
        val id = refresh()
        repository.deleteBatch(1, id)
        assertNull(repository.appendPage(1, id, "page-2", listOf(card(3)), null, 500))
        assertTrue(repository.listBatches(1).isEmpty())
    }

    @Test fun `delete and retention do not affect browse history watch later bookmarks or preferences`() = runBlocking {
        provider.historyRepository.recordVisit(BrowseHistoryEntry(10, "visited", 9, "author", "url", "illust"))
        provider.watchLaterRepository.addWatchLater(WatchLaterEntry(20, "illust", "later", "author", "url"))
        provider.settingsRepository.save(PtiloSettings(
            history = BrowsingHistorySettings(
                recommendationHistoryMaxBatches = 20,
                recommendationHistoryMaxAgeDays = 7,
            ),
        ))
        // There is no local bookmarks table: bookmark state is remote; no gateway call is made by deletion.
        val id = refresh()
        repository.deleteBatch(1, id)
        refresh()
        repository.clear(1)
        assertEquals(10L, provider.historyRepository.listRecent().single().workId)
        assertEquals(20L, provider.watchLaterRepository.listWatchLater().single().workId)
        assertEquals(20, provider.settingsRepository.load().recommendationHistoryMaxBatches)
        assertEquals(7, provider.settingsRepository.load().recommendationHistoryMaxAgeDays)
    }

    @Test fun `retention and paginated queries preserve newest batches and original item positions`() = runBlocking {
        repeat(5) { index -> repository.createBatch(batch("b$index", createdAt = (index + 1) * 86_400_000L), listOf(card(index.toLong() + 1))) }
        repository.createBatch(batch("other", accountId = 2), listOf(card(8)))
        assertEquals(listOf("b3", "b2"), repository.listBatches(1, 2, 1).map { it.id })
        repository.prune(1, RecommendationRetention(3, 2), 5 * 86_400_000L)
        assertEquals(listOf("b4", "b3", "b2"), repository.listBatches(1).map { it.id })
        assertEquals(1, repository.listBatches(2).size)
        val id = refresh()
        assertEquals(listOf(2L), repository.listItems(1, id, 1, 1).map { it.artworkId })
    }

    @Test fun `desktop additive migration preserves all pre-existing rows and snapshots with unknown fields`() = runBlocking {
        val id = refresh()
        PtiloDatabase.getConnection().use { conn ->
            conn.createStatement().use { it.executeUpdate("UPDATE recommendation_items SET snapshot=json_set(snapshot, '$.futureField', 'kept')") }
        }
        PtiloDatabase.initialize(directory)
        assertEquals(listOf(1L, 2L), ids(id))
        assertEquals(1, provider.accountRepository.getAllAccounts().size)
        // Emulate the pre-history desktop schema without disturbing the other application tables.
        PtiloDatabase.getConnection().use { conn -> conn.createStatement().use { stmt ->
            listOf("recommendation_items", "recommendation_pages", "recommendation_batches", "recommendation_imports").forEach { stmt.execute("DROP TABLE $it") }
        } }
        PtiloDatabase.initialize(directory)
        assertEquals(1, provider.accountRepository.getAllAccounts().size)
        assertEquals(PtiloSettings(), provider.settingsRepository.load())
        refresh()
        assertEquals(1, repository.listBatches(1).size)
    }

    @Test fun `successful empty first page is a batch but a failed first request is not`() = runBlocking {
        fetch = { PagedItems(emptyList(), null) }
        val id = refresh()
        assertEquals(0, repository.getBatch(1, id)?.itemCount)
        assertEquals(RecommendationStatus.COMPLETE, repository.getBatch(1, id)?.status)
        fetch = { error("first page failed") }
        assertFalse(pixiv.getHomeFeed(mode = "recommended").ok)
        assertEquals(listOf(id), repository.listBatches(1).map { it.id })
    }

    @Test fun `looping server cursor stops paging without claiming full completion`() = runBlocking {
        val id = refresh()
        repository.appendPage(1, id, "page-2", listOf(card(3)), "page-2", currentTimeMillis())
        assertNull(repository.getBatch(1, id)?.nextCursor)
        assertEquals(RecommendationStatus.PARTIAL, repository.getBatch(1, id)?.status)
        assertEquals(listOf(1L, 2L, 3L), ids(id))
    }

    @Test fun `persistence failure is reported separately from a successful recommendation request`() = runBlocking {
        val failingRepository = object : RecommendationHistoryRepository by repository {
            override suspend fun createBatch(batch: RecommendationBatch, items: List<IllustSummaryDto>, importKey: String?): RecommendationBatch? {
                error("disk full")
            }
        }
        val useCases = PixivUseCases(pixiv.pixivGateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
            recommendationHistory = RecommendationHistoryUseCase(failingRepository, provider.accountRepository, provider.settingsRepository))
        val response = useCases.getHomeFeed(mode = "recommended")
        assertTrue(response.ok)
        assertEquals(listOf(1L, 2L), response.data?.items?.map { it.id })
        assertTrue(response.data?.persistenceWarning?.contains("disk full") == true)
        assertTrue(repository.listBatches(1).isEmpty())
    }

    @Test fun `failed refresh persistence cannot associate new pages with the preceding batch`() = runBlocking {
        val old = refresh()
        val failingRepository = object : RecommendationHistoryRepository by repository {
            override suspend fun createBatch(batch: RecommendationBatch, items: List<IllustSummaryDto>, importKey: String?): RecommendationBatch? {
                error("disk full")
            }
        }
        val useCases = PixivUseCases(pixiv.pixivGateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
            recommendationHistory = RecommendationHistoryUseCase(failingRepository, provider.accountRepository, provider.settingsRepository))
        fetch = { PagedItems(listOf(illust(9)), "page-2") }
        val refreshed = useCases.getHomeFeed(mode = "recommended", recommendationBatchId = old)
        assertTrue(refreshed.ok)
        assertNull(refreshed.data?.recommendationBatchId)
        assertNotNull(refreshed.data?.persistenceWarning)
        val next = useCases.getHomeFeed(mode = "recommended", cursor = "page-2", recommendationBatchId = refreshed.data?.recommendationBatchId)
        assertTrue(next.ok)
        assertNotNull(next.data?.persistenceWarning)
        assertEquals(listOf(1L, 2L), ids(old))
        assertEquals(listOf(old), repository.listBatches(1).map { it.id })
    }

    private suspend fun refresh() = assertNotNull(pixiv.getHomeFeed(mode = "recommended").data?.recommendationBatchId)
    private suspend fun ids(batchId: String) = repository.listItems(1, batchId).map { it.artworkId }
    private fun activate(id: Long) = provider.accountRepository.saveAndActivate(AccountSession(id, "User $id", "u$id", "", "token", "refresh", Long.MAX_VALUE))
    private fun illust(id: Long) = PixivIllust(id = id, title = "Title $id", user = PixivUser(9, "Author"), previewUrl = "https://i.pximg.net/$id.jpg")
    private fun card(id: Long) = IllustSummaryDto(id, "Title $id", 9, "Author", 0, 0, 1, 0, 0, false, false, false, emptyList(), "https://i.pximg.net/$id.jpg")
    private fun batch(id: String, accountId: Long = 1, createdAt: Long = currentTimeMillis()) = RecommendationBatch(
        id, accountId, "illust", createdAt, createdAt, createdAt, RecommendationStatus.PARTIAL, "page-2")
}
