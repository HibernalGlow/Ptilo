package org.ptilo.infrastructure.storage

import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.NovelMergeChapterHeaderStyle
import org.ptilo.core.contracts.NovelMergeSortMode
import org.ptilo.core.domain.MergedNovelExportOptions
import org.ptilo.core.domain.NovelContent
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import kotlin.test.Test
import kotlin.test.assertTrue

class MergedNovelExportTest {

    @Test
    fun exportsCrossSeriesMultiAuthorNovelsIntoEpubAndTxtWithSmartAndCustomOrder() = runBlocking {
        val tempDir = Files.createTempDirectory("ptilo_merged_novel_test").toFile()
        try {
            val gateway = DefaultNovelExportGateway(defaultPlatformFileSystem())
            val settings = PtiloSettings()
            val n1 = PixivNovel(
                id = 1002L,
                title = "第二章 黎明",
                user = PixivUser(id = 1L, name = "作者甲"),
                seriesId = 10L,
                seriesTitle = "晨星篇",
                textLength = 1200,
                tags = listOf(PixivTag("奇幻"))
            )
            val c1 = NovelContent(novelId = 1002L, title = n1.title, authorName = "作者甲", text = "第二章正文内容")
            val n2 = PixivNovel(
                id = 1001L,
                title = "第一章 初遇",
                user = PixivUser(id = 1L, name = "作者甲"),
                seriesId = 10L,
                seriesTitle = "晨星篇",
                textLength = 900,
                tags = listOf(PixivTag("奇幻"))
            )
            val c2 = NovelContent(novelId = 1001L, title = n2.title, authorName = "作者甲", text = "第一章正文内容")
            val n3 = PixivNovel(
                id = 2001L,
                title = "独立番外：咖啡馆",
                user = PixivUser(id = 2L, name = "作者乙"),
                seriesId = null,
                seriesTitle = null,
                textLength = 600,
                tags = listOf(PixivTag("日常"))
            )
            val c3 = NovelContent(novelId = 2001L, title = n3.title, authorName = "作者乙", text = "独立短篇正文")

            val epubOut = gateway.exportMergedNovels(
                settings = settings,
                novels = listOf(n1 to c1, n3 to c3, n2 to c2),
                options = MergedNovelExportOptions(
                    bookTitle = "深夜精选合集",
                    format = NovelExportFormatKind.EPUB,
                    outputDir = tempDir.absolutePath,
                    sortMode = NovelMergeSortMode.SMART_AUTO,
                    headerStyle = NovelMergeChapterHeaderStyle.DETAILED
                )
            ).getOrThrow()

            val epubFile = File(epubOut.outputPath)
            assertTrue(epubFile.exists() && epubFile.length() > 0L)
            ZipFile(epubFile).use { zip ->
                val nav = zip.getInputStream(zip.getEntry("OEBPS/nav.xhtml")).bufferedReader().readText()
                val info = zip.getInputStream(zip.getEntry("OEBPS/info.xhtml")).bufferedReader().readText()
                val ch0 = zip.getInputStream(zip.getEntry("OEBPS/ch0.xhtml")).bufferedReader().readText()
                assertTrue(nav.contains("1. 第一章 初遇"))
                assertTrue(nav.indexOf("第一章 初遇") < nav.indexOf("第二章 黎明"))
                assertTrue(nav.indexOf("第二章 黎明") < nav.indexOf("独立番外：咖啡馆"))
                assertTrue(info.contains("共收录 3 篇小说"))
                assertTrue(ch0.contains("作者甲") && ch0.contains("晨星篇"))
            }

            val txtOut = gateway.exportMergedNovels(
                settings = settings,
                novels = listOf(n1 to c1, n2 to c2, n3 to c3),
                options = MergedNovelExportOptions(
                    bookTitle = "自定义顺序合集",
                    format = NovelExportFormatKind.TXT,
                    outputDir = tempDir.absolutePath,
                    sortMode = NovelMergeSortMode.CUSTOM,
                    customOrderIds = listOf(2001L, 1002L, 1001L)
                )
            ).getOrThrow()

            val txtContent = File(txtOut.outputPath).readText()
            assertTrue(txtContent.indexOf("1. 独立番外：咖啡馆") < txtContent.indexOf("2. 第二章 黎明"))
            assertTrue(txtContent.indexOf("2. 第二章 黎明") < txtContent.indexOf("3. 第一章 初遇"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
