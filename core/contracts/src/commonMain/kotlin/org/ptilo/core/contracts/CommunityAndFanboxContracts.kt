package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

@Serializable
data class ArtlistDto(
    val id: Long,
    val uid: Long,
    val name: String,
    val description: String = "",
    val ownerName: String = "",
    val workCount: Int = 0,
    val saveCount: Int = 0,
    val saved: Boolean = false,
    val cover: IllustSummaryDto? = null,
    val containsWork: Boolean = false
)

@Serializable
data class ArtlistPageDto(
    val items: List<ArtlistDto> = emptyList(),
    val nextBefore: Long? = null
)

@Serializable
data class ArtlistCreateRequestDto(
    val name: String,
    val description: String = "",
    val ownerName: String = "",
    val requestId: String = ""
)

@Serializable
data class ArtlistEditRequestDto(
    val name: String? = null,
    val description: String? = null,
    val coverId: Long? = null
)

@Serializable
data class SynonymTargetDto(
    val id: Long = 0L,
    val name: String,
    val createdAt: Long = 0L,
    val lastUsedAt: Long = 0L
)

@Serializable
data class SynonymTagDto(
    val id: Long = 0L,
    val targetId: Long = 0L,
    val name: String,
    val remark: String? = null,
    val createdAt: Long = 0L
)

@Serializable
data class SynonymGroupDto(
    val target: SynonymTargetDto,
    val synonyms: List<SynonymTagDto> = emptyList()
)

@Serializable
data class RequestPlanDto(
    val id: Long,
    val standardPrice: Int = 0,
    val aiType: Int = 0,
    val titleOriginal: String? = null,
    val titleTranslation: String? = null,
    val titleLang: String? = null,
    val descriptionOriginal: String? = null,
    val descriptionTranslation: String? = null,
    val descriptionLang: String? = null,
    val coverImageUrl: String? = null,
    val cardImageUrl: String? = null,
    val acceptAdult: Boolean = false,
    val acceptAnonymous: Boolean = false,
    val acceptIllust: Boolean = false,
    val acceptUgoira: Boolean = false,
    val acceptManga: Boolean = false,
    val acceptNovel: Boolean = false
) {
    val displayTitle: String
        get() = titleTranslation?.takeIf { it.isNotBlank() } ?: titleOriginal.orEmpty()

    val displayDescription: String
        get() = descriptionTranslation?.takeIf { it.isNotBlank() } ?: descriptionOriginal.orEmpty()
}

@Serializable
data class RequestPlanDetailDto(
    val plan: RequestPlanDto,
    val author: UserSummaryDto? = null,
    val authorBackgroundImageUrl: String? = null,
    val commissionWebUrl: String = ""
)

@Serializable
data class FanboxCreatorDto(
    val creatorId: String,
    val userId: String = "",
    val name: String = "",
    val iconUrl: String = "",
    val description: String = "",
    val coverImageUrl: String = "",
    val hasAdultContent: Boolean = false,
    val isFollowed: Boolean = false,
    val isSupported: Boolean = false,
    val hasPublishedPost: Boolean = false,
    val category: String? = null,
    val profileImageUrls: List<String> = emptyList()
)

@Serializable
data class FanboxPlanDto(
    val id: String,
    val title: String = "",
    val fee: Int = 0,
    val description: String = "",
    val coverImageUrl: String = "",
    val creatorId: String = "",
    val hasAdultContent: Boolean = false
)

@Serializable
data class FanboxCommentDto(
    val id: String,
    val body: String = "",
    val createdDatetime: String = "",
    val likeCount: Int = 0,
    val isLiked: Boolean = false,
    val userId: String = "",
    val userName: String = "",
    val userIconUrl: String = "",
    val replies: List<FanboxCommentDto> = emptyList()
)

@Serializable
data class FanboxPostBodyBlockDto(
    val type: String,
    val text: String? = null,
    val imageId: String? = null,
    val imageUrl: String? = null,
    val imageThumbnailUrl: String? = null,
    val fileId: String? = null,
    val fileName: String? = null,
    val fileExtension: String? = null,
    val fileSize: Long = 0L,
    val fileUrl: String? = null,
    val embedProvider: String? = null,
    val embedContentId: String? = null,
    val linkUrl: String? = null
)

