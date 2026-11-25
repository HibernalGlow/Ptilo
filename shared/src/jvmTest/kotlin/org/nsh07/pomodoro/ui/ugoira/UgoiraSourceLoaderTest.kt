package org.nsh07.pomodoro.ui.ugoira

import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.UgoiraMetadata
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.defaultPlatformFileSystem
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class UgoiraSourceLoaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testLocalCacheHit() = runBlocking {
        val rootDir = tempFolder.newFolder("ugoira_cache")
        val illustId = 99999L
        val workDir = File(rootDir, illustId.toString()).apply { mkdirs() }

        // 写入已缓存的元数据与帧文件
        val metaJson = """
            {
                "zipUrl": "https://example.com/test.zip",
                "frames": [
                    { "file": "000000.jpg", "delay": 100 },
                    { "file": "000001.jpg", "delay": 150 }
                ]
            }
        """.trimIndent()
        File(workDir, "metadata.json").writeText(metaJson)
        File(workDir, "000000.jpg").writeBytes(ByteArray(10) { 1 })
        File(workDir, "000001.jpg").writeBytes(ByteArray(10) { 2 })

        val mockFs = object : PlatformFileSystem by defaultPlatformFileSystem() {
            override fun ensureDirectory(path: String) = path.also { File(it).mkdirs() }
            override fun defaultUgoiraDir(illustId: Long) = workDir.absolutePath
            override fun exists(path: String) = File(path).exists()
            override fun readBytes(path: String) = File(path).readBytes()
            override fun writeBytes(path: String, bytes: ByteArray): Long {
                File(path).writeBytes(bytes)
                return bytes.size.toLong()
            }
            override fun deleteFile(path: String) = File(path).delete()
            override fun joinPath(parent: String, child: String) = File(parent, child).absolutePath
            override fun extractZipSafely(zipPath: String, targetDirPath: String) = 0L
        }

        var reportedPhase: String? = null
        val info = UgoiraSourceLoader.resolveSource(
            illustId = illustId,
            settings = PtiloSettings(),
            fs = mockFs,
            onPhase = { phase, _ -> reportedPhase = phase }
        )

        assertNotNull(info)
        assertEquals(illustId, info.illustId)
        assertEquals(2, info.frames.size)
        assertEquals("000000.jpg", info.frames[0].file)
        assertEquals(100, info.frames[0].delay)
        assertEquals("000001.jpg", info.frames[1].file)
        assertEquals(150, info.frames[1].delay)
        assertTrue(reportedPhase?.contains("本地缓存") == true)
    }

    @Test
    fun testPurgeBrokenCacheRemovesCorruptDirAndInvalidatesEngine() = runBlocking {
        val rootDir = tempFolder.newFolder("ugoira_broken")
        val illustId = 88888L
        val workDir = File(rootDir, illustId.toString()).apply { mkdirs() }
        File(workDir, "000000.jpg").writeBytes(ByteArray(0)) // 0 字节损坏帧

        UgoiraEngine.purgeBrokenCache(illustId, workDir.absolutePath)

        assertEquals(false, workDir.exists())
        assertEquals(null, UgoiraEngine.peekReady(illustId))
    }
}
