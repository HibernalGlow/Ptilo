package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.ptilo.core.application.PresetCollectionScheduler
import org.ptilo.core.application.PresetCollectorUseCases
import org.ptilo.core.domain.*
import kotlin.test.*
import kotlin.time.Instant

class PresetCollectionIntegrationTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun `429 commits first page, globally defers other presets, then resumes the original cursor`() = runBlocking {
        val day = Instant.parse("2026-11-21T07:00:00Z").toEpochMilliseconds()
        var now = day
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val first = SearchPreset("one", "One", "one", collectionConfig = PresetCollectionConfig(automatic = true))
            val second = SearchPreset("two", "Two", "two")
            storage.settingsRepository.save(PtiloSettings(search = SearchSettings(searchPresets = listOf(first, second))))
            storage.accountRepository.saveAndActivate(AccountSession(7, "name", "account", "", "test-access", "test-refresh", Long.MAX_VALUE))
            val cursors = mutableListOf<String?>()
            val gateway = object : PresetCollectionGateway {
                override suspend fun searchCollectionPage(accountId: Long, settings: PtiloSettings, query: String, filter: ShaftSearchFilterV3,
                    today: String, cursor: String?): PresetCollectionPage {
                    assertEquals(7L, accountId)
                    assertEquals(ShaftSortType.DATE_DESC, filter.sort)
                    cursors += cursor
                    if (cursor == null) return PresetCollectionPage(listOf(work(1, day, 0, 200)), "next")
                    if (now == day) throw PresetCollectionNetworkException(429, 180_000)
                    return PresetCollectionPage(listOf(work(2, day, 4, 300)), null)
                }
                override suspend fun collectionWork(accountId: Long, settings: PtiloSettings, id: Long) = error("Both counters were present")
            }
            val collector = PresetCollectorUseCases(storage.presetCollectionRepository, gateway, storage.accountRepository,
                storage.settingsRepository, clock = { now }, pace = {})
            val paused = assertNotNull(collector.collect(first, PresetCollectionMode.INCREMENTAL, PresetCollectionTrigger.MANUAL))
            assertEquals(PresetRunStatus.PAUSED, paused.status)
            assertEquals(now + 180_000, paused.retryAt)
            assertEquals("next", paused.checkpoint.cursor)
            assertEquals(1, paused.newWorks)
            assertEquals(PresetRunStatus.QUEUED, collector.collect(second, PresetCollectionMode.INCREMENTAL, PresetCollectionTrigger.MANUAL)?.status)
            assertEquals(listOf(null, "next"), cursors)
            now += 180_001
            val scheduler = PresetCollectionScheduler(collector, storage.settingsRepository, storage.accountRepository, clock = { now })
            val completed = scheduler.runDue(PresetCollectionTrigger.NETWORK_RESTORED, first.id, PresetCollectionMode.INCREMENTAL).single()
            assertEquals(paused.id, completed.id)
            assertEquals(PresetRunStatus.COMPLETED, completed.status)
            assertEquals(2, completed.newWorks)
            assertEquals(listOf(null, "next", "next"), cursors)
            assertEquals(2, storage.presetCollectionRepository.versions(7, first.id).single().watermark?.workId?.toInt())
        }
    }

    @Test fun `rank queries use shared snapshots, keep archived scores and never cross account boundaries`() = runBlocking {
        val midnight = Instant.parse("2026-11-21T00:00:00Z").toEpochMilliseconds()
        JvmPtiloStorageProvider(files.newFolder()).use { storage ->
            val repo = storage.presetCollectionRepository
            val first = repo.activate(7, "first", "old", midnight)
            val second = repo.activate(7, "second", "v1", midnight)
            val earlier = midnight + 100
            val later = midnight + 86_400_100
            save(repo, first, earlier, listOf(work(1, midnight, 10, 250), work(2, midnight, 100, 30)))
            save(repo, second, later, listOf(work(1, midnight, 30, 300)))
            assertEquals(PresetRankOverlap(1, 1, 0), repo.overlap(7, first.id, second.id))
            assertEquals(65.0, repo.totals(7, first.id, PresetRankQuery()).medianBookmarks)
            assertEquals(listOf(1L), repo.rank(7, first.id, PresetRankQuery(sort = PresetRankSort.RATE), later).map { it.work.id })
            val growth = repo.rank(7, first.id, PresetRankQuery(sort = PresetRankSort.BOOKMARK_GROWTH), later).single()
            assertEquals(20.0, growth.score)
            assertEquals(earlier, growth.sampleFrom)
            assertEquals(later, growth.sampleTo)
            val formula = repo.rank(7, first.id, PresetRankQuery(sort = PresetRankSort.FORMULA,
                weights = PresetRankWeights(.5, .02, 0.0)), later)
            assertEquals(21.0, formula.first { it.work.id == 1L }.score)
            repo.activate(7, "first", "changed", later + 1_000)
            save(repo, second, later + 22_000_000, listOf(work(1, midnight, 99, 600)))
            assertEquals(30L, repo.rank(7, first.id, PresetRankQuery(), later).first { it.work.id == 1L }.work.bookmarks)
            assertEquals(2, repo.samples(7, first.id, 1).size)
            assertEquals(3, repo.samples(7, second.id, 1).size)
            assertTrue(repo.rank(8, first.id, PresetRankQuery(), later).isEmpty())
            assertTrue(repo.samples(8, second.id, 1).isEmpty())
            assertEquals(0L, repo.totals(7, first.id, PresetRankQuery(fromDay = "2026-12-01")).count)
            assertTrue(repo.insights(7, first.id).tags.isNotEmpty())
        }
    }

    @Test fun `independent providers serialize claims and expired owners cannot write`() = runBlocking {
        val dir = files.newFolder()
        JvmPtiloStorageProvider(dir).use { a -> JvmPtiloStorageProvider(dir).use { b ->
            val first = a.presetCollectionRepository
            val second = b.presetCollectionRepository
            val revision = first.activate(7, "one", "word", 100)
            val run = first.start(run(revision, 100))
            assertTrue(first.claim(run, "token-a", 101, 120))
            assertFalse(second.claim(run, "token-b", 102, 200))
            assertTrue(second.claim(run, "token-b", 121, 200))
            assertNull(first.savePage(run.copy(updatedAt = 122), "token-a", listOf(work(1, 0, 4, 25)), true, true))
            assertNotNull(second.savePage(run.copy(updatedAt = 122), "token-b", listOf(work(1, 0, 4, 25)), true, true))
            second.control(7, run.id, PresetRunStatus.PAUSED, 123)
            assertFalse(second.finish(run.copy(updatedAt = 124, status = PresetRunStatus.COMPLETED), "token-b"))
        } }
    }

    private fun work(id: Long, publishedAt: Long, bookmarks: Long, views: Long) = CollectedPresetWork(id, "Title $id", 3, "Artist", "",
        listOf("tag"), 0, 0, publishedAt, "2026-11-21", bookmarks, views)

    private fun run(revision: PresetCollectionRevision, now: Long) = PresetCollectionRun("${revision.id}:$now", revision.id,
        revision.accountId, PresetCollectionMode.INCREMENTAL, PresetCollectionTrigger.MANUAL, PresetRunStatus.QUEUED,
        PresetCollectionCheckpoint("2026-11-21", emptyList()), now, now)

    private suspend fun save(repo: PresetCollectionRepository, revision: PresetCollectionRevision, now: Long, works: List<CollectedPresetWork>) {
        val run = repo.start(run(revision, now))
        assertTrue(repo.claim(run, run.id, now, now + 1000))
        val persisted = assertNotNull(repo.savePage(run, run.id, works, capture = true, discover = true))
        assertTrue(repo.finish(persisted.copy(status = PresetRunStatus.COMPLETED), run.id))
        repo.release(run, run.id)
    }
}
