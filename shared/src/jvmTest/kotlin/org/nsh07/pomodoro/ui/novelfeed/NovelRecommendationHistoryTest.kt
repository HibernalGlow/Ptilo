package org.nsh07.pomodoro.ui.novelfeed

import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.clearBatchesByType
import org.ptilo.core.application.listBatchesByType
import org.ptilo.core.application.loadNovelRecommendations
import org.ptilo.core.application.toNovelSummaryFromSnapshot
import org.ptilo.core.application.toRecommendationSnapshot
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.NovelRecommendations
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NovelRecommendationHistoryTest {
    private val directory = Files.createTempDirectory("ptilo-novel-history").toFile()
    private val provider = JvmPtiloStorageProvider(directory)
    private val repository = provider.recommendationHistoryRepository
    private val history = RecommendationHistoryUseCase(repository, provider.accountRepository, provider.settingsRepository)
    private var calls = 0
    private var fetch: (String?) -> NovelRecommendations = {
        NovelRecommendations(PagedItems(listOf(novel(1), novel(2)), "next"), listOf(novel(99)))
    }
    private val gateway = Proxy.newProxyInstance(
        PixivGateway::class.java.classLoader, arrayOf(PixivGateway::class.java)
    ) { _, method, args ->
        check(method.name == "getNovelRecommendations") { "Unexpected API: ${method.name}" }
        calls++
        fetch(args[1] as String?)
    } as PixivGateway
    private val pixiv = PixivUseCases(
        gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
        recommendationHistory = history
    )

    @BeforeTest fun setup() { activate(1) }
    @AfterTest fun cleanup() { directory.deleteRecursively() }

    @Test fun `novel pages persist snapshots in order without ranking previews and refresh creates a new batch`() = runBlocking {
        val first = pixiv.loadNovelRecommendations()
        val id = assertNotNull(first.page.recommendationBatchId)
        assertEquals(listOf(99L), first.rankingPreview.map { it.id })
        assertEquals(listOf(1L, 2L), repository.listItems(1, id).map { it.artworkId })
        fetch = { cursor ->
            assertEquals("next", cursor)
            NovelRecommendations(PagedItems(listOf(novel(2), novel(3)), null))
        }
        val second = pixiv.loadNovelRecommendations("next", id)
        assertEquals(id, second.page.recommendationBatchId)
        assertEquals(listOf(1L, 2L, 3L), repository.listItems(1, id).map { it.artworkId })
        assertEquals(RecommendationStatus.COMPLETE, repository.getBatch(1, id)?.status)
        val restored = repository.listItems(1, id).first().snapshot.toNovelSummaryFromSnapshot()
        assertEquals(1234, restored.textLength)
        assertEquals("Series", restored.seriesTitle)
        assertEquals("cover-1", restored.coverUrl)
        assertEquals("Author", restored.authorName)
        fetch = { NovelRecommendations(PagedItems(listOf(novel(4)), null)) }
        assertNotEquals(id, pixiv.loadNovelRecommendations().page.recommendationBatchId)
        assertEquals(2, history.listBatchesByType(1, "novel").size)
    }

    @Test fun `empty final remote page completes the saved batch without erasing its novels`() = runBlocking {
        val id = assertNotNull(pixiv.loadNovelRecommendations().page.recommendationBatchId)
        fetch = { NovelRecommendations(PagedItems(emptyList(), null)) }
        assertEquals(id, pixiv.loadNovelRecommendations("next", id).page.recommendationBatchId)
        assertEquals(RecommendationStatus.COMPLETE, repository.getBatch(1, id)?.status)
        assertNull(repository.getBatch(1, id)?.nextCursor)
        assertEquals(listOf(1L, 2L), repository.listItems(1, id).map { it.artworkId })
    }

    @Test fun `novel filtering happens before pagination and locating and clearing only affect that account and type`() = runBlocking {
        repeat(35) { saveBatch("novel-$it", type = "novel", createdAt = it.toLong()) }
        repeat(110) { saveBatch("illust-$it", type = "illust", createdAt = 1000L + it) }
        saveBatch("other-account", type = "novel", account = 2)
        val first = history.listBatchesByType(1, "novel")
        val second = history.listBatchesByType(1, "novel", offset = first.size)
        assertEquals((34 downTo 5).map { "novel-$it" }, first.map { it.id })
        assertEquals((4 downTo 0).map { "novel-$it" }, second.map { it.id })
        assertEquals(listOf("novel-3"), history.listBatchesByType(
            1, "novel", lookup = RecommendationBatchLookup.CreatedBetween(3, 4)
        ).map { it.id })
        assertTrue(history.listBatchesByType(1, "novel", lookup = RecommendationBatchLookup.IdPrefix("illust-")).isEmpty())
        history.clearBatchesByType(1, "novel")
        assertTrue(history.listBatchesByType(1, "novel").isEmpty())
        assertEquals(30, history.listBatchesByType(1, "illust").size)
        assertNotNull(repository.getBatch(1, "illust-0"))
        assertNotNull(repository.getBatch(2, "other-account"))
        Unit
    }

    @Test fun `cold restore reads every local chunk before continuing the original remote cursor`() = runBlocking {
        saveBatch("saved", count = 190, next = "saved-next")
        val store = NovelFeedStore(this, pixiv, 1)
        val feed = store.feedFor(NovelFeedSource.Recommended)
        feed.load(NovelFeedSource.Recommended)
        idle(feed)
        assertEquals(60, feed.snapshot.items.size)
        repeat(3) { feed.loadMore(); idle(feed) }
        assertEquals((1L..190L).toList(), feed.snapshot.items.map { it.novel.id })
        assertEquals(0, calls)
        assertEquals("saved-next", feed.snapshot.nextCursor)
        fetch = { cursor ->
            assertEquals("saved-next", cursor)
            NovelRecommendations(PagedItems(listOf(novel(191)), null))
        }
        feed.loadMore(); idle(feed)
        assertEquals((1L..191L).toList(), feed.snapshot.items.map { it.novel.id })
        assertEquals(191, repository.getBatch(1, "saved")?.itemCount)
        assertEquals(1, calls)
        assertNull(feed.snapshot.nextCursor)
    }

    @Test fun `failed refresh retries remotely instead of silently restoring an older batch`() = runBlocking {
        saveBatch("saved")
        val store = NovelFeedStore(this, pixiv, 1)
        val feed = store.feedFor(NovelFeedSource.Recommended)
        feed.load(NovelFeedSource.Recommended); idle(feed)
        fetch = { error("offline") }
        store.refreshRecommended(); idle(feed)
        assertEquals("offline", feed.snapshot.error)
        fetch = { NovelRecommendations(PagedItems(listOf(novel(9)), null)) }
        feed.retry(); idle(feed)
        assertEquals(listOf(9L), feed.snapshot.items.map { it.novel.id })
        assertEquals(2, calls)
        assertEquals(2, history.listBatchesByType(1, "novel").size)
        feed.loadIfNeeded(NovelFeedSource.Recommended); idle(feed)
        assertEquals(2, calls)
    }

    @Test fun `a store belonging to a previous account cannot restore the next accounts novels`() = runBlocking {
        val store = NovelFeedStore(this, pixiv, 1)
        saveBatch("private", account = 2)
        activate(2)
        val feed = store.feedFor(NovelFeedSource.Recommended)
        feed.load(NovelFeedSource.Recommended); idle(feed)
        assertTrue(feed.snapshot.items.isEmpty())
        assertFalse(feed.snapshot.loaded)
        assertEquals(0, calls)
    }

    @Test fun `history write failure keeps novels visible and exposes a persistence warning`() = runBlocking {
        val failingRepository = object : RecommendationHistoryRepository by repository {
            override suspend fun createBatch(
                batch: RecommendationBatch, items: List<IllustSummaryDto>, importKey: String?
            ): RecommendationBatch? = error("disk full")
        }
        val failingPixiv = PixivUseCases(
            gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
            recommendationHistory = RecommendationHistoryUseCase(
                failingRepository, provider.accountRepository, provider.settingsRepository
            )
        )
        val feed = NovelFeedStore(this, failingPixiv, 1).feedFor(NovelFeedSource.Recommended)
        feed.load(NovelFeedSource.Recommended); idle(feed)
        assertEquals(listOf(1L, 2L), feed.snapshot.items.map { it.novel.id })
        assertEquals("小说推荐历史保存失败：disk full", feed.snapshot.persistenceWarning)
        assertNull(feed.snapshot.error)
        assertTrue(repository.listBatches(1).isEmpty())
    }

    private suspend fun saveBatch(
        id: String,
        type: String = "novel",
        account: Long = 1,
        createdAt: Long = currentTimeMillis(),
        count: Int = 1,
        next: String? = null
    ) {
        repository.createBatch(
            RecommendationBatch(id, account, type, createdAt, createdAt, createdAt,
                if (next == null) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL, next),
            (1L..count.toLong()).map { NovelSummaryDto(it, "Novel $it", 7, "Author", 100, 0, false, tags = emptyList()).toRecommendationSnapshot() }
        )
    }

    private fun novel(id: Long) = PixivNovel(
        id = id, title = "Novel $id", user = PixivUser(id = 7, name = "Author"),
        textLength = 1234, seriesId = 5, seriesTitle = "Series", coverUrl = "cover-$id"
    )

    private fun activate(id: Long) {
        provider.accountRepository.saveAndActivate(
            AccountSession(id, "User $id", "u$id", "", "token", "refresh", Long.MAX_VALUE)
        )
    }

    private suspend fun idle(feed: CursorFeedState<NovelFeedSource, NovelFeedEntry>) {
        withTimeout(10_000) { while (feed.snapshot.loading) yield() }
    }
}
