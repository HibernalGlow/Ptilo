package org.ptilo.mediaai.runtime.cli

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BinaryResolverTest {

    @Test
    fun testResolveWithExplicitBaseDir() {
        val tempDir = Files.createTempDirectory("ptilo-bin-resolver-test-").toFile()
        try {
            val candidate = File(tempDir, "realsr-ncnn-vulkan")
            candidate.writeText("#!/bin/sh\necho ok\n")
            candidate.setExecutable(true)

            // When baseDir is provided and candidate exists, it should resolve directly
            val resolved = BinaryResolver.resolveNcnnExecutable(tempDir, "realsr")
            // On mac/linux, candidate name matches; on windows it would look for .exe
            if (File(tempDir, "realsr-ncnn-vulkan").exists() && !System.getProperty("os.name").lowercase().contains("win")) {
                assertNotNull(resolved)
                assertEquals(candidate.absolutePath, resolved.absolutePath)
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testResolveNonExistentReturnsNull() {
        val tempDir = Files.createTempDirectory("ptilo-bin-empty-").toFile()
        try {
            val resolved = BinaryResolver.resolveNcnnExecutable(tempDir, "non_existent_tool_xyz_123")
            assertNull(resolved)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testResolveWithNullBaseDirDoesNotThrow() {
        // Safe probing fallback
        val resolved = BinaryResolver.resolveNcnnExecutable(null, "unknown_tool_fake_probe_456")
        assertNull(resolved)
    }
}
