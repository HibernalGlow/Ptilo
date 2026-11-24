package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.media.UgoiraFrameScheduler

/**
 * Ugoira 动图播放控制器（统一管理绝对时间轴、有界帧缓存与用户播控交互）。
 */
class UgoiraPlayerController(
    val illustId: Long,
    private val settings: PtiloSettings,
    private val scope: CoroutineScope,
    private val pixivGateway: org.ptilo.core.domain.PixivGateway? = null,
    val rifeEngine: UgoiraRifeEngine? = null
) {
    // 播放核心状态
    var currentFrameIndex by mutableIntStateOf(0)
        private set
    var currentBitmap by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set
    var isPlaying by mutableStateOf(true)
        private set
    var speedMultiplier by mutableFloatStateOf(1.0f)
        private set
    var isLooping by mutableStateOf(true)
        private set

    // RIFE 补帧状态
    var isRifeEnabled by mutableStateOf(false)
        private set
    var isRifeInterpolating by mutableStateOf(false)
        private set
    var rifePhase by mutableStateOf("")
        private set
    var rifeProgress by mutableFloatStateOf(0f)
        private set

    val isRifeSupported: Boolean get() = rifeEngine?.isSupported == true
    val isRifeModelReady: Boolean get() = rifeEngine?.isModelReady() == true

    // 加载状态
    var isLoading by mutableStateOf(true)
        private set
    var loadingPhase by mutableStateOf("正在获取动图元数据...")
        private set
    var downloadProgress by mutableFloatStateOf(0f)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    // 调度器与有界解码器
    var scheduler: UgoiraFrameScheduler? = null
        private set
    private var decoder: UgoiraBoundedDecoder? = null
    var sourceInfo: UgoiraSourceInfo? = null
        private set

    private var originalSourceInfo: UgoiraSourceInfo? = null
    private var rifeSourceInfo: UgoiraSourceInfo? = null
    private var rifeJob: Job? = null
    private var loopJob: Job? = null
    private var loadJob: Job? = null
    private var startNanos: Long = 0L
    private var pausedElapsedScaledMs: Long = 0L

    init {
        loadSource()
    }

    fun loadSource() {
        loadJob?.cancel()
        loopJob?.cancel()
        isLoading = true
        errorMessage = null
        downloadProgress = 0f
        loadingPhase = "正在检查本地帧缓存..."

        loadJob = scope.launch(Dispatchers.Main) {
            try {
                val info = UgoiraSourceLoader.resolveSource(
                    illustId = illustId,
                    settings = settings,
                    pixivGateway = pixivGateway,
                    onPhase = { phase, progress ->
                        loadingPhase = phase
                        downloadProgress = progress
                    }
                )
                originalSourceInfo = info
                sourceInfo = info
                val sched = UgoiraFrameScheduler(info.frames)
                scheduler = sched
                val dec = UgoiraBoundedDecoder(info.baseDir, scope = scope)
                decoder = dec

                currentFrameIndex = 0
                isLoading = false
                pausedElapsedScaledMs = 0L

                // 立即预加载解码首帧
                if (info.frames.isNotEmpty()) {
                    currentBitmap = dec.getFrameBitmap(info.frames[0].file)
                    dec.prefetch(info.frames.take(3).map { it.file })
                }

                if (isPlaying) {
                    startPlaybackLoop()
                }
            } catch (e: CancellationException) {
                // 协程被取消，正常退出
            } catch (e: Exception) {
                errorMessage = e.message ?: "加载动图失败"
                isLoading = false
            }
        }
    }

    private fun startPlaybackLoop() {
        loopJob?.cancel()
        val sched = scheduler ?: return
        val dec = decoder ?: return
        if (sched.isEmpty) return

        startNanos = System.nanoTime() - (pausedElapsedScaledMs * 1_000_000L)

        loopJob = scope.launch(Dispatchers.Default) {
            var consecutiveFailures = 0
            while (isActive && isPlaying) {
                val nowNanos = System.nanoTime()
                val realElapsedMs = (nowNanos - startNanos) / 1_000_000L
                val scaledMs = (realElapsedMs * speedMultiplier).toLong()

                if (!isLooping && scaledMs >= sched.totalDurationMs) {
                    currentFrameIndex = sched.frameCount - 1
                    isPlaying = false
                    break
                }

                val targetIndex = sched.frameIndexAt(scaledMs, isLooping = isLooping)
                if (targetIndex != currentFrameIndex || currentBitmap == null) {
                    currentFrameIndex = targetIndex
                    val fileName = sched.frames.getOrNull(targetIndex)?.file
                    if (fileName != null) {
                        val bmp = dec.getFrameBitmap(fileName)
                        if (bmp != null) {
                            currentBitmap = bmp
                            consecutiveFailures = 0
                            // 预解码后续 2 帧
                            val next1 = sched.frames.getOrNull((targetIndex + 1) % sched.frameCount)?.file
                            val next2 = sched.frames.getOrNull((targetIndex + 2) % sched.frameCount)?.file
                            dec.prefetch(listOfNotNull(next1, next2))
                        } else {
                            consecutiveFailures++
                            if (consecutiveFailures >= 5) {
                                errorMessage = "帧文件读取连续失败，请重试"
                                break
                            }
                        }
                    }
                }
                delay(8L) // 对应 ~120fps 极低抖动高频轮询检查绝对时间轴
            }
        }
    }

    fun play() {
        if (isPlaying) return
        isPlaying = true
        startPlaybackLoop()
    }

    fun pause() {
        if (!isPlaying) return
        isPlaying = false
        val nowNanos = System.nanoTime()
        val realElapsedMs = (nowNanos - startNanos) / 1_000_000L
        pausedElapsedScaledMs = (realElapsedMs * speedMultiplier).toLong()
        loopJob?.cancel()
    }

    fun togglePlay() {
        if (isPlaying) pause() else play()
    }

    fun seekTo(frameIndex: Int) {
        val sched = scheduler ?: return
        val dec = decoder ?: return
        val safeIndex = frameIndex.coerceIn(0, sched.frameCount - 1)
        currentFrameIndex = safeIndex
        pausedElapsedScaledMs = sched.frameStartMs(safeIndex)
        startNanos = System.nanoTime() - (pausedElapsedScaledMs * 1_000_000L)

        scope.launch(Dispatchers.Default) {
            val file = sched.frames.getOrNull(safeIndex)?.file ?: return@launch
            val bmp = dec.getFrameBitmap(file)
            if (bmp != null) currentBitmap = bmp
        }
    }

    fun stepForward() {
        pause()
        val sched = scheduler ?: return
        val next = sched.stepForward(currentFrameIndex, isLooping)
        seekTo(next)
    }

    fun stepBackward() {
        pause()
        val sched = scheduler ?: return
        val prev = sched.stepBackward(currentFrameIndex, isLooping)
        seekTo(prev)
    }

    fun setSpeed(multiplier: Float) {
        val oldSpeed = speedMultiplier
        val nowNanos = System.nanoTime()
        val realElapsedMs = (nowNanos - startNanos) / 1_000_000L
        val currentScaledMs = (realElapsedMs * oldSpeed).toLong()

        speedMultiplier = multiplier
        // 重新锚定 startNanos 保证速率调整平滑不跳帧
        val adjustedMs = if (multiplier > 0f) (currentScaledMs / multiplier).toLong() else currentScaledMs
        startNanos = nowNanos - (adjustedMs * 1_000_000L)
    }

    fun toggleLoop() {
        isLooping = !isLooping
    }

    /**
     * 切换 AI 补帧（对齐 Shaft 原版机制）。
     * - 关闭：立即中止后台补帧任务并热切换回原速帧序列；
     * - 开启：若补帧已就绪立即热切换；否则在后台拉取模型并执行插帧，完毕后平滑替换当前画面。
     */
    fun toggleRife(enable: Boolean? = null) {
        val target = enable ?: !isRifeEnabled
        if (target == isRifeEnabled && !isRifeInterpolating) return
        val engine = rifeEngine ?: return
        val orig = originalSourceInfo ?: sourceInfo ?: return

        if (!target) {
            rifeJob?.cancel()
            isRifeInterpolating = false
            isRifeEnabled = false
            rifePhase = ""
            hotSwapSource(orig)
            return
        }

        isRifeEnabled = true
        val readyRife = rifeSourceInfo
        if (readyRife != null) {
            hotSwapSource(readyRife)
            return
        }

        rifeJob?.cancel()
        isRifeInterpolating = true
        rifePhase = "正在准备 RIFE 补帧..."
        rifeProgress = 0f

        rifeJob = scope.launch(Dispatchers.Main) {
            try {
                val rifeSource = UgoiraSourceLoader.resolveRifeSource(
                    originalSource = orig,
                    rifeEngine = engine,
                    isActive = { isActive && isRifeEnabled },
                    onPhase = { phase, prog ->
                        rifePhase = phase
                        rifeProgress = prog
                    }
                )
                rifeSourceInfo = rifeSource
                isRifeInterpolating = false
                if (isRifeEnabled && rifeSource.baseDir != orig.baseDir) {
                    hotSwapSource(rifeSource)
                }
            } catch (e: CancellationException) {
                isRifeInterpolating = false
            } catch (e: Exception) {
                isRifeInterpolating = false
                rifePhase = "补帧失败: ${e.message}"
            }
        }
    }

    private fun hotSwapSource(newSource: UgoiraSourceInfo) {
        val oldDec = decoder
        val currentMs = if (isPlaying) {
            val now = System.nanoTime()
            ((now - startNanos) / 1_000_000L * speedMultiplier).toLong()
        } else {
            pausedElapsedScaledMs
        }

        val newSched = UgoiraFrameScheduler(newSource.frames)
        val newDec = UgoiraBoundedDecoder(newSource.baseDir, scope = scope)

        sourceInfo = newSource
        scheduler = newSched
        decoder = newDec

        scope.launch(Dispatchers.Default) {
            oldDec?.clear()
        }

        if (!newSched.isEmpty) {
            val targetIdx = newSched.frameIndexAt(currentMs, isLooping = isLooping)
            currentFrameIndex = targetIdx
            val fName = newSched.frames.getOrNull(targetIdx)?.file
            if (fName != null) {
                scope.launch(Dispatchers.Default) {
                    val bmp = newDec.getFrameBitmap(fName)
                    if (bmp != null) currentBitmap = bmp
                }
                newDec.prefetch(listOfNotNull(
                    newSched.frames.getOrNull((targetIdx + 1) % newSched.frameCount)?.file,
                    newSched.frames.getOrNull((targetIdx + 2) % newSched.frameCount)?.file
                ))
            }
        }
    }

    fun release() {
        loadJob?.cancel()
        loopJob?.cancel()
        rifeJob?.cancel()
        scope.launch(Dispatchers.Default) {
            decoder?.clear()
        }
    }
}
