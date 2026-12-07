package org.ptilo.core.domain

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FreyaDesktopStorageTest {
    private val home = createTempDirectory("ptilo-home").toFile().absolutePath

    @Test
    fun macRoot() = assertEquals(
        File(home, "Library/Application Support/Freya"),
        FreyaDesktopStorage.hostRoot("Mac OS X", emptyMap(), home),
    )

    @Test
    fun windowsRootRequiresAbsoluteLocalAppData() {
        val local = File(home, "Local").absolutePath
        assertEquals(File(local, "Freya"), FreyaDesktopStorage.hostRoot("Windows 11", mapOf("LOCALAPPDATA" to local), home))
        assertNull(FreyaDesktopStorage.hostRoot("Windows 11", emptyMap(), home))
        assertNull(FreyaDesktopStorage.hostRoot("Windows 11", mapOf("LOCALAPPDATA" to "rel"), home))
    }

    @Test
    fun linuxRootUsesXdgWithFallback() {
        val xdg = File(home, "xdg").absolutePath
        assertEquals(File(xdg, "freya"), FreyaDesktopStorage.hostRoot("Linux", mapOf("XDG_DATA_HOME" to xdg), home))
        val fallback = File(home, ".local/share/freya")
        assertEquals(fallback, FreyaDesktopStorage.hostRoot("Linux", mapOf("XDG_DATA_HOME" to "rel"), home))
        assertEquals(fallback, FreyaDesktopStorage.hostRoot("Linux", emptyMap(), home))
    }

    @Test
    fun unknownOsHasNoRoot() = assertNull(FreyaDesktopStorage.hostRoot("FreeBSD", emptyMap(), home))
}
