package org.nsh07.pomodoro.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.reader.ReaderPreferences
import org.ptilo.core.domain.reader.ReaderUtterance

@Composable
internal actual fun rememberReaderPlatform(): ReaderPlatform {
    val context = LocalContext.current
    val pending = remember { AndroidReaderImport() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pending.continuation?.let { continuation ->
            pending.continuation = null
            if (continuation.isActive) continuation.resume(uri?.toString())
        }
    }
    val platform = remember(context) { AndroidReaderPlatform(context.applicationContext) {
        val uri = suspendCancellableCoroutine<String?> { continuation ->
            check(pending.continuation == null) { "文件选择器已打开" }
            pending.continuation = continuation
            continuation.invokeOnCancellation { if (pending.continuation === continuation) pending.continuation = null }
            launcher.launch(arrayOf("text/plain", "text/*"))
        } ?: return@AndroidReaderPlatform null
        withContext(Dispatchers.IO) {
            val parsed = android.net.Uri.parse(uri)
            val name = context.contentResolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor: Cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "本地小说"
            val bytes = context.contentResolver.openInputStream(parsed)?.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val size = stream.read(buffer)
                    if (size < 0) break
                    require(output.size() + size <= 32 * 1024 * 1024) { "TXT 文件超过 32 MiB" }
                    output.write(buffer, 0, size)
                }
                output.toByteArray()
            } ?: error("无法打开文件")
            ReaderImportedText(uri, name.removeSuffix(".txt"), decodeReaderTxt(bytes))
        }
    } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(platform, owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) platform.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); pending.continuation?.cancel(); platform.dispose() }
    }
    return platform
}
private class AndroidReaderImport { var continuation: CancellableContinuation<String?>? = null }
private class AndroidReaderPlatform(context: Context, private val pick: suspend () -> ReaderImportedText?) : ReaderPlatform {
    override val speech = MutableStateFlow(ReaderSpeechState())
    override val speechAvailable = true
    override val supportsBrightness = true
    override val supportsFullscreen = true
    override val supportsKeepScreen = true
    private val handler = Handler(Looper.getMainLooper())
    private var ready = false
    private var disposed = false
    private var engine: TextToSpeech? = null
    private var segments = emptyList<ReaderUtterance>()
    private var index = 0
    private var generation = 0
    private var preferences = ReaderPreferences()
    init {
        engine = TextToSpeech(context) { status -> handler.post {
            if (!disposed) {
                ready = status == TextToSpeech.SUCCESS
                if (ready && speech.value.status == "preparing") play()
                else if (!ready) speech.value = ReaderSpeechState("error", error = "系统 TTS 初始化失败，请安装语音引擎")
            }
        } }
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) { handler.post {
                if (!disposed && id == "$generation:$index" && speech.value.status == "playing") { index++; play() }
            } }
            @Deprecated("Platform callback")
            override fun onError(id: String?) { handler.post {
                if (!disposed && id == "$generation:$index") speech.value = ReaderSpeechState("error", error = "系统朗读失败，请检查语音数据")
            } }
        })
    }
    override suspend fun importTxt() = pick()
    override fun speak(segments: List<ReaderUtterance>, preferences: ReaderPreferences) {
        stop(); this.segments = segments; this.preferences = preferences; index = 0
        resume()
    }
    override fun resume() {
        if (disposed || segments.isEmpty()) return
        if (!ready) speech.value = ReaderSpeechState("preparing") else play()
    }
    private fun play() {
        val segment = segments.getOrNull(index) ?: run { speech.value = ReaderSpeechState(); return }
        val locale = if (preferences.speechLocale.isNotBlank()) Locale.forLanguageTag(preferences.speechLocale)
            else if (segments.take(5).any { it.text.any { char -> char in '\u3040'..'\u30ff' } }) Locale.JAPAN else Locale.getDefault()
        val result = engine?.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            speech.value = ReaderSpeechState("error", error = "系统未安装 ${locale.displayName} 语音数据"); return
        }
        engine?.setSpeechRate(preferences.speechRate)
        engine?.setPitch(preferences.speechPitch)
        speech.value = ReaderSpeechState("playing", segment.start, segment.end)
        if (engine?.speak(segment.text, TextToSpeech.QUEUE_FLUSH, null, "$generation:$index") == TextToSpeech.ERROR)
            speech.value = ReaderSpeechState("error", error = "无法启动系统朗读")
    }
    override fun skipPrevious() {
        if (disposed || segments.isEmpty()) return
        generation++
        engine?.stop()
        index = (index - 1).coerceAtLeast(0)
        if (ready) play() else speech.value = ReaderSpeechState("preparing")
    }
    override fun skipNext() {
        if (disposed || segments.isEmpty()) return
        generation++
        engine?.stop()
        index = (index + 1).coerceAtMost(segments.lastIndex)
        if (ready) play() else speech.value = ReaderSpeechState("preparing")
    }
    override fun updateSpeechPreferences(preferences: ReaderPreferences) {
        this.preferences = preferences
        if (speech.value.status == "playing" && ready) {
            generation++
            engine?.stop()
            play()
        }
    }
    override fun pause() {
        if (speech.value.status !in listOf("playing", "preparing")) return
        generation++; engine?.stop()
        val seg = segments.getOrNull(index)
        speech.value = ReaderSpeechState("paused", seg?.start, seg?.end)
    }
    override fun stop() {
        generation++; engine?.stop(); segments = emptyList(); index = 0; speech.value = ReaderSpeechState()
    }
    override fun dispose() { disposed = true; stop(); engine?.shutdown(); engine = null }
}
private tailrec fun Context.readerActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.readerActivity()
    else -> null
}
@Composable
internal actual fun ReaderWindowEffect(platform: ReaderPlatform, preferences: ReaderPreferences, chromeVisible: Boolean) {
    val activity = LocalContext.current.readerActivity()
    DisposableEffect(activity, preferences.keepScreenOn, preferences.brightness, preferences.fullscreen, chromeVisible) {
        val window = activity?.window
        val oldBrightness = window?.attributes?.screenBrightness
        val oldKeep = window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val oldBehavior = controller?.systemBarsBehavior
        val insets = window?.decorView?.let(ViewCompat::getRootWindowInsets)
        val barsWereVisible = insets?.isVisible(WindowInsetsCompat.Type.systemBars()) ?: true
        if (window != null) {
            if (preferences.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = preferences.brightness }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (preferences.fullscreen && !chromeVisible) controller?.hide(WindowInsetsCompat.Type.systemBars())
            else controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null) {
                if (oldKeep) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.attributes = window.attributes.apply { screenBrightness = oldBrightness ?: -1f }
                oldBehavior?.let { controller?.systemBarsBehavior = it }
                if (barsWereVisible) controller?.show(WindowInsetsCompat.Type.systemBars()) else controller?.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
