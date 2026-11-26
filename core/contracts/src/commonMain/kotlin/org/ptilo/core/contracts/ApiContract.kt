package org.ptilo.core.contracts

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object ExitCodes {
    const val SUCCESS = 0
    const val INTERNAL_ERROR = 1
    const val INVALID_ARGS = 2
    const val UNAUTHORIZED = 3
    const val NETWORK_ERROR = 4
    const val NOT_FOUND = 5
    const val CONFIRMATION_REQUIRED = 6
}

@Serializable
enum class ErrorCode(val exitCode: Int) {
    INVALID_ARGUMENT(ExitCodes.INVALID_ARGS),
    UNAUTHORIZED(ExitCodes.UNAUTHORIZED),
    TOKEN_EXPIRED(ExitCodes.UNAUTHORIZED),
    NETWORK_ERROR(ExitCodes.NETWORK_ERROR),
    NOT_FOUND(ExitCodes.NOT_FOUND),
    CONFIRMATION_REQUIRED(ExitCodes.CONFIRMATION_REQUIRED),
    IO_ERROR(ExitCodes.INTERNAL_ERROR),
    INTERNAL_ERROR(ExitCodes.INTERNAL_ERROR)
}

@Serializable
data class PtiloError(
    val code: ErrorCode,
    val message: String,
    val retryable: Boolean = false,
    val details: String? = null
)

@Serializable
data class PtiloMeta(
    val command: String? = null,
    val durationMs: Long = 0L,
    val activeUserId: Long? = null
)

@Serializable
data class PtiloResponse<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: PtiloError? = null,
    val meta: PtiloMeta? = null
) {
    companion object {
        fun <T> success(data: T, meta: PtiloMeta? = null): PtiloResponse<T> =
            PtiloResponse(ok = true, data = data, error = null, meta = meta)

        fun <T> failure(
            code: ErrorCode,
            message: String,
            retryable: Boolean = false,
            details: String? = null,
            meta: PtiloMeta? = null
        ): PtiloResponse<T> = PtiloResponse(
            ok = false,
            data = null,
            error = PtiloError(code = code, message = message, retryable = retryable, details = details),
            meta = meta
        )
    }
}

@Serializable
data class PagedResult<T>(
    val items: List<T>,
    val nextCursor: String? = null,
    val count: Int = items.size,
    val recommendationBatchId: String? = null,
    val persistenceWarning: String? = null
)

@Serializable
data class FileOutputInfo(
    val path: String,
    val format: String,
    val sizeBytes: Long
)

@Serializable
data class AccountSummaryDto(
    val userId: Long,
    val userName: String,
    val userAccount: String,
    val isPremium: Boolean,
    val isActive: Boolean,
    val avatarUrl: String = ""
)

@Serializable
data class AuthStatusDto(
    val authenticated: Boolean,
    val activeAccount: AccountSummaryDto? = null,
    val totalAccounts: Int = 0
)

@Serializable
data class AuthLoginStartDto(
    val loginUrl: String,
    val codeVerifier: String
)

@Serializable
data class IllustSummaryDto(
    val id: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val width: Int,
    val height: Int,
    val pageCount: Int,
    val totalBookmarks: Int,
    val totalViews: Int,
    val isBookmarked: Boolean,
    val isAi: Boolean,
    val isR18: Boolean,
    val tags: List<String>,
    val previewUrl: String,
    /** 列表接口可直接提供的多图预览地址；旧缓存没有该字段时为空。 */
    val pageUrls: List<String> = emptyList(),
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val type: String = "illust",
    val authorAvatarUrl: String = "",
    val recommendedFromIllustId: Long? = null,
    val recommendedFromTitle: String? = null,
    /** Use these original names for tag searches; legacy [tags] may contain translated labels. */
    val tagDetails: List<WorkTagDto> = emptyList(),
    val createDate: String = ""
) {
    val isUgoira: Boolean get() = type.equals("ugoira", ignoreCase = true) || tags.any {
        it.contains("うごイラ") || it.equals("ugoira", ignoreCase = true) || it.contains("动图") || it.contains("動图")
    }
}

