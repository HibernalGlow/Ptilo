package org.ptilo.infrastructure.network.shaft

import ceui.pixiv.db.synonym.SynonymMatcher
import ceui.pixiv.db.synonym.SynonymTagEntity
import ceui.pixiv.db.synonym.SynonymTargetEntity
import ceui.pixiv.db.synonym.TargetWithSynonyms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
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
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShaftCommunityGateway
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.network.PixivNetworkFactory
import retrofit2.Retrofit
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Shaft 社区生态、邮箱备份恢复与本地换机迁移适配器：
 * - 网络端点直接调用由 `syncShaftCommunityAndFanboxApis` 从 `upstream/pixiv-shaft` 同步生成的 Retrofit 接口；
 * - 同义词词典直接复用上游 `ceui.pixiv.db.synonym.SynonymMatcher` 进行规范化与匹配，并持久化到本地 JSON；
 * - 置顶内容本地持久化，换机迁移采用 PBKDF2-HMAC-SHA256 + AES-256-GCM 认证加密封装。
 */
class ShaftCommunityAdapter(
    private val accountRepository: AccountRepository,
    private val localStoreDir: File,
    private val defaultBaseUrl: String = SHAFT_UPSTREAM_COMMUNITY_BASE_URL,
    private val defaultEventsBaseUrl: String = SHAFT_UPSTREAM_COMMUNITY_BASE_URL,
    private val flavorHeader: String = "github",
    private val signingSecret: String = ""
) : ShaftCommunityGateway {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val random = SecureRandom()

    private fun resolvedBase(settings: PtiloSettings, fallback: String): String {
        val raw = settings.ptiloExtensions.shaftCommunityBaseUrl.trim().ifBlank { fallback }
        return if (raw.endsWith("/")) raw else "$raw/"
    }

    private fun activeUid(): Long = accountRepository.getActiveAccount()?.userId ?: 0L

    private fun r18Level(settings: PtiloSettings): Int = if (settings.mainViewR18) 1 else 0

    private fun client(settings: PtiloSettings): OkHttpClient =
        PixivNetworkFactory.createApiClient(settings = settings, bearerTokenProvider = { null })

    private fun artlistApi(settings: PtiloSettings): ShaftArtlistRawApi =
        Retrofit.Builder().baseUrl(resolvedBase(settings, defaultBaseUrl)).client(client(settings)).build()
            .create(ShaftArtlistRawApi::class.java)

    private fun plazaApi(settings: PtiloSettings): ShaftPlazaRawApi =
        Retrofit.Builder().baseUrl(resolvedBase(settings, defaultBaseUrl)).client(client(settings)).build()
            .create(ShaftPlazaRawApi::class.java)

    private fun pixshaftApi(settings: PtiloSettings): ShaftPixshaftRawApi =
        Retrofit.Builder().baseUrl(resolvedBase(settings, defaultBaseUrl)).client(client(settings)).build()
            .create(ShaftPixshaftRawApi::class.java)

    private fun chatApi(settings: PtiloSettings): ShaftChatRawApi =
        Retrofit.Builder().baseUrl(resolvedBase(settings, defaultEventsBaseUrl)).client(client(settings)).build()
            .create(ShaftChatRawApi::class.java)

    private fun ResponseBody.toJsonObject(): JsonObject = use { body ->
        val raw = body.string()
        if (raw.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(raw).jsonObject
    }

    private fun JsonObject.toBody(): RequestBody = toString().toRequestBody(jsonMediaType)

    private fun hmacSign(payload: String): String {
        if (signingSecret.isBlank()) return ""
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(signingSecret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    // ── Artlists 画单 ──

    override suspend fun getArtlists(
        settings: PtiloSettings,
        scope: String,
        before: Long?,
        containsWorkId: Long?
    ): ArtlistPageDto = withContext(Dispatchers.IO) {
        val obj = artlistApi(settings).lists(scope, before, r18Level(settings), containsWorkId).toJsonObject()
        ShaftCommunityResponseParsers.parseArtlistPage(obj)
    }

    override suspend fun getArtlistDetail(settings: PtiloSettings, artlistId: Long): ArtlistDto? =
        withContext(Dispatchers.IO) {
            val obj = artlistApi(settings).detail(artlistId, r18Level(settings)).toJsonObject()
            ShaftCommunityResponseParsers.parseArtlist(obj).takeIf { it.id > 0L }
        }

    override suspend fun getArtlistWorks(
        settings: PtiloSettings,
        artlistId: Long,
        cursor: String?
    ): PagedItems<PixivIllust> = withContext(Dispatchers.IO) {
        val api = artlistApi(settings)
        val obj = if (!cursor.isNullOrBlank()) api.nextWorks(cursor).toJsonObject()
        else api.works(artlistId, r18Level(settings)).toJsonObject()
        ShaftCommunityResponseParsers.parseIllustListPage(obj)
    }

    override suspend fun createArtlist(settings: PtiloSettings, request: ArtlistCreateRequestDto): ArtlistDto =
        withContext(Dispatchers.IO) {
            val reqId = request.requestId.ifBlank { UUID.randomUUID().toString() }
            val body = buildJsonObject {
                put("name", request.name)
                put("description", request.description)
                put("ownerName", request.ownerName.ifBlank { accountRepository.getActiveAccount()?.userName.orEmpty() })
                put("requestId", reqId)
            }.toBody()
            val obj = artlistApi(settings).create(activeUid(), body).toJsonObject()
            ShaftCommunityResponseParsers.parseArtlist(obj)
        }

    override suspend fun editArtlist(
        settings: PtiloSettings,
        artlistId: Long,
        request: ArtlistEditRequestDto
    ): ArtlistDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            request.name?.let { put("name", it) }
            request.description?.let { put("description", it) }
            request.coverId?.let { put("coverId", it) }
        }.toBody()
        val obj = artlistApi(settings).edit(artlistId, activeUid(), r18Level(settings), body).toJsonObject()
        ShaftCommunityResponseParsers.parseArtlist(obj)
    }

    override suspend fun deleteArtlist(settings: PtiloSettings, artlistId: Long): Boolean =
        withContext(Dispatchers.IO) {
            artlistApi(settings).delete(artlistId, activeUid()).close()
            true
        }

    override suspend fun addWorkToArtlist(settings: PtiloSettings, artlistId: Long, workId: Long): ArtlistDto =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("illust", buildJsonObject { put("id", workId) })
            }.toBody()
            val obj = artlistApi(settings).add(artlistId, activeUid(), r18Level(settings), body).toJsonObject()
            ShaftCommunityResponseParsers.parseArtlist(obj)
        }

    override suspend fun removeWorkFromArtlist(settings: PtiloSettings, artlistId: Long, workId: Long): ArtlistDto =
        withContext(Dispatchers.IO) {
            val obj = artlistApi(settings).remove(artlistId, workId, activeUid(), r18Level(settings)).toJsonObject()
            ShaftCommunityResponseParsers.parseArtlist(obj)
        }

    override suspend fun setArtlistSaved(settings: PtiloSettings, artlistId: Long, saved: Boolean): ArtlistDto =
        withContext(Dispatchers.IO) {
            val api = artlistApi(settings)
            val obj = if (saved) api.save(artlistId, activeUid(), r18Level(settings)).toJsonObject()
            else api.unsave(artlistId, activeUid(), r18Level(settings)).toJsonObject()
            ShaftCommunityResponseParsers.parseArtlist(obj)
        }

    // ── Synonyms 同义词词典（本地持久化 + 上游 SynonymMatcher） ──

    private fun synonymsFile(): File = localStoreDir.apply { mkdirs() }.resolve("synonyms.json")

    override suspend fun listSynonymGroups(settings: PtiloSettings): List<SynonymGroupDto> =
        withContext(Dispatchers.IO) {
            val f = synonymsFile()
            if (!f.isFile) return@withContext emptyList()
            runCatching { json.decodeFromString<List<SynonymGroupDto>>(f.readText()) }.getOrDefault(emptyList())
        }

    override suspend fun syncSynonyms(
        settings: PtiloSettings,
        groups: List<SynonymGroupDto>
    ): List<SynonymGroupDto> = withContext(Dispatchers.IO) {
        val normalized = groups.map { group ->
            val cleanSynonyms = group.synonyms.distinctBy { it.name.trim().lowercase() }
            group.copy(synonyms = cleanSynonyms)
        }
        synonymsFile().writeText(json.encodeToString(normalized))
        normalized
    }

    override suspend fun searchSynonyms(settings: PtiloSettings, query: String): List<SynonymGroupDto> {
        val trimmed = query.trim()
        val all = listSynonymGroups(settings)
        if (trimmed.isBlank()) return all
        val upstreamList = all.map { group ->
            TargetWithSynonyms(
                target = SynonymTargetEntity(
                    id = group.target.id,
                    name = group.target.name,
                    createdAt = group.target.createdAt,
                    lastUsedAt = group.target.lastUsedAt
                ),
                synonyms = group.synonyms.map { s ->
                    SynonymTagEntity(
                        id = s.id,
                        targetId = s.targetId,
                        name = s.name,
                        remark = s.remark,
                        createdAt = s.createdAt
                    )
                }
            )
        }
        val matchedTargetNames = SynonymMatcher.matchedTargetNames(listOf(trimmed), upstreamList)
            .map { it.trim().lowercase() }
            .toSet()
        return all.filter { it.target.name.trim().lowercase() in matchedTargetNames }
    }

    // ── Nana7mi 用量与认领 ──

    override suspend fun getNana7miUsage(settings: PtiloSettings, uid: Long): Nana7miUsageDto =
        withContext(Dispatchers.IO) {
            val api = pixshaftApi(settings)
            val reqBody = buildJsonObject { put("uid", uid) }.toBody()
            val quotaObj = api.fetchNana7miQuotaRaw(reqBody).toJsonObject()
            val translateObj = runCatching {
                api.fetchTranslateQuotaRaw(buildJsonObject { put("uid", uid) }.toBody()).toJsonObject()
            }.getOrNull()
            ShaftCommunityResponseParsers.parseNana7miUsage(uid, quotaObj, translateObj)
        }

    override suspend fun claimAfdianOrder(
        settings: PtiloSettings,
        uid: Long,
        outTradeNo: String
    ): Nana7miUsageDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("uid", uid)
            put("outTradeNo", outTradeNo.trim())
        }.toBody()
        val claimObj = pixshaftApi(settings).afdianClaim(body).toJsonObject()
        val refreshed = runCatching { getNana7miUsage(settings, uid) }.getOrNull()
        refreshed ?: ShaftCommunityResponseParsers.parseNana7miUsage(uid, claimObj)
    }

    // ── Referral 推介计划 ──

    override suspend fun getReferralPlan(settings: PtiloSettings, campaign: String?): ReferralPlanDto =
        withContext(Dispatchers.IO) {
            val obj = pixshaftApi(settings).referralState(flavorHeader, campaign).toJsonObject()
            ShaftCommunityResponseParsers.parseReferralPlan(obj)
        }

    override suspend fun bindReferralInviter(
        settings: PtiloSettings,
        code: String,
        campaign: String?
    ): ReferralPlanDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("code", code.trim())
            campaign?.let { put("campaign", it) }
            activeUid().takeIf { it > 0L }?.let { put("uid", it) }
        }.toBody()
        val obj = pixshaftApi(settings).referralBind(flavorHeader, body).toJsonObject()
        ShaftCommunityResponseParsers.parseReferralPlan(obj)
    }

    override suspend fun claimReferralReward(
        settings: PtiloSettings,
        taskKey: String,
        campaign: String?
    ): ReferralPlanDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("task", taskKey.trim())
            campaign?.let { put("campaign", it) }
            activeUid().takeIf { it > 0L }?.let { put("uid", it) }
        }.toBody()
        val obj = pixshaftApi(settings).referralClaim(flavorHeader, body).toJsonObject()
        ShaftCommunityResponseParsers.parseReferralPlan(obj)
    }

    override suspend fun activateReferralCard(
        settings: PtiloSettings,
        cardId: Long,
        campaign: String?
    ): ReferralPlanDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("id", cardId)
            campaign?.let { put("campaign", it) }
            activeUid().takeIf { it > 0L }?.let { put("uid", it) }
        }.toBody()
        val obj = pixshaftApi(settings).referralActivate(flavorHeader, body).toJsonObject()
        ShaftCommunityResponseParsers.parseReferralPlan(obj)
    }

    // ── Corpus 作品库 ──

    override suspend fun getCorpusTags(
        settings: PtiloSettings,
        limit: Int,
        minWorks: Int?
    ): List<CorpusTagDto> = withContext(Dispatchers.IO) {
        val obj = pixshaftApi(settings).corpusTags(limit, minWorks).toJsonObject()
        ShaftCommunityResponseParsers.parseCorpusTags(obj)
    }

    override suspend fun getCorpusWorks(
        settings: PtiloSettings,
        tag: String?,
        limit: Int,
        cursor: String?,
        r18Limit: Int,
        minBookmarks: Int?
    ): PagedItems<PixivIllust> = withContext(Dispatchers.IO) {
        val obj = pixshaftApi(settings).corpusWorks(limit, cursor, r18Limit, tag, minBookmarks).toJsonObject()
        ShaftCommunityResponseParsers.parseIllustListPage(obj, cursorKey = "next_cursor")
    }

    // ── Pinned Content 置顶内容（本地持久化） ──

    private fun pinnedFile(): File = localStoreDir.apply { mkdirs() }.resolve("pinned_content.json")

    override suspend fun getPinnedContent(settings: PtiloSettings, kind: String?): List<PinnedContentDto> =
        withContext(Dispatchers.IO) {
            val f = pinnedFile()
            if (!f.isFile) return@withContext emptyList()
            val all = runCatching { json.decodeFromString<List<PinnedContentDto>>(f.readText()) }.getOrDefault(emptyList())
            val filtered = if (kind.isNullOrBlank()) all else all.filter { it.kind.equals(kind, ignoreCase = true) }
            filtered.sortedByDescending { it.pinnedAt }
        }

    override suspend fun savePinnedContent(
        settings: PtiloSettings,
        item: PinnedContentDto
    ): List<PinnedContentDto> = withContext(Dispatchers.IO) {
        val existing = getPinnedContent(settings, kind = null)
            .filterNot { it.kind.equals(item.kind, ignoreCase = true) && it.id == item.id }
        val stamped = if (item.pinnedAt > 0L) item else item.copy(pinnedAt = currentTimeMillis())
        val updated = (listOf(stamped) + existing).sortedByDescending { it.pinnedAt }
        pinnedFile().writeText(json.encodeToString(updated))
        updated
    }

    override suspend fun removePinnedContent(settings: PtiloSettings, kind: String, id: String): Boolean =
        withContext(Dispatchers.IO) {
            val existing = getPinnedContent(settings, kind = null)
            val updated = existing.filterNot { it.kind.equals(kind, ignoreCase = true) && it.id == id }
            if (updated.size == existing.size) return@withContext false
            pinnedFile().writeText(json.encodeToString(updated))
            true
        }

    // ── Plaza 广场 ──

    override suspend fun getPlazaPosts(
        settings: PtiloSettings,
        before: Long?,
        limit: Int,
        authorUid: Long?,
        replyTo: Long?
    ): PagedItems<PlazaPostDto> = withContext(Dispatchers.IO) {
        val obj = plazaApi(settings).feed(before, limit, authorUid, replyTo).toJsonObject()
        ShaftCommunityResponseParsers.parsePlazaPage(obj)
    }

    override suspend fun createPlazaPost(
        settings: PtiloSettings,
        title: String,
        text: String,
        mediaIds: List<String>,
        objectId: Long?,
        objectType: String?,
        replyTo: Long?
    ): PlazaPostDto = withContext(Dispatchers.IO) {
        val active = accountRepository.getActiveAccount()
        val body = buildJsonObject {
            put("requestId", UUID.randomUUID().toString())
            put("title", title)
            put("text", text)
            put("displayName", active?.userName.orEmpty())
            put("mediaIds", buildJsonArray { mediaIds.forEach { add(JsonPrimitive(it)) } })
            objectId?.let { put("objectId", it) }
            objectType?.let { put("objectType", it) }
            replyTo?.let { put("replyTo", it) }
            active?.avatarUrl?.takeIf { it.isNotBlank() }?.let { put("avatarUrl", it) }
        }.toBody()
        val obj = plazaApi(settings).create(body).toJsonObject()
        ShaftCommunityResponseParsers.parsePlazaPost(obj)
    }

    override suspend fun setPlazaPostLiked(
        settings: PtiloSettings,
        postId: Long,
        liked: Boolean
    ): PlazaPostDto = withContext(Dispatchers.IO) {
        val api = plazaApi(settings)
        val obj = if (liked) api.like(postId).toJsonObject() else api.unlike(postId).toJsonObject()
        ShaftCommunityResponseParsers.parsePlazaPost(obj)
    }

    override suspend fun reportPlazaPost(
        settings: PtiloSettings,
        postId: Long,
        targetType: String,
        reason: String,
        details: String
    ): Boolean = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("targetType", targetType)
            put("reason", reason)
            put("details", details)
        }.toBody()
        plazaApi(settings).report(postId, body).close()
        true
    }

    // ── Chat 聊天室 ──

    override suspend fun getChatRooms(
        settings: PtiloSettings,
        uid: Long,
        limit: Int,
        cursor: String?
    ): PagedItems<ChatRoomDto> = withContext(Dispatchers.IO) {
        val ts = currentTimeMillis().toString()
        val sig = hmacSign("$uid|$ts")
        val obj = chatApi(settings).listConversations(sig, uid, ts, limit, cursor).toJsonObject()
        ShaftCommunityResponseParsers.parseChatRooms(obj)
    }

    override suspend fun getChatMessages(
        settings: PtiloSettings,
        roomId: String,
        limit: Int,
        beforeMessageId: Long?
    ): List<ChatMessageDto> = withContext(Dispatchers.IO) {
        val obj = chatApi(settings).history(roomId, limit, beforeMessageId).toJsonObject()
        ShaftCommunityResponseParsers.parseChatMessages(obj, roomId)
    }

    override suspend fun sendChatMessage(
        settings: PtiloSettings,
        roomId: String,
        text: String,
        illustId: Long?,
        stickerId: Long?,
        replyToMessageId: String?
    ): ChatMessageDto = withContext(Dispatchers.IO) {
        val active = accountRepository.getActiveAccount()
        val uid = active?.userId ?: 0L
        val ts = currentTimeMillis()
        val clientMsgId = UUID.randomUUID().toString()
        val payload = buildJsonObject {
            put("room", roomId)
            put("uid", uid)
            put("client_msg_id", clientMsgId)
            put("display_name", active?.userName.orEmpty())
            put("text", text)
            illustId?.let { put("illust_id", it) }
            stickerId?.let { put("sticker_id", it) }
            replyToMessageId?.let { put("reply_to_message_id", it) }
            put("ts", ts)
        }
        val req = Request.Builder()
            .url("${resolvedBase(settings, defaultEventsBaseUrl)}api/v1/chat/messages")
            .header("X-Shaft-Sign", hmacSign("$uid|$ts"))
            .post(payload.toBody())
            .build()
        client(settings).newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.isSuccessful && raw.isNotBlank()) {
                val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (obj != null) {
                    return@withContext ChatMessageDto(
                        id = (obj["id"] as? JsonPrimitive)?.longOrNull ?: 0L,
                        roomId = roomId,
                        uid = uid,
                        clientMsgId = clientMsgId,
                        displayName = active?.userName,
                        text = text,
                        illustId = illustId,
                        stickerId = stickerId,
                        replyToMessageId = replyToMessageId,
                        ts = ts
                    )
                }
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("发送聊天消息失败 (HTTP ${resp.code})")
            }
        }
        ChatMessageDto(
            id = 0L,
            roomId = roomId,
            uid = uid,
            clientMsgId = clientMsgId,
            displayName = active?.userName,
            text = text,
            illustId = illustId,
            stickerId = stickerId,
            replyToMessageId = replyToMessageId,
            ts = ts
        )
    }

    override suspend fun markChatRoomRead(
        settings: PtiloSettings,
        roomId: String,
        uid: Long,
        lastReadMessageId: Long
    ): Boolean = withContext(Dispatchers.IO) {
        if (roomId == "global") return@withContext false
        val ts = currentTimeMillis().toString()
        val sig = hmacSign("$uid|$ts")
        val body = buildJsonObject {
            put("uid", uid)
            put("ts", ts)
            put("last_read_message_id", lastReadMessageId)
        }.toBody()
        chatApi(settings).markRead(roomId, sig, body).close()
        true
    }

    // ── Email Backup & Restore 邮箱备份恢复 ──

    override suspend fun getAccountBackupStatus(settings: PtiloSettings, uid: Long): AccountBackupStatusDto =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject { put("uid", uid) }.toBody()
            val obj = pixshaftApi(settings).bindStatus(body).toJsonObject()
            ShaftCommunityResponseParsers.parseBackupStatus(uid, obj)
        }

    override suspend fun requestEmailBackupCode(
        settings: PtiloSettings,
        email: String,
        forRestore: Boolean
    ): AccountBackupStatusDto = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("email", email.trim()) }.toBody()
        val api = pixshaftApi(settings)
        val obj = if (forRestore) api.restoreRequest(body).toJsonObject() else api.bindRequest(body).toJsonObject()
        ShaftCommunityResponseParsers.parseBackupStatus(
            uid = activeUid(),
            obj = obj,
            message = if (forRestore) "恢复验证码已发送" else "绑定验证码已发送"
        )
    }

    override suspend fun confirmEmailBackup(
        settings: PtiloSettings,
        email: String,
        code: String,
        session: AccountSession
    ): AccountBackupStatusDto = withContext(Dispatchers.IO) {
        val accountObj = buildJsonObject {
            put("access_token", session.accessToken)
            put("refresh_token", session.refreshToken)
            put("expires_in", ((session.expiresAt - currentTimeMillis()) / 1000L).coerceAtLeast(60L))
            put(
                "user",
                buildJsonObject {
                    put("id", session.userId)
                    put("name", session.userName)
                    put("account", session.userAccount)
                    put("is_premium", session.isPremium)
                    put("profile_image_urls", buildJsonObject { put("px_170x170", session.avatarUrl) })
                }
            )
        }
        val body = buildJsonObject {
            put("email", email.trim())
            put("code", code.trim())
            put("account", accountObj)
        }.toBody()
        val obj = pixshaftApi(settings).bindConfirm(body).toJsonObject()
        ShaftCommunityResponseParsers.parseBackupStatus(session.userId, obj, message = "邮箱备份已完成")
    }

    override suspend fun restoreAccountFromEmail(
        settings: PtiloSettings,
        email: String,
        code: String
    ): Result<AccountSession> = withContext(Dispatchers.IO) {
        runCatching {
            val body = buildJsonObject {
                put("email", email.trim())
                put("code", code.trim())
            }.toBody()
            val obj = pixshaftApi(settings).restoreConfirm(body).toJsonObject()
            ShaftCommunityResponseParsers.parseRestoredAccountSession(obj)
                ?: error("服务端未返回有效账号会话")
        }
    }

    // ── Device Transfer 换机迁移（PBKDF2-HMAC-SHA256 + AES-256-GCM） ──

    override suspend fun createDeviceTransferCode(settings: PtiloSettings, uid: Long): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(8) {
            repeat(8) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
    }

    override suspend fun exportDeviceTransferPayload(
        settings: PtiloSettings,
        uid: Long,
        pairingCode: String
    ): ByteArray = withContext(Dispatchers.IO) {
        val session = accountRepository.getAllAccounts().firstOrNull { it.userId == uid }
            ?: accountRepository.getActiveAccount()
            ?: error("未找到可导出的账号会话: uid=$uid")
        require(pairingCode.trim().length >= 6) { "换机配对码至少 6 位" }
        val plain = json.encodeToString(session).toByteArray(Charsets.UTF_8)
        val salt = ByteArray(TRANSFER_SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(TRANSFER_IV_LEN).also { random.nextBytes(it) }
        val key = deriveTransferKey(pairingCode.trim(), salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain)
        ByteArrayOutputStream().apply {
            write(TRANSFER_MAGIC)
            write(salt)
            write(iv)
            write(encrypted)
        }.toByteArray()
    }

    override suspend fun importDeviceTransferPayload(
        settings: PtiloSettings,
        pairingCode: String,
        payload: ByteArray
    ): Result<AccountSession> = withContext(Dispatchers.IO) {
        runCatching {
            val minLen = TRANSFER_MAGIC.size + TRANSFER_SALT_LEN + TRANSFER_IV_LEN + 16
            require(payload.size >= minLen) { "换机迁移包格式无效或已损坏" }
            val magic = payload.copyOfRange(0, TRANSFER_MAGIC.size)
            require(magic.contentEquals(TRANSFER_MAGIC)) { "不支持的换机迁移包版本" }
            val saltStart = TRANSFER_MAGIC.size
            val ivStart = saltStart + TRANSFER_SALT_LEN
            val cipherStart = ivStart + TRANSFER_IV_LEN
            val salt = payload.copyOfRange(saltStart, ivStart)
            val iv = payload.copyOfRange(ivStart, cipherStart)
            val encrypted = payload.copyOfRange(cipherStart, payload.size)
            val key = deriveTransferKey(pairingCode.trim(), salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(encrypted)
            json.decodeFromString<AccountSession>(plain.toString(Charsets.UTF_8))
        }
    }

    private fun deriveTransferKey(code: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(code.toCharArray(), salt, 65_536, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    companion object {
        private val TRANSFER_MAGIC = "PTXFER01".toByteArray(Charsets.US_ASCII)
        private const val TRANSFER_SALT_LEN = 16
        private const val TRANSFER_IV_LEN = 12
    }
}
