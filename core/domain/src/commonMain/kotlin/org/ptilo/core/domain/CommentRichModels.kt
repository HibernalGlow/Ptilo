package org.ptilo.core.domain

import org.ptilo.core.contracts.CommentStampDto
import org.ptilo.core.contracts.IllustCommentDto

data class CommentReplyBranch(
    val parentCommentId: Long,
    val replies: List<IllustCommentDto> = emptyList(),
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val nextCursor: String? = null
)

data class TranslationEntry(
    val commentId: Long,
    val translatedText: String,
    val targetLang: String = "",
    val engine: String = "",
    val visible: Boolean = true
)

enum class CommentComposerPicker {
    NONE,
    KAOMOJI,
    STAMP
}

data class CommentThreadState(
    val rootComment: IllustCommentDto,
    val artworkAuthorId: Long,
    val replyBranch: CommentReplyBranch = CommentReplyBranch(rootComment.id),
    val translations: Map<Long, TranslationEntry> = emptyMap()
) {
    val isAuthorComment: Boolean
        get() = artworkAuthorId == rootComment.userId
}

data class CommentComposerState(
    val draftText: String = "",
    val replyToComment: IllustCommentDto? = null,
    val replyParentCommentId: Long? = null,
    val activePicker: CommentComposerPicker = CommentComposerPicker.NONE,
    val availableStamps: List<CommentStampDto> = emptyList(),
    val sending: Boolean = false,
    val errorMessage: String? = null
) {
    val canSendText: Boolean
        get() = !sending && draftText.isNotBlank()
}