@Serializable
data class IllustSeriesDetailDto(
    val id: Long,
    val title: String,
    val caption: String = "",
    val total: Int = 0,
    val authorId: Long = 0L,
    val authorName: String = "",
    val illusts: List<IllustSummaryDto> = emptyList(),
    val nextCursor: String? = null
)

@Serializable
data class NovelSummaryDto(
    val id: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val textLength: Int,
    val totalBookmarks: Int,
    val isBookmarked: Boolean,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val tags: List<String>,
    val coverUrl: String = "",
    val caption: String = "",
    val authorAvatarUrl: String = "",
    /** Use these original names for tag searches; legacy [tags] may contain translated labels. */
    val tagDetails: List<WorkTagDto> = emptyList()
)

@Serializable
data class NovelSeriesDetailDto(
    val id: Long,
    val title: String,
    val caption: String = "",
    val total: Int = 0,
    val totalCharacters: Int = 0,
    val authorId: Long = 0L,
    val authorName: String = "",
    val novels: List<NovelSummaryDto> = emptyList(),
    val nextCursor: String? = null
)

@Serializable
data class NovelReadDto(
    val id: Long,
    val title: String,
    val authorName: String,
    val text: String,
    val prevNovelId: Long? = null,
    val nextNovelId: Long? = null,
    val isBookmarked: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    // null identifies caches written before image metadata was persisted.
    val images: Map<String, String>? = null
)

@Serializable
data class UserSummaryDto(
    val id: Long,
    val name: String,
    val account: String,
    val avatarUrl: String,
    val isFollowed: Boolean = false
)

@Serializable
data class UserDetailDto(
    val id: Long,
    val name: String,
    val account: String,
    val avatarUrl: String,
    val comment: String = "",
    val isFollowed: Boolean = false,
    val totalIllusts: Int = 0,
    val totalManga: Int = 0,
    val totalNovels: Int = 0,
    val totalFollowUsers: Int = 0,
    val totalIllustSeries: Int = 0,
    val totalNovelSeries: Int = 0,
    val totalIllustBookmarksPublic: Int = 0,
    val totalMypixivUsers: Int = 0,
    val backgroundImageUrl: String = "",
    val gender: String = "",
    val region: String = "",
    val birthDay: String = "",
    val job: String = "",
    val webpage: String = "",
    val twitterAccount: String = "",
    val twitterUrl: String = "",
    val pawooUrl: String = "",
    val isPremium: Boolean = false,
    val workspaceInfo: Map<String, String> = emptyMap()
)

@Serializable
data class UserMangaSeriesItemDto(
    val id: Long,
    val title: String,
    val caption: String = "",
    val coverUrl: String = "",
    val workCount: Int = 0
)

@Serializable
data class UserNovelSeriesItemDto(
    val id: Long,
    val title: String,
    val caption: String = "",
    val contentCount: Int = 0,
    val totalCharacterCount: Int = 0
)

@Serializable
data class IllustDetailDto(
    val summary: IllustSummaryDto,
    val caption: String = "",
    val pageUrls: List<String> = emptyList()
)

@Serializable
data class BrowseHistoryDto(
    val workId: Long,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val coverUrl: String,
    val workType: String,
    val visitedAt: Long,
    val pageCount: Int = 1,
    val pageUrls: List<String> = emptyList()
)

@Serializable
data class TrendingTagDto(
    val tag: String,
    val translatedName: String? = null,
    val previewUrl: String = "",
    val workId: Long? = null,
    val workTitle: String = ""
)

@Serializable
data class IllustCommentDto(
    val id: Long,
    val comment: String,
    val date: String,
    val userId: Long,
    val userName: String,
    val userAvatarUrl: String = "",
    val parentCommentId: Long? = null,
    val hasReplies: Boolean = false,
    val replyCount: Int = 0,
    val stampId: Long? = null,
    val stampUrl: String? = null
)

