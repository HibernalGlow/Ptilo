package org.ptilo.core.application

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal actual fun writeIllustrationCaption(path: String, text: String, replace: Boolean): Long {
    val target = File(path).absoluteFile.toPath()
    Files.createDirectories(target.parent)
    val staging = Files.createTempFile(target.parent, ".ptilo-caption-", ".tmp")
    try {
        val bytes = text.encodeToByteArray()
        Files.write(staging, bytes)
        if (replace) {
            try {
                Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } else {
            Files.move(staging, target)
        }
        return bytes.size.toLong()
    } finally {
        Files.deleteIfExists(staging)
    }
}
