package org.ptilo.core.domain

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FreyaDesktopStorageTest {
    private val home = createTempDirectory("ptilo-home").toFile().absolutePath

    private fun writeManifest(freyaRoot: File, status: String, mode: String) {
        freyaRoot.mkdirs()
        freyaRoot.resolve("manifest.json").writeText(
            """
            {
              "product": "Freya",
              "data_layout_version": 1,
              "projects": {
                "ptilo": {
                  "schema_version": 14,
                  "data_version": 2,
                  "status": "$status",
                  "mode": "$mode"
                }
              }
            }
            """.trimIndent(),
        )
    }

    @Test
    fun macAndLinuxRootsUseDotFreya() {
        assertEquals(
            File(home, ".freya"),
            FreyaDesktopStorage.hostRoot("Mac OS X", emptyMap(), home),
        )
        assertEquals(
            File(home, ".freya"),
            FreyaDesktopStorage.hostRoot("Linux", emptyMap(), home),
        )
    }

    @Test
    fun windowsRootRequiresAbsoluteUserProfile() {
        val profile = File(home, "WinProfile").absolutePath
        assertEquals(
            File(profile, ".freya"),
            FreyaDesktopStorage.hostRoot("Windows 11", mapOf("USERPROFILE" to profile), home),
        )
        assertNull(FreyaDesktopStorage.hostRoot("Windows 11", emptyMap(), home))
        assertNull(FreyaDesktopStorage.hostRoot("Windows 11", mapOf("USERPROFILE" to "rel"), home))
    }

    @Test
    fun unknownOsHasNoRoot() = assertNull(FreyaDesktopStorage.hostRoot("FreeBSD", emptyMap(), home))

    @Test
    fun resolvesProjectIsolatedSubdirectoriesAndGuards() {
        val localHome = createTempDirectory("ptilo-manifest-test").toFile()
        val legacy = File(localHome, ".ptilo")
        assertEquals(legacy, FreyaDesktopStorage.directory(localHome.absolutePath))
        assertEquals(legacy, FreyaDesktopStorage.databaseDirectory(localHome.absolutePath))
        assertEquals(legacy, FreyaDesktopStorage.configDirectory(localHome.absolutePath))

        val freya = File(localHome, ".freya")
        val dbDir = freya.resolve("projects/ptilo/database").apply { mkdirs() }

        // Project directory without manifest entry must fail closed.
        assertFailsWith<IllegalStateException> { FreyaDesktopStorage.directory(localHome.absolutePath) }

        writeManifest(freya, status = "active", mode = "rust-v1")
        // Missing activated DB must fail closed.
        assertFailsWith<IllegalStateException> { FreyaDesktopStorage.directory(localHome.absolutePath) }

        dbDir.resolve("ptilo_rust.db").writeText("sqlite-placeholder")
        val projectRoot = freya.resolve("projects/ptilo")
        assertEquals(projectRoot, FreyaDesktopStorage.directory(localHome.absolutePath))
        assertEquals(dbDir, FreyaDesktopStorage.databaseDirectory(localHome.absolutePath))
        assertEquals(projectRoot.resolve("library"), FreyaDesktopStorage.libraryDirectory(localHome.absolutePath))
        assertEquals(projectRoot.resolve("plugins"), FreyaDesktopStorage.pluginsDirectory(localHome.absolutePath))
        assertEquals(projectRoot.resolve("config"), FreyaDesktopStorage.configDirectory(localHome.absolutePath))
        assertEquals(projectRoot.resolve("logs"), FreyaDesktopStorage.logsDirectory(localHome.absolutePath))
        assertFailsWith<IllegalStateException> { FreyaDesktopStorage.roomDirectory(localHome.absolutePath) }

        // Dual mode enables Room directory.
        writeManifest(freya, status = "active", mode = "dual-v1")
        dbDir.resolve("ptilo_room.db").writeText("sqlite-placeholder")
        assertEquals(dbDir, FreyaDesktopStorage.roomDirectory(localHome.absolutePath))

        // Rolled back returns legacy ~/.ptilo without deleting project dir.
        writeManifest(freya, status = "rolled_back", mode = "dual-v1")
        assertEquals(legacy, FreyaDesktopStorage.directory(localHome.absolutePath))

        // Maintenance lock takes precedence over everything.
        freya.resolve("system/locks").apply { mkdirs() }.resolve("maintenance").writeText("locked")
        assertFailsWith<IllegalStateException> { FreyaDesktopStorage.directory(localHome.absolutePath) }
    }
}
