package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.media.UgoiraFrameScheduler
import kotlin.coroutines.coroutineContext

/**
 * Ugoira 动图播放控制器（对齐 upstream/pixiv-shaft `FrameSequencePlayer` + `UgoiraEngine` 架构）。
 *
 * 核心播放链路：
 * 1. **共享引擎加载**：通过 [UgoiraEngine] 跨详情页与全屏看图器共享下载/解压任务与内存缓存，
 *    从详情页点开全屏可零 IO 秒开，且绝不会并发写坏临时 ZIP。
 * 2. **双阶段解码/呈现解耦（Shaft `FrameSequencePlayer` 模型）**：
 *    - 后台单协程（`Dispatchers.IO`）：沿绝对时间轴前瞻 `LOOKAHEAD_MS = 12L` 毫秒解码目标帧并预热下一帧，
 *      存入有界 LRU 与 `pendingFrame` 槽位，彻底杜绝并发协程风暴。
 *    - Compose 原生 UI 帧循环（直接使用 `rememberCoroutineScope()` 提供的 `scope`，绝不用 `Dispatchers.Main` 覆盖）：
 *      通过 `withFrameNanos` 与屏幕 VSync 同步读取绝对时间轴，O(1) 取出已解码位图更新 Compose 状态，
 *      确保 Desktop (Skiko/FlushCoroutineDispatcher) 与 Android (AndroidUiDispatcher) 均稳定触发重绘。
 * 3. **损坏自愈**：连续解码失败达 `MAX_CONSECUTIVE_DECODE_FAILURES = 3` 次时自动清理损坏目录并重下一遍。
 */
