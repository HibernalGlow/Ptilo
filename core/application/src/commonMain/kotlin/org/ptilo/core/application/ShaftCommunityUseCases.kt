package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.AccountBackupStatusDto
import org.ptilo.core.contracts.ArtlistCreateRequestDto
import org.ptilo.core.contracts.ArtlistDto
import org.ptilo.core.contracts.ArtlistEditRequestDto
import org.ptilo.core.contracts.ArtlistPageDto
import org.ptilo.core.contracts.ChatMessageDto
import org.ptilo.core.contracts.ChatRoomDto
import org.ptilo.core.contracts.CorpusTagDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.Nana7miUsageDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PinnedContentDto
import org.ptilo.core.contracts.PlazaPostDto
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.ReferralPlanDto
import org.ptilo.core.contracts.SynonymGroupDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.ShaftCommunityGateway
import org.ptilo.core.domain.currentTimeMillis

/**
 * P2 社区生态（画单 / 同义词 / Nana7mi / 推介计划 / 作品库 / 置顶 / 广场 / 聊天室）
 * 与 P3 账号邮箱备份恢复 / 换机迁移用例集。
 */
class ShaftCommunityUseCases(
    private val gateway: ShaftCommunityGateway,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository
) {
    private inline fun <T> runSafe(command: String, block: () -> T): PtiloResponse<T> {
        val start = currentTimeMillis()
        return try {
            PtiloResponse.success(
                data = block(),
                meta = PtiloMeta(command, currentTimeMillis() - start, accountRepository.getActiveAccount()?.userId)
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (iae: IllegalArgumentException) {
            PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, iae.message ?: "参数无效")
        } catch (e: Exception) {
            PtiloResponse.failure(ErrorCode.NETWORK_ERROR, e.message ?: "$command 执行失败", retryable = true)
        }
    }

    // ── Artlists ──
    suspend fun getArtlists(scope: String = "all", before: Long? = null, containsWorkId: Long? = null): PtiloResponse<ArtlistPageDto> =
        runSafe("community.artlists.list") { gateway.getArtlists(settingsRepository.load(), scope, before, containsWorkId) }

    suspend fun getArtlistDetail(artlistId: Long): PtiloResponse<ArtlistDto> =
        runSafe("community.artlists.detail") {
            gateway.getArtlistDetail(settingsRepository.load(), artlistId) ?: throw IllegalArgumentException("未找到画单 #$artlistId")
        }

    suspend fun getArtlistWorks(artlistId: Long, cursor: String? = null): PtiloResponse<PagedResult<PixivIllust>> =
        runSafe("community.artlists.works") {
            val page = gateway.getArtlistWorks(settingsRepository.load(), artlistId, cursor)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun createArtlist(request: ArtlistCreateRequestDto): PtiloResponse<ArtlistDto> =
        runSafe("community.artlists.create") {
            require(request.name.isNotBlank()) { "画单名称不能为空" }
            gateway.createArtlist(settingsRepository.load(), request)
        }

    suspend fun editArtlist(artlistId: Long, request: ArtlistEditRequestDto): PtiloResponse<ArtlistDto> =
        runSafe("community.artlists.edit") { gateway.editArtlist(settingsRepository.load(), artlistId, request) }

    suspend fun deleteArtlist(artlistId: Long): PtiloResponse<Boolean> =
        runSafe("community.artlists.delete") { gateway.deleteArtlist(settingsRepository.load(), artlistId) }

    suspend fun addWorkToArtlist(artlistId: Long, workId: Long): PtiloResponse<ArtlistDto> =
        runSafe("community.artlists.add_work") { gateway.addWorkToArtlist(settingsRepository.load(), artlistId, workId) }

    suspend fun removeWorkFromArtlist(artlistId: Long, workId: Long): PtiloResponse<ArtlistDto> =
        runSafe("community.artlists.remove_work") { gateway.removeWorkFromArtlist(settingsRepository.load(), artlistId, workId) }

    suspend fun setArtlistSaved(artlistId: Long, saved: Boolean): PtiloResponse<ArtlistDto> =
        runSafe("community.artlists.save") { gateway.setArtlistSaved(settingsRepository.load(), artlistId, saved) }

    // ── Synonyms ──
    suspend fun listSynonymGroups(): PtiloResponse<List<SynonymGroupDto>> =
        runSafe("community.synonyms.list") { gateway.listSynonymGroups(settingsRepository.load()) }

    suspend fun syncSynonyms(groups: List<SynonymGroupDto>): PtiloResponse<List<SynonymGroupDto>> =
        runSafe("community.synonyms.sync") { gateway.syncSynonyms(settingsRepository.load(), groups) }

    suspend fun searchSynonyms(query: String): PtiloResponse<List<SynonymGroupDto>> =
        runSafe("community.synonyms.search") { gateway.searchSynonyms(settingsRepository.load(), query) }

    // ── Nana7mi & Referral ──
    suspend fun getNana7miUsage(): PtiloResponse<Nana7miUsageDto> =
        runSafe("community.nana7mi.usage") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            gateway.getNana7miUsage(settingsRepository.load(), uid)
        }

    suspend fun claimAfdianOrder(outTradeNo: String): PtiloResponse<Nana7miUsageDto> =
        runSafe("community.nana7mi.claim") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            require(outTradeNo.isNotBlank()) { "订单号不能为空" }
            gateway.claimAfdianOrder(settingsRepository.load(), uid, outTradeNo)
        }

    suspend fun getReferralPlan(campaign: String? = null): PtiloResponse<ReferralPlanDto> =
        runSafe("community.referral.state") { gateway.getReferralPlan(settingsRepository.load(), campaign) }

    suspend fun bindReferralInviter(code: String, campaign: String? = null): PtiloResponse<ReferralPlanDto> =
        runSafe("community.referral.bind") {
            require(code.isNotBlank()) { "邀请码不能为空" }
            gateway.bindReferralInviter(settingsRepository.load(), code, campaign)
        }

    suspend fun claimReferralReward(taskKey: String, campaign: String? = null): PtiloResponse<ReferralPlanDto> =
        runSafe("community.referral.claim") { gateway.claimReferralReward(settingsRepository.load(), taskKey, campaign) }

    suspend fun activateReferralCard(cardId: Long, campaign: String? = null): PtiloResponse<ReferralPlanDto> =
        runSafe("community.referral.activate") { gateway.activateReferralCard(settingsRepository.load(), cardId, campaign) }

    // ── Corpus & Pinned ──
    suspend fun getCorpusTags(limit: Int = 60, minWorks: Int? = null): PtiloResponse<List<CorpusTagDto>> =
        runSafe("community.corpus.tags") { gateway.getCorpusTags(settingsRepository.load(), limit, minWorks) }

    suspend fun getCorpusWorks(tag: String? = null, limit: Int = 30, cursor: String? = null, r18Limit: Int = 0, minBookmarks: Int? = null): PtiloResponse<PagedResult<PixivIllust>> =
        runSafe("community.corpus.works") {
            val page = gateway.getCorpusWorks(settingsRepository.load(), tag, limit, cursor, r18Limit, minBookmarks)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun getPinnedContent(kind: String? = null): PtiloResponse<List<PinnedContentDto>> =
        runSafe("community.pinned.list") { gateway.getPinnedContent(settingsRepository.load(), kind) }

    suspend fun savePinnedContent(item: PinnedContentDto): PtiloResponse<List<PinnedContentDto>> =
        runSafe("community.pinned.save") { gateway.savePinnedContent(settingsRepository.load(), item) }

    suspend fun removePinnedContent(kind: String, id: String): PtiloResponse<Boolean> =
        runSafe("community.pinned.remove") { gateway.removePinnedContent(settingsRepository.load(), kind, id) }

    // ── Plaza & Chat ──
    suspend fun getPlazaPosts(before: Long? = null, limit: Int = 20, authorUid: Long? = null, replyTo: Long? = null): PtiloResponse<PagedResult<PlazaPostDto>> =
        runSafe("community.plaza.feed") {
            val page = gateway.getPlazaPosts(settingsRepository.load(), before, limit, authorUid, replyTo)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun createPlazaPost(title: String = "", text: String, mediaIds: List<String> = emptyList(), objectId: Long? = null, objectType: String? = null, replyTo: Long? = null): PtiloResponse<PlazaPostDto> =
        runSafe("community.plaza.create") {
            require(text.isNotBlank()) { "帖子内容不能为空" }
            gateway.createPlazaPost(settingsRepository.load(), title, text, mediaIds, objectId, objectType, replyTo)
        }

    suspend fun setPlazaPostLiked(postId: Long, liked: Boolean): PtiloResponse<PlazaPostDto> =
        runSafe("community.plaza.like") { gateway.setPlazaPostLiked(settingsRepository.load(), postId, liked) }

    suspend fun reportPlazaPost(postId: Long, reason: String, details: String = ""): PtiloResponse<Boolean> =
        runSafe("community.plaza.report") { gateway.reportPlazaPost(settingsRepository.load(), postId, reason = reason, details = details) }

    suspend fun getChatRooms(limit: Int = 50, cursor: String? = null): PtiloResponse<PagedResult<ChatRoomDto>> =
        runSafe("community.chat.rooms") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            val page = gateway.getChatRooms(settingsRepository.load(), uid, limit, cursor)
            PagedResult(page.items, page.nextCursor)
        }

    suspend fun getChatMessages(roomId: String = "global", limit: Int = 50, beforeMessageId: Long? = null): PtiloResponse<List<ChatMessageDto>> =
        runSafe("community.chat.messages") { gateway.getChatMessages(settingsRepository.load(), roomId, limit, beforeMessageId) }

    suspend fun sendChatMessage(roomId: String = "global", text: String, illustId: Long? = null, stickerId: Long? = null, replyToMessageId: String? = null): PtiloResponse<ChatMessageDto> =
        runSafe("community.chat.send") {
            require(text.isNotBlank() || stickerId != null) { "消息内容不能为空" }
            gateway.sendChatMessage(settingsRepository.load(), roomId, text, illustId, stickerId, replyToMessageId)
        }

    suspend fun markChatRoomRead(roomId: String, lastReadMessageId: Long): PtiloResponse<Boolean> =
        runSafe("community.chat.read") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            gateway.markChatRoomRead(settingsRepository.load(), roomId, uid, lastReadMessageId)
        }

    // ── Account Backup & Device Transfer (P3) ──
    suspend fun getAccountBackupStatus(): PtiloResponse<AccountBackupStatusDto> =
        runSafe("account.backup.status") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            gateway.getAccountBackupStatus(settingsRepository.load(), uid)
        }

    suspend fun requestEmailBackupCode(email: String, forRestore: Boolean = false): PtiloResponse<AccountBackupStatusDto> =
        runSafe("account.backup.request_code") {
            require(email.contains("@")) { "请输入有效邮箱地址" }
            gateway.requestEmailBackupCode(settingsRepository.load(), email, forRestore)
        }

    suspend fun confirmEmailBackup(email: String, code: String): PtiloResponse<AccountBackupStatusDto> =
        runSafe("account.backup.confirm") {
            val active = accountRepository.getActiveAccount() ?: throw IllegalArgumentException("请先登录账号")
            gateway.confirmEmailBackup(settingsRepository.load(), email, code, active)
        }

    suspend fun restoreAccountFromEmail(email: String, code: String): PtiloResponse<AccountSession> =
        runSafe("account.backup.restore") {
            val restored = gateway.restoreAccountFromEmail(settingsRepository.load(), email, code).getOrThrow()
            accountRepository.saveAndActivate(restored)
            restored
        }

    suspend fun createDeviceTransferCode(): PtiloResponse<String> =
        runSafe("account.transfer.code") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            gateway.createDeviceTransferCode(settingsRepository.load(), uid)
        }

    suspend fun exportDeviceTransferPayload(pairingCode: String): PtiloResponse<ByteArray> =
        runSafe("account.transfer.export") {
            val uid = accountRepository.getActiveAccount()?.userId ?: throw IllegalArgumentException("请先登录账号")
            gateway.exportDeviceTransferPayload(settingsRepository.load(), uid, pairingCode)
        }

    suspend fun importDeviceTransferPayload(pairingCode: String, payload: ByteArray): PtiloResponse<AccountSession> =
        runSafe("account.transfer.import") {
            val restored = gateway.importDeviceTransferPayload(settingsRepository.load(), pairingCode, payload).getOrThrow()
            accountRepository.saveAndActivate(restored)
            restored
        }
}
