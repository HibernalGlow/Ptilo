package org.ptilo.rpc

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import java.security.SecureRandom

@Serializable
data class RpcRequestEnvelope(
    val method: String,
    val params: JsonObject = buildJsonObject {}
)

@Serializable
data class RpcHandshakeInfo(
    val host: String = "127.0.0.1",
    val port: Int,
    val token: String,
    val version: String = "1",
    val platform: String
)

object PtiloRpcTokens {
    fun generate(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
