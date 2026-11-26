package org.ptilo.core.domain

import org.ptilo.core.contracts.AccountBackupStatusDto
import org.ptilo.core.contracts.ArtlistCreateRequestDto
import org.ptilo.core.contracts.ArtlistDto
import org.ptilo.core.contracts.ArtlistEditRequestDto
import org.ptilo.core.contracts.ArtlistPageDto
import org.ptilo.core.contracts.ChatMessageDto
import org.ptilo.core.contracts.ChatRoomDto
import org.ptilo.core.contracts.CorpusTagDto
import org.ptilo.core.contracts.Nana7miUsageDto
import org.ptilo.core.contracts.PinnedContentDto
import org.ptilo.core.contracts.PlazaPostDto
import org.ptilo.core.contracts.ReferralPlanDto
import org.ptilo.core.contracts.SynonymGroupDto

/**
 * Shaft 社区与扩展后端网关接口（Artlists / 同义词词典 / Nana7mi / 推介计划 / 作品库 /
 * 置顶内容 / 广场 / 聊天室 / 邮箱备份恢复 / 换机迁移）。
 */
interface ShaftCommunityGateway {

    // ── Artlists 画单 ──
    suspend fun getArtlists(
        settings: PtiloSettings,
        scope: String = "all",
        before: Long? = null,
        containsWorkId: Long? = null
    ): ArtlistPageDto = ArtlistPageDto()

    suspend fun getArtlistDetail(
        settings: PtiloSettings,
        artlistId: Long
    ): ArtlistDto? = null

    suspend fun getArtlistWorks(
        settings: PtiloSettings,
        artlistId: Long,
        cursor: String? = null
    ): PagedItems<PixivIllust> = PagedItems(emptyList())

    suspend fun createArtlist(
        settings: PtiloSettings,
        request: ArtlistCreateRequestDto
    ): ArtlistDto {
        throw UnsupportedOperationException("当前网关不支持创建画单")
    }

    suspend fun editArtlist(
        settings: PtiloSettings,
        artlistId: Long,
        request: ArtlistEditRequestDto
    ): ArtlistDto {
        throw UnsupportedOperationException("当前网关不支持编辑画单")
    }

    suspend fun deleteArtlist(
        settings: PtiloSettings,
        artlistId: Long
    ): Boolean = false

    suspend fun addWorkToArtlist(
        settings: PtiloSettings,
        artlistId: Long,
        workId: Long
    ): ArtlistDto {
        throw UnsupportedOperationException("当前网关不支持向画单添加作品")
    }

    suspend fun removeWorkFromArtlist(
        settings: PtiloSettings,
        artlistId: Long,
        workId: Long
    ): ArtlistDto {
        throw UnsupportedOperationException("当前网关不支持从画单移除作品")
    }

    suspend fun setArtlistSaved(
        settings: PtiloSettings,
        artlistId: Long,
        saved: Boolean
    ): ArtlistDto {
        throw UnsupportedOperationException("当前网关不支持收藏/取消收藏画单")
    }

    // ── Synonyms 同义词词典 ──
    suspend fun listSynonymGroups(
        settings: PtiloSettings
    ): List<SynonymGroupDto> = emptyList()

    suspend fun syncSynonyms(
        settings: PtiloSettings,
        groups: List<SynonymGroupDto>
    ): List<SynonymGroupDto> = groups

    suspend fun searchSynonyms(
        settings: PtiloSettings,
        query: String
    ): List<SynonymGroupDto> = emptyList()

    // ── Nana7mi 用量与认领 ──
    suspend fun getNana7miUsage(
        settings: PtiloSettings,
        uid: Long
    ): Nana7miUsageDto = Nana7miUsageDto(uid = uid)

    suspend fun claimAfdianOrder(
        settings: PtiloSettings,
        uid: Long,
        outTradeNo: String
    ): Nana7miUsageDto {
        throw UnsupportedOperationException("当前网关不支持爱发电订单认领")
    }

    // ── Referral 推介计划 ──
    suspend fun getReferralPlan(
        settings: PtiloSettings,
        campaign: String? = null
    ): ReferralPlanDto = ReferralPlanDto()

    suspend fun bindReferralInviter(
        settings: PtiloSettings,
        code: String,
        campaign: String? = null
    ): ReferralPlanDto {
        throw UnsupportedOperationException("当前网关不支持绑定推介邀请码")
    }

    suspend fun claimReferralReward(
        settings: PtiloSettings,
        taskKey: String,
        campaign: String? = null
    ): ReferralPlanDto {
        throw UnsupportedOperationException("当前网关不支持领取推介奖励")
    }

    suspend fun activateReferralCard(
        settings: PtiloSettings,
        cardId: Long,
        campaign: String? = null
    ): ReferralPlanDto {
        throw UnsupportedOperationException("当前网关不支持激活推介体验卡")
    }

