package org.ptilo.infrastructure.sync

import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

class ReadingSyncFailure(message: String) : IOException(message)

internal data class ReadingRemote(val bytes: ByteArray?, val etag: String?)

/** A separate binary WebDAV channel: never falls back to an unconditional write. */
internal class ReadingWebDavClient(
    baseUrl: String,
    remotePath: String,
    private val username: String,
    private val password: String,
    private val http: OkHttpClient = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(25, TimeUnit.SECONDS).build()
) {
    private val base = requireNotNull(baseUrl.trim().toHttpUrlOrNull()) { "WebDAV 地址无效" }.also {
        require(it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null) {
            "阅读同步需要 HTTPS WebDAV 地址"
        }
    }
    private val directoryNames = remotePath.split('/').filter { it.isNotBlank() }.dropLast(1) + "ptilo-reading-v1"
    private val directory = base.newBuilder().apply {
        directoryNames.forEach { segment ->
            require(segment != "." && segment != "..") { "WebDAV 路径无效" }
            addPathSegment(segment)
        }
    }.build()
    private val binary = "application/octet-stream".toMediaType()
    private var verified = false

    fun pull(name: String): ReadingRemote = execute(resource(name), "GET") { response ->
        when (response.code) {
            404 -> ReadingRemote(null, null)
            200 -> {
                val etag = response.header("ETag")?.takeIf(::isStrong)
                if (etag == null) throw ReadingSyncFailure("WebDAV 未返回强 ETag，阅读数据未被覆盖")
                val body = response.body
                val source = body.source()
                if (source.request(MAX_READING_SYNC_BYTES.toLong() + 1)) throw ReadingSyncFailure("阅读同步数据超出容量上限")
                ReadingRemote(source.readByteArray(), etag)
            }
            else -> throw ReadingSyncFailure("阅读同步拉取失败（HTTP ${response.code}）")
        }
    }

    fun push(name: String, bytes: ByteArray, etag: String?): Boolean {
        ensureVerified()
        return when (val code = put(resource(name), bytes, etag)) {
            200, 201, 204 -> true
            412 -> false
            else -> throw ReadingSyncFailure("阅读同步上传失败（HTTP $code）")
        }
    }

    private fun ensureVerified() {
        if (verified) return
        var parent = base
        for (segment in directoryNames) {
            parent = parent.newBuilder().addPathSegment(segment).build()
            execute(parent, "MKCOL") { response ->
                if (response.code !in setOf(200, 201, 204, 405)) throw ReadingSyncFailure("无法创建阅读同步目录（HTTP ${response.code}）")
            }
        }
        // Verify actual precondition enforcement on an isolated probe, never on a user's data.
        val name = "probe-${UUID.randomUUID()}"
        val url = resource(name)
        val probe = byteArrayOf(0x54)
        try {
            require(put(url, probe, null) in setOf(200, 201, 204)) { "WebDAV 无法验证条件写入" }
            if (put(url, probe, null) != 412 || put(url, probe, "\"not-current\"") != 412) {
                throw ReadingSyncFailure("WebDAV 不支持可靠的条件写入，阅读记录仍保留在本机")
            }
            val etag = pull(name).etag ?: error("WebDAV 不支持强 ETag")
            require(put(url, probe, etag) in setOf(200, 201, 204)) { "WebDAV 无法验证更新条件" }
            verified = true
        } finally {
            runCatching { execute(url, "DELETE") {} }
        }
    }

    private fun isStrong(etag: String): Boolean = etag.length >= 2 && etag.startsWith('"') && etag.endsWith('"') &&
        etag.substring(1, etag.lastIndex).all { it == '!' || it in '#'..'~' || it in '\u0080'..'\u00ff' }
    private fun resource(name: String) = directory.newBuilder().addPathSegment(name).build()

    private fun put(url: HttpUrl, bytes: ByteArray, etag: String?): Int =
        execute(url, "PUT", bytes, etag) { it.code }

    private fun <T> execute(url: HttpUrl, method: String, data: ByteArray? = null, etag: String? = null, parse: (Response) -> T): T {
        val request = Request.Builder().url(url).method(method, data?.toRequestBody(binary)).apply {
            if (username.isNotEmpty() || password.isNotEmpty()) header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
            if (method == "PUT") {
                if (etag == null) header("If-None-Match", "*") else {
                    check(isStrong(etag))
                    header("If-Match", etag)
                }
            }
        }.build()
        return http.newCall(request).execute().use(parse)
    }
}
