package org.ptilo.rpc

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class PtiloLocalRpcServerTest {

    private fun withTestSession(block: (PtiloRpcSession) -> Unit) {
        val tempDir = Files.createTempDirectory("ptilo-rpc-test").toFile()
        val storage = JvmPtiloStorageProvider(tempDir)
        val (runtime, _) = createJvmPtiloRpcRuntime(storage = storage, platformLabel = "test-jvm")
        val session = PtiloRpcSession(runtime)
        try {
            block(session)
        } finally {
            session.close()
            if (storage is AutoCloseable) storage.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun invokeRawHandlesHealthAuthAndKeepLifecycle() = withTestSession { session ->
        runBlocking {
            val health = session.invokeRaw("system.health")
            assertTrue(health.contains(""""ok": true"""))
            assertTrue(health.contains(""""platform": "test-jvm""""))

            val auth = session.invokeRaw("auth.status")
            assertTrue(auth.contains(""""authenticated": false"""))

            val toggle = session.invokeRaw("keep.toggle", """{"artworkId": 987654}""")
            assertTrue(toggle.contains(""""kept": true"""))

            val list = session.invokeRaw("keep.list", """{"limit": 20}""")
            assertTrue(list.contains("987654"))
        }
    }

    @Test
    fun serveStreamProcessesNdjsonAndEmitsEvents() = withTestSession { session ->
        val commands = listOf(
            """{"id":"req-1","method":"system.health","params":{}}""",
            """{"id":"req-2","method":"keep.toggle","params":{"artworkId":123456}}""",
            """{"id":"req-3","method":"keep.list","params":{"limit":10}}"""
        ).joinToString("\n") + "\n"

        val input = ByteArrayInputStream(commands.toByteArray(StandardCharsets.UTF_8))
        val output = ByteArrayOutputStream()

        runBlocking {
            session.serveStream(input, output)
        }

        val lines = output.toString(StandardCharsets.UTF_8).lines().filter { it.isNotBlank() }
        assertTrue("应包含握手就绪事件", lines.any { it.contains(""""event": "rpc.ready"""") })
        assertTrue("应返回 req-1 响应", lines.any { it.contains(""""id": "req-1"""") && it.contains(""""platform": "test-jvm"""") })
        assertTrue("应返回 req-2 keep.toggle 响应", lines.any { it.contains(""""id": "req-2"""") && it.contains(""""kept": true""") })
        assertTrue("应返回 req-3 keep.list 响应", lines.any { it.contains(""""id": "req-3"""") && it.contains("123456") })
    }
}
