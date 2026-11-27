package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.application.ShaftDownloadPolicyEngine
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.SnapshotManifestBundleDto
import org.ptilo.core.contracts.UgoiraClipExportFormat
import org.ptilo.core.contracts.UgoiraClipRangeDto
import org.ptilo.core.contracts.UgoiraClipSpecDto
import org.ptilo.core.domain.DownloadBucket
import org.ptilo.core.domain.DownloadSettings
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.NovelExportOptions
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SeriesNovelExportOptions
import org.ptilo.core.domain.UgoiraClipFrame
import org.ptilo.core.domain.UgoiraClipSource
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.download.Author
import org.ptilo.core.domain.download.Flag
import org.ptilo.core.domain.download.ItemMeta
import org.ptilo.core.domain.download.OverwritePolicy
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class PtiloP1StorageAndEnginesTest {

    private fun tempFileSystem(root: File): PlatformFileSystem = defaultPlatformFileSystem()

    @Test
    fun snapshotRepositoryRoundTripsShaftSnapArchiveUsingUpstreamZip() = runBlocking {
        val tmp = Files.createTempDirectory("ptilo_snap_test").toFile()
        try {
            val assetFile = File(tmp, "cover.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val repo = FileSnapshotArchiveRepository(File(tmp, "snapshots"))

            val saved = repo.saveSnapshot(
                SnapshotManifestBundleDto(
                    snapshotId = "snap_1001",
                    illustId = 1001L,
                    isAuto = true,
                    title = "Spring Breeze",
                    authorName = "Alice",
                    pageCount = 2,
                    originalPageCount = 2,
                    includeOriginal = true,
                    assets = mapOf("images/cover.jpg" to assetFile.absolutePath)
                )
            )
            assertTrue(saved.isAuto)
            assertEquals(1001L, repo.findByIllustId(1001L)?.illustId)

            val promoted = repo.promoteAutoSnapshot("snap_1001")
            assertNotNull(promoted)
            assertFalse(promoted!!.isAuto)

            val exportedPath = File(tmp, "exported/1001.shaftsnap").absolutePath
            val exportRes = repo.exportShaftSnapArchive("snap_1001", exportedPath)
            assertTrue(exportRes.isSuccess)
            assertTrue(File(exportedPath).isFile)

            assertTrue(repo.deleteSnapshot("snap_1001"))
            assertTrue(repo.listSnapshots().isEmpty())

            val imported = repo.importShaftSnapArchive(exportedPath).getOrThrow()
            assertEquals("snap_1001", imported.snapshotId)
            assertEquals("Spring Breeze", imported.title)
            assertTrue(File(imported.archivePath, "images/cover.jpg").isFile)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun novelExportGatewayWritesAllFiveFormatsAndSeriesEpub() = runBlocking {
        val tmp = Files.createTempDirectory("ptilo_novel_export").toFile()
        try {
            val fs = tempFileSystem(tmp)
            val gateway = DefaultNovelExportGateway(fs)
            val settings = PtiloSettings(download = DownloadSettings(illustPath = File(tmp, "out").absolutePath))
            val novel = PixivNovel(
                id = 55L,
                title = "Starlight",
                caption = "Short story",
                user = PixivUser(id = 7L, name = "Bob")
            )
            val content = NovelContent(
                novelId = 55L,
                title = "Starlight",
                authorName = "Bob",
                text = "[chapter:Prologue]\nHello [[rb:World>Sekai]][newpage]Page two."
            )

            NovelExportFormatKind.entries.forEach { format ->
                val out = gateway.exportNovel(settings, novel, content, NovelExportOptions(format = format)).getOrThrow()
                val file = File(out.outputPath)
                assertTrue("Format $format should exist", file.isFile)
                assertTrue("Format $format should be non-empty", file.length() > 0L)
                if (format == NovelExportFormatKind.EPUB) {
                    ZipFile(file).use { zip ->
                        assertNotNull(zip.getEntry("mimetype"))
                        assertNotNull(zip.getEntry("OEBPS/content.opf"))
                    }
                }
            }

            val seriesOut = gateway.exportSeries(
                settings = settings,
                series = NovelSeriesDetailDto(id = 99L, title = "Starlight Saga", authorName = "Bob", total = 2),
                chapters = listOf(novel to content, novel.copy(id = 56L, title = "Ch2") to content.copy(novelId = 56L, title = "Ch2")),
                options = SeriesNovelExportOptions(seriesId = 99L, format = NovelExportFormatKind.EPUB)
            ).getOrThrow()
            assertTrue(File(seriesOut.outputPath).isFile)
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun ugoiraClipEngineTrimsFramesAndWritesDelaysManifest() = runBlocking {
        val tmp = Files.createTempDirectory("ptilo_ugoira_clip").toFile()
        try {
            val fs = tempFileSystem(tmp)
            val engine = DefaultUgoiraClipEngine(fs)
            val frames = (0 until 5).map { i ->
                val f = File(tmp, "f$i.jpg").apply { writeBytes(byteArrayOf(i.toByte(), 9, 9)) }
                UgoiraClipFrame(index = i, filePath = f.absolutePath, delayMs = 100)
            }
            val result = engine.exportClipped(
                source = UgoiraClipSource(illustId = 808L, frames = frames),
                spec = UgoiraClipSpecDto(
                    illustId = 808L,
                    range = UgoiraClipRangeDto(startFrame = 1, endFrame = 3, totalFrames = 5),
                    format = UgoiraClipExportFormat.ZIP,
                    speedMultiplier = 2.0f,
                    outputDir = File(tmp, "clipped").absolutePath
                )
            ).getOrThrow()
            assertEquals(1, result.range.startFrame)
            assertEquals(3, result.range.endFrame)
            val zipFile = File(result.output.path)
            assertTrue(zipFile.isFile)
            ZipFile(zipFile).use { zip ->
                val manifest = zip.getInputStream(zip.getEntry("delays.json")).bufferedReader().readText()
                assertTrue(manifest.contains("\"delay\": 50"))
                assertNotNull(zip.getEntry("000000.jpg"))
                assertNotNull(zip.getEntry("000002.jpg"))
            }
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun downloadPolicyEngineAppliesBucketAndOverwritePolicy() {
        val tmp = Files.createTempDirectory("ptilo_policy_test").toFile()
        try {
            val engine = ShaftDownloadPolicyEngine(tempFileSystem(tmp))
            val settings = PtiloSettings(
                download = DownloadSettings(
                    illustPath = tmp.absolutePath,
                    downloadOverwritePolicy = OverwritePolicy.Skip
                )
            )
            val meta = ItemMeta(
                id = 42L,
                title = "Sunset",
                author = Author(1L, "Artist"),
                createdAt = 0L,
                page = 0,
                totalPages = 1,
                flags = setOf(Flag.Original)
            )
            val target = engine.resolveTarget(
                settings = settings,
                bucket = DownloadBucket.NOVEL,
                meta = meta,
                extension = "epub",
                exists = { true }
            )
            assertTrue(target.resolvedTarget.contains("/novels/"))
            assertTrue(target.skip)
            assertEquals("application/epub+zip", target.mimeType)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
