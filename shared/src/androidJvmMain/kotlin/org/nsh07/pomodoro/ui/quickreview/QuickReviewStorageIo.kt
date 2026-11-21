package org.nsh07.pomodoro.ui.quickreview

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import org.ptilo.core.domain.PlatformFileSystem

internal actual fun quickReviewAtomicWrite(fs: PlatformFileSystem, path: String, text: String) {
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
