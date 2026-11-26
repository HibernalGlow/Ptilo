package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

@Serializable
data class UgoiraClipRangeDto(
    val startFrame: Int,
    val endFrame: Int,
    val totalFrames: Int
)

@Serializable
enum class UgoiraClipExportFormat {
    GIF,
    MP4,
    ZIP,
    WEBP
}

@Serializable
data class UgoiraClipSpecDto(
    val illustId: Long,
    val range: UgoiraClipRangeDto,
    val format: UgoiraClipExportFormat = UgoiraClipExportFormat.GIF,
    val speedMultiplier: Float = 1.0f,
    val shareCopy: Boolean = false,
    val outputDir: String? = null
)

@Serializable
data class UgoiraClipExportResultDto(
    val illustId: Long,
    val range: UgoiraClipRangeDto,
    val requestedFormat: UgoiraClipExportFormat,
    val actualFormat: UgoiraClipExportFormat,
    val fellBackToGif: Boolean = false,
    val output: FileOutputInfo
)

@Serializable
data class SnapshotCommentThreadDto(
    val comment: IllustCommentDto,
    val replies: List<IllustCommentDto> = emptyList()
)

@Serializable
data class SnapshotCommentCacheDto(
    val illustId: Long = 0L,
    val threads: List<SnapshotCommentThreadDto> = emptyList()
)

@Serializable
enum class SnapshotOriginalCoverageDto {
    ALL,
    SOME,
    NONE
}

@Serializable
data class SnapshotManifestBundleDto(
    val schemaVersion: Int = 1,
    val snapshotId: String,
    val createdAt: Long = 0L,
    val illustId: Long,
    val type: String = "illust",
    val isAuto: Boolean = false,
    val includeComments: Boolean = false,
    val includeOriginal: Boolean = false,
    val originalPageCount: Int? = null,
    val originalCoverage: SnapshotOriginalCoverageDto = SnapshotOriginalCoverageDto.NONE,
    val isBookmarked: Boolean = false,
    val isFollowed: Boolean = false,
    val xRestrict: Int? = null,
    val pageCount: Int? = null,
    val title: String? = null,
    val authorName: String? = null,
    val authorId: Long? = null,
    val coverPath: String? = null,
    val coverWidth: Int? = null,
    val coverHeight: Int? = null,
    val fileCount: Int = 0,
    val totalSize: Long = 0L,
    val assets: Map<String, String> = emptyMap(),
    val illust: IllustDetailDto? = null,
    val comments: SnapshotCommentCacheDto? = null,
    val hasUgoiraFrames: Boolean = false
)
