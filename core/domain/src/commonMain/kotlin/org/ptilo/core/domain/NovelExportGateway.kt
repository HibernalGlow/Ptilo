package org.ptilo.core.domain

import org.ptilo.core.contracts.EpubExportOptionsDto
import org.ptilo.core.contracts.NovelExportFormatKind
import org.ptilo.core.contracts.NovelMergeChapterHeaderStyle
import org.ptilo.core.contracts.NovelMergeSortMode
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.OverwritePolicyKind
import org.ptilo.core.contracts.PdfExportOptionsDto

data class NovelExportOptions(
    val format: NovelExportFormatKind = NovelExportFormatKind.TXT,
    val outputDir: String? = null,
    val fileNameOverride: String? = null,
    val overwritePolicy: OverwritePolicyKind = OverwritePolicyKind.REPLACE,
    val epubOptions: EpubExportOptionsDto = EpubExportOptionsDto(),
    val pdfOptions: PdfExportOptionsDto = PdfExportOptionsDto()
)

data class SeriesNovelExportOptions(
    val seriesId: Long? = null,
    val authorId: Long? = null,
    val format: NovelExportFormatKind = NovelExportFormatKind.EPUB,
    val outputDir: String? = null,
    val mergeAllAuthorSeries: Boolean = false,
    val numberChapters: Boolean = true,
    val overwritePolicy: OverwritePolicyKind = OverwritePolicyKind.REPLACE,
    val epubOptions: EpubExportOptionsDto = EpubExportOptionsDto(),
    val pdfOptions: PdfExportOptionsDto = PdfExportOptionsDto()
)

data class MergedNovelExportOptions(
    val bookTitle: String = "",
    val authorOverride: String = "",
    val format: NovelExportFormatKind = NovelExportFormatKind.EPUB,
    val outputDir: String? = null,
    val fileNameOverride: String? = null,
    val sortMode: NovelMergeSortMode = NovelMergeSortMode.SMART_AUTO,
    val customOrderIds: List<Long> = emptyList(),
    val numberChapters: Boolean = true,
    val includeChapterMetadata: Boolean = true,
    val includeSourceIndex: Boolean = true,
    val headerStyle: NovelMergeChapterHeaderStyle = NovelMergeChapterHeaderStyle.DETAILED,
    val overwritePolicy: OverwritePolicyKind = OverwritePolicyKind.REPLACE,
    val epubOptions: EpubExportOptionsDto = EpubExportOptionsDto(),
    val pdfOptions: PdfExportOptionsDto = PdfExportOptionsDto()
)

data class NovelExportOutput(
    val outputPath: String,
    val relativePath: String,
    val format: NovelExportFormatKind,
    val sizeBytes: Long,
    val skipped: Boolean = false,
    val failedImages: List<String> = emptyList()
)

/**
 * 小说单篇、系列合集与跨系列任意多篇合并导出网关（TXT / MD / HTML / EPUB / PDF）。
 */
interface NovelExportGateway {
    suspend fun exportNovel(
        settings: PtiloSettings,
        novel: PixivNovel,
        content: NovelContent,
        options: NovelExportOptions = NovelExportOptions()
    ): Result<NovelExportOutput>

    suspend fun exportSeries(
        settings: PtiloSettings,
        series: NovelSeriesDetailDto,
        chapters: List<Pair<PixivNovel, NovelContent>>,
        options: SeriesNovelExportOptions = SeriesNovelExportOptions(seriesId = series.id)
    ): Result<NovelExportOutput>

    suspend fun exportMergedNovels(
        settings: PtiloSettings,
        novels: List<Pair<PixivNovel, NovelContent>>,
        options: MergedNovelExportOptions = MergedNovelExportOptions()
    ): Result<NovelExportOutput> {
        val sorted = NovelMergeSortEngine.sortByCandidate(
            items = novels,
            mode = options.sortMode,
            customOrderIds = options.customOrderIds
        ) { (novel, _) -> novel.toMergeCandidate() }
        val candidates = sorted.map { (novel, _) -> novel.toMergeCandidate() }
        val title = options.bookTitle.ifBlank { NovelMergeSortEngine.suggestBookTitle(candidates) }
        val author = options.authorOverride.ifBlank { NovelMergeSortEngine.summarizeAuthors(candidates) }
        val syntheticSeries = NovelSeriesDetailDto(
            id = 0L,
            title = title,
            authorName = author,
            total = sorted.size,
            totalCharacters = sorted.sumOf { (novel, content) ->
                novel.textLength.takeIf { it > 0 } ?: content.text.length
            }
        )
        return exportSeries(
            settings = settings,
            series = syntheticSeries,
            chapters = sorted,
            options = SeriesNovelExportOptions(
                seriesId = null,
                format = options.format,
                outputDir = options.outputDir,
                numberChapters = options.numberChapters,
                overwritePolicy = options.overwritePolicy,
                epubOptions = options.epubOptions,
                pdfOptions = options.pdfOptions
            )
        )
    }
}