@Serializable
data class FanboxPostDto(
    val id: String,
    val title: String = "",
    val creatorId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userIconUrl: String = "",
    val feeRequired: Int = 0,
    val publishedDatetime: String = "",
    val tags: List<String> = emptyList(),
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val isRestricted: Boolean = false,
    val hasAdultContent: Boolean = false,
    val coverUrl: String = "",
    val excerpt: String = "",
    val type: String? = null,
    val bodyText: String? = null,
    val bodyHtml: String? = null,
    val blocks: List<FanboxPostBodyBlockDto> = emptyList()
)

@Serializable
data class Nana7miQuotaWindowDto(
    val key: String = "",
    val scope: String = "",
    val windowHours: Int = 0,
    val used: Double = 0.0,
    val max: Int = 0,
    val remaining: Double? = null,
    val resetsAt: Long? = null
)

@Serializable
data class Nana7miUsageDto(
    val uid: Long = 0L,
    val planKey: String = "free",
    val planLabel: String = "Free",
    val multiplier: Int = 1,
    val expiresAt: Long? = null,
    val ownedPlan: String? = null,
    val ownedExpiresAt: Long? = null,
    val serverTime: Long = 0L,
    val quotas: List<Nana7miQuotaWindowDto> = emptyList(),
    val translateEnabled: Boolean = false,
    val translateQuotas: List<Nana7miQuotaWindowDto> = emptyList()
)

@Serializable
data class ReferralTaskDto(
    val key: String,
    val status: String = "new",
    val progress: Int = 0,
    val target: Int = 1,
    val plan: String = "pro",
    val days: Int = 7,
    val enabled: Boolean = true,
    val reviewNote: String? = null,
    val submittedUrl: String? = null
)

@Serializable
data class ReferralCardDto(
    val id: Long,
    val taskKey: String,
    val plan: String = "pro",
    val days: Int = 7,
    val issuedAt: Long = 0L,
    val expiresAt: Long = 0L,
    val activatedAt: Long = 0L
)

@Serializable
data class ReferralPlanDto(
    val uid: Long? = null,
    val campaign: String? = null,
    val campaigns: List<String> = emptyList(),
    val enabled: Boolean = false,
    val code: String? = null,
    val inviteUrl: String? = null,
    val inviterUid: Long? = null,
    val inviteRejected: Boolean = false,
    val effective: Int = 0,
    val retained: Int = 0,
    val pendingInvites: Int = 0,
    val flaggedInvites: Int = 0,
    val activeUntil: Long = 0L,
    val tasks: List<ReferralTaskDto> = emptyList(),
    val cards: List<ReferralCardDto> = emptyList()
)

@Serializable
data class CorpusTagDto(
    val name: String,
    val count: Int = 0,
    val previewUrls: List<String> = emptyList()
)

@Serializable
data class PinnedContentDto(
    val kind: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val avatarOrCoverUrl: String = "",
    val terms: List<String> = emptyList(),
    val userId: Long? = null,
    val pinnedAt: Long = 0L
)

@Serializable
data class ThemeColorPresetDto(
    val index: Int,
    val name: String,
    val hex: String,
    val colorArgb: Long,
    val selected: Boolean = false,
    val isCustom: Boolean = false
)

@Serializable
data class PlazaPostDto(
    val id: Long,
    val uid: Long,
    val displayName: String,
    val title: String = "",
    val text: String,
    val createdAt: Long = 0L,
    val objectId: Long? = null,
    val objectType: String? = null,
    val replyTo: Long? = null,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val liked: Boolean = false,
    val avatarUrl: String? = null,
    val imageUrls: List<String> = emptyList(),
    val linkedIllust: IllustSummaryDto? = null
)

@Serializable
data class ChatRoomDto(
    val roomId: String,
    val kind: String = "global",
    val peerUid: Long? = null,
    val peerDisplayName: String? = null,
    val unreadCount: Int? = null,
    val lastReadMessageId: Long? = null,
    val muted: Boolean = false,
    val pinned: Boolean = false,
    val lastMessagePreview: String? = null,
    val lastMessageAt: Long? = null
)

@Serializable
data class ChatMessageDto(
    val id: Long = 0L,
    val roomId: String = "global",
    val uid: Long,
    val clientMsgId: String? = null,
    val displayName: String? = null,
    val text: String? = null,
    val illustId: Long? = null,
    val stickerId: Long? = null,
    val replyToMessageId: String? = null,
    val replyToDisplayName: String? = null,
    val replyToText: String? = null,
    val ts: Long = 0L
)

@Serializable
data class AccountBackupStatusDto(
    val uid: Long = 0L,
    val bound: Boolean = false,
    val emailMasked: String? = null,
    val updatedAt: Long = 0L,
    val codeSent: Boolean = false,
    val message: String = ""
)
