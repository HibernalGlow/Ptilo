package org.nsh07.pomodoro.ui

import org.ptilo.infrastructure.network.shaft.*

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.DirectStepStatus
import org.ptilo.infrastructure.network.shaft.DirectTargetReport
import org.ptilo.infrastructure.network.shaft.DirectTargetStatus
import org.ptilo.infrastructure.network.shaft.DirectTestSnapshot
import org.ptilo.infrastructure.network.shaft.DirectTestStep

class PtiloDirectTestPresentationTest {
    @Test
    fun bypassUsesOfficialDirectSettingsForTheRun() {
        val original = PtiloSettings(
            network = PixivConnectionSettings(
                desktopProxyType = ProxyType.HTTP,
                desktopProxyHost = "127.0.0.1",
                desktopProxyPort = 7890,
                directConnect = false,
                useSecureDns = false,
                appApiProxy = "https://proxy.example/api",
                imageHostMode = ImageHostMode.CUSTOM,
                customImageHost = "https://proxy.example/images",
                allowInsecureNoSniImageTls = false,
                imageReadTimeoutSeconds = 20,
            ),
        )

        val effective = original.forDirectTest(bypassProxy = true)

        assertEquals(ProxyType.DIRECT, effective.desktopProxyType)
        assertTrue(effective.directConnect)
        assertTrue(effective.useSecureDns)
        assertEquals(ImageHostMode.PIXIV, effective.imageHostMode)
        assertEquals("", effective.appApiProxy)
        assertEquals("", effective.customImageHost)
        assertFalse(effective.allowInsecureNoSniImageTls)
        assertEquals(20, effective.imageReadTimeoutSeconds)
        assertEquals(ProxyType.HTTP, original.desktopProxyType)
        assertFalse(original.directConnect)
        assertSame(original, original.forDirectTest(bypassProxy = false))
    }

    @Test
    fun standaloneArtworkProbeHasReadableCopyableLog() {
        val report = DirectTargetReport(
            title = "作品 API 探测 · #123",
            subtitle = "/v1/illust/detail",
            status = DirectTargetStatus.FAILED,
            steps = listOf(DirectTestStep("API 响应", "HTTP 401", DirectStepStatus.FAIL))
        )

        val log = directTestLog(snapshot = null, illustReport = report)

        assertContains(log, "作品 API 探测 · #123 · 失败")
        assertContains(log, "/v1/illust/detail")
        assertContains(log, "失败 · API 响应")
        assertContains(log, "HTTP 401")
    }

    @Test
    fun combinedLogPreservesFullRunAndArtworkDetails() {
        val snapshot = DirectTestSnapshot(rawLog = "Shaft network run\nDNS OK\n")
        val artwork = DirectTargetReport(
            "作品 API 探测 · #456", "/v1/illust/detail", DirectTargetStatus.OK,
            listOf(DirectTestStep("API 响应", "成功 · 120ms", DirectStepStatus.OK))
        )

        val log = directTestLog(snapshot, artwork)

        assertTrue(log.startsWith("Shaft network run\nDNS OK\n\n"))
        assertContains(log, "通过 · API 响应\n成功 · 120ms")
        assertEquals("Shaft network run\nDNS OK", directTestLog(snapshot, null))
        assertEquals("", directTestLog(null, null))
    }
}
