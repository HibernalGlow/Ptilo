package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import java.net.InetSocketAddress

class ShaftDirectTestProgressTest {
    @Test
    fun proxyEndpointResultsUpdateTheirOwnStepsAfterAnExistingInfoStep() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = "{}".toByteArray()
            exchange.sendResponseHeaders(if (exchange.requestMethod == "POST") 400 else 200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        server.start()
        try {
            val steps = mutableListOf(DirectTestStep("跳过 HTTPS 握手", status = DirectStepStatus.INFO))
            val clients = mutableSetOf<OkHttpClient>()
            ShaftDirectTargetProber(clients).probePxveEndpoints(
                idx = 0,
                cfg = TargetConfig("127.0.0.1:${server.address.port}", "proxy", null, TargetKind.APP_API),
                settings = PtiloSettings(desktopProxyType = ProxyType.DIRECT),
                addStep = { _, step -> steps.add(step); steps.lastIndex },
                updateStep = { _, index, detail, status -> steps[index] = steps[index].copy(detail = detail, status = status) },
                setStatus = { _, _ -> fail("Both forwarding paths returned a response") },
                log = {}
            )
            assertEquals(listOf(DirectStepStatus.INFO, DirectStepStatus.OK, DirectStepStatus.OK), steps.map { it.status })
            assertNull(steps.first().detail)
            assertTrue(steps[1].detail.orEmpty().startsWith("HTTP 200"))
            assertTrue(steps[2].detail.orEmpty().startsWith("HTTP 400"))
            assertTrue(clients.isEmpty())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun interruptedSnapshotPreservesCompletedResultsAndClosesPendingSteps() {
        val complete = DirectTargetReport("complete", "", DirectTargetStatus.OK,
            listOf(DirectTestStep("done", "HTTP 200", DirectStepStatus.OK)))
        val pending = DirectTargetReport("pending", "", steps = listOf(
            DirectTestStep("DNS", "resolved", DirectStepStatus.OK),
            DirectTestStep("TLS", "sampling", DirectStepStatus.RUNNING)
        ))
        val result = DirectTestSnapshot(running = true, targets = listOf(complete, pending),
            imageDownloadReport = pending, rawLog = "prior log\n").failed("测试已取消")
        assertFalse(result.running)
        assertEquals(complete, result.targets.first())
        assertEquals(DirectTargetStatus.FAILED, result.targets.last().status)
        assertEquals(pending.steps.first(), result.targets.last().steps.first())
        assertEquals(DirectTestStep("TLS", "测试已取消", DirectStepStatus.FAIL), result.targets.last().steps.last())
        assertEquals(result.targets.last(), result.imageDownloadReport)
        assertEquals("prior log\n测试已取消\n", result.rawLog)
    }
}