class UgoiraPlayerController(
    val illustId: Long,
    private val settings: PtiloSettings,
    private val scope: CoroutineScope,
    private val pixivGateway: org.ptilo.core.domain.PixivGateway? = null,
    val rifeEngine: UgoiraRifeEngine? = null,
    autoPlay: Boolean = true
) {
    companion object {
        private const val LOOKAHEAD_MS = 12L
        private const val MAX_CONSECUTIVE_DECODE_FAILURES = 3
    }

    // 播放核心状态（严格仅在 Compose scope 主线程写入）
    var currentFrameIndex by mutableIntStateOf(0)
        private set
    var currentBitmap by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set
    var isPlaying by mutableStateOf(autoPlay)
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
    private var decodeJob: Job? = null
    private var renderJob: Job? = null
    private var loadJob: Job? = null
    private var autoHealedDir: String? = null
    private var started: Boolean = false

    @Volatile
    private var startNanos: Long = 0L
    @Volatile
    private var pausedElapsedScaledMs: Long = 0L
    @Volatile
    private var playbackGeneration: Long = 0L

    private val slotLock = Any()
    private var pendingIndex: Int = -1
    private var pendingBitmap: androidx.compose.ui.graphics.ImageBitmap? = null

    /**
     * 在 Composable `LaunchedEffect(controller)` 中调用，确保 `scope` 已挂接到 Compose 帧时钟再启动加载与播放。
     */
    fun start() {
        if (started) return
        started = true
        loadSource()
    }

    fun loadSource() {
        started = true
        loadJob?.cancel()
        stopPlaybackJobs()
        isLoading = true
        errorMessage = null
        downloadProgress = 0f
        loadingPhase = "正在检查本地帧缓存..."

        loadJob = scope.launch {
            val progressCollector = launch {
                UgoiraEngine.progressOf(illustId).collect { p ->
                    loadingPhase = p.phase
                    downloadProgress = p.progress
                }
            }
            try {
                // 优先走内存零 IO 秒开（例如从详情页切进全屏看图器）
                val info = UgoiraEngine.peekReady(illustId) ?: UgoiraEngine.loadSource(
                    illustId = illustId,
                    settings = settings,
                    pixivGateway = pixivGateway
                )
                progressCollector.cancel()

                originalSourceInfo = info
                sourceInfo = info
                val sched = UgoiraFrameScheduler(info.frames)
                scheduler = sched
                val dec = UgoiraBoundedDecoder(info.baseDir)
                decoder = dec

                currentFrameIndex = 0
                pausedElapsedScaledMs = 0L
                isLoading = false
                downloadProgress = 1f

                // 在后台解码首帧后回到 Compose UI 线程上屏，并预热前 3 帧
                if (info.frames.isNotEmpty()) {
                    val firstBmp = withContext(Dispatchers.IO) {
                        dec.getFrameBitmap(info.frames[0].file)
                    }
                    if (firstBmp != null) {
                        currentBitmap = firstBmp
                    } else {
                        handleDecodeBroken(info)
                        return@launch
                    }
                    launch(Dispatchers.IO) {
                        dec.prefetchSequential(info.frames.drop(1).take(3).map { it.file })
                    }
                }

                if (isPlaying) {
                    startPlaybackLoop()
                }
            } catch (e: CancellationException) {
                progressCollector.cancel()
            } catch (e: Exception) {
                progressCollector.cancel()
                errorMessage = e.message ?: "加载动图失败"
                isLoading = false
            }
        }
    }

    private fun stopPlaybackJobs() {
        decodeJob?.cancel()
        decodeJob = null
        renderJob?.cancel()
        renderJob = null
        synchronized(slotLock) {
            pendingIndex = -1
            pendingBitmap = null
        }
    }

    private fun currentScaledElapsedMs(nowNanos: Long = System.nanoTime()): Long {
        val realElapsedMs = ((nowNanos - startNanos) / 1_000_000L).coerceAtLeast(0L)
        return (realElapsedMs * speedMultiplier).toLong()
    }

    private fun anchorTimeline(scaledMs: Long) {
        val speed = speedMultiplier.coerceAtLeast(0.05f)
        val realMs = (scaledMs / speed).toLong()
        startNanos = System.nanoTime() - (realMs * 1_000_000L)
    }

    private fun startPlaybackLoop() {
        stopPlaybackJobs()
        val sched = scheduler ?: return
        val dec = decoder ?: return
        val activeSource = sourceInfo ?: return
        if (sched.isEmpty) return

        val gen = ++playbackGeneration
        anchorTimeline(pausedElapsedScaledMs)

        // 阶段 1：单一后台解码协程（对齐 Shaft FrameSequencePlayer 的 LOOKAHEAD_MS = 12ms 前瞻解码）
        decodeJob = scope.launch(Dispatchers.IO) {
            var lastDecodedIdx = -1
            var consecutiveFailures = 0
            while (isActive && isPlaying && gen == playbackGeneration) {
                val scaledMs = currentScaledElapsedMs()
                if (!isLooping && scaledMs >= sched.totalDurationMs) {
                    break
                }
                val want = sched.frameIndexAt(scaledMs + LOOKAHEAD_MS, isLooping = isLooping)
                if (want != lastDecodedIdx) {
                    val fileName = sched.frames.getOrNull(want)?.file
                    if (fileName != null) {
                        val bmp = dec.getFrameBitmap(fileName)
                        if (bmp != null) {
                            synchronized(slotLock) {
                                pendingIndex = want
                                pendingBitmap = bmp
                            }
                            lastDecodedIdx = want
                            consecutiveFailures = 0
                            // 顺手预热下一帧，避免高帧率/RIFE 50fps 时现解卡顿
                            val nextIdx = (want + 1) % sched.frameCount
                            sched.frames.getOrNull(nextIdx)?.file?.let { nextFile ->
                                if (dec.peek(nextFile) == null) {
                                    dec.getFrameBitmap(nextFile)
                                }
                            }
                        } else {
                            consecutiveFailures++
                            if (consecutiveFailures >= MAX_CONSECUTIVE_DECODE_FAILURES) {
                                scope.launch {
                                    if (gen == playbackGeneration) {
                                        handleDecodeBroken(activeSource)
                                    }
                                }
                                break
                            }
                        }
                    }
                }
                delay(6L)
            }
        }

        // 阶段 2：Compose 原生 VSync 呈现循环（沿用 rememberCoroutineScope() 的帧时钟与 UI 调度器）
        renderJob = scope.launch {
            val hasFrameClock = coroutineContext[MonotonicFrameClock] != null
            while (isActive && isPlaying && gen == playbackGeneration) {
                if (hasFrameClock) {
                    withFrameNanos {
                        presentFrameTick(sched, dec)
                    }
                } else {
                    presentFrameTick(sched, dec)
                    delay(16L)
                }
            }
        }
    }

    private fun presentFrameTick(sched: UgoiraFrameScheduler, dec: UgoiraBoundedDecoder) {
        val scaledMs = currentScaledElapsedMs()
        if (!isLooping && scaledMs >= sched.totalDurationMs) {
            val lastIdx = sched.frameCount - 1
            currentFrameIndex = lastIdx
            sched.frames.getOrNull(lastIdx)?.file?.let { f ->
                dec.peek(f)?.let { currentBitmap = it }
            }
            pausedElapsedScaledMs = sched.totalDurationMs
            isPlaying = false
            return
        }

        val targetIndex = sched.frameIndexAt(scaledMs, isLooping = isLooping)
        if (targetIndex != currentFrameIndex || currentBitmap == null) {
            val fileName = sched.frames.getOrNull(targetIndex)?.file
            val readyFromLru = fileName?.let { dec.peek(it) }
            if (readyFromLru != null) {
                currentFrameIndex = targetIndex
                currentBitmap = readyFromLru
            } else {
                // 若目标帧尚未解码完成，消费后台最新可用帧避免画面僵死
                val (pIdx, pBmp) = synchronized(slotLock) {
                    val pair = pendingIndex to pendingBitmap
                    pendingBitmap = null
                    pair
                }
                if (pBmp != null && pIdx >= 0) {
                    currentFrameIndex = pIdx
                    currentBitmap = pBmp
                }
            }
        }
    }

    /**
     * 对齐 Shaft `UgoiraPlayerView.onPlaybackBroken`：
     * 若缓存目录中的帧文件损坏或被系统清理，自动清缓存并重下一次；同一目录二次仍失败则转手动重试。
     */
    private fun handleDecodeBroken(brokenSource: UgoiraSourceInfo) {
        stopPlaybackJobs()
        if (autoHealedDir == brokenSource.baseDir) {
            errorMessage = "动图帧解码失败，请点击重试"
            isLoading = false
            return
        }
        autoHealedDir = brokenSource.baseDir
        isLoading = true
        errorMessage = null
        loadingPhase = "检测到帧缓存异常，正在重新拉取..."
        scope.launch {
            UgoiraEngine.purgeBrokenCache(illustId, brokenSource.baseDir)
            loadSource()
        }
    }

    fun play() {
        if (isPlaying && renderJob?.isActive == true) return
        val sched = scheduler
        if (sched != null && !isLooping && pausedElapsedScaledMs >= sched.totalDurationMs) {
            pausedElapsedScaledMs = 0L
            currentFrameIndex = 0
        }
        isPlaying = true
        if (scheduler != null && decoder != null) {
            startPlaybackLoop()
        } else if (loadJob?.isActive != true) {
            loadSource()
        }
    }

    fun pause() {
        if (!isPlaying) return
        pausedElapsedScaledMs = currentScaledElapsedMs()
        isPlaying = false
        stopPlaybackJobs()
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
        anchorTimeline(pausedElapsedScaledMs)

        val file = sched.frames.getOrNull(safeIndex)?.file ?: return
        dec.peek(file)?.let {
            currentBitmap = it
            return
        }
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { dec.getFrameBitmap(file) }
            if (bmp != null) currentBitmap = bmp
        }
    }

    fun stepForward() {
        pause()
        val sched = scheduler ?: return
        seekTo(sched.stepForward(currentFrameIndex, isLooping))
    }

    fun stepBackward() {
        pause()
        val sched = scheduler ?: return
        seekTo(sched.stepBackward(currentFrameIndex, isLooping))
    }

    fun setSpeed(multiplier: Float) {
        val currentScaledMs = if (isPlaying) currentScaledElapsedMs() else pausedElapsedScaledMs
        speedMultiplier = multiplier.coerceIn(0.25f, 4.0f)
        pausedElapsedScaledMs = currentScaledMs
        anchorTimeline(currentScaledMs)
    }

    fun toggleLoop() {
        isLooping = !isLooping
    }

    /**
     * 切换 AI 补帧（对齐 Shaft 原版机制）：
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
        val readyRife = rifeSourceInfo ?: UgoiraEngine.peekReadyRife(illustId)
        if (readyRife != null) {
            rifeSourceInfo = readyRife
            hotSwapSource(readyRife)
            return
        }

        rifeJob?.cancel()
        isRifeInterpolating = true
        rifePhase = "正在准备 RIFE 补帧..."
        rifeProgress = 0f

        rifeJob = scope.launch {
            try {
                val rifeSource = UgoiraEngine.loadRifeSource(
                    originalSource = orig,
                    rifeEngine = engine,
                    isActive = { isActive && isRifeEnabled },
                    onPhase = { phase, prog ->
                        scope.launch {
                            rifePhase = phase
                            rifeProgress = prog
                        }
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
        val wasPlaying = isPlaying
        val currentMs = if (wasPlaying) currentScaledElapsedMs() else pausedElapsedScaledMs
        stopPlaybackJobs()

        val oldDec = decoder
        val newSched = UgoiraFrameScheduler(newSource.frames)
        val newDec = UgoiraBoundedDecoder(newSource.baseDir)

        sourceInfo = newSource
        scheduler = newSched
        decoder = newDec
        pausedElapsedScaledMs = currentMs

        oldDec?.clear()

        if (!newSched.isEmpty) {
            val targetIdx = newSched.frameIndexAt(currentMs, isLooping = isLooping)
            currentFrameIndex = targetIdx
            val fName = newSched.frames.getOrNull(targetIdx)?.file
            if (fName != null) {
                scope.launch {
                    val bmp = withContext(Dispatchers.IO) { newDec.getFrameBitmap(fName) }
                    if (bmp != null) currentBitmap = bmp
                    if (wasPlaying && isPlaying) {
                        startPlaybackLoop()
                    }
                }
            } else if (wasPlaying) {
                startPlaybackLoop()
            }
        }
    }

    fun release() {
        playbackGeneration++
        loadJob?.cancel()
        rifeJob?.cancel()
        stopPlaybackJobs()
        decoder?.clear()
    }
}
