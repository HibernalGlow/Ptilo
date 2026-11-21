package org.ptilo.infrastructure.storage

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class SqliteBookmarkStateTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File.createTempFile("ptilo_test_bookmark_db_", "").apply {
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
    fun testBookmarkStatesAreAccountScopedAndRemovable() {
        val repo = SqliteBookmarkStateRepository()
        assertNull(repo.get(1, 100))

        repo.set(1, 100, true)
        repo.set(1, 101, false)
        repo.set(2, 100, false)
        assertEquals(true, repo.get(1, 100))
        assertEquals(false, repo.get(1, 101))
        assertEquals(false, repo.get(2, 100))
        assertEquals(mapOf(100L to true, 101L to false), repo.list(1))

        repo.set(1, 100, false)
        assertEquals(false, repo.get(1, 100))

        assertTrue(repo.remove(1, 100))
        assertNull(repo.get(1, 100))
        assertEquals(mapOf(101L to false), repo.list(1))

        repo.clearAccount(1)
        assertTrue(repo.list(1).isEmpty())
        assertEquals(false, repo.get(2, 100))
    }
}
