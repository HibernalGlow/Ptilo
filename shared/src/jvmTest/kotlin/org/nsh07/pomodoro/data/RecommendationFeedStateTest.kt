package org.nsh07.pomodoro.data

import kotlinx.coroutines.*
import org.nsh07.pomodoro.ui.*
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.*
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.test.*

class RecommendationFeedStateTest {
    private val directory = Files.createTempDirectory("ptilo-feed-history").toFile()
    private val provider = JvmPtiloStorageProvider(directory)
    private val repository = provider.recommendationHistoryRepository
    private val source = ShaftRecommendationCacheSource { emptyList() }
    private val history = RecommendationHistoryUseCase(repository, provider.accountRepository, provider.settingsRepository)
    private var networkCalls = 0
    private var fetch: (String?, Continuation<PagedItems<PixivIllust>>) -> Any? = { _, _ ->
        networkCalls++; PagedItems(listOf(PixivIllust(id = 99, title = "network")), "next")
    }
    private val gateway = Proxy.newProxyInstance(PixivGateway::class.java.classLoader, arrayOf(PixivGateway::class.java)) { _, method, args ->
        check(method.name == "getRecommendedIllusts")
        @Suppress("UNCHECKED_CAST")
        fetch(args[1] as String?, args.last() as Continuation<PagedItems<PixivIllust>>)
    } as PixivGateway
    private val pixiv = PixivUseCases(gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
        recommendationHistory = history)

    @BeforeTest fun setup() { activate(1) }
    @AfterTest fun cleanup() { directory.deleteRecursively() }

    @Test fun `cold restore reads local chunks in order without replaying remote cursor until explicit load`(): Unit = runBlocking {
        val batch = RecommendationBatch("saved", 1, "illust", currentTimeMillis(), currentTimeMillis(), null, RecommendationStatus.PARTIAL, "expired")
        repository.createBatch(batch, (1L..130L).map(::card))
        val state = state(this)
        state.load(); idle(state)
        assertEquals((1L..60L).toList(), state.items.value.map { it.id })
        assertEquals(0, networkCalls)
        state.load(append = true); idle(state)
        assertEquals((1L..120L).toList(), state.items.value.map { it.id })
        assertEquals(0, networkCalls)
        state.load(append = true); idle(state)
        assertEquals((1L..130L).toList(), state.items.value.map { it.id })
        assertEquals(0, networkCalls)
        fetch = { _, _ -> networkCalls++; error("cursor expired") }
        state.load(append = true); idle(state)
        assertEquals(1, networkCalls)
        assertEquals((1L..130L).toList(), state.items.value.map { it.id })
        assertEquals(130, repository.getBatch(1, "saved")?.itemCount)
        assertNotNull(state.error.value)
    }

    @Test fun `switching away and back uses memory cache without creating a new batch`() = runBlocking {
        val state = state(this)
        state.load(); idle(state)
        val firstId = repository.listBatches(1).single().id
        state.load(); idle(state)
        assertEquals(1, networkCalls)
        assertEquals(firstId, repository.listBatches(1).single().id)
        state.load(forceRefresh = true); idle(state)
        assertEquals(2, networkCalls)
        assertEquals(2, repository.listBatches(1).size)
    }

    @Test fun `account reset immediately clears visible cards and stale first page cannot repopulate them`() = runBlocking {
        val waiting = CompletableDeferred<Continuation<PagedItems<PixivIllust>>>()
        fetch = { _, continuation -> waiting.complete(continuation); COROUTINE_SUSPENDED }
        val state = state(this)
        state.load()
        val response = waiting.await()
        activate(2)
        state.resetAccount()
        assertTrue(state.items.value.isEmpty())
        response.resume(PagedItems(listOf(PixivIllust(id = 7)), null))
        yield()
        assertTrue(state.items.value.isEmpty())
        assertTrue(repository.listBatches(2).isEmpty())
        assertFalse(state.loading.value)
    }

    @Test fun `late pagination after a refresh never appends into the new visible generation`() = runBlocking {
        val state = state(this)
        state.load(); idle(state)
        val old = repository.listBatches(1).single().id
        val waiting = CompletableDeferred<Continuation<PagedItems<PixivIllust>>>()
        fetch = { cursor, continuation ->
            if (cursor != null) { waiting.complete(continuation); COROUTINE_SUSPENDED }
            else PagedItems(listOf(PixivIllust(id = 200)), "fresh-next")
        }
        state.load(append = true)
        val response = waiting.await()
        state.load(forceRefresh = true); idle(state)
        val fresh = repository.listBatches(1).first { it.id != old }.id
        response.resume(PagedItems(listOf(PixivIllust(id = 100)), null))
        withTimeout(10_000) { while (repository.getBatch(1, old)?.itemCount != 2) delay(5) }
        assertEquals(listOf(200L), state.items.value.map { it.id })
        assertEquals(listOf(99L, 100L), repository.listItems(1, old).map { it.artworkId })
        assertEquals(listOf(200L), repository.listItems(1, fresh).map { it.artworkId })
    }

    @Test fun `bad accessible Shaft cache source does not prevent normal first network load`() = runBlocking {
        val state = PtiloDiscoverFeedState(DiscoverChannel.RECOMMENDED, RankingPeriod.DAY, this, pixiv,
            ShaftRecommendationCacheSource { error("unreadable legacy directory") }, {})
        state.load(); idle(state)
        assertEquals(listOf(99L), state.items.value.map { it.id })
        assertEquals(1, repository.listBatches(1).size)
    }

    @Test fun `many newer manga batches do not hide the latest saved illustration batch`() = runBlocking {
        val now = currentTimeMillis()
        val original = RecommendationBatch("illust", 1, "illust", now - 100, now - 100, null, RecommendationStatus.COMPLETE, null)
        repository.createBatch(original, listOf(card(7)))
        repeat(35) { index ->
            repository.createBatch(original.copy(id = "manga-$index", recommendationType = "manga", createdAt = now), listOf(card(8)))
        }
        val state = state(this)
        state.load(); idle(state)
        assertEquals(listOf(7L), state.items.value.map { it.id })
        assertEquals(0, networkCalls)
    }

    private fun state(scope: CoroutineScope) = PtiloDiscoverFeedState(DiscoverChannel.RECOMMENDED, RankingPeriod.DAY, scope, pixiv, source, {})
    private suspend fun idle(state: PtiloDiscoverFeedState) { withTimeout(10_000) { while (state.loading.value) delay(5) } }
    private fun activate(id: Long) = provider.accountRepository.saveAndActivate(AccountSession(id, "user", "account", "", "token", "refresh", Long.MAX_VALUE))
    private fun card(id: Long) = IllustSummaryDto(id, "Title $id", 1, "Author", 800, 600, 1, 0, 0, false, false, false, emptyList(), "url")
}
