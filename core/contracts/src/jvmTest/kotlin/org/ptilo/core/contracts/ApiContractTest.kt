package org.ptilo.core.contracts

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.*
import org.junit.Test

class ApiContractTest {

    @Test
    fun testSuccessEnvelopeSerialization() {
        val resp = PtiloResponse.success(
            data = mapOf("status" to "ok"),
            meta = PtiloMeta(command = "test.cmd", durationMs = 12L, activeUserId = 1001L)
        )
        val encoded = PtiloJson.instance.encodeToString(
            PtiloResponse.serializer(MapSerializer(String.serializer(), String.serializer())),
            resp
        )
        assertTrue(encoded.contains("\"ok\": true"))
        assertTrue(encoded.contains("\"durationMs\": 12"))
        assertTrue(encoded.contains("\"activeUserId\": 1001"))
    }

    @Test
    fun testErrorExitCodesAreStable() {
        assertEquals(ExitCodes.SUCCESS, 0)
        assertEquals(ExitCodes.INVALID_ARGS, ErrorCode.INVALID_ARGUMENT.exitCode)
        assertEquals(ExitCodes.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.exitCode)
        assertEquals(ExitCodes.NETWORK_ERROR, ErrorCode.NETWORK_ERROR.exitCode)
        assertEquals(ExitCodes.NOT_FOUND, ErrorCode.NOT_FOUND.exitCode)
        assertEquals(ExitCodes.CONFIRMATION_REQUIRED, ErrorCode.CONFIRMATION_REQUIRED.exitCode)
    }
}
