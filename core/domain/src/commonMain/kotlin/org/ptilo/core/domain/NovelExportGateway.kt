package org.ptilo.core.domain

import org.ptilo.core.contracts.EpubExportOptionsDto
import org.ptilo.core.contracts.NovelExportFormatKind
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

data class NovelExportOutput(
    val outputPath: String,
    val relativePath: String,
    val format: NovelExportFormatKind,
    val sizeBytes: Long,
    val skipped: Boolean = false,
    val failedImages: List<String> = emptyList()
)

/**
 * 小说单篇与系列合集多格式导出网关（TXT / MD / HTML / EPUB / PDF）。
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
}
