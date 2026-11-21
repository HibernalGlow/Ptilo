package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberPtiloExternalOpener(): PtiloExternalOpener = remember { JvmPtiloExternalOpener() }

private class JvmPtiloExternalOpener : PtiloExternalOpener {
    override val supportsCustomProgramPath: Boolean = true

    private val isMac: Boolean
        get() = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

    private val isWindows: Boolean
        get() = System.getProperty("os.name").orEmpty().lowercase().contains("win")

    override suspend fun pickProgram(title: String): String? = withContext(Dispatchers.IO) {
        if (isMac) {
            val escapedTitle = title.replace("\"", "\\\"")
            val macPicked = runCatching {
                val process = ProcessBuilder(
                    "osascript",
                    "-e",
                    "POSIX path of (choose application with prompt \"$escapedTitle\")"
                ).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                val exit = process.waitFor()
                if (exit == 0 && output.isNotBlank()) output.trimEnd('/') else null
            }.getOrNull()
            if (!macPicked.isNullOrBlank()) return@withContext macPicked
        }

        withContext(Dispatchers.Main) {
            runCatching {
                val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
                    if (isMac && File("/Applications").isDirectory) {
                        directory = "/Applications"
                    }
                    isVisible = true
                }
                val dir = dialog.directory ?: return@runCatching null
                val file = dialog.file ?: return@runCatching null
                File(dir, file).absolutePath
            }.getOrNull()
        }
    }

    override suspend fun openFile(
        fileName: String,
        bytes: ByteArray,
        mimeType: String,
        programPath: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val tempDir = File(System.getProperty("java.io.tmpdir"), "ptilo_external_open").apply { mkdirs() }
            val targetFile = File(tempDir, fileName)
            targetFile.writeBytes(bytes)
            launchTarget(targetFile.absolutePath, isUrl = false, programPath = programPath)
        }
    }

    override suspend fun openUrl(
        url: String,
        programPath: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            launchTarget(url, isUrl = true, programPath = programPath)
        }
    }

    private fun launchTarget(target: String, isUrl: Boolean, programPath: String?) {
        val customProgram = programPath?.trim()?.takeIf { it.isNotBlank() }
        if (customProgram != null) {
            val programFile = File(customProgram)
            require(programFile.exists()) { "指定的程序不存在：$customProgram" }
            if (isMac) {
                val args = if (customProgram.endsWith(".app", ignoreCase = true) || programFile.isDirectory) {
                    listOf("open", "-a", customProgram, target)
                } else {
                    listOf(customProgram, target)
                }
                ProcessBuilder(args).start()
            } else {
                ProcessBuilder(customProgram, target).start()
            }
            return
        }

        if (Desktop.isDesktopSupported()) {
            val desktop = Desktop.getDesktop()
            if (isUrl && desktop.isSupported(Desktop.Action.BROWSE)) {
                desktop.browse(URI(target))
                return
            }
            if (!isUrl && desktop.isSupported(Desktop.Action.OPEN)) {
                desktop.open(File(target))
                return
            }
        }

        when {
            isMac -> ProcessBuilder("open", target).start()
            isWindows -> ProcessBuilder("cmd", "/c", "start", "", target).start()
            else -> ProcessBuilder("xdg-open", target).start()
        }
    }
}
