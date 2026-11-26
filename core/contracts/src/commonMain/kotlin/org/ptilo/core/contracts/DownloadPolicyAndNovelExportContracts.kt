package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

@Serializable
enum class DownloadBucketKind {
    ILLUST,
    UGOIRA,
    NOVEL,
    SERIES,
    CAPTION,
    BACKUP,
    LOG
}

@Serializable
enum class StorageChoiceKind {
    APP_CACHE,
    LOCAL_DIRECTORY,
    MEDIA_STORE,
    SAF
}

@Serializable
enum class OverwritePolicyKind {
    SKIP,
    REPLACE,
    RENAME
}

@Serializable
data class DownloadPolicyDto(
    val bucket: DownloadBucketKind,
    val template: String,
    val directoryTemplate: String = "",
    val storageChoice: StorageChoiceKind = StorageChoiceKind.LOCAL_DIRECTORY,
    val storageLocation: String = "",
    val overwritePolicy: OverwritePolicyKind = OverwritePolicyKind.REPLACE,
    val pageIndexFrom1: Boolean = true,
    val padPageNumber: Boolean = false,
    val writeExifTags: Boolean = false,
    val wifiOnly: Boolean = false,
    val maxConcurrentDownloads: Int = 3
)

@Serializable
data class ResolvedDownloadTargetDto(
    val bucket: DownloadBucketKind,
    val relativePath: String,
    val resolvedTarget: String,
    val storageChoice: StorageChoiceKind,
    val overwritePolicy: OverwritePolicyKind,
    val skip: Boolean = false,
    val mimeType: String = ""
)

@Serializable
enum class NovelExportFormatKind {
    TXT,
    MD,
    HTML,
    EPUB,
    PDF
}

@Serializable
enum class EpubImageRetryModeDto {
    AUTO,
    BATCH,
    FOREGROUND
}

@Serializable
data class EpubExportOptionsDto(
    val embedImages: Boolean = true,
    val imageRetryMode: EpubImageRetryModeDto = EpubImageRetryModeDto.AUTO,
    val maxSilentRetries: Int = 3,
    val language: String = "zh-CN",
    val includeCaption: Boolean = true
)

@Serializable
data class PdfExportOptionsDto(
    val pageWidthPt: Int = 595,
    val pageHeightPt: Int = 842,
    val marginPt: Float = 48f,
    val bodyFontSizePt: Float = 12f,
    val chapterFontSizePt: Float = 18f,
    val lineSpacingMultiplier: Float = 1.55f,
    val includeCoverBlock: Boolean = true,
    val startChapterOnNewPage: Boolean = true
)

@Serializable
data class SeriesMergeExportOptionsDto(
    val seriesId: Long? = null,
    val authorId: Long? = null,
    val format: NovelExportFormatKind = NovelExportFormatKind.EPUB,
    val mergeAllAuthorSeries: Boolean = false,
    val numberChapters: Boolean = true,
    val truncateTxtHeaderAt: Int = 28,
    val epubOptions: EpubExportOptionsDto = EpubExportOptionsDto(),
    val pdfOptions: PdfExportOptionsDto = PdfExportOptionsDto()
)
