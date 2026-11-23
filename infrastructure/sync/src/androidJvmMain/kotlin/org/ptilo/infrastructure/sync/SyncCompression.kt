package org.ptilo.infrastructure.sync

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * 统一的云同步压缩与紧凑序列化工具：
 * - 所有云同步通道（WebDAV / GitHub / 加密阅读与采集同步）统一使用紧凑 JSON + 最高压缩率 GZIP，显著节省云端空间与流量
 * - 解码时自动识别 GZIP 魔数（0x1F 0x8B）并无缝兼容旧版未压缩 JSON，同时强制解压体积上限防止压缩炸弹
 */
object SyncCompression {
    internal const val MAX_ENVELOPE_CLEAR_BYTES = 16 * 1024 * 1024

    @OptIn(ExperimentalSerializationApi::class)
    val compactJson: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = false
        explicitNulls = false
    }

    fun isGzip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()

    fun gzip(raw: ByteArray, level: Int = Deflater.BEST_COMPRESSION): ByteArray {
        val output = ByteArrayOutputStream(maxOf(64, raw.size / 4))
        object : GZIPOutputStream(output) {
            init {
                def.setLevel(level)
            }
        }.use { it.write(raw) }
        return output.toByteArray()
    }

    fun gunzip(compressed: ByteArray, maxClearBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(compressed)).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                require(output.size() + count <= maxClearBytes) { "同步数据解压后超出容量上限" }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    /** 若为 GZIP 载荷则解压，否则按旧版明文载荷直接校验体积后返回。 */
    fun decodeBytes(bytes: ByteArray, maxClearBytes: Int): ByteArray =
        if (isGzip(bytes)) {
            gunzip(bytes, maxClearBytes)
        } else {
            require(bytes.size <= maxClearBytes) { "同步数据超出容量上限" }
            bytes
        }

    fun <T> encodeJsonGzip(serializer: KSerializer<T>, value: T, maxClearBytes: Int): ByteArray {
        val plain = compactJson.encodeToString(serializer, value).encodeToByteArray()
        require(plain.size <= maxClearBytes) { "同步数据超出容量上限，本机记录未删除" }
        return gzip(plain)
    }

    fun <T> decodeJsonMaybeGzip(serializer: KSerializer<T>, bytes: ByteArray, maxClearBytes: Int): T {
        val clear = decodeBytes(bytes, maxClearBytes)
        return compactJson.decodeFromString(serializer, clear.decodeToString(throwOnInvalidSequence = true))
    }
}
