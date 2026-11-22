package org.ptilo.infrastructure.sync

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private const val MAX_CLEAR_BYTES = 16 * 1024 * 1024
internal const val MAX_READING_SYNC_BYTES = 4 * 1024 * 1024
private const val NONCE_BYTES = 12
private const val TAG_BYTES = 16
private const val FORMAT: Byte = 1

/** A random recovery key, not a human password. Never written to the sync envelope. */
object ReadingSyncKey {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val random = SecureRandom()

    fun generate(): String = "pt1_" + encoder.encodeToString(ByteArray(32).also(random::nextBytes))
    fun isValid(value: String): Boolean = runCatching { decode(value); true }.getOrDefault(false)

    internal fun decode(value: String): SecretKeySpec {
        val key = value.trim()
        require(key.startsWith("pt1_") && key.length == 47) { "阅读同步密钥无效" }
        val bytes = decoder.decode(key.removePrefix("pt1_"))
        require(bytes.size == 32 && encoder.encodeToString(bytes) == key.removePrefix("pt1_")) { "阅读同步密钥无效" }
        return SecretKeySpec(bytes, "AES")
    }
}

internal class ReadingSyncCodec(recoveryKey: String) {
    private val key = ReadingSyncKey.decode(recoveryKey)
    private val random = SecureRandom()
    // Tolerate fields added by newer clients. FORMAT/namespace stay unchanged so existing cloud files remain readable.
    private val json = Json { ignoreUnknownKeys = true }

    private fun cipher(mode: Int, nonce: ByteArray, account: Long, resource: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
        updateAAD("ptilo-reading/$FORMAT/$account/$resource".encodeToByteArray())
    }

    fun <T> encode(serializer: KSerializer<T>, value: T, account: Long, resource: String): ByteArray {
        val plain = json.encodeToString(serializer, value).encodeToByteArray()
        require(plain.size <= MAX_CLEAR_BYTES) { "阅读同步数据超出容量上限，本机记录未删除" }
        val packed = ByteArrayOutputStream().apply { GZIPOutputStream(this).use { it.write(plain) } }.toByteArray()
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val bytes = byteArrayOf(FORMAT) + nonce + cipher(Cipher.ENCRYPT_MODE, nonce, account, resource).doFinal(packed)
        require(bytes.size <= MAX_READING_SYNC_BYTES) { "阅读同步数据超出容量上限，本机记录未删除" }
        return bytes
    }

    fun <T> decode(serializer: KSerializer<T>, bytes: ByteArray, account: Long, resource: String): T {
        require(bytes.size in (1 + NONCE_BYTES + TAG_BYTES)..MAX_READING_SYNC_BYTES && bytes.first() == FORMAT) {
            "阅读同步数据格式不支持"
        }
        val nonce = bytes.copyOfRange(1, 1 + NONCE_BYTES)
        val packed = try {
            cipher(Cipher.DECRYPT_MODE, nonce, account, resource).doFinal(bytes, 1 + NONCE_BYTES, bytes.size - 1 - NONCE_BYTES)
        } catch (_: javax.crypto.AEADBadTagException) {
            throw ReadingSyncFailure("无法解密云端记录，请核对恢复密钥；云端文件未被覆盖")
        }
        val output = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(packed)).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                require(output.size() + count <= MAX_CLEAR_BYTES) { "阅读同步数据超出容量上限" }
                output.write(buffer, 0, count)
            }
        }
        return json.decodeFromString(serializer, output.toByteArray().decodeToString(throwOnInvalidSequence = true))
    }
}
