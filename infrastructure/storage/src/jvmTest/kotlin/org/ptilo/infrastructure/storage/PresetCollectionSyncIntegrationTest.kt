package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.ptilo.core.domain.CollectedPresetWork
import org.ptilo.core.domain.PresetCollectionCheckpoint
import org.ptilo.core.domain.PresetCollectionMode
import org.ptilo.core.domain.PresetCollectionRepository
import org.ptilo.core.domain.PresetCollectionRun
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.PresetCollectionTrigger
import org.ptilo.core.domain.PresetRankQuery
import org.ptilo.core.domain.PresetRunStatus
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PresetCollectionSyncIntegrationTest {

    private suspend fun collectWork(
        repo: PresetCollectionRepository,
        accountId: Long,
        presetId: String,
        fingerprint: String,
        now: Long,
        work: CollectedPresetWork
    ) {
        val rev = repo.activate(accountId, presetId, fingerprint, now)
        val run = repo.start(
            PresetCollectionRun(
                id = "run-${work.id}-$now",
                revisionId = rev.id,
                accountId = accountId,
                mode = PresetCollectionMode.INCREMENTAL,
                trigger = PresetCollectionTrigger.MANUAL,
                status = PresetRunStatus.DISCOVERING,
                checkpoint = PresetCollectionCheckpoint("2026-11-23", emptyList()),
                startedAt = now,
                updatedAt = now
            )
        )
        repo.claim(run, "tok-$now", now, now + 60_000L)
        repo.savePage(run, "tok-$now", listOf(work), capture = true, discover = true)
        repo.finish(run.copy(status = PresetRunStatus.COMPLETED, updatedAt = now), "tok-$now")
        repo.release(run, "tok-$now")
    }

    @Test
    fun `deleted preset is tombstoned so a stale cloud copy cannot resurrect it`() = runBlocking {
        val dir = Files.createTempDirectory("ptilo-collection-removal").toFile()
        try {
            JvmPtiloStorageProvider(dir).use { storage ->
                val repo = storage.presetCollectionRepository
                val sync = repo as PresetCollectionSyncRepository
                val accountId = 7L

                collectWork(
                    repo, accountId, "preset-1", "fp-1", 10_000L,
                    CollectedPresetWork(
                        id = 1001L, title = "A Work", authorId = 1L, author = "Alice", thumb = "https://img/1",
                        tags = listOf("original"), restriction = 0, aiType = 1, publishedAt = 5_000L,
                        publishedDay = "2026-11-22", bookmarks = 10L, views = 100L
                    )
                )
                val staleCloud = sync.mergeCollectionArchive(accountId, PresetCollectionSyncArchive(), 20_000L)
                assertEquals(1, repo.versions(accountId, "preset-1").size)

                repo.deleteMissing(accountId, emptySet(), 25_000L)
                assertEquals(0, repo.versions(accountId, "preset-1").size)

                val merged = sync.mergeCollectionArchive(accountId, staleCloud, 26_000L)
                assertTrue(merged.versions.isEmpty())
                assertEquals(0, repo.versions(accountId, "preset-1").size)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `two devices converge active revisions, collected works, and popularity snapshots via room sync`() = runBlocking {
        val dirA = Files.createTempDirectory("ptilo-collection-sync-a").toFile()
        val dirB = Files.createTempDirectory("ptilo-collection-sync-b").toFile()
        try {
            JvmPtiloStorageProvider(dirA).use { storageA ->
                JvmPtiloStorageProvider(dirB).use { storageB ->
                    val repoA = storageA.presetCollectionRepository
                    val repoB = storageB.presetCollectionRepository
                    val syncA = repoA as PresetCollectionSyncRepository
                    val syncB = repoB as PresetCollectionSyncRepository
                    val accountId = 99L

                    collectWork(
                        repoA, accountId, "preset-1", "fp-same", 10_000L,
                        CollectedPresetWork(
                            id = 1001L, title = "A Work", authorId = 1L, author = "Alice", thumb = "https://img/1",
                            tags = listOf("original"), restriction = 0, aiType = 1, publishedAt = 5_000L,
                            publishedDay = "2026-11-22", bookmarks = 120L, views = 1_200L
                        )
                    )
                    collectWork(
                        repoB, accountId, "preset-1", "fp-same", 20_000L,
                        CollectedPresetWork(
                            id = 1002L, title = "B Work", authorId = 2L, author = "Bob", thumb = "https://img/2",
                            tags = listOf("landscape"), restriction = 0, aiType = 1, publishedAt = 6_000L,
                            publishedDay = "2026-11-22", bookmarks = 350L, views = 3_500L
                        )
                    )

                    // Sync A -> cloud, B <-> cloud, A <-> cloud
                    val cloudAfterA = syncA.mergeCollectionArchive(accountId, PresetCollectionSyncArchive(), 30_000L)
                    val cloudAfterB = syncB.mergeCollectionArchive(accountId, cloudAfterA, 31_000L)
                    syncA.mergeCollectionArchive(accountId, cloudAfterB, 32_000L)

                    val revA = repoA.versions(accountId, "preset-1").single()
                    val revB = repoB.versions(accountId, "preset-1").single()
                    assertEquals(revA.id, revB.id)

                    val rankA = repoA.rank(accountId, revA.id, PresetRankQuery(), 32_000L)
                    val rankB = repoB.rank(accountId, revB.id, PresetRankQuery(), 32_000L)
                    assertEquals(listOf(1002L, 1001L), rankA.map { it.work.id })
                    assertEquals(listOf(1002L, 1001L), rankB.map { it.work.id })

                    assertEquals(1, repoA.samples(accountId, revA.id, 1002L).size)
                    assertEquals(1, repoB.samples(accountId, revB.id, 1001L).size)
                }
            }
        } finally {
            dirA.deleteRecursively()
            dirB.deleteRecursively()
        }
    }
}
