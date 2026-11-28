package org.nsh07.pomodoro.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.nsh07.pomodoro.MainActivity
import org.nsh07.pomodoro.R
import java.util.Locale

data class PtiloTtsPlaybackState(
    val active: Boolean = false,
    val playing: Boolean = false,
    val title: String = "",
    val author: String = "",
    val currentIndex: Int = 0,
    val totalParagraphs: Int = 0,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f
)

/**
 * 小说听书 Android 后台前台服务（M4）：
 * - 前台媒体播放服务 (`mediaPlayback`) + 通知栏控制（上一句 / 暂停继续 / 下一句 / 停止）；
 * - 完整音频焦点管理 (`AudioFocusRequest`)，来电/其他媒体抢占自动暂停，耳机拔出 (`ACTION_AUDIO_BECOMING_NOISY`) 自动暂停；
 * - 全流程异常捕获与状态同步，不拖垮主进程。
 */
class PtiloTtsPlaybackService : Service() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var noisyReceiverRegistered = false

    private var paragraphs: List<String> = emptyList()
    private var currentTitle: String = ""
    private var currentAuthor: String = ""
    private var currentIndex: Int = 0
    private var speechRate: Float = 1.0f
    private var pitch: Float = 1.0f
    private var isPlaying: Boolean = false
    private var pausedByTransientFocusLoss: Boolean = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientFocusLoss = false
                pausePlayback()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (isPlaying) {
                    pausedByTransientFocusLoss = true
                    pausePlayback()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    resumePlayback()
                }
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && isPlaying) {
                pausePlayback()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AUDIO_SERVICE) as? AudioManager
        ensureChannel()
        initTtsEngine()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val incomingParagraphs = intent.getStringArrayListExtra(EXTRA_PARAGRAPHS)?.filter { it.isNotBlank() }.orEmpty()
                if (incomingParagraphs.isNotEmpty()) {
                    paragraphs = incomingParagraphs
                    currentTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "小说听书" }
                    currentAuthor = intent.getStringExtra(EXTRA_AUTHOR).orEmpty()
                    currentIndex = intent.getIntExtra(EXTRA_START_INDEX, 0).coerceIn(0, paragraphs.lastIndex)
                    speechRate = intent.getFloatExtra(EXTRA_RATE, 1.0f).coerceIn(0.5f, 2.5f)
                    pitch = intent.getFloatExtra(EXTRA_PITCH, 1.0f).coerceIn(0.5f, 2.0f)
                    startPlayback()
                }
            }
            ACTION_TOGGLE -> {
                if (isPlaying) pausePlayback() else resumePlayback()
            }
            ACTION_PREV -> {
                if (paragraphs.isNotEmpty()) {
                    currentIndex = (currentIndex - 1).coerceAtLeast(0)
                    startPlayback()
                }
            }
            ACTION_NEXT -> {
                if (paragraphs.isNotEmpty()) {
                    if (currentIndex < paragraphs.lastIndex) {
                        currentIndex += 1
                        startPlayback()
                    } else {
                        stopPlaybackAndService()
                    }
                }
            }
            ACTION_STOP -> stopPlaybackAndService()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        abandonAudioFocus()
        unregisterNoisyReceiver()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
        _state.value = PtiloTtsPlaybackState()
        super.onDestroy()
    }

    private fun initTtsEngine() {
        runCatching {
            tts = TextToSpeech(applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.language = Locale.getDefault()
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            if (!isPlaying) return
                            if (currentIndex < paragraphs.lastIndex) {
                                currentIndex += 1
                                speakCurrentParagraph()
                            } else {
                                stopPlaybackAndService()
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            pausePlayback()
                        }
                    })
                    if (isPlaying && paragraphs.isNotEmpty()) {
                        speakCurrentParagraph()
                    }
                }
            }
        }
    }

    private fun startPlayback() {
        if (paragraphs.isEmpty()) return
        if (!requestAudioFocus()) return
        registerNoisyReceiver()
        isPlaying = true
        publishState()
        promoteOrUpdateNotification()
        if (ttsReady) {
            speakCurrentParagraph()
        }
    }

    private fun resumePlayback() {
        if (paragraphs.isEmpty()) {
            stopPlaybackAndService()
            return
        }
        startPlayback()
    }

    private fun pausePlayback() {
        isPlaying = false
        runCatching { tts?.stop() }
        publishState()
        promoteOrUpdateNotification()
    }

    private fun stopPlaybackAndService() {
        isPlaying = false
        pausedByTransientFocusLoss = false
        runCatching { tts?.stop() }
        abandonAudioFocus()
        unregisterNoisyReceiver()
        _state.value = PtiloTtsPlaybackState()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun speakCurrentParagraph() {
        val text = paragraphs.getOrNull(currentIndex) ?: return
        publishState()
        promoteOrUpdateNotification()
        runCatching {
            tts?.setSpeechRate(speechRate)
            tts?.setPitch(pitch)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ptilo_tts_$currentIndex")
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        if (hasAudioFocus) return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (!hasAudioFocus) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(audioFocusListener)
        }
        hasAudioFocus = false
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        runCatching {
            registerReceiver(becomingNoisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(becomingNoisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "小说听书朗读",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "控制后台小说 TTS 朗读播放、暂停与切段"
                setShowBadge(false)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun promoteOrUpdateNotification() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val statusText = buildString {
            if (currentAuthor.isNotBlank()) append("$currentAuthor · ")
            append(if (isPlaying) "正在朗读" else "已暂停")
            if (paragraphs.isNotEmpty()) append(" · 第 ${currentIndex + 1}/${paragraphs.size} 段")
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.tomato_logo_notification)
            .setContentTitle(currentTitle.ifBlank { "小说听书" })
            .setContentText(statusText)
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(0, "上一句", actionPendingIntent(ACTION_PREV, 1))
            .addAction(0, if (isPlaying) "暂停" else "继续", actionPendingIntent(ACTION_TOGGLE, 2))
            .addAction(0, "下一句", actionPendingIntent(ACTION_NEXT, 3))
            .addAction(0, "停止", actionPendingIntent(ACTION_STOP, 4))
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, PtiloTtsPlaybackService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun publishState() {
        _state.value = PtiloTtsPlaybackState(
            active = paragraphs.isNotEmpty(),
            playing = isPlaying,
            title = currentTitle,
            author = currentAuthor,
            currentIndex = currentIndex,
            totalParagraphs = paragraphs.size,
            speechRate = speechRate,
            pitch = pitch
        )
    }

    companion object {
        private const val CHANNEL_ID = "ptilo_tts_playback"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_PLAY = "org.nsh07.pomodoro.tts.PLAY"
        const val ACTION_TOGGLE = "org.nsh07.pomodoro.tts.TOGGLE"
        const val ACTION_PREV = "org.nsh07.pomodoro.tts.PREV"
        const val ACTION_NEXT = "org.nsh07.pomodoro.tts.NEXT"
        const val ACTION_STOP = "org.nsh07.pomodoro.tts.STOP"

        const val EXTRA_TITLE = "title"
        const val EXTRA_AUTHOR = "author"
        const val EXTRA_PARAGRAPHS = "paragraphs"
        const val EXTRA_START_INDEX = "start_index"
        const val EXTRA_RATE = "rate"
        const val EXTRA_PITCH = "pitch"

        private val _state = MutableStateFlow(PtiloTtsPlaybackState())
        val state: StateFlow<PtiloTtsPlaybackState> = _state.asStateFlow()

        fun start(
            context: Context,
            title: String,
            author: String,
            paragraphs: List<String>,
            startIndex: Int = 0,
            speechRate: Float = 1.0f,
            pitch: Float = 1.0f
        ) {
            val intent = Intent(context, PtiloTtsPlaybackService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_AUTHOR, author)
                putStringArrayListExtra(EXTRA_PARAGRAPHS, ArrayList(paragraphs))
                putExtra(EXTRA_START_INDEX, startIndex)
                putExtra(EXTRA_RATE, speechRate)
                putExtra(EXTRA_PITCH, pitch)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, PtiloTtsPlaybackService::class.java).apply { this.action = action }
            context.startService(intent)
        }
    }
}
