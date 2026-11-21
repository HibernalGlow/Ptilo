package org.nsh07.pomodoro.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.reader.ReaderPreferences
import org.ptilo.core.domain.reader.ReaderUtterance

@Composable
internal actual fun rememberReaderPlatform(): ReaderPlatform {
    val scope = rememberCoroutineScope()
    val platform = remember { DesktopReaderPlatform(scope) }
    DisposableEffect(platform) { onDispose { platform.dispose() } }
    return platform
}

private class DesktopReaderPlatform(private val scope: CoroutineScope) : ReaderPlatform {
    private val executable = if (System.getProperty("os.name").contains("Mac", true)) File("/usr/bin/say").takeIf { it.canExecute() }
        else listOf("/usr/bin/espeak-ng", "/usr/local/bin/espeak-ng", "/usr/bin/espeak", "/usr/local/bin/espeak").map(::File).firstOrNull { it.canExecute() }
    override val speech = MutableStateFlow(ReaderSpeechState())
    override val speechAvailable = executable != null
    override val supportsBrightness = false
    override val supportsFullscreen = false
    override val supportsKeepScreen = File("/usr/bin/caffeinate").canExecute()
    private var job: Job? = null
    @Volatile private var process: Process? = null
    private var segments: List<ReaderUtterance> = emptyList()
    private var index = 0
    private var preferences = ReaderPreferences()
    private var generation = 0

    override suspend fun importTxt(): ReaderImportedText? {
        val path = withContext(Dispatchers.Swing) {
            val dialog = FileDialog(null as Frame?, "导入 TXT 小说", FileDialog.LOAD)
            try {
                dialog.setFilenameFilter { _, name -> name.endsWith(".txt", true) }
                dialog.isVisible = true
                dialog.file?.let { File(dialog.directory, it) }
            } finally { dialog.dispose() }
        } ?: return null
        return withContext(Dispatchers.IO) {
            require(path.length() <= 32 * 1024 * 1024) { "TXT 文件超过 32 MiB" }
            ReaderImportedText(path.canonicalPath, path.nameWithoutExtension, decodeReaderTxt(path.readBytes()))
        }
    }

    override fun speak(segments: List<ReaderUtterance>, preferences: ReaderPreferences) {
        stop()
        this.segments = segments
        this.preferences = preferences
        index = 0
        resume()
    }

    override fun resume() {
        val executable = executable ?: run { speech.value = ReaderSpeechState("error", error = "未安装系统朗读程序"); return }
        if (job?.isActive == true || index >= segments.size) return
        val ticket = ++generation
        speech.value = ReaderSpeechState("playing", segments[index].start, segments[index].end)
        job = scope.launch(Dispatchers.IO) {
            try {
                while (index < segments.size) {
                    ensureActive()
                    val segment = segments[index]
                    speech.value = ReaderSpeechState("playing", segment.start, segment.end)
                    val args = if (executable.name == "say") listOf(executable.path, "-r", (175 * preferences.speechRate).toInt().toString(), "-f", "-")
                        else buildList {
                            add(executable.path); add("-s"); add((175 * preferences.speechRate).toInt().toString())
                            if (preferences.speechLocale.isNotBlank()) { add("-v"); add(preferences.speechLocale) }
                            add("--stdin")
                        }
                    val child = ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
                    if (ticket != generation) { child.destroyForcibly(); return@launch }
                    process = child
                    child.outputStream.bufferedWriter().use { it.write(segment.text) }
                    val code = child.waitFor()
                    ensureActive()
                    check(code == 0) { "系统朗读程序退出码 $code" }
                    index++
                }
                speech.value = ReaderSpeechState()
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) { if (ticket == generation) speech.value = ReaderSpeechState("error", error = error.message) }
            finally { if (ticket == generation) { process?.destroyForcibly(); process = null } }
        }
    }

    override fun skipPrevious() {
        if (segments.isEmpty()) return
        pause()
        index = (index - 1).coerceAtLeast(0)
        resume()
    }

    override fun skipNext() {
        if (segments.isEmpty()) return
        pause()
        index = (index + 1).coerceAtMost(segments.lastIndex)
        resume()
    }

    override fun updateSpeechPreferences(preferences: ReaderPreferences) {
        this.preferences = preferences
        if (speech.value.status == "playing") {
            pause()
            resume()
        }
    }

    override fun pause() {
        generation++
        job?.cancel(); job = null
        process?.destroyForcibly(); process = null
        val seg = segments.getOrNull(index)
        speech.value = ReaderSpeechState("paused", seg?.start, seg?.end)
    }

    override fun stop() {
        pause(); segments = emptyList(); index = 0
        speech.value = ReaderSpeechState()
    }

    override fun dispose() = stop()
}

@Composable
internal actual fun ReaderWindowEffect(platform: ReaderPlatform, preferences: ReaderPreferences, chromeVisible: Boolean) {
    DisposableEffect(preferences.keepScreenOn) {
        val inhibitor = if (preferences.keepScreenOn && platform.supportsKeepScreen) {
            try { ProcessBuilder("/usr/bin/caffeinate", "-d", "-i").start() } catch (_: Exception) { null }
        } else null
        onDispose { inhibitor?.destroy() }
    }
}
