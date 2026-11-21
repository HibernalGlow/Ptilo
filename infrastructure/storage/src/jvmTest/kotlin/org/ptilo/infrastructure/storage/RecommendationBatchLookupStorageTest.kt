package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.application.parseRecommendationBatchLookup
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import org.ptilo.core.domain.RecommendationStatus
import java.nio.file.Files
import kotlin.test.*

class RecommendationBatchLookupStorageTest {
    private val directory = Files.createTempDirectory("ptilo-batch-lookup").toFile()
    private val provider = JvmPtiloStorageProvider(directory)
    private val repository = provider.recommendationHistoryRepository

    @After fun cleanup() { directory.deleteRecursively() }

    @Test fun `lookup finds an old batch outside the first page and ignores identifier case`() = runBlocking {
        repository.createBatch(batch("a1b2c3d4-old", 100), emptyList())
        repeat(40) { repository.createBatch(batch("new-$it", 200 + it.toLong()), emptyList()) }
        assertFalse(repository.listBatches(1).any { it.id == "a1b2c3d4-old" })
        val found = repository.searchBatches(1, parseRecommendationBatchLookup("#A1B2C3D4"))
        assertEquals(listOf("a1b2c3d4-old"), found.map { it.id })
    }

    @Test fun `ambiguous prefixes return all candidates in deterministic order with paging`() = runBlocking {
        repeat(5) { repository.createBatch(batch("a1b2c3d4-$it", 100), emptyList()) }
        val query = parseRecommendationBatchLookup("a1b2c3d4")
        assertEquals(listOf("a1b2c3d4-4", "a1b2c3d4-3"), repository.searchBatches(1, query, 2).map { it.id })
        assertEquals(listOf("a1b2c3d4-2", "a1b2c3d4-1"), repository.searchBatches(1, query, 2, 2).map { it.id })
        assertEquals(listOf("a1b2c3d4-0"), repository.searchBatches(1, query, 2, 4).map { it.id })
    }

    @Test fun `timestamp bounds are inclusive exclusive and accounts never leak`() = runBlocking {
        repository.createBatch(batch("before", 999), emptyList())
        repository.createBatch(batch("first", 1000), emptyList())
        repository.createBatch(batch("last", 1999), emptyList())
        repository.createBatch(batch("after", 2000), emptyList())
        repository.createBatch(batch("foreign", 1500, account = 2), emptyList())
        val query = RecommendationBatchLookup.CreatedBetween(1000, 2000)
        assertEquals(listOf("last", "first"), repository.searchBatches(1, query).map { it.id })
        assertEquals(listOf("foreign"), repository.searchBatches(2, query).map { it.id })
        assertTrue(repository.searchBatches(2, RecommendationBatchLookup.IdPrefix("first")).isEmpty())
        assertTrue(repository.searchBatches(3, query).isEmpty())
    }

    @Test fun `SQL wildcard characters in direct prefix queries remain literal`() = runBlocking {
        repository.createBatch(batch("normal", 100), emptyList())
        listOf("%", "_", "' OR 1=1 --").forEach {
            assertTrue(repository.searchBatches(1, RecommendationBatchLookup.IdPrefix(it)).isEmpty())
        }
        assertEquals(1, repository.searchBatches(1, RecommendationBatchLookup.IdPrefix("norm")).size)
    }

    @Test fun `use case queries all persisted matches rather than filtering the visible page`() = runBlocking {
        repeat(35) { repository.createBatch(batch("match-$it", it.toLong()), emptyList()) }
        val history = RecommendationHistoryUseCase(repository, provider.accountRepository, provider.settingsRepository)
        val query = RecommendationBatchLookup.IdPrefix("match-")
        assertEquals(30, history.listBatches(1, lookup = query).size)
        assertEquals(listOf("match-4", "match-3", "match-2", "match-1", "match-0"), history.listBatches(1, offset = 30, lookup = query).map { it.id })
        assertTrue(history.listBatches(2, lookup = query).isEmpty())
    }

    @Test fun `lookup survives restart and does not resurrect a deleted match`() = runBlocking {
        repository.createBatch(batch("persisted", 1_800_000_000_123), emptyList())
        PtiloDatabase.initialize(directory)
        val restarted = JvmPtiloStorageProvider(directory).recommendationHistoryRepository
        val query = parseRecommendationBatchLookup("1800000000123")
        assertEquals(listOf("persisted"), restarted.searchBatches(1, query).map { it.id })
        restarted.deleteBatch(1, "persisted")
        assertTrue(restarted.searchBatches(1, query).isEmpty())
    }

    private fun batch(id: String, created: Long, account: Long = 1) = RecommendationBatch(
        id, account, "illust", created, created, created, RecommendationStatus.COMPLETE, null
    )
}
