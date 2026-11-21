package org.ptilo.cli

import org.ptilo.infrastructure.network.shaft.*

import com.github.ajalt.clikt.core.subcommands
import com.github.ajalt.clikt.testing.test
import kotlinx.coroutines.delay
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.ptilo.core.contracts.ExitCodes
import org.ptilo.core.contracts.PtiloJson
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.DirectOverallStatus
import org.ptilo.infrastructure.network.shaft.DirectTestSnapshot
import org.ptilo.infrastructure.storage.PtiloDatabase
import org.ptilo.infrastructure.storage.SqliteSettingsRepository
import java.nio.file.Files

class DirectTestCommandTest {
    private lateinit var directory: java.io.File

    @Before fun setup() {
        directory = Files.createTempDirectory("ptilo-direct-cli-test-").toFile()
        PtiloDatabase.initialize(directory)
        SqliteSettingsRepository().save(PtiloSettings(network = PixivConnectionSettings(directConnect = true, useSecureDns = true)))
    }
    @After fun cleanup() { directory.deleteRecursively() }

    @Test fun omittedOverridesUseSavedSettingsAndExplicitOverridesDoNotPersist() {
        for ((flags, expected) in listOf("" to (true to true), "--no-direct" to (false to true),
            "--no-doh" to (true to false), "--direct --doh" to (true to true))) {
            var observed: PtiloSettings? = null
            val root = PtiloRootCommand().subcommands(SettingsDirectTestCommand(runTest = { settings, skip, _ ->
                observed = settings
                assertTrue(skip)
                DirectTestSnapshot(overall = DirectOverallStatus.CLEAN)
            }))
            val result = root.test("--json direct-test --skip-image $flags")
            assertEquals(result.output, ExitCodes.SUCCESS, result.statusCode)
            assertEquals(expected.first, observed?.directConnect)
            assertEquals(expected.second, observed?.useSecureDns)
            assertTrue(SqliteSettingsRepository().load().directConnect)
            assertTrue(SqliteSettingsRepository().load().useSecureDns)
        }
    }

    @Test fun noProxyUsesOfficialOriginsWithoutChangingSavedSettings() {
        val settings = PtiloSettings(
            network = PixivConnectionSettings(
                desktopProxyType = org.ptilo.core.domain.ProxyType.HTTP,
                desktopProxyHost = "127.0.0.1",
                desktopProxyPort = 7890,
                appApiProxy = "https://api.example.test",
                imageHostMode = org.ptilo.core.domain.ImageHostMode.CUSTOM,
                customImageHost = "https://images.example.test",
            ),
        )
        SqliteSettingsRepository().save(settings)
        val savedSettings = SqliteSettingsRepository().load()
        val root = PtiloRootCommand().subcommands(SettingsDirectTestCommand(runTest = { observed, _, _ ->
            assertEquals(org.ptilo.core.domain.ProxyType.DIRECT, observed.desktopProxyType)
            assertEquals("", observed.appApiProxy)
            assertEquals(org.ptilo.core.domain.ImageHostMode.PIXIV, observed.imageHostMode)
            assertEquals("", observed.customImageHost)
            DirectTestSnapshot(overall = DirectOverallStatus.CLEAN)
        }))
        assertEquals(0, root.test("--json direct-test --no-proxy").statusCode)
        assertEquals(savedSettings, SqliteSettingsRepository().load())
    }

    @Test fun failedNetworkKeepsFullJsonReportAndExitsWithNetworkError() {
        val root = PtiloRootCommand().subcommands(SettingsDirectTestCommand(runTest = { _, _, _ ->
            DirectTestSnapshot(overall = DirectOverallStatus.NETWORK_DOWN, overallSub = "主 API 握手失败", rawLog = "trace-result")
        }))
        val result = root.test("--json direct-test")
        assertEquals(ExitCodes.NETWORK_ERROR, result.statusCode)
        val json = PtiloJson.instance.parseToJsonElement(result.stdout).jsonObject
        assertEquals("false", json["ok"]?.jsonPrimitive?.content)
        assertEquals("NETWORK_ERROR", json["error"]?.jsonObject?.get("code")?.jsonPrimitive?.content)
        assertEquals("trace-result", json["data"]?.jsonObject?.get("snapshot")?.jsonObject?.get("rawLog")?.jsonPrimitive?.content)
    }

    @Test fun bypassedPollutionPassesAndUnbypassedPollutionFails() {
        for (bypassed in listOf(false, true)) {
            val root = PtiloRootCommand().subcommands(SettingsDirectTestCommand(runTest = { _, _, _ ->
                DirectTestSnapshot(overall = DirectOverallStatus.POLLUTED, pollutionBypassed = bypassed)
            }))
            assertEquals(if (bypassed) 0 else ExitCodes.NETWORK_ERROR, root.test("--json direct-test").statusCode)
        }
    }

    @Test fun invalidInputsNeverStartNetworkTest() {
        for (option in listOf("--illust 0", "--illust -1", "--timeout 0", "--timeout 601")) {
            val root = PtiloRootCommand().subcommands(SettingsDirectTestCommand(runTest = { _, _, _ ->
                error("Invalid input must not reach the network")
            }))
            assertEquals(ExitCodes.INVALID_ARGS, root.test("--json direct-test $option").statusCode)
        }
    }

    @Test fun deadlineCancelsTestAndProducesStructuredFailure() {
        val root = PtiloRootCommand().subcommands(SettingsDirectTestCommand(runTest = { _, _, progress ->
            progress(DirectTestSnapshot(running = true, rawLog = "completed DNS probe\n"))
            delay(60_000)
            error("Deadline should cancel this work")
        }))
        val result = root.test("--json direct-test --timeout 1")
        assertEquals(result.output, ExitCodes.NETWORK_ERROR, result.statusCode)
        assertTrue(result.stdout.contains("已取消"))
        assertTrue(result.stdout.contains("completed DNS probe"))
    }

    @Test fun bothPublicCommandPathsAreRegistered() {
        assertEquals(0, buildPtiloCli().test("direct-test --help").statusCode)
        assertEquals(0, buildPtiloCli().test("settings direct-test --help").statusCode)
    }
}
