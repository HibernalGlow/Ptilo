package org.ptilo.infrastructure.network.shaft

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import okio.sink
import org.ptilo.infrastructure.network.DoHDnsResolver
import org.ptilo.infrastructure.network.withQuicFallback
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/** Desktop equivalent of Shaft's Cronet adapter: verified TLS over QUIC, with pinned API DNS. */
internal class CurlHttp3Interceptor(
    private val executable: String,
    private val proxy: Proxy?,
    private val proxySelector: ProxySelector?,
    private val fallbackOnConnectivityFailure: Boolean = false,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val startProcess: (ProcessBuilder) -> Process = { it.start() }
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!DirectConnectPolicy.shouldIntercept(request, proxy, proxySelector)) return chain.proceed(request)
        if (fallbackOnConnectivityFailure && isInCooldown(request.url.host, clockMillis())) {
            return chain.proceed(request.withQuicFallback("QUIC 暂停重试"))
        }
        val replaySafe = request.method in setOf("GET", "HEAD") && request.body == null
        val directory = Files.createTempDirectory("ptilo-http3-").toFile()
        var process: Process? = null
        val started = System.currentTimeMillis()
        val fallbackReason: String
        try {
            val bodyFile = File(directory, "body")
            val headersFile = File(directory, "headers")
            val errorFile = File(directory, "errors")
            val metaFile = File(directory, "meta")
            val uploadFile = request.body?.let { body ->
                if (body.isDuplex()) throw IOException("HTTP/3 adapter does not support duplex uploads")
                File(directory, "upload").also { file -> file.sink().buffer().use { body.writeTo(it) } }
            }
            val callTimeout = chain.call().timeout().timeoutNanos().let {
                if (it > 0L) TimeUnit.NANOSECONDS.toMillis(it) else 30_000L
            }
            val remainingDeadline = chain.call().timeout().let { timeout ->
                if (timeout.hasDeadline()) TimeUnit.NANOSECONDS.toMillis(timeout.deadlineNanoTime() - System.nanoTime())
                else callTimeout
            }
            val timeoutMs = minOf(callTimeout, remainingDeadline).coerceAtLeast(1L)
            val connectTimeoutMs = if (fallbackOnConnectivityFailure) {
                minOf(chain.connectTimeoutMillis().coerceAtLeast(1), FAST_FAIL_CONNECT_TIMEOUT_MS)
            } else {
                chain.connectTimeoutMillis().coerceAtLeast(1)
            }
            val config = buildString {
                fun option(name: String, value: String) { append(name).append(" = ").append(quote(value)).append('\n') }
                append("http3-only\nsilent\nshow-error\ncompressed\n")
                option("noproxy", "*")
                option("proto", "=https")
                option("url", request.url.toString())
                option("connect-timeout", (connectTimeoutMs / 1000.0).toString())
                option("max-time", (timeoutMs / 1000.0).toString())
                option("max-filesize", MAX_RESPONSE_BYTES.toString())
                if (request.url.host in DirectConnectPolicy.pinnedHosts) {
                    option("resolve", "${request.url.host}:443:${DoHDnsResolver.FALLBACK_API_IPS.joinToString(",")}")
                }
                if (request.method == "HEAD") append("head\n") else option("request", request.method)
                request.headers.forEach { (name, value) ->
                    if (name.lowercase() !in setOf("host", "content-length", "transfer-encoding")) {
                        option("header", "$name: $value")
                    }
                }
                request.body?.contentType()?.takeIf { request.header("Content-Type") == null }?.let {
                    option("header", "Content-Type: $it")
                }
                uploadFile?.let { option("data-binary", "@${it.absolutePath}") }
                option("dump-header", headersFile.absolutePath)
                option("output", bodyFile.absolutePath)
                option("write-out", "%{http_code}\\n%{http_version}\\n")
            }
            // Tokens and OAuth form data never appear in process arguments or logs.
            process = startProcess(ProcessBuilder(executable, "--disable", "--config", "-")
                .redirectOutput(metaFile).redirectError(errorFile))
            process.outputStream.bufferedWriter().use { it.write(config) }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                if (chain.call().isCanceled()) throw IOException("Canceled")
                if (System.nanoTime() >= deadline) throw SocketTimeoutException("HTTP/3 request timed out")
                if (bodyFile.length() > MAX_RESPONSE_BYTES) throw IOException("HTTP/3 response exceeds size limit")
            }
            if (chain.call().isCanceled()) throw IOException("Canceled")
            val exitCode = process.exitValue()
            if (exitCode != 0) {
                if (fallbackOnConnectivityFailure && replaySafe && exitCode in FALLBACK_EXIT_CODES) {
                    throw QuicUnavailable("QUIC 连接失败（curl $exitCode）")
                }
                // Avoid copying curl stderr: it can contain a private URL or credentials.
                throw IOException("curl HTTP/3 failed (exit=$exitCode); check UDP:443 connectivity")
            }
            val metadata = metaFile.readText().trim().lines()
            val code = metadata.firstOrNull()?.toIntOrNull() ?: throw IOException("Missing HTTP/3 response status")
            if (metadata.getOrNull(1) != "3") throw IOException("HTTP/3 was not negotiated")
            if (bodyFile.length() > MAX_RESPONSE_BYTES) throw IOException("HTTP/3 response exceeds size limit")
            val headers = parseHeaders(headersFile.readText())
            val bytes = if (request.method == "HEAD") ByteArray(0) else bodyFile.readBytes()
            return Response.Builder().request(request).protocol(Protocol.QUIC).code(code).message("")
                .headers(headers).body(bytes.toResponseBody(headers["Content-Type"]?.toMediaTypeOrNull()))
                .sentRequestAtMillis(started).receivedResponseAtMillis(System.currentTimeMillis()).build()
        } catch (failure: QuicUnavailable) {
            fallbackReason = failure.message.orEmpty()
        } catch (failure: SocketTimeoutException) {
            if (!fallbackOnConnectivityFailure || !replaySafe || chain.call().isCanceled()) throw failure
            fallbackReason = "QUIC 超时"
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("HTTP/3 request interrupted").apply { initCause(e) }
        } finally {
            process?.let { child ->
                child.destroyForcibly()
                // Reap the child before deleting files it may still be writing.
                runCatching { child.waitFor(1, TimeUnit.SECONDS) }
            }
            directory.deleteRecursively()
        }
        if (chain.call().isCanceled()) throw IOException("Canceled")
        markCooldown(request.url.host, clockMillis())
        return chain.proceed(request.withQuicFallback(fallbackReason))
    }

    private class QuicUnavailable(reason: String) : IOException(reason)

    companion object {
        private const val MAX_RESPONSE_BYTES = 10L * 1024 * 1024
        private const val FAST_FAIL_CONNECT_TIMEOUT_MS = 4_000
        internal const val COOLDOWN_MS = 5L * 60L * 1000L
        // No certificate or handshake verification errors in this list.
        private val FALLBACK_EXIT_CODES = setOf(6, 7, 28, 52, 55, 56, 95)
        private val cooldownByHost = java.util.concurrent.ConcurrentHashMap<String, Long>()

        private fun isInCooldown(host: String, nowMs: Long): Boolean =
            (cooldownByHost[host] ?: 0) > nowMs

        private fun markCooldown(host: String, nowMs: Long) {
            cooldownByHost[host] = nowMs + COOLDOWN_MS
        }

        internal fun resetCooldownForTest() = cooldownByHost.clear()

        internal fun quote(value: String): String = "\"" + value.replace("\\", "\\\\")
            .replace("\"", "\\\"").replace("\r", "\\r").replace("\n", "\\n") + "\""

        internal fun parseHeaders(raw: String): Headers {
            val builder = Headers.Builder()
            raw.replace("\r\n", "\n").trim().split(Regex("\n\n+")).last().lineSequence().drop(1).forEach { line ->
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val name = line.substring(0, colon)
                    if (!name.equals("content-encoding", true) && !name.equals("content-length", true)) {
                        builder.add(name, line.substring(colon + 1).trim())
                    }
                }
            }
            return builder.build()
        }
    }
}
