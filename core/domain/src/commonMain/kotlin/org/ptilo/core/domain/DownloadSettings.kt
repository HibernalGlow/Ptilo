package org.ptilo.core.domain

import org.ptilo.core.domain.download.OverwritePolicy

enum class DateGroupingMode(val displayName: String, val pattern: String) {
    NONE("不按日期", ""),
    YEAR("按年份", "{date:yyyy}"),
    YEAR_MONTH("按年月（推荐）", "{date:yyyy}/{date:MM}"),
    YEAR_MONTH_DAY("按年月日", "{date:yyyy}/{date:MM}/{date:dd}"),
}

enum class DateGroupingSource(val displayName: String, val variableName: String) {
    DOWNLOADED("下载日期", "downloaded"),
    CREATED("投稿日期", "created"),
}

data class DownloadSettings(
    val directDownloadAllImage: Boolean = true,
    val writeTagsToImageExif: Boolean = false,
    val silentDownload: Boolean = false,
    val r18DivideSave: Boolean = false,
    val AIDivideSave: Boolean = false,
    val illustPath: String = "",
    val novelPath: String = "",
    val gifResultPath: String = "",
    val gifZipPath: String = "",
    val gifUnzipPath: String = "",
    val webDownloadPath: String = "",
    val fileNameJson: String = "",
    val rootPathUri: String = "",
    val downloadWay: Int = 0,
    val transformerType: Int = 5,
    val illustLongPressDownload: Boolean = false,
    val saveForSeparateAuthorStatus: Int = 0,
    val autoPostLikeWhenDownload: Boolean = false,
    val autoSnapshotOnBookmark: Boolean = false,
    val autoSnapshotOnIllustManga: Boolean = false,
    val autoSnapshotPreferCachedOriginal: Boolean = false,
    val autoSnapshotMaxMb: Int = 200,
    val imageCacheMaxMb: Int = 250,
    val originalImageCacheMaxMb: Int = 1024,
    val toastDownloadResult: Boolean = true,
    val mutedDownloadToasts: List<String> = emptyList(),
    val downloadToastsMigrated: Boolean = false,
    val autoExportIllustCaption: Boolean = false,
    val autoExportCaptionMinLength: Int = 1,
    val downloadLimitType: Int = 0,
    val maxConcurrentDownloads: Int = 3,
    val downloadConcurrentTasks: Int = 3,
    val fileNameTemplate: String = "{id}_{title}_p{page}",
    val directoryTemplate: String = "",
    val dateGroupingMode: DateGroupingMode = DateGroupingMode.NONE,
    val dateGroupingSource: DateGroupingSource = DateGroupingSource.DOWNLOADED,
    val createIllustSubfolder: Boolean = false,
    val downloadOverwritePolicy: OverwritePolicy = OverwritePolicy.Replace,
    val downloadPageIndexFrom1: Boolean = true,
    val downloadPadPageNumber: Boolean = false,
    val ugoiraSaveFormat: Int = 1,
    val desktopDownloadDir: String = "",
)
