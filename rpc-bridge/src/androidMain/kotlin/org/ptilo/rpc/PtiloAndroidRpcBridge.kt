package org.ptilo.rpc

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.ptilo.core.contracts.PtiloJson
import java.io.Closeable

/**
 * Android 进程内单入口桥接助手（零 Flutter SDK 强依赖）：
 * 在 FlutterActivity 中仅需约 10 行代码把 MethodChannel("org.ptilo.rpc/invoke")
 * 与 EventChannel("org.ptilo.rpc/events") 分别转发到 [invoke] 和 [observeEventsJson]。
 */
class PtiloAndroidRpcBridge(
    runtime: PtiloRpcRuntime
) : Closeable {
    private val session = PtiloRpcSession(runtime)
    private val json = PtiloJson.instance
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun invoke(method: String, paramsJson: String, onResult: (String) -> Unit) {
        scope.launch {
            val result = session.invokeRaw(method, paramsJson)
            onResult(result)
        }
    }

    fun observeEventsJson(onEventJson: (String) -> Unit): () -> Unit {
        val job = scope.launch {
            session.runtime.eventBus.events.collect { ev ->
                val wire = RpcWireEvent(
                    event = ev.type,
                    timestampMs = ev.timestampMs,
                    payload = ev.payload
                )
                onEventJson(json.encodeToString(RpcWireEvent.serializer(), wire).replace("\n", " "))
            }
        }
        return { job.cancel() }
    }

    override fun close() {
        session.close()
        scope.cancel()
    }
}
