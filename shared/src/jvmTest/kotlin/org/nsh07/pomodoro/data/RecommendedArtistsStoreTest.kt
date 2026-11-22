package org.nsh07.pomodoro.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.nsh07.pomodoro.ui.PtiloRecommendedArtistsStore
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.clearBatchesByTypes
import org.ptilo.core.application.listBatchesByType
import org.ptilo.core.application.listBatchesByTypes
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import java.lang.reflect.Proxy
import java.nio.file.Files
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.test.*

class RecommendedArtistsStoreTest {
    private val directory = Files.createTempDirectory("ptilo-recommended-artists").toFile()
    private val provider = JvmPtiloStorageProvider(directory)
    private val repository = provider.recommendationHistoryRepository
    private val history = RecommendationHistoryUseCase(repository, provider.accountRepository, provider.settingsRepository)
    private var userCalls = 0
    private var workCalls = 0
    private var usersResponse: (Continuation<PagedItems<PixivUser>>) -> Any? = {
        userCalls++
        PagedItems((1L..3L).map(::artist), "next")
    }
    private val gateway = Proxy.newProxyInstance(
        PixivGateway::class.java.classLoader,
        arrayOf(PixivGateway::class.java)
    ) { _, method, args ->
        when (method.name) {
            "getRecommendedUsers" -> {
                @Suppress("UNCHECKED_CAST")
                usersResponse(args.last() as Continuation<PagedItems<PixivUser>>)
            }
            "getUserIllusts" -> {
                workCalls++
                val userId = args[1] as Long
                PagedItems(listOf(PixivIllust(id = userId * 100, title = "Work", user = artist(userId))))
            }
            else -> error("Unexpected API: ${method.name}")
        }
    } as PixivGateway
    private val pixiv = PixivUseCases(
        gateway, provider.accountRepository, provider.settingsRepository, provider.historyRepository,
        recommendationHistory = history
    )

    @BeforeTest fun setup() {
        PtiloRecommendedArtistsStore.reset()
        activate(1)
    }

    @AfterTest fun cleanup() {
        PtiloRecommendedArtistsStore.reset()
        directory.deleteRecursively()
    }

