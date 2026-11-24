package org.ptilo.cli

import com.github.ajalt.clikt.testing.test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import java.nio.file.Files
import java.sql.DriverManager

class BookmarkFavoriteTagSyncCommandTest {
    @Test
    fun readsFavoritesFromDesktopDatabaseWithoutModifyingIt() {
        val file = Files.createTempFile("favorites", ".db").toFile()
        try {
            DriverManager.getConnection("jdbc:sqlite:${file.path}").use { connection ->
                connection.createStatement().use { it.execute("CREATE TABLE string_preference (`key` TEXT PRIMARY KEY, value TEXT NOT NULL)") }
                connection.prepareStatement("INSERT INTO string_preference VALUES (?, ?)").use {
                    it.setString(1, "ptilo_favorite_tags")
                    it.setString(2, "[\"cat\",\"夜空\"]")
                    it.executeUpdate()
                }
            }
            assertEquals(listOf("cat", "夜空"), loadDesktopFavoriteTags(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun applyRequiresExplicitRootConfirmationBeforeReadingOrNetworking() {
        val dir = Files.createTempDirectory("ptilo-favorite-cli").toFile()
        try {
            val result = buildPtiloCli { JvmPtiloStorageProvider(dir) }.test("bookmarks tag sync-favorites --apply")
            assertEquals(6, result.statusCode)
            assertTrue(result.stderr.contains("--yes"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
