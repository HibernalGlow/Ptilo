package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.decodePtiloImageBitmap
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem

/**
 * 有界帧解码器（Bounded LRU Frame Decoder，对齐 Shaft `FrameSequencePlayer` 有界位图缓存策略）。
 *
 * 核心优化：
 * 1. 绝不一次性将数百张完整分辨率动图解码到内存，仅保留 [MAX_POOL_SIZE] 帧热缓存。
 * 2. 提供零挂起、线程安全的 [peek] 供主线程 `withFrameNanos` VSync 直接 O(1) 取帧。
 * 3. 解码由单一后台解码协程顺序调用 [getFrameBitmap]，避免并发协程风暴争抢锁。
 */
class UgoiraBoundedDecoder(
    private val baseDir: String,
    private val fs: PlatformFileSystem = defaultPlatformFileSystem(),
    @Suppress("UNUSED_PARAMETER") private val scope: CoroutineScope? = null
) {
    companion object {
        const val MAX_POOL_SIZE = 6
    }

    private val lock = Any()
    private val lruCache = LinkedHashMap<String, ImageBitmap>(MAX_POOL_SIZE + 1, 0.75f, true)

    /**
     * 主线程零挂起快速查询缓存帧。
     */
    fun peek(fileName: String): ImageBitmap? = synchronized(lock) {
        lruCache[fileName]
    }

    /**
     * 获取指定帧的 ImageBitmap。优先命中 LRU，未命中则从磁盘读取并解码。
     */
    suspend fun getFrameBitmap(fileName: String): ImageBitmap? {
        peek(fileName)?.let { return it }

        val filePath = fs.joinPath(baseDir, fileName)
        val bitmap = withContext(Dispatchers.Default) {
            runCatching {
                if (!fs.exists(filePath)) return@runCatching null
                val bytes = fs.readBytes(filePath)
                if (bytes.isEmpty()) return@runCatching null
                decodePtiloImageBitmap(bytes)
            }.getOrNull()
        } ?: return null

        synchronized(lock) {
            lruCache[fileName] = bitmap
            while (lruCache.size > MAX_POOL_SIZE) {
                val iterator = lruCache.iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                } else break
            }
        }
        return bitmap
    }

    /**
     * 顺序预解码后续少量帧（由单一后台解码协程调用，不额外派生并发协程风暴）。
     */
    suspend fun prefetchSequential(fileNames: List<String>) {
        for (file in fileNames) {
            if (peek(file) == null) {
                getFrameBitmap(file)
            }
        }
    }

    /**
     * 释放所有解码帧缓存。
     */
    fun clear() {
        synchronized(lock) {
            lruCache.clear()
        }
    }
}