    // ── Corpus 作品库 ──
    suspend fun getCorpusTags(
        settings: PtiloSettings,
        limit: Int = 60,
        minWorks: Int? = null
    ): List<CorpusTagDto> = emptyList()

    suspend fun getCorpusWorks(
        settings: PtiloSettings,
        tag: String? = null,
        limit: Int = 30,
        cursor: String? = null,
        r18Limit: Int = 0,
        minBookmarks: Int? = null
    ): PagedItems<PixivIllust> = PagedItems(emptyList())

    // ── Pinned Content 置顶内容 ──
    suspend fun getPinnedContent(
        settings: PtiloSettings,
        kind: String? = null
    ): List<PinnedContentDto> = emptyList()

    suspend fun savePinnedContent(
        settings: PtiloSettings,
        item: PinnedContentDto
    ): List<PinnedContentDto> = emptyList()

    suspend fun removePinnedContent(
        settings: PtiloSettings,
        kind: String,
        id: String
    ): Boolean = false

    // ── Plaza 广场 ──
    suspend fun getPlazaPosts(
        settings: PtiloSettings,
        before: Long? = null,
        limit: Int = 20,
        authorUid: Long? = null,
        replyTo: Long? = null
    ): PagedItems<PlazaPostDto> = PagedItems(emptyList())

    suspend fun createPlazaPost(
        settings: PtiloSettings,
        title: String = "",
        text: String,
        mediaIds: List<String> = emptyList(),
        objectId: Long? = null,
        objectType: String? = null,
        replyTo: Long? = null
    ): PlazaPostDto {
        throw UnsupportedOperationException("当前网关不支持广场发帖")
    }

    suspend fun setPlazaPostLiked(
        settings: PtiloSettings,
        postId: Long,
        liked: Boolean
    ): PlazaPostDto {
        throw UnsupportedOperationException("当前网关不支持广场点赞")
    }

    suspend fun reportPlazaPost(
        settings: PtiloSettings,
        postId: Long,
        targetType: String = "post",
        reason: String,
        details: String = ""
    ): Boolean = false

    // ── Chat 聊天室 ──
    suspend fun getChatRooms(
        settings: PtiloSettings,
        uid: Long,
        limit: Int = 50,
        cursor: String? = null
    ): PagedItems<ChatRoomDto> = PagedItems(emptyList())

    suspend fun getChatMessages(
        settings: PtiloSettings,
        roomId: String = "global",
        limit: Int = 50,
        beforeMessageId: Long? = null
    ): List<ChatMessageDto> = emptyList()

    suspend fun sendChatMessage(
        settings: PtiloSettings,
        roomId: String = "global",
        text: String,
        illustId: Long? = null,
        stickerId: Long? = null,
        replyToMessageId: String? = null
    ): ChatMessageDto {
        throw UnsupportedOperationException("当前网关不支持发送聊天消息")
    }

    suspend fun markChatRoomRead(
        settings: PtiloSettings,
        roomId: String,
        uid: Long,
        lastReadMessageId: Long
    ): Boolean = false

    // ── Email Backup & Restore 邮箱备份恢复 ──
    suspend fun getAccountBackupStatus(
        settings: PtiloSettings,
        uid: Long
    ): AccountBackupStatusDto = AccountBackupStatusDto(uid = uid)

    suspend fun requestEmailBackupCode(
        settings: PtiloSettings,
        email: String,
        forRestore: Boolean = false
    ): AccountBackupStatusDto {
        throw UnsupportedOperationException("当前网关不支持邮箱验证码请求")
    }

    suspend fun confirmEmailBackup(
        settings: PtiloSettings,
        email: String,
        code: String,
        session: AccountSession
    ): AccountBackupStatusDto {
        throw UnsupportedOperationException("当前网关不支持确认邮箱备份")
    }

    suspend fun restoreAccountFromEmail(
        settings: PtiloSettings,
        email: String,
        code: String
    ): Result<AccountSession> = Result.failure(
        UnsupportedOperationException("当前网关不支持通过邮箱恢复账号")
    )

    // ── Device Transfer 换机迁移 ──
    suspend fun createDeviceTransferCode(
        settings: PtiloSettings,
        uid: Long
    ): String {
        throw UnsupportedOperationException("当前网关不支持生成换机配对码")
    }

    suspend fun exportDeviceTransferPayload(
        settings: PtiloSettings,
        uid: Long,
        pairingCode: String
    ): ByteArray {
        throw UnsupportedOperationException("当前网关不支持导出换机迁移包")
    }

    suspend fun importDeviceTransferPayload(
        settings: PtiloSettings,
        pairingCode: String,
        payload: ByteArray
    ): Result<AccountSession> = Result.failure(
        UnsupportedOperationException("当前网关不支持导入换机迁移包")
    )
}
