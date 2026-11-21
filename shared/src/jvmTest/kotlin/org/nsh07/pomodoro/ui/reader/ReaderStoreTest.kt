package org.nsh07.pomodoro.ui.reader

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.reader.ReaderAnchor

class ReaderStoreTest {
    @Test
    fun storeRecoversPositionAndIsolatesAccountsAcrossInstances() {
        val directory = createTempDirectory("ptilo-reader-test").toFile()
        try {
            val fs = object : PlatformFileSystem by defaultPlatformFileSystem() {
                override fun defaultConfigDir() = directory.absolutePath
            }
            val first = ReaderSource.pixiv(1, 42)
            val second = ReaderSource.pixiv(2, 42)
            ReaderStore(fs).apply {
                cache(first, NovelReadDto(42, "书名", "作者", "正文"))
                saveProgress(first, ReaderAnchor(1))
                saveProgress(first, ReaderAnchor(2))
            }
            val reopened = ReaderStore(fs)
            assertEquals(2, reopened.progress(first).offset)
            assertEquals(0, reopened.progress(second).offset)
            assertNull(reopened.cached(second))
            assertEquals("正文", reopened.cached(first)?.text)
            File(directory, "novel-reader-v1/${first.storageKey}.progress.json").writeText("partial")
            assertEquals(1, reopened.progress(first).offset)
            reopened.deleteCache(first)
            assertNull(reopened.cached(first))
            assertEquals(1, reopened.progress(first).offset)
        } finally {
            directory.deleteRecursively()
        }
    }
}
