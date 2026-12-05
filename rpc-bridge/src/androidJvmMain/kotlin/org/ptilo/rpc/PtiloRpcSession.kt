package org.ptilo.rpc

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import org.ptilo.core.contracts.PtiloJson
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.nio.charset.StandardCharsets

@Serializable
data class RpcWireRequest(
    val id: String = "0",
    val method: String,
    val params: JsonObject = buildJsonObject {}
)

@Serializable
data class RpcWireResponse(
    val type: String = "response",
    val id: String,
    val payload: JsonElement
)

@Serializable
data class RpcWireEvent(
    val type: String = "event",
    val event: String,
    val timestampMs: Long,
    val payload: JsonObject
)

/**
 * 零端口、零 Socket、零三方网络依赖的单入口 NDJSON RPC 会话引擎。
 * - Desktop：直接挂接 stdin / stdout（与 LSP / MCP 同构，生命周期随 Flutter 宿主自动回收）。
 * - Android：直接进程内调用 [invokeRaw] 与订阅 [runtime.eventBus]，共用 100% 同一套协议与 DTO。
 */
class PtiloRpcSession(
    val runtime: PtiloRpcRuntime
) : Closeable {
    private val dispatcher = PtiloRpcDispatcher(runtime)
    private val json = PtiloJson.instance
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()

    suspend fun invokeRaw(method: String, paramsJson: String = "{}"): String {
        val params = runCatching {
            json.parseToJsonElement(paramsJson) as? JsonObject
        }.getOrNull() ?: buildJsonObject {}
        return dispatcher.dispatch(method, params)
    }

    /**
     * 阻塞运行一条基于 NDJSON 流的双向 RPC + 实时事件推送会话。
     */
    suspend fun serveStream(input: InputStream, output: OutputStream) {
        val writer = PrintWriter(OutputStreamWriter(output, StandardCharsets.UTF_8), true)
        val reader = BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8))

        val eventJob = scope.launch {
            runtime.eventBus.events.collect { ev ->
                val wire = RpcWireEvent(
                    event = ev.type,
                    timestampMs = ev.timestampMs,
                    payload = ev.payload
                )
                val line = json.encodeToString(RpcWireEvent.serializer(), wire).replace("\n", " ")
                writeLine(writer, line)
            }
        }

        // 首行输出握手就绪事件
        val ready = RpcWireEvent(
            event = "rpc.ready",
            timestampMs = System.currentTimeMillis(),
            payload = buildJsonObject {
                put("protocol", kotlinx.serialization.json.JsonPrimitive("1"))
                put("platform", kotlinx.serialization.json.JsonPrimitive(runtime.platformLabel))
            }
        )
        writeLine(writer, json.encodeToString(RpcWireEvent.serializer(), ready).replace("\n", " "))

        try {
            while (true) {
                val line = reader.readLine() ?: break
                val trimmed = line.trim()
                if (trimmed.isEmpty()) continue
                val req = runCatching {
                    json.decodeFromString(RpcWireRequest.serializer(), trimmed)
                }.getOrElse { err ->
                    val msg = json.encodeToString(String.serializer(), err.message ?: "Invalid JSON")
                    writeLine(
                        writer,
                        """{"type":"response","id":"0","payload":{"ok":false,"error":{"code":"INVALID_ARGUMENT","message":$msg}}}"""
                    )
                    continue
                }
                val resultJson = dispatcher.dispatch(req.method, req.params)
                val payloadElement = json.parseToJsonElement(resultJson)
                val wireResp = RpcWireResponse(id = req.id, payload = payloadElement)
                writeLine(writer, json.encodeToString(RpcWireResponse.serializer(), wireResp).replace("\n", " "))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            eventJob.cancel()
        }
    }

    private suspend fun writeLine(writer: PrintWriter, line: String) {
        writeMutex.withLock {
            writer.println(line)
            writer.flush()
        }
    }

    override fun close() {
        scope.cancel()
    }
}
