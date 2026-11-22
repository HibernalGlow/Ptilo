package org.nsh07.pomodoro.ui.reader

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.*
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.reader.ReaderAnchor
import org.ptilo.core.domain.reader.ReaderMark
import org.ptilo.core.domain.reader.ReaderPreferences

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

    @Test
    fun captureAndApplyOnlyAccountPixivSourcesAndKeepTextLocal() {
        val directory = createTempDirectory("ptilo-reader-sync-test").toFile()
        val otherDirectory = createTempDirectory("ptilo-reader-sync-other-test").toFile()
        try {
            fun fs(dir: File) = object : PlatformFileSystem by defaultPlatformFileSystem() {
                override fun defaultConfigDir() = dir.absolutePath
            }
            val store = ReaderStore(fs(directory))
            val source = ReaderSource.pixiv(1, 42)
            store.saveProgress(source, ReaderAnchor(7), notify = false)
            store.saveMarks(source, listOf(ReaderMark("m1", ReaderAnchor(2), 3, "quote", "note")), notify = false)
            store.saveProgress(ReaderSource.pixiv(null, 43), ReaderAnchor(9), notify = false)
            store.saveProgress(ReaderSource.local(1, "file:///x"), ReaderAnchor(11), notify = false)
            store.cache(source, NovelReadDto(42, "标题", "作者", "正文"))
            store.savePreferences(ReaderPreferences(fontSize = 24f))

            val snapshot = store.capture(1)
            assertEquals(listOf(42L), snapshot.progress.map { it.novelId })
            assertEquals(listOf(42L), snapshot.marks.map { it.novelId })
            assertEquals(7, snapshot.progress.single().anchor.offset)
            assertEquals("note", snapshot.marks.single().marks.single().note)
            assertEquals(24f, snapshot.preferences?.fontSize)
            assertTrue(snapshot.progress.single().version.tick > 0)

            val other = ReaderStore(fs(otherDirectory))
            other.apply(1, snapshot)
            val imported = ReaderSource.pixiv(1, 42)
            assertEquals(7, other.progress(imported).offset)
            assertEquals(listOf("m1"), other.marks(imported).map { it.id })
            assertNull(other.cached(imported))
            assertEquals(0, other.progress(ReaderSource.pixiv(2, 42)).offset)
            assertEquals(snapshot, other.capture(1))
        } finally {
            directory.deleteRecursively()
            otherDirectory.deleteRecursively()
        }
    }
}