    @Test fun `entering following with refresh disabled reuses the cached artists`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)
        assertEquals(1, userCalls)

        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv, refreshOnEnter = false)

        assertEquals(1, userCalls)
        assertEquals(listOf(1L, 2L, 3L), PtiloRecommendedArtistsStore.state.value.users.map { it.id })
    }

    @Test fun `an empty cache still loads once even when refresh is disabled`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv, refreshOnEnter = false)

        assertEquals(1, userCalls)
        assertEquals(listOf(1L, 2L, 3L), PtiloRecommendedArtistsStore.state.value.users.map { it.id })
    }

    @Test fun `first entry caches artists and saves one artist batch with readable snapshots`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)

        assertEquals(1, userCalls)
        val visible = PtiloRecommendedArtistsStore.state.value
        assertEquals(listOf(1L, 2L, 3L), visible.users.map { it.id })
        assertEquals("next", visible.cursor)

        val batch = repository.listBatches(1).single()
        assertEquals(RecommendationHistoryUseCase.ARTIST, batch.recommendationType)
        val restored = history.listItems(1, batch.id).map { it.snapshot }
        assertEquals(listOf(1L, 2L, 3L), restored.map { it.id })
        assertEquals("Artist 1", restored.first().authorName)
        assertEquals(listOf("artist1"), restored.first().tags)
        assertEquals("avatar1", restored.first().previewUrl)
    }

    @Test fun `returning to following refreshes artists but reuses works and keeps a single batch`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)
        val firstBatch = repository.listBatches(1).single().id
        PtiloRecommendedArtistsStore.ensureWorks(1, pixiv, artistId = 1, count = 2)
        assertEquals(1, workCalls)

        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)

        assertEquals(2, userCalls)
        assertEquals(1, workCalls)
        assertEquals(1, repository.listBatches(1).size)
        assertNotEquals(firstBatch, repository.listBatches(1).single().id)
        assertEquals(1, PtiloRecommendedArtistsStore.state.value.works[1]?.size)
    }

    @Test fun `works are fetched once per artist and only when the preview count grows`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)

        PtiloRecommendedArtistsStore.ensureWorks(1, pixiv, artistId = 2, count = 2)
        PtiloRecommendedArtistsStore.ensureWorks(1, pixiv, artistId = 2, count = 2)
        assertEquals(1, workCalls)

        PtiloRecommendedArtistsStore.ensureWorks(1, pixiv, artistId = 2, count = 4)
        assertEquals(2, workCalls)
    }

    @Test fun `account switch isolates the cache and each account keeps its own batch`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)
        activate(2)
        PtiloRecommendedArtistsStore.enterFollowing(2, pixiv)

        assertEquals(2L, PtiloRecommendedArtistsStore.state.value.accountId)
        assertEquals(1, repository.listBatches(1).size)
        assertEquals(1, repository.listBatches(2).size)
    }

    @Test fun `cold start restores artists from history even when the refresh fails`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)
        PtiloRecommendedArtistsStore.reset()
        usersResponse = {
            userCalls++
            error("offline")
        }

        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)

        val visible = PtiloRecommendedArtistsStore.state.value
        assertEquals(listOf(1L, 2L, 3L), visible.users.map { it.id })
        assertNotNull(visible.error)
        assertEquals(listOf(1L, 2L, 3L), repository.listItems(1, visible.batchId!!).map { it.artworkId })
    }

    @Test fun `late response from the previous account never replaces the new account cache`() = runBlocking {
        val waiting = CompletableDeferred<Continuation<PagedItems<PixivUser>>>()
        var first = true
        usersResponse = { continuation ->
            if (first) {
                first = false
                userCalls++
                waiting.complete(continuation)
                COROUTINE_SUSPENDED
            } else {
                userCalls++
                PagedItems(listOf(artist(9)), null)
            }
        }
        val pending = async(Dispatchers.Default) {
            PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)
        }
        val continuation = waiting.await()
        activate(2)
        PtiloRecommendedArtistsStore.enterFollowing(2, pixiv)
        continuation.resume(PagedItems((1L..3L).map(::artist), "old-next"))
        pending.await()
        yield()

        val visible = PtiloRecommendedArtistsStore.state.value
        assertEquals(2L, visible.accountId)
        assertEquals(listOf(9L), visible.users.map { it.id })
        assertTrue(repository.listBatches(1).isEmpty())
        assertEquals(1, repository.listBatches(2).size)
    }

    @Test fun `picture history includes artist batches while novel history stays separate`() = runBlocking {
        PtiloRecommendedArtistsStore.enterFollowing(1, pixiv)
        val now = currentTimeMillis()
        repository.createBatch(
            RecommendationBatch(
                "novel-batch", 1, RecommendationHistoryUseCase.NOVEL, now, now, now,
                RecommendationStatus.COMPLETE, null
            ),
            listOf(
                IllustSummaryDto(
                    1, "Novel", 7, "Author", 0, 0, 1, 0, 0, false, false, false, emptyList(), "cover", type = "novel"
                )
            )
        )

        val pictureTypes = setOf(
            RecommendationHistoryUseCase.ILLUST,
            RecommendationHistoryUseCase.MANGA,
            RecommendationHistoryUseCase.ARTIST
        )
        val pictureHistory = history.listBatchesByTypes(1, pictureTypes)
        assertEquals(listOf(RecommendationHistoryUseCase.ARTIST), pictureHistory.map { it.recommendationType })
        assertEquals(
            listOf(RecommendationHistoryUseCase.NOVEL),
            history.listBatchesByType(1, RecommendationHistoryUseCase.NOVEL).map { it.recommendationType }
        )

        history.clearBatchesByTypes(1, pictureTypes)
        assertEquals(listOf(RecommendationHistoryUseCase.NOVEL), repository.listBatches(1).map { it.recommendationType })
    }

    private fun activate(id: Long) = provider.accountRepository.saveAndActivate(
        AccountSession(id, "User $id", "u$id", "", "token", "refresh", Long.MAX_VALUE)
    )

    private fun artist(id: Long) = PixivUser(id = id, name = "Artist $id", account = "artist$id", avatarUrl = "avatar$id")
}
