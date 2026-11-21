package org.ptilo.infrastructure.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** PiXEz's verified, direct AliDNS bootstrap for Cloudflare's Pixiv ECH front. */
internal object PixivEchConfigSource {
    private val client = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()
    private val request = Request.Builder()
        .url("https://223.5.5.5/resolve?name=cloudflare-ech.com&type=HTTPS")
        .header("Accept", "application/json")
        .build()
    private val json = Json { ignoreUnknownKeys = true }
    private val echParam = Regex("""(?:^|\s)ech=(?:"([^"\s]+)"|([^"\s]+))(?=\s|$)""")
    private var cached: Pair<ByteArray, Long>? = null
    private var retryAtNanos: Long? = null

    @Synchronized
    fun get(): ByteArray {
        val now = System.nanoTime()
        cached?.takeIf { now - it.second < 0 }?.let { return it.first }
        if (retryAtNanos?.let { now - it < 0 } == true) throw IOException("ECH 配置暂不可用")
        try {
            return client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("ECH 配置查询 HTTP ${response.code}")
                val configBody = response.peekBody(65_537).string()
                val (bytes, ttl) = parse(configBody) ?: throw IOException("没有有效的 ECH 配置")
                cached = bytes to (System.nanoTime() + TimeUnit.SECONDS.toNanos(ttl))
                retryAtNanos = null
                bytes
            }
        } catch (failure: IOException) {
            retryAtNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
            throw failure
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    internal fun parse(body: String): Pair<ByteArray, Long>? {
        if (body.length > 65_536) return null
        val answers = runCatching { json.decodeFromString<AnswerSet>(body).Answer }.getOrNull() ?: return null
        return answers.firstNotNullOfOrNull { answer ->
            if (answer.type != 65 || answer.name.trimEnd('.') != "cloudflare-ech.com") return@firstNotNullOfOrNull null
            val match = echParam.find(answer.data) ?: return@firstNotNullOfOrNull null
            val bytes = runCatching { Base64.decode(match.groupValues[1].ifEmpty { match.groupValues[2] }) }.getOrNull()
                ?: return@firstNotNullOfOrNull null
            val length = bytes.takeIf { it.size > 2 }?.let { ((it[0].toInt() and 255) shl 8) or (it[1].toInt() and 255) }
            if (length != bytes.size - 2) return@firstNotNullOfOrNull null
            bytes to answer.TTL.coerceIn(0, 300)
        }
    }

    @Serializable
    private data class AnswerSet(val Answer: List<Answer> = emptyList())

    @Serializable
    private data class Answer(val name: String = "", val TTL: Long = 0, val type: Int = 0, val data: String = "")
}
