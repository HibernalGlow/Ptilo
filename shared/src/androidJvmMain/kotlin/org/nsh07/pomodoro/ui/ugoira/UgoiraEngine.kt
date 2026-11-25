package org.nsh07.pomodoro.ui.ugoira

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 动图加载进度快照（对齐 Shaft UgoiraEngine 的共享 StateFlow 进度广播）。
 */
data class UgoiraLoadProgress(
    val phase: String = "正在获取动图元数据...",
    val progress: Float = 0f
)

/**
 * Ugoira 跨视图共享播放引擎（对齐 upstream/pixiv-shaft `UgoiraEngine` 核心设计）：
 *
 * 1. **引擎级作用域**：下载、解压、RIFE 补帧不绑定单个界面生命周期；
 *    从详情页点开全屏看图器时无缝复用同一任务与内存缓存，绝不重复下载或互相写坏临时 ZIP。
 * 2. **按作品级文件互斥 + 并发去重**：`fileLockFor(illustId)` 与 `jobs[illustId]` 保证同一作品同时只有一个下载/解压任务。
 * 3. **内存秒开**：`peekReady(illustId)` 零 IO 命中，打开全屏或再次浏览同作品立即开播。
 * 4. **自动自愈**：解码连续失败时可通过 `purgeBrokenCache` 清理坏目录并重下，彻底杜绝卡死在首帧。
 */
object UgoiraEngine {

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val fileLocks = ConcurrentHashMap<Long, Mutex>()
    private val readyCache = ConcurrentHashMap<Long, UgoiraSourceInfo>()
    private val rifeCache = ConcurrentHashMap<Long, UgoiraSourceInfo>()
    private val progressFlows = ConcurrentHashMap<Long, MutableStateFlow<UgoiraLoadProgress>>()
    private val inFlightJobs = HashMap<Long, Deferred<UgoiraSourceInfo>>()

    fun fileLockFor(illustId: Long): Mutex =
        fileLocks.computeIfAbsent(illustId) { Mutex() }

    /** 纯内存零 IO 查询，供详情页 / 全屏播放器秒开复用。 */
    fun peekReady(illustId: Long): UgoiraSourceInfo? = readyCache[illustId]

    /** 纯内存零 IO 查询已就绪的 RIFE 补帧源。 */
    fun peekReadyRife(illustId: Long): UgoiraSourceInfo? = rifeCache[illustId]

    fun progressOf(illustId: Long): StateFlow<UgoiraLoadProgress> =
        progressFlowFor(illustId).asStateFlow()

    private fun progressFlowFor(illustId: Long): MutableStateFlow<UgoiraLoadProgress> =
        progressFlows.computeIfAbsent(illustId) { MutableStateFlow(UgoiraLoadProgress()) }

    /**
     * 加载可播放的原速帧序列：优先命中内存缓存，否则 join 或启动引擎级共享下载/解压任务。
     */
    suspend fun loadSource(
        illustId: Long,
        settings: PtiloSettings,
        fs: PlatformFileSystem = defaultPlatformFileSystem(),
        pixivGateway: PixivGateway? = null
    ): UgoiraSourceInfo {
        readyCache[illustId]?.let { cached ->
            val dir = File(cached.baseDir)
            if (dir.isDirectory && cached.frames.isNotEmpty() && File(dir, cached.frames.first().file).let { it.isFile && it.length() > 0L }) {
                return cached
            }
            readyCache.remove(illustId)
        }

        val deferred = synchronized(lock) {
            inFlightJobs[illustId]?.takeIf { it.isActive } ?: engineScope.async {
                val flow = progressFlowFor(illustId)
                try {
                    fileLockFor(illustId).withLock {
                        val resolved = UgoiraSourceLoader.resolveSource(
                            illustId = illustId,
                            settings = settings,
                            fs = fs,
                            pixivGateway = pixivGateway,
                            onPhase = { phase, progress ->
                                flow.value = UgoiraLoadProgress(phase = phase, progress = progress)
                            }
                        )
                        readyCache[illustId] = resolved
                        resolved
                    }
                } finally {
                    synchronized(lock) {
                        inFlightJobs.remove(illustId)
                    }
                }
            }.also { inFlightJobs[illustId] = it }
        }

        return deferred.await()
    }

    /**
     * 加载或执行 Shaft RIFE 补帧变体（独立 `_rife` 目录，不污染原速帧）。
     */
    suspend fun loadRifeSource(
        originalSource: UgoiraSourceInfo,
        rifeEngine: UgoiraRifeEngine,
        fs: PlatformFileSystem = defaultPlatformFileSystem(),
        isActive: () -> Boolean = { true },
        onPhase: (phase: String, progress: Float) -> Unit
    ): UgoiraSourceInfo {
        val illustId = originalSource.illustId
        rifeCache[illustId]?.let { cached ->
            val dir = File(cached.baseDir)
            if (dir.isDirectory && cached.frames.isNotEmpty() && File(dir, cached.frames.first().file).let { it.isFile && it.length() > 0L }) {
                onPhase("RIFE 补帧缓存就绪", 1.0f)
                return cached
            }
            rifeCache.remove(illustId)
        }

        val resolved = fileLockFor(illustId).withLock {
            UgoiraSourceLoader.resolveRifeSource(
                originalSource = originalSource,
                rifeEngine = rifeEngine,
                fs = fs,
                isActive = isActive,
                onPhase = onPhase
            )
        }
        if (resolved.baseDir != originalSource.baseDir) {
            rifeCache[illustId] = resolved
        }
        return resolved
    }

    /**
     * 清理单条动图内存缓存记录。
     */
    fun invalidate(illustId: Long) {
        readyCache.remove(illustId)
        rifeCache.remove(illustId)
        progressFlows.remove(illustId)
    }

    /**
     * 播放器检测到连续解码失败时自动自愈：清空内存记录并在文件锁内删除损坏目录。
     */
    suspend fun purgeBrokenCache(illustId: Long, dirPath: String) = withContext(Dispatchers.IO) {
        invalidate(illustId)
        fileLockFor(illustId).withLock {
            runCatching {
                val dir = File(dirPath)
                if (dir.exists()) dir.deleteRecursively()
            }
        }
    }

    /**
     * RIFE 开关切换或模型更新时清掉全部补帧缓存（对齐 Shaft `invalidateAll`）。
     */
    fun invalidateAllRife() {
        rifeCache.clear()
    }
}
