package org.ptilo.infrastructure.storage

import org.ptilo.core.domain.statistics.BehaviorEvent
import org.ptilo.core.domain.statistics.BehaviorEventType
import org.ptilo.core.domain.statistics.DiscoverySource
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SqliteStatisticsRepositoryTest {
    private val dir = Files.createTempDirectory("ptilo-sqlite-stats").toFile()

    @AfterTest
    fun cleanup() {
        dir.deleteRecursively()
    }

    @Test
    fun `persists queries prunes and isolates behavior events per account`() {
        PtiloDatabase.initialize(dir)
        val repo = SqliteStatisticsRepository()

        repo.recordEvents(
            listOf(
                BehaviorEvent("a1", 10L, BehaviorEventType.WORK_VIEW, 100L, "illust", 1L, "AuthorA", listOf("tag1", "tag2"), DiscoverySource.RECOMMENDED, occurredAt = 1_000L),
                BehaviorEvent("a2", 10L, BehaviorEventType.BOOKMARK_ADD, 100L, "illust", 1L, "AuthorA", listOf("tag1"), DiscoverySource.RECOMMENDED, occurredAt = 2_000L),
                BehaviorEvent("b1", 20L, BehaviorEventType.WORK_VIEW, 200L, "novel", 2L, "AuthorB", listOf("novelTag"), DiscoverySource.SEARCH, queryText = "sci-fi", occurredAt = 3_000L)
            )
        )

        assertEquals(2, repo.countEvents(10L))
        assertEquals(1, repo.countEvents(20L))

        val list10 = repo.listEvents(10L)
        assertEquals(listOf("a2", "a1"), list10.map { it.eventId })
        assertEquals(listOf("tag1", "tag2"), list10[1].tags)

        assertEquals(1, repo.deleteEventsOlderThan(10L, 1_500L))
        assertEquals(1, repo.countEvents(10L))
        assertEquals(1, repo.clearEvents(10L))
        assertEquals(0, repo.countEvents(10L))
        assertEquals(1, repo.countEvents(20L))
    }
}
