package org.ptilo.cli

import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import com.github.ajalt.clikt.testing.test
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class PtiloCliTest {
    private val provider get() = JvmPtiloStorageProvider(tempDir)

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_cli_test_${System.currentTimeMillis()}").also { it.mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testAuthStatusJsonOutput() {
        val result = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json --no-input auth status")
        assertEquals(0, result.statusCode)
        assertTrue(result.stdout.contains("\"ok\": true"))
        assertTrue(result.stdout.contains("\"authenticated\": false"))
    }

    @Test
    fun testSettingsGetSetAndExportJson() {
        val setRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings set network.imageHostMode PIXIV_RE")
        assertEquals(0, setRes.statusCode)

        val getRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings get network.imageHostMode")
        assertEquals(0, getRes.statusCode)
        assertTrue(getRes.stdout.contains("PIXIV_RE"))

        val exportRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings export")
        assertEquals(0, exportRes.statusCode)
        assertTrue(exportRes.stdout.contains("imageHostMode"))
    }

    @Test
    fun testTasksListAndMcpToolsJson() {
        val tasksRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json tasks list")
        assertEquals(0, tasksRes.statusCode)
        assertTrue(tasksRes.stdout.contains("\"items\": []"))

        val mcpRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json mcp tools")
        assertEquals(0, mcpRes.statusCode)
        assertTrue(mcpRes.stdout.contains("search_illustrations"))
    }

    @Test
    fun downloadCaptionHelpExposesWorkIdAndOutput() {
        val result = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("download caption --help")
        assertEquals(0, result.statusCode)
        assertTrue(result.stdout.contains("作品 ID"))
        assertTrue(result.stdout.contains("--output"))
    }

    @Test
    fun testAuthLoginNoInputReturnsPkceUrlAndVerifier() {
        val res = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json --no-input auth login")
        assertEquals(0, res.statusCode)
        assertTrue(res.stdout.contains("\"ok\": true"))
        assertTrue(res.stdout.contains("loginUrl"))
        assertTrue(res.stdout.contains("codeVerifier"))
    }

    @Test
    fun testUiSettingsDotPathRoundTrip() {
        val setSidebar = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings set ui.sidebar true")
        assertEquals(0, setSidebar.statusCode)
        val getSidebar = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings get ui.sidebar")
        assertEquals(0, getSidebar.statusCode)
        assertTrue(getSidebar.stdout.contains("\"value\": \"true\""))

        val setLang = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings set ui.language ja")
        assertEquals(0, setLang.statusCode)
        val getLang = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json settings get ui.language")
        assertEquals(0, getLang.statusCode)
        assertTrue(getLang.stdout.contains("\"value\": \"ja\""))
    }

    @Test
    fun testMultiAccountSwitchScopeAndRemove() {
        val repo = provider.accountRepository
        repo.saveAndActivate(
            org.ptilo.core.domain.AccountSession(
                userId = 1001L,
                userName = "Alice",
                userAccount = "alice_pix",
                avatarUrl = "",
                accessToken = "tok_a",
                refreshToken = "ref_a",
                expiresAt = System.currentTimeMillis() + 3600_000L,
                isActive = true
            )
        )
        repo.saveAndActivate(
            org.ptilo.core.domain.AccountSession(
                userId = 2002L,
                userName = "Bob",
                userAccount = "bob_pix",
                avatarUrl = "",
                accessToken = "tok_b",
                refreshToken = "ref_b",
                expiresAt = System.currentTimeMillis() + 3600_000L,
                isActive = true
            )
        )

        val listRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json auth list")
        assertEquals(0, listRes.statusCode)
        assertTrue(listRes.stdout.contains("Alice"))
        assertTrue(listRes.stdout.contains("Bob"))

        // 单次命令使用 --account 1001 不改变默认活跃账号 (2002)
        val scopedRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json --account 1001 auth status")
        assertEquals(0, scopedRes.statusCode)
        assertTrue(scopedRes.stdout.contains("\"userId\": 1001"))

        val defaultRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json auth status")
        assertEquals(0, defaultRes.statusCode)
        assertTrue(defaultRes.stdout.contains("\"userId\": 2002"))

        val switchRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json auth switch 1001")
        assertEquals(0, switchRes.statusCode)
        assertTrue(switchRes.stdout.contains("\"userId\": 1001"))

        val historyRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json feed history")
        assertEquals(0, historyRes.statusCode)
        assertTrue(historyRes.stdout.contains("\"ok\": true"))
    }

    @Test
    fun searchAndPresetRankHelpExposeContentTypeAndSecondaryFilters() {
        val searchHelp = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("search illustrations --help")
        assertEquals(0, searchHelp.statusCode)
        assertTrue(searchHelp.stdout.contains("--type"))
        assertTrue(searchHelp.stdout.contains("ugoira"))
        assertTrue(searchHelp.stdout.contains("--target"))
        assertTrue(searchHelp.stdout.contains("--ratio"))

        val rankHelp = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("preset rank --help")
        assertEquals(0, rankHelp.statusCode)
        assertTrue(rankHelp.stdout.contains("--type"))
        assertTrue(rankHelp.stdout.contains("--filter-keyword"))
        assertTrue(rankHelp.stdout.contains("--hide-bookmarked"))
    }
}
