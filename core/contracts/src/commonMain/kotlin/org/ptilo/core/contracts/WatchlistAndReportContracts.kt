package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

@Serializable
enum class ReportTargetType {
    ILLUST,
    NOVEL,
    USER
}

@Serializable
data class ReportSubmitResultDto(
    val targetType: ReportTargetType,
    val targetId: Long,
    val topicId: Int,
    val accepted: Boolean = true,
    val message: String = ""
)

@Serializable
data class WatchlistActionResultDto(
    val seriesId: Long,
    val contentType: String = "manga",
    val watched: Boolean,
    val message: String = ""
)

@Serializable
data class CommentReplyBranchDto(
    val parentCommentId: Long,
    val replies: List<IllustCommentDto> = emptyList(),
    val nextCursor: String? = null,
    val loaded: Boolean = false
)

@Serializable
data class CommentPageDto(
    val comments: List<IllustCommentDto> = emptyList(),
    val nextCursor: String? = null,
    val replyBranches: List<CommentReplyBranchDto> = emptyList()
)

@Serializable
data class CommentTranslationDto(
    val commentId: Long,
    val parentCommentId: Long = 0L,
    val originalText: String = "",
    val translatedText: String = "",
    val targetLang: String = "",
    val engine: String = ""
)
