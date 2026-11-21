package org.ptilo.infrastructure.storage

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.IllustPreviewPages
import org.ptilo.core.domain.WatchLaterEntry
import java.io.File

class SqliteMuteAndWatchLaterTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File.createTempFile("ptilo_test_db_", "").apply {
            delete()
            mkdirs()
        }
        PtiloDatabase.initialize(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testMutedTagsCrud() {
        val repo = SqliteMuteRepository()
        assertFalse(repo.isTagMuted("R-18"))

        repo.addMuteTag("R-18")
        repo.addMuteTag("AI")
        assertTrue(repo.isTagMuted("R-18"))
        assertTrue(repo.isTagMuted("AI"))
        assertEquals(2, repo.getMutedTags().size)

        val removed = repo.removeMuteTag("R-18")
        assertTrue(removed)
        assertFalse(repo.isTagMuted("R-18"))
        assertTrue(repo.isTagMuted("AI"))
        assertEquals(1, repo.getMutedTags().size)
    }

    @Test
    fun testMutedUsersCrud() {
        val repo = SqliteMuteRepository()
        assertFalse(repo.isUserMuted(12345L))

        repo.addMuteUser(12345L, "TestArtist")
        assertTrue(repo.isUserMuted(12345L))
        val users = repo.getMutedUsers()
        assertEquals(1, users.size)
        assertEquals(12345L, users.first().userId)
        assertEquals("TestArtist", users.first().userName)

        val removed = repo.removeMuteUser(12345L)
        assertTrue(removed)
        assertFalse(repo.isUserMuted(12345L))
        assertTrue(repo.getMutedUsers().isEmpty())
    }

    @Test
    fun testMutedWorksCrud() {
        val repo = SqliteMuteRepository()
        assertFalse(repo.isWorkMuted(999L, "illust"))

        repo.addMuteWork(999L, "illust", "Sample Work")
        repo.addMuteWork(888L, "novel", "Sample Novel")
        assertTrue(repo.isWorkMuted(999L, "illust"))
        assertFalse(repo.isWorkMuted(999L, "novel"))
        assertTrue(repo.isWorkMuted(888L, "novel"))

        val illusts = repo.getMutedWorks("illust")
        assertEquals(1, illusts.size)
        assertEquals(999L, illusts.first().workId)

        val all = repo.getMutedWorks()
        assertEquals(2, all.size)

        val removed = repo.removeMuteWork(999L, "illust")
        assertTrue(removed)
        assertFalse(repo.isWorkMuted(999L, "illust"))
        assertEquals(1, repo.getMutedWorks().size)
    }

    @Test
    fun previewPagesSurviveDatabaseReopenAndLegacyWritesStillWork() {
        val pages = IllustPreviewPages(3, listOf("p0", "p1", "p2"))
        SqliteHistoryRepository().recordVisit(BrowseHistoryEntry(1, "Title", 2, "Artist", "cover", "illust", previewPages = pages))
        SqliteWatchLaterRepository().addWatchLater(WatchLaterEntry(1, previewPages = pages))
        PtiloDatabase.getConnection().use { connection ->
            connection.createStatement().use { statement ->
                statement.executeUpdate("INSERT INTO watch_later (work_id, work_type, title, author_name, cover_url, added_at) VALUES (2, 'illust', '', '', 'legacy-cover', 0)")
            }
        }
        PtiloDatabase.initialize(tempDir)
        assertEquals(pages, SqliteHistoryRepository().listRecent().single().previewPages)
        val restored = SqliteWatchLaterRepository().listWatchLater().associateBy { it.workId }
        assertEquals(pages, restored.getValue(1).previewPages)
        assertEquals(IllustPreviewPages(), restored.getValue(2).previewPages)
    }

    @Test
    fun testWatchLaterCrud() {
        val repo = SqliteWatchLaterRepository()
        assertFalse(repo.isWatchLater(1001L, "illust"))

        repo.addWatchLater(
            WatchLaterEntry(
                workId = 1001L,
                workType = "illust",
                title = "Beautiful Sky",
                authorName = "Artist A",
                coverUrl = "https://example.com/cover1.jpg"
            )
        )
        repo.addWatchLater(
            WatchLaterEntry(
                workId = 2002L,
                workType = "novel",
                title = "Long Story",
                authorName = "Author B",
                coverUrl = "https://example.com/cover2.jpg"
            )
        )

        assertTrue(repo.isWatchLater(1001L, "illust"))
        assertTrue(repo.isWatchLater(2002L, "novel"))

        val list = repo.listWatchLater(10, 0)
        assertEquals(2, list.size)
        assertEquals(2002L, list[0].workId) // sorted by added_at desc

        val removed = repo.removeWatchLater(1001L, "illust")
        assertTrue(removed)
        assertFalse(repo.isWatchLater(1001L, "illust"))
        assertEquals(1, repo.listWatchLater().size)

        repo.clearAll()
        assertTrue(repo.listWatchLater().isEmpty())
    }
}
