package org.ptilo.core.application

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal actual suspend fun writeImageKeywords(path: String, tags: List<String>): Boolean =
    withContext(Dispatchers.IO) {
        try {
            writeKeywords(path, tags)
        } catch (_: java.io.IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

private fun writeKeywords(path: String, tags: List<String>): Boolean {
    val image = File(path)
    if (!image.extension.equals("jpg", ignoreCase = true) && !image.extension.equals("jpeg", ignoreCase = true)) return false
    val segment = buildKeywordSegment(tags) ?: return false
    if (!image.isFile || image.length() > 32L * 1024 * 1024) return false
    val original = image.readBytes()
    if (original.size < 2 || original[0] != 0xff.toByte() || original[1] != 0xd8.toByte()) return false
    val signature = "http://ns.adobe.com/xap/1.0/".encodeToByteArray()
    val header = original.copyOfRange(0, minOf(original.size, 64 * 1024))
    if ((0..header.size - signature.size).any { offset ->
            signature.indices.all { header[offset + it] == signature[it] }
        }) return false
    val directory = image.absoluteFile.parentFile ?: return false
    if (directory.usableSpace < original.size.toLong() + segment.size + 4L * 1024 * 1024) return false
    val temporary = File.createTempFile(".ptilo-xmp-", ".tmp", directory)
    try {
        temporary.outputStream().use { output ->
            output.write(original, 0, 2)
            output.write(segment)
            output.write(original, 2, original.size - 2)
        }
        val permissions = runCatching { Files.getPosixFilePermissions(image.toPath()) }.getOrNull()
        if (permissions != null) Files.setPosixFilePermissions(temporary.toPath(), permissions)
        Files.setLastModifiedTime(temporary.toPath(), Files.getLastModifiedTime(image.toPath()))
        Files.move(temporary.toPath(), image.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        return true
    } finally {
        temporary.delete()
    }
}
