package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.decodePtiloImageBitmap
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem

/**
 * 有界帧解码器（Bounded LRU Frame Decoder）。
 *
 * 核心优化：
 * 绝不一次性将数百张完整分辨率动图解码到内存。
 * 维护大小为 [MAX_POOL_SIZE] 的有界 LRU 缓存，当前帧优先解码，
 * 异步预加载后续 1~2 帧，滑出窗口的帧自动驱逐并释放位图资源。
 */
class UgoiraBoundedDecoder(
    private val baseDir: String,
    private val fs: PlatformFileSystem = defaultPlatformFileSystem(),
    private val scope: CoroutineScope
) {
    companion object {
        const val MAX_POOL_SIZE = 4
    }

    private val mutex = Mutex()
    // LinkedHashMap 作为有界 LRU (key: fileName, value: ImageBitmap)
    private val lruCache = LinkedHashMap<String, ImageBitmap>(MAX_POOL_SIZE + 1, 0.75f, true)

    /**
     * 获取指定帧的 ImageBitmap。优先命中 LRU，未命中则从磁盘读取并解码。
     */
    suspend fun getFrameBitmap(fileName: String): ImageBitmap? {
        mutex.withLock {
            val cached = lruCache[fileName]
            if (cached != null) return cached
        }

        val filePath = fs.joinPath(baseDir, fileName)
        val bitmap = withContext(Dispatchers.Default) {
            runCatching {
                if (!fs.exists(filePath)) return@runCatching null
                val bytes = fs.readBytes(filePath)
                if (bytes.isEmpty()) return@runCatching null
                decodePtiloImageBitmap(bytes)
            }.getOrNull()
        } ?: return null

        mutex.withLock {
            lruCache[fileName] = bitmap
            // 维持有界容量，超出则移除最久未使用的帧
            if (lruCache.size > MAX_POOL_SIZE) {
                val iterator = lruCache.iterator()
                if (iterator.hasNext()) {
                    iterator.next()
                    iterator.remove()
                }
            }
        }
        return bitmap
    }

    /**
     * 异步预加载后续帧
     */
    fun prefetch(fileNames: List<String>) {
        if (fileNames.isEmpty()) return
        scope.launch(Dispatchers.Default) {
            for (file in fileNames) {
                val needLoad = mutex.withLock { !lruCache.containsKey(file) }
                if (needLoad) {
                    val filePath = fs.joinPath(baseDir, file)
                    if (fs.exists(filePath)) {
                        val bytes = runCatching { fs.readBytes(filePath) }.getOrNull() ?: continue
                        val bmp = decodePtiloImageBitmap(bytes) ?: continue
                        mutex.withLock {
                            lruCache[file] = bmp
                            if (lruCache.size > MAX_POOL_SIZE) {
                                val it = lruCache.iterator()
                                if (it.hasNext()) {
                                    it.next()
                                    it.remove()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 释放所有解码帧缓存
     */
    suspend fun clear() {
        mutex.withLock {
            lruCache.clear()
        }
    }
}
