package org.ptilo.cli

import com.github.ajalt.clikt.testing.test
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.ptilo.infrastructure.storage.PtiloDatabase
import java.io.File

class PtiloCliTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_cli_test_${System.currentTimeMillis()}").also { it.mkdirs() }
        PtiloDatabase.initialize(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testAuthStatusJsonOutput() {
        val result = buildPtiloCli().test("--json --no-input auth status")
        assertEquals(0, result.statusCode)
        assertTrue(result.stdout.contains("\"ok\": true"))
        assertTrue(result.stdout.contains("\"authenticated\": false"))
    }

    @Test
    fun testSettingsGetSetAndExportJson() {
        val setRes = buildPtiloCli().test("--json settings set network.imageHostMode PIXIV_RE")
        assertEquals(0, setRes.statusCode)

        val getRes = buildPtiloCli().test("--json settings get network.imageHostMode")
        assertEquals(0, getRes.statusCode)
        assertTrue(getRes.stdout.contains("PIXIV_RE"))

        val exportRes = buildPtiloCli().test("--json settings export")
        assertEquals(0, exportRes.statusCode)
        assertTrue(exportRes.stdout.contains("imageHostMode"))
    }

    @Test
    fun testTasksListAndMcpToolsJson() {
        val tasksRes = buildPtiloCli().test("--json tasks list")
        assertEquals(0, tasksRes.statusCode)
        assertTrue(tasksRes.stdout.contains("\"items\": []"))

        val mcpRes = buildPtiloCli().test("--json mcp tools")
        assertEquals(0, mcpRes.statusCode)
        assertTrue(mcpRes.stdout.contains("search_illustrations"))
    }
}
