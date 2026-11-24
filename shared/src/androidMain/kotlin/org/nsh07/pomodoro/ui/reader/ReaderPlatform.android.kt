package org.nsh07.pomodoro.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.database.Cursor
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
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
    val platform = remember(context) {
        AndroidReaderPlatform(context.applicationContext) {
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
        }
    }

    DisposableEffect(platform) {
        onDispose {
            pending.continuation?.cancel()
            platform.dispose()
        }
    }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, platform) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) platform.pause()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    return platform
}

private class AndroidReaderImport { var continuation: CancellableContinuation<String?>? = null }

private fun resolveLocale(speechLocale: String, sampleText: String): Locale {
    if (speechLocale.isNotBlank()) {
        return when (speechLocale.lowercase()) {
            "zh", "zh-cn", "zh_cn", "zh-hans" -> Locale.SIMPLIFIED_CHINESE
            "zh-tw", "zh_tw", "zh-hant" -> Locale.TRADITIONAL_CHINESE
            "ja", "ja-jp", "ja_jp" -> Locale.JAPAN
            "en", "en-us", "en_us" -> Locale.US
            else -> Locale.forLanguageTag(speechLocale)
        }
    }
    return if (sampleText.any { it in '\u3040'..'\u309F' || it in '\u30A0'..'\u30FF' }) {
        Locale.JAPAN
    } else {
        Locale.getDefault()
    }
}