@Serializable
data class DownloadTaskDto(
    val taskId: String,
    val workId: Long,
    val title: String,
    val workType: String,
    val state: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val files: List<FileOutputInfo> = emptyList(),
    val errorMessage: String? = null,
    val createdAt: Long,
    val authorName: String = "",
    val sourceUrl: String = "",
    val destFilePath: String = ""
)

@Serializable
data class DiagnosticItemDto(
    val name: String,
    val targetUrl: String,
    val success: Boolean,
    val latencyMs: Long,
    val httpStatus: Int? = null,
    val message: String
)

@Serializable
data class DiagnosticReportDto(
    val allSuccess: Boolean,
    val items: List<DiagnosticItemDto>
)

@Serializable
data class UgoiraFrameDto(
    val file: String,
    val delay: Int
)

@Serializable
data class UgoiraMetadataDto(
    val zipUrl: String,
    val frames: List<UgoiraFrameDto>
)

@Serializable
data class MutedTagDto(
    val tagName: String,
    val createdAt: Long
)

@Serializable
data class MutedUserDto(
    val userId: Long,
    val userName: String = "",
    val createdAt: Long
)

@Serializable
data class MutedWorkDto(
    val workId: Long,
    val workType: String = "illust",
    val title: String = "",
    val createdAt: Long
)

@Serializable
data class WatchLaterEntryDto(
    val workId: Long,
    val workType: String = "illust",
    val title: String = "",
    val authorName: String = "",
    val coverUrl: String = "",
    val addedAt: Long
)

@Serializable
data class NovelMarkerDto(
    val novelId: Long,
    val page: Int,
    val isCancelled: Boolean = false
)

@Serializable
data class MarkedNovelDto(
    val novel: NovelSummaryDto,
    val marker: NovelMarkerDto
)

@Serializable
data class ParsedNovelChapterDto(
    val title: String,
    val text: String,
    val pageIndex: Int
)

@Serializable
data class ParsedNovelDocumentDto(
    val title: String,
    val author: String,
    val chapters: List<ParsedNovelChapterDto>,
    val rawText: String,
    val plainText: String
)

@Serializable
data class SpotlightArticleDto(
    val id: Long,
    val title: String,
    val category: String = "",
    val subcategoryLabel: String = "",
    val publishDate: String = "",
    val thumbnailUrl: String = "",
    val articleUrl: String = ""
)

@Serializable
data class SearchAutocompleteTagDto(
    val name: String,
    val translatedName: String? = null
)

@Serializable
data class BookmarkTagDto(
    val name: String,
    val count: Int = 0,
    val isRegistered: Boolean = false
)

/** 覆盖式迁移（重命名/删除收藏标签）的结果汇总。 */
@Serializable
data class BookmarkTagMigrationResultDto(
    val tag: String,
    val operation: String,
    val newTag: String? = null,
    val restrict: String = "all",
    val workType: String = "all",
    val scanned: Int = 0,
    val updated: Int = 0,
    val failed: Int = 0,
    val failures: List<String> = emptyList(),
    val cancelled: Boolean = false
)

@Serializable
data class WatchlistSeriesDto(
    val id: Long,
    val title: String,
    val maskText: String = "",
    val url: String = "",
    val contentType: String = "manga",
    val lastPublishedContentTitle: String = "",
    val publishedContentCount: Int = 0,
    val userId: Long = 0L,
    val userName: String = ""
)

@Serializable
data class CommentStampDto(
    val stampId: Long,
    val stampUrl: String
)

@Serializable
data class ReportTopicDto(
    val topicId: Int,
    val name: String,
    val description: String = ""
)

@Serializable
data class NotificationItemDto(
    val id: Long,
    val title: String,
    val message: String = "",
    val createdAt: String = "",
    val targetUrl: String = "",
    val thumbnailUrl: String = ""
)

object PtiloJson {
    val instance = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
}
