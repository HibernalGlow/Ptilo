package org.ptilo.cli

import com.github.ajalt.clikt.testing.test
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.domain.SearchPreset
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import java.io.File

class PresetCommandsTest {
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_preset_cli_test_${System.currentTimeMillis()}").also { it.mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testPresetListReturnsSavedPresets() {
        JvmPtiloStorageProvider(tempDir).use { storage ->
            val current = storage.settingsRepository.load()
            storage.settingsRepository.save(
                current.copy(
                    search = current.search.copy(
                        searchPresets = listOf(
                            SearchPreset(id = "p1", name = "踩脚袜", query = "トレンカ"),
                            SearchPreset(id = "p2", name = "白丝", query = "白タイツ")
                        )
                    )
                )
            )
        }

        val jsonRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset list")
        assertEquals(0, jsonRes.statusCode)
        assertTrue(jsonRes.stdout.contains("\"ok\": true"))
        assertTrue(jsonRes.stdout.contains("トレンカ"))
        assertTrue(jsonRes.stdout.contains("踩脚袜"))

        val humanRes = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("preset list")
        assertEquals(0, humanRes.statusCode)
        assertTrue(humanRes.stdout.contains("p1 | 踩脚袜 | 词: トレンカ"))
    }

    @Test
    fun testPresetCollectValidationAndQueryMatching() {
        JvmPtiloStorageProvider(tempDir).use { storage ->
            val current = storage.settingsRepository.load()
            storage.settingsRepository.save(
                current.copy(
                    search = current.search.copy(
                        searchPresets = listOf(
                            SearchPreset(id = "p1", name = "踩脚袜", query = "トレンカ")
                        )
                    )
                )
            )
        }

        val conflict = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset collect --preset p1 --query トレンカ")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, conflict.statusCode)

        val badRange = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset collect --query トレンカ --from 2026-11-20 --to 2026-11-01")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, badRange.statusCode)

        val missing = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset collect --query 不存在的词")
        assertEquals(ErrorCode.NOT_FOUND.exitCode, missing.statusCode)

        val unauth = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset collect --query トレンカ --from 2026-11-01 --to 2026-11-20")
        assertEquals(ErrorCode.UNAUTHORIZED.exitCode, unauth.statusCode)
    }

    @Test
    fun testPresetRankRequiresTargetAndLogin() {
        val noTarget = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset rank")
        assertEquals(ErrorCode.INVALID_ARGUMENT.exitCode, noTarget.statusCode)

        val unauth = buildPtiloCli { JvmPtiloStorageProvider(tempDir) }.test("--json preset rank --query トレンカ")
        assertEquals(ErrorCode.UNAUTHORIZED.exitCode, unauth.statusCode)
    }
}