private class AndroidReaderPlatform(
    private val context: Context,
    private val pick: suspend () -> ReaderImportedText?
) : ReaderPlatform {
    override val speech = MutableStateFlow(ReaderSpeechState())
    override val speechAvailable = true
    override val supportsBrightness = true
    override val supportsFullscreen = true
    override val supportsKeepScreen = true

    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var audioFocusListener: AudioManager.OnAudioFocusChangeListener? = null
    private var hasAudioFocus = false
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private var ready = false
    private var initializing = false
    private var disposed = false
    private var engine: TextToSpeech? = null
    private var segments = emptyList<ReaderUtterance>()
    private var index = 0
    private var generation = 0
    private var preferences = ReaderPreferences()

    init {
        initEngine()
    }

    private fun initEngine() {
        if (disposed || initializing) return
        initializing = true
        try {
            engine = TextToSpeech(context) { status ->
                handler.post {
                    initializing = false
                    if (!disposed) {
                        if (status == TextToSpeech.SUCCESS) {
                            onEngineReady()
                        } else {
                            ready = false
                            speech.value = ReaderSpeechState("error", error = "系统 TTS 初始化失败，请检查语音引擎或权限")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            initializing = false
            ready = false
            speech.value = ReaderSpeechState("error", error = "启动 TTS 服务失败: ${e.message}")
        }
    }

    private fun onEngineReady() {
        ready = true
        engine?.setAudioAttributes(audioAttributes)
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                handler.post {
                    if (!disposed && id == "$generation:$index" && speech.value.status == "playing") {
                        val segment = segments.getOrNull(index)
                        if (segment != null) {
                            speech.value = ReaderSpeechState("playing", segment.start, segment.end)
                        }
                    }
                }
            }

            override fun onDone(id: String?) {
                handler.post {
                    if (!disposed && id == "$generation:$index" && speech.value.status == "playing") {
                        index++
                        play()
                    }
                }
            }

            @Deprecated("Platform callback")
            override fun onError(id: String?) {
                handler.post {
                    if (!disposed && id == "$generation:$index") {
                        speech.value = ReaderSpeechState("error", error = "系统朗读失败，请检查语音数据")
                    }
                }
            }

            override fun onError(id: String?, errorCode: Int) {
                handler.post {
                    if (!disposed && id == "$generation:$index") {
                        val desc = when (errorCode) {
                            TextToSpeech.ERROR_SYNTHESIS -> "语音合成错误"
                            TextToSpeech.ERROR_SERVICE -> "TTS 服务错误"
                            TextToSpeech.ERROR_OUTPUT -> "音频输出失败"
                            TextToSpeech.ERROR_NETWORK -> "网络超时或离线"
                            TextToSpeech.ERROR_NETWORK_TIMEOUT -> "网络超时"
                            TextToSpeech.ERROR_INVALID_REQUEST -> "无效的朗读请求"
                            TextToSpeech.ERROR_NOT_INSTALLED_YET -> "语音包尚未安装完成"
                            else -> "系统朗读失败(代码 $errorCode)"
                        }
                        speech.value = ReaderSpeechState("error", error = desc)
                    }
                }
            }

            override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) {
                handler.post {
                    if (!disposed && id == "$generation:$index" && speech.value.status == "playing") {
                        val segment = segments.getOrNull(index)
                        if (segment != null && start in 0 until segment.text.length && end in (start + 1)..segment.text.length) {
                            val highlightStart = segment.start + start
                            val highlightEnd = segment.start + end
                            speech.value = ReaderSpeechState("playing", highlightStart, highlightEnd)
                        }
                    }
                }
            }
        })
        if (speech.value.status == "preparing") {
            play()
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true
        val manager = audioManager ?: return false
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            handler.post {
                if (disposed) return@post
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> stop()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> pause()
                }
            }
        }
        audioFocusListener = listener
        val result = if (Build.VERSION.SDK_INT >= 26) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(audioAttributes)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener(listener, handler)
                .build()
            audioFocusRequest = request
            manager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasAudioFocus) abandonAudioFocus()
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= 26) {
            audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioFocusListener?.let { audioManager?.abandonAudioFocus(it) }
        }
        audioFocusListener = null
        hasAudioFocus = false
    }

    override suspend fun importTxt() = pick()

    override fun speak(segments: List<ReaderUtterance>, preferences: ReaderPreferences) {
        stop()
        this.segments = segments
        this.preferences = preferences
        index = 0
        resume()
    }

    override fun resume() {
        if (disposed || segments.isEmpty()) return
        if (engine == null) {
            speech.value = ReaderSpeechState("preparing")
            initEngine()
            return
        }
        if (!ready) speech.value = ReaderSpeechState("preparing") else play()
    }

    private fun play() {
        val segment = segments.getOrNull(index) ?: run {
            abandonAudioFocus()
            speech.value = ReaderSpeechState()
            return
        }
        val sample = segments.take(5).joinToString("") { it.text }
        val targetLocale = resolveLocale(preferences.speechLocale, sample)
        var activeLocale = targetLocale
        var setRes = engine?.setLanguage(activeLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
        if (setRes == TextToSpeech.LANG_MISSING_DATA || setRes == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = if (activeLocale != Locale.getDefault()) Locale.getDefault() else Locale.SIMPLIFIED_CHINESE
            val fallbackRes = engine?.setLanguage(fallback) ?: TextToSpeech.LANG_NOT_SUPPORTED
            if (fallbackRes != TextToSpeech.LANG_MISSING_DATA && fallbackRes != TextToSpeech.LANG_NOT_SUPPORTED) {
                activeLocale = fallback
            } else {
                abandonAudioFocus()
                speech.value = ReaderSpeechState("error", error = "系统未安装 ${targetLocale.displayName} 语音数据，请在系统设置中下载")
                return
            }
        }
        engine?.setSpeechRate(preferences.speechRate)
        engine?.setPitch(preferences.speechPitch)

        if (!requestAudioFocus()) {
            speech.value = ReaderSpeechState("paused", segment.start, segment.end)
            return
        }
        speech.value = ReaderSpeechState("playing", segment.start, segment.end)
        val params = Bundle()
        val speakResult = engine?.speak(segment.text, TextToSpeech.QUEUE_FLUSH, params, "$generation:$index")
        if (speakResult == TextToSpeech.ERROR) {
            abandonAudioFocus()
            speech.value = ReaderSpeechState("error", error = "无法启动系统朗读")
        }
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
        generation++
        engine?.stop()
        abandonAudioFocus()
        val seg = segments.getOrNull(index)
        speech.value = ReaderSpeechState("paused", seg?.start, seg?.end)
    }

    override fun stop() {
        generation++
        engine?.stop()
        abandonAudioFocus()
        segments = emptyList()
        index = 0
        speech.value = ReaderSpeechState()
    }

    override fun dispose() {
        disposed = true
        stop()
        engine?.shutdown()
        engine = null
    }

    override fun openTtsSettings() {
        try {
            val intent = Intent("com.android.settings.TTS_SETTINGS").apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (_: Exception) {}
        }
    }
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
        if (window != null) {
            if (preferences.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = preferences.brightness }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            // 始终保护系统状态栏不进入彻底全屏，沉浸模式仅隐藏底部导航栏
            controller?.show(WindowInsetsCompat.Type.statusBars())
            if (preferences.fullscreen && !chromeVisible) controller?.hide(WindowInsetsCompat.Type.navigationBars())
            else controller?.show(WindowInsetsCompat.Type.navigationBars())
        }
        onDispose {
            if (window != null) {
                if (oldKeep) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.attributes = window.attributes.apply { screenBrightness = oldBrightness ?: -1f }
                oldBehavior?.let { controller?.systemBarsBehavior = it }
                controller?.show(WindowInsetsCompat.Type.statusBars())
                controller?.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}
