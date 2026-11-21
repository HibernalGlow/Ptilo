package org.nsh07.pomodoro.ui.reader

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import org.ptilo.core.domain.PlatformFileSystem

internal actual fun readerStorageKey(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

internal actual fun readerAtomicWrite(fs: PlatformFileSystem, path: String, text: String) {
    val temporary = "$path.tmp"
    fs.writeText(temporary, text)
    try {
        Files.move(Paths.get(temporary), Paths.get(path), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(Paths.get(temporary), Paths.get(path), StandardCopyOption.REPLACE_EXISTING)
    } finally {
        fs.deleteFile(temporary)
    }
}

internal fun decodeReaderTxt(bytes: ByteArray): String {
    require(bytes.size <= 32 * 1024 * 1024) { "TXT 文件超过 32 MiB，请拆分后导入" }
    val charset = when {
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
        else -> {
            val utf8 = Charsets.UTF_8.newDecoder()
            try { utf8.decode(java.nio.ByteBuffer.wrap(bytes)); Charsets.UTF_8 }
            catch (_: java.nio.charset.CharacterCodingException) { charset("GB18030") }
        }
    }
    return String(bytes, charset).removePrefix("\uFEFF")
}
