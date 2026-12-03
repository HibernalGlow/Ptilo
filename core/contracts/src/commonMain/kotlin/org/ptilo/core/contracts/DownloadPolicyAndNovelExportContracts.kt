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

@Serializable
enum class NovelMergeSortMode(val displayName: String, val description: String) {
    SMART_AUTO(
        "智能推荐序",
        "同系列自动聚合并按序章→正文章节→终章→番外自然排序，跨系列按作者与发布序衔接"
    ),
    SERIES_GROUP_THEN_CHAPTER(
        "按系列分组",
        "先按所属系列分组（单篇归类至末尾），组内按章节号与自然标题排序"
    ),
    TITLE_NATURAL_ASC(
        "标题自然序 A→Z",
        "识别中文数字、阿拉伯数字、罗马数字与上中下卷，按自然语义升序排列"
    ),
    TITLE_NATURAL_DESC(
        "标题自然序 Z→A",
        "按标题自然语义降序排列"
    ),
    AUTHOR_GROUP_THEN_SERIES(
        "按作者分组",
        "适合多作者同人合集：先按作者名分组，再按系列与章节序排列"
    ),
    PUBLISH_TIME_ASC(
        "发布时间从早到晚",
        "按发布时间或作品 ID 升序排列，还原连载时间线"
    ),
    PUBLISH_TIME_DESC(
        "发布时间从晚到早",
        "按发布时间或作品 ID 降序排列，最新篇章排在最前"
    ),
    BOOKMARKS_DESC(
        "收藏热度优先",
        "按收藏数从高到低排列，精选高人气篇章在前"
    ),
    WORD_COUNT_DESC(
        "字数从多到少",
        "长篇主线在前，短篇番外在后"
    ),
    WORD_COUNT_ASC(
        "字数从少到多",
        "短篇轻读在前，长篇压轴"
    ),
    CUSTOM(
        "自定义顺序",
        "完全遵循手动上移/下移/置顶调整后的章节顺序"
    )
}

@Serializable
enum class NovelMergeChapterHeaderStyle(val displayName: String) {
    DETAILED("完整信息（作者 · 系列 · 字数 · 标签）"),
    COMPACT("精简信息（作者 · 系列）"),
    MINIMAL("仅章节标题")
}

@Serializable
data class MergedNovelExportOptionsDto(
    val bookTitle: String = "",
    val authorOverride: String = "",
    val format: NovelExportFormatKind = NovelExportFormatKind.EPUB,
    val sortMode: NovelMergeSortMode = NovelMergeSortMode.SMART_AUTO,
    val customOrderIds: List<Long> = emptyList(),
    val numberChapters: Boolean = true,
    val includeChapterMetadata: Boolean = true,
    val includeSourceIndex: Boolean = true,
    val headerStyle: NovelMergeChapterHeaderStyle = NovelMergeChapterHeaderStyle.DETAILED,
    val epubOptions: EpubExportOptionsDto = EpubExportOptionsDto(),
    val pdfOptions: PdfExportOptionsDto = PdfExportOptionsDto()
)

@Serializable
data class BatchDownloadLinksExportDto(
    val count: Int,
    val urls: List<String>,
    val savedFilePath: String? = null
)

@Serializable
data class BatchNovelDownloadResultDto(
    val mode: String,
    val totalRequested: Int,
    val completedCount: Int,
    val skippedCount: Int = 0,
    val failedIds: List<Long> = emptyList(),
    val tasks: List<DownloadTaskDto> = emptyList(),
    val mergedOutputPath: String? = null
)
