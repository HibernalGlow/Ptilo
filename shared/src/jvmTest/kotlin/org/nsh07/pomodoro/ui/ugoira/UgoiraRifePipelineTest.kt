package org.nsh07.pomodoro.ui.ugoira

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.defaultPlatformFileSystem
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UgoiraRifePipelineTest {

    private lateinit var tempDir: File
    private lateinit var mockFs: PlatformFileSystem

    @BeforeTest
    fun setup() {
        tempDir = File.createTempFile("ugoira_rife_test", "")
        tempDir.delete()
        tempDir.mkdirs()

        mockFs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun defaultUgoiraDir(illustId: Long): String = File(tempDir, "ugoira_$illustId").absolutePath
            override fun ensureDirectory(path: String): String {
                File(path).mkdirs()
                return path
            }
            override fun extractZipSafely(zipPath: String, targetDirPath: String): Long = 0L
            override fun exists(path: String): Boolean = File(path).exists()
            override fun readText(path: String): String = File(path).readText()
            override fun writeText(path: String, content: String): Long {
                File(path).writeText(content)
                return content.toByteArray().size.toLong()
            }
        }
    }

    @AfterTest
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun testResolveRifeSource_interpolatesAndCaches() = runBlocking {
        val illustId = 123456L
        val baseDir = File(tempDir, "ugoira_$illustId")
        baseDir.mkdirs()

        // 模拟原始 2 帧，每帧 80ms
        File(baseDir, "00000000.jpg").writeText("frame0")
        File(baseDir, "00000001.jpg").writeText("frame1")

        val originalSource = UgoiraSourceInfo(
            illustId = illustId,
            baseDir = baseDir.absolutePath,
            zipUrl = "https://example.com/test.zip",
            mimeType = "image/jpeg",
            frames = listOf(
                UgoiraFrame("00000000.jpg", 80),
                UgoiraFrame("00000001.jpg", 80)
            )
        )

        var interpolateCalled = 0
        val mockEngine = object : UgoiraRifeEngine {
            override val isSupported: Boolean = true
            override fun isModelReady(): Boolean = true
            override fun worthInterpolating(delays: List<Int>): Boolean = true
            override suspend fun downloadModel(onProgress: (Long, Long) -> Unit): Boolean = true
            override suspend fun interpolate(
                unzipFolder: File,
                delays: List<Int>,
                workRoot: File,
                isActive: () -> Boolean,
                onProgress: (Int) -> Unit
            ): UgoiraRifeResult {
                interpolateCalled++
                val out = File(workRoot, "rife_out").apply { mkdirs() }
                // 2x 补帧产生 4 帧
                for (i in 0 until 4) {
                    File(out, "%08d.jpg".format(i)).writeText("rife_frame_$i")
                }
                return UgoiraRifeResult(out, listOf(40, 40, 40, 40))
            }
        }

        // 首次调用：应执行插帧并生成 _rife 缓存
        val rifeSource = UgoiraSourceLoader.resolveRifeSource(
            originalSource = originalSource,
            rifeEngine = mockEngine,
            fs = mockFs,
            onPhase = { _, _ -> }
        )

        assertEquals(1, interpolateCalled)
        assertEquals(4, rifeSource.frames.size)
        assertEquals(listOf(40, 40, 40, 40), rifeSource.frames.map { it.delay })
        assertTrue(rifeSource.baseDir.endsWith("_rife"))
        assertTrue(File(rifeSource.baseDir, "metadata.json").exists())

        // 第二次调用：应直接命中磁盘缓存，不重复执行插帧
        val cachedRifeSource = UgoiraSourceLoader.resolveRifeSource(
            originalSource = originalSource,
            rifeEngine = mockEngine,
            fs = mockFs,
            onPhase = { _, _ -> }
        )

        assertEquals(1, interpolateCalled, "第二次调用应命中缓存，不应重复插帧")
        assertEquals(4, cachedRifeSource.frames.size)
    }

    @Test
    fun testResolveRifeSource_fallsBackWhenNotWorth() = runBlocking {
        val illustId = 654321L
        val baseDir = File(tempDir, "ugoira_$illustId").apply { mkdirs() }
        val originalSource = UgoiraSourceInfo(
            illustId = illustId,
            baseDir = baseDir.absolutePath,
            zipUrl = "https://example.com/test.zip",
            mimeType = "image/jpeg",
            frames = listOf(UgoiraFrame("00000000.jpg", 20)) // 延时 20ms 已是 50fps，不应补帧
        )

        val mockEngine = object : UgoiraRifeEngine {
            override val isSupported: Boolean = true
            override fun isModelReady(): Boolean = true
            override fun worthInterpolating(delays: List<Int>): Boolean = false
            override suspend fun downloadModel(onProgress: (Long, Long) -> Unit): Boolean = true
            override suspend fun interpolate(
                unzipFolder: File,
                delays: List<Int>,
                workRoot: File,
                isActive: () -> Boolean,
                onProgress: (Int) -> Unit
            ): UgoiraRifeResult? = null
        }

        val result = UgoiraSourceLoader.resolveRifeSource(
            originalSource = originalSource,
            rifeEngine = mockEngine,
            fs = mockFs,
            onPhase = { _, _ -> }
        )

        assertEquals(originalSource.baseDir, result.baseDir)
        assertEquals(1, result.frames.size)
    }
}
