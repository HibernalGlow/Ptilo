package org.ptilo.infrastructure.network.shaft

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.ptilo.core.contracts.AccountBackupStatusDto
import org.ptilo.core.contracts.ArtlistDto
import org.ptilo.core.contracts.ArtlistPageDto
import org.ptilo.core.contracts.ChatMessageDto
import org.ptilo.core.contracts.ChatRoomDto
import org.ptilo.core.contracts.CorpusTagDto
import org.ptilo.core.contracts.FanboxCommentDto
import org.ptilo.core.contracts.FanboxCreatorDto
import org.ptilo.core.contracts.FanboxPlanDto
import org.ptilo.core.contracts.FanboxPostBodyBlockDto
import org.ptilo.core.contracts.FanboxPostDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.Nana7miQuotaWindowDto
import org.ptilo.core.contracts.Nana7miUsageDto
import org.ptilo.core.contracts.PlazaPostDto
import org.ptilo.core.contracts.ReferralCardDto
import org.ptilo.core.contracts.ReferralPlanDto
import org.ptilo.core.contracts.ReferralTaskDto
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser
import org.ptilo.core.domain.currentTimeMillis

internal object ShaftCommunityResponseParsers {

    private fun JsonObject?.str(key: String): String =
        (this?.get(key) as? JsonPrimitive)?.contentOrNull?.takeUnless { it == "null" }.orEmpty()

    private fun JsonObject?.optStr(key: String): String? =
        (this?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject?.intVal(key: String, default: Int = 0): Int =
        (this?.get(key) as? JsonPrimitive)?.intOrNull ?: default

    private fun JsonObject?.longVal(key: String, default: Long = 0L): Long =
        (this?.get(key) as? JsonPrimitive)?.longOrNull ?: default

    private fun JsonObject?.doubleVal(key: String, default: Double = 0.0): Double =
        (this?.get(key) as? JsonPrimitive)?.doubleOrNull ?: default

    private fun JsonObject?.boolVal(key: String, default: Boolean = false): Boolean =
        (this?.get(key) as? JsonPrimitive)?.booleanOrNull ?: default

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray

    // ── Illust / Summary ──

    fun parseIllust(obj: JsonObject): PixivIllust {
        val userObj = obj["user"].asObj()
        val avatar = userObj?.get("profile_image_urls").asObj().optStr("medium").orEmpty()
        val user = PixivUser(
            id = userObj.longVal("id"),
            name = userObj.str("name"),
            account = userObj.str("account"),
            avatarUrl = avatar,
            isFollowed = userObj.boolVal("is_followed")
        )
        val imgs = obj["image_urls"].asObj()
        val preview = imgs.optStr("square_medium") ?: imgs.optStr("medium") ?: imgs.optStr("large") ?: ""
        val large = imgs.optStr("large") ?: imgs.optStr("medium") ?: preview
        val metaPages = obj["meta_pages"].asArr().orEmpty().mapNotNull { el ->
            val p = el.asObj()?.get("image_urls").asObj()
            p.optStr("original") ?: p.optStr("large") ?: p.optStr("medium")
        }
        val singleOrig = obj["meta_single_page"].asObj().optStr("original_image_url")
        val pageUrls = if (metaPages.isNotEmpty()) metaPages else listOfNotNull(singleOrig ?: large.takeIf { it.isNotBlank() })
        val tags = obj["tags"].asArr().orEmpty().mapNotNull { el ->
            val t = el.asObj() ?: return@mapNotNull null
            t.optStr("name")?.let { PixivTag(it, t.optStr("translated_name")) }
        }
        return PixivIllust(
            id = obj.longVal("id"),
            title = obj.str("title"),
            type = obj.optStr("type") ?: "illust",
            caption = obj.str("caption"),
            user = user,
            tags = tags,
            previewUrl = preview,
            largeUrl = large,
            pageUrls = pageUrls,
            width = obj.intVal("width"),
            height = obj.intVal("height"),
            pageCount = obj.intVal("page_count", 1).coerceAtLeast(1),
            totalBookmarks = obj.intVal("total_bookmarks"),
            totalViews = obj.intVal("total_view"),
            isBookmarked = obj.boolVal("is_bookmarked"),
            xRestrict = obj.intVal("x_restrict"),
            illustAiType = obj.intVal("illust_ai_type"),
            createDate = obj.str("create_date")
        )
    }

    fun parseIllustSummary(obj: JsonObject): IllustSummaryDto {
        val i = parseIllust(obj)
        return IllustSummaryDto(
            id = i.id,
            title = i.title,
            authorId = i.user.id,
            authorName = i.user.name,
            width = i.width,
            height = i.height,
            pageCount = i.pageCount,
            totalBookmarks = i.totalBookmarks,
            totalViews = i.totalViews,
            isBookmarked = i.isBookmarked,
            isAi = i.isAi,
            isR18 = i.isR18,
            tags = i.tags.map { it.name },
            previewUrl = i.previewUrl,
            pageUrls = i.pageUrls,
            type = i.type,
            authorAvatarUrl = i.user.avatarUrl,
            createDate = i.createDate
        )
    }

    // ── Artlists ──

    fun parseArtlist(obj: JsonObject): ArtlistDto = ArtlistDto(
        id = obj.longVal("id"),
        uid = obj.longVal("uid"),
        name = obj.str("name"),
        description = obj.str("description"),
        ownerName = obj.optStr("ownerName") ?: obj.str("owner_name"),
        workCount = obj.intVal("workCount", obj.intVal("work_count")),
        saveCount = obj.intVal("saveCount", obj.intVal("save_count")),
        saved = obj.boolVal("saved"),
        cover = obj["cover"].asObj()?.let(::parseIllustSummary),
        containsWork = obj.boolVal("containsWork", obj.boolVal("contains_work"))
    )

    fun parseArtlistPage(obj: JsonObject): ArtlistPageDto = ArtlistPageDto(
        items = obj["items"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseArtlist) },
        nextBefore = (obj["nextBefore"] ?: obj["next_before"])?.let { (it as? JsonPrimitive)?.longOrNull }
    )

    fun parseIllustListPage(obj: JsonObject, cursorKey: String = "next_url"): PagedItems<PixivIllust> {
        val items = obj["illusts"].asArr().orEmpty().mapNotNull { el ->
            el.asObj()?.let(::parseIllust)?.takeIf { it.id > 0L }
        }
        return PagedItems(items = items, nextCursor = obj.optStr(cursorKey))
    }

    // ── Corpus ──

    fun parseCorpusTags(obj: JsonObject): List<CorpusTagDto> =
        obj["tags"].asArr().orEmpty().mapNotNull { el ->
            val t = el.asObj() ?: return@mapNotNull null
            val name = t.optStr("name") ?: return@mapNotNull null
            val previews = t["preview"].asArr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            CorpusTagDto(name = name, count = t.intVal("count"), previewUrls = previews)
        }

    // ── Nana7mi ──

    private fun parseQuotaWindows(arr: JsonArray?): List<Nana7miQuotaWindowDto> =
        arr.orEmpty().mapNotNull { el ->
            val q = el.asObj() ?: return@mapNotNull null
            Nana7miQuotaWindowDto(
                key = q.str("key"),
                scope = q.str("scope"),
                windowHours = q.intVal("windowHours", q.intVal("window_hours")),
                used = q.doubleVal("used"),
                max = q.intVal("max"),
                remaining = (q["remaining"] as? JsonPrimitive)?.doubleOrNull,
                resetsAt = (q["resetsAt"] ?: q["resets_at"])?.let { (it as? JsonPrimitive)?.longOrNull }
            )
        }

    fun parseNana7miUsage(
        uid: Long,
        quotaObj: JsonObject,
        translateObj: JsonObject? = null
    ): Nana7miUsageDto {
        val planObj = quotaObj["plan"].asObj() ?: translateObj?.get("plan").asObj()
        return Nana7miUsageDto(
            uid = quotaObj.longVal("uid", uid),
            planKey = planObj.optStr("key") ?: "free",
            planLabel = planObj.optStr("label") ?: "Free",
            multiplier = planObj.intVal("multiplier", 1),
            expiresAt = (planObj?.get("expiresAt") as? JsonPrimitive)?.longOrNull,
            ownedPlan = planObj.optStr("owned"),
            ownedExpiresAt = (planObj?.get("ownedExpiresAt") as? JsonPrimitive)?.longOrNull,
            serverTime = quotaObj.longVal("serverTime", currentTimeMillis()),
            quotas = parseQuotaWindows(quotaObj["quotas"].asArr()),
            translateEnabled = translateObj?.boolVal("enabled", true) ?: false,
            translateQuotas = parseQuotaWindows(translateObj?.get("quotas").asArr())
        )
    }

    // ── Referral ──

    fun parseReferralPlan(obj: JsonObject): ReferralPlanDto {
        val state = obj["state"].asObj() ?: obj
        val boundTo = state["boundTo"].asObj()
        val tasks = state["tasks"].asArr().orEmpty().mapNotNull { el ->
            val t = el.asObj() ?: return@mapNotNull null
            val key = t.optStr("key") ?: return@mapNotNull null
            ReferralTaskDto(
                key = key,
                status = t.optStr("status") ?: "new",
                progress = t.intVal("progress"),
                target = t.intVal("target", 1),
                plan = t.optStr("plan") ?: "pro",
                days = t.intVal("days", 7),
                enabled = t.boolVal("enabled", true),
                reviewNote = t.optStr("reviewNote"),
                submittedUrl = t.optStr("submittedUrl")
            )
        }
        val cards = state["rewards"].asArr().orEmpty().mapNotNull { el ->
            val c = el.asObj() ?: return@mapNotNull null
            val id = c.longVal("id")
            if (id <= 0L) return@mapNotNull null
            ReferralCardDto(
                id = id,
                taskKey = c.optStr("task") ?: c.str("taskKey"),
                plan = c.optStr("plan") ?: "pro",
                days = c.intVal("days", 7),
                issuedAt = c.longVal("issuedAt"),
                expiresAt = c.longVal("expiresAt"),
                activatedAt = c.longVal("activatedAt")
            )
        }
        return ReferralPlanDto(
            uid = (state["uid"] as? JsonPrimitive)?.longOrNull,
            campaign = state.optStr("campaign"),
            campaigns = state["campaigns"].asArr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            enabled = state.boolVal("enabled"),
            code = state.optStr("code"),
            inviteUrl = state.optStr("inviteUrl"),
            inviterUid = (boundTo?.get("inviterUid") as? JsonPrimitive)?.longOrNull,
            inviteRejected = boundTo.optStr("reviewState") == "rejected",
            effective = state.intVal("effective"),
            retained = state.intVal("retained"),
            pendingInvites = state.intVal("pending"),
            flaggedInvites = state.intVal("flagged"),
            activeUntil = state.longVal("activeUntil"),
            tasks = tasks,
            cards = cards
        )
    }

    // ── Plaza ──

    fun parsePlazaPost(obj: JsonObject): PlazaPostDto {
        val images = obj["images"].asArr().orEmpty().mapNotNull { it.asObj().optStr("url") }
        val linked = obj["objectExtensions"].asObj()?.get("illust").asObj()?.let(::parseIllustSummary)
        return PlazaPostDto(
            id = obj.longVal("id"),
            uid = obj.longVal("uid"),
            displayName = obj.str("displayName"),
            title = obj.str("title"),
            text = obj.str("text"),
            createdAt = obj.longVal("createdAt"),
            objectId = (obj["objectId"] as? JsonPrimitive)?.longOrNull,
            objectType = obj.optStr("objectType"),
            replyTo = (obj["replyTo"] as? JsonPrimitive)?.longOrNull,
            likeCount = obj.intVal("likeCount"),
            replyCount = obj.intVal("replyCount"),
            liked = obj.boolVal("liked"),
            avatarUrl = obj.optStr("avatarUrl"),
            imageUrls = images,
            linkedIllust = linked
        )
    }

    fun parsePlazaPage(obj: JsonObject): PagedItems<PlazaPostDto> = PagedItems(
        items = obj["items"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parsePlazaPost) },
        nextCursor = (obj["nextBefore"] as? JsonPrimitive)?.longOrNull?.toString()
    )

    // ── Chat ──

    fun parseChatRooms(obj: JsonObject): PagedItems<ChatRoomDto> {
        val items = obj["items"].asArr().orEmpty().mapNotNull { el ->
            val r = el.asObj() ?: return@mapNotNull null
            val roomId = r.optStr("room_id") ?: return@mapNotNull null
            val last = r["last_message"].asObj()
            ChatRoomDto(
                roomId = roomId,
                kind = r.optStr("kind") ?: "global",
                peerUid = (r["peer_uid"] as? JsonPrimitive)?.longOrNull,
                peerDisplayName = r.optStr("peer_display_name"),
                unreadCount = (r["unread_count"] as? JsonPrimitive)?.intOrNull,
                lastReadMessageId = (r["last_read_message_id"] as? JsonPrimitive)?.longOrNull,
                muted = r.boolVal("muted"),
                pinned = r.boolVal("pinned"),
                lastMessagePreview = last.optStr("text"),
                lastMessageAt = (last?.get("ts") as? JsonPrimitive)?.longOrNull
            )
        }
        return PagedItems(items = items, nextCursor = obj.optStr("next_cursor"))
    }

    fun parseChatMessages(obj: JsonObject, fallbackRoomId: String): List<ChatMessageDto> {
        val room = obj.optStr("room") ?: fallbackRoomId
        return obj["items"].asArr().orEmpty().mapNotNull { el ->
            val m = el.asObj() ?: return@mapNotNull null
            val reply = m["reply_to"].asObj()
            ChatMessageDto(
                id = m.longVal("id"),
                roomId = room,
                uid = m.longVal("uid"),
                clientMsgId = m.optStr("client_msg_id"),
                displayName = m.optStr("display_name"),
                text = m.optStr("text"),
                illustId = (m["illust_id"] as? JsonPrimitive)?.longOrNull,
                stickerId = (m["sticker_id"] as? JsonPrimitive)?.longOrNull,
                replyToMessageId = reply.optStr("client_msg_id"),
                replyToDisplayName = reply.optStr("display_name"),
                replyToText = reply.optStr("text"),
                ts = m.longVal("ts")
            )
        }
    }

    // ── Account Backup & Restore ──

    fun parseBackupStatus(uid: Long, obj: JsonObject, message: String = ""): AccountBackupStatusDto =
        AccountBackupStatusDto(
            uid = obj.longVal("uid", uid),
            bound = obj.boolVal("bound", obj.boolVal("ok")),
            emailMasked = obj.optStr("emailMasked"),
            updatedAt = obj.longVal("updatedAt"),
            codeSent = obj.boolVal("ok"),
            message = message
        )

    fun parseRestoredAccountSession(obj: JsonObject): AccountSession? {
        val acc = obj["account"].asObj() ?: return null
        val user = acc["user"].asObj()
        val uid = obj.longVal("uid", user.longVal("id"))
        val access = acc.optStr("access_token") ?: return null
        val refresh = acc.optStr("refresh_token") ?: return null
        if (uid <= 0L) return null
        val avatar = user?.get("profile_image_urls").asObj().optStr("px_170x170")
            ?: user?.get("profile_image_urls").asObj().optStr("px_50x50")
            ?: ""
        val expiresIn = acc.longVal("expires_in", 3600L)
        return AccountSession(
            userId = uid,
            userName = user.str("name"),
            userAccount = user.str("account"),
            avatarUrl = avatar,
            accessToken = access,
            refreshToken = refresh,
            expiresAt = currentTimeMillis() + expiresIn * 1000L,
            isPremium = user.boolVal("is_premium"),
            isActive = true,
            updatedAt = obj.longVal("updatedAt", currentTimeMillis())
        )
    }

    // ── Fanbox ──

    fun parseFanboxCreator(obj: JsonObject): FanboxCreatorDto {
        val user = obj["user"].asObj()
        val profiles = obj["profileItems"].asArr().orEmpty().mapNotNull { el ->
            val p = el.asObj()
            p.optStr("thumbnailUrl") ?: p.optStr("imageUrl")
        }
        return FanboxCreatorDto(
            creatorId = obj.str("creatorId"),
            userId = user.str("userId"),
            name = user.str("name"),
            iconUrl = user.str("iconUrl"),
            description = obj.str("description"),
            coverImageUrl = obj.str("coverImageUrl"),
            hasAdultContent = obj.boolVal("hasAdultContent"),
            isFollowed = obj.boolVal("isFollowed"),
            isSupported = obj.boolVal("isSupported"),
            hasPublishedPost = obj.boolVal("hasPublishedPost"),
            category = obj.optStr("category"),
            profileImageUrls = profiles
        )
    }

    fun parseFanboxPost(obj: JsonObject): FanboxPostDto {
        val user = obj["user"].asObj()
        val cover = obj["cover"].asObj().optStr("url") ?: obj.str("coverImageUrl")
        val bodyObj = obj["body"].asObj()
        val imageMap = bodyObj?.get("imageMap").asObj()
        val fileMap = bodyObj?.get("fileMap").asObj()
        val embedMap = bodyObj?.get("embedMap").asObj()
        val urlEmbedMap = bodyObj?.get("urlEmbedMap").asObj()
        val blocks = buildList {
            bodyObj?.get("blocks").asArr().orEmpty().forEach { el ->
                val b = el.asObj() ?: return@forEach
                val type = b.optStr("type") ?: "p"
                val img = b.optStr("imageId")?.let { imageMap?.get(it).asObj() }
                val file = b.optStr("fileId")?.let { fileMap?.get(it).asObj() }
                val embed = b.optStr("embedId")?.let { embedMap?.get(it).asObj() }
                val urlEmbed = b.optStr("urlEmbedId")?.let { urlEmbedMap?.get(it).asObj() }
                add(
                    FanboxPostBodyBlockDto(
                        type = type,
                        text = b.optStr("text"),
                        imageId = b.optStr("imageId"),
                        imageUrl = img.optStr("originalUrl"),
                        imageThumbnailUrl = img.optStr("thumbnailUrl"),
                        fileId = b.optStr("fileId"),
                        fileName = file.optStr("name"),
                        fileExtension = file.optStr("extension"),
                        fileSize = file.longVal("size"),
                        fileUrl = file.optStr("url"),
                        embedProvider = embed.optStr("serviceProvider"),
                        embedContentId = embed.optStr("contentId"),
                        linkUrl = urlEmbed.optStr("url")
                    )
                )
            }
            if (isEmpty()) {
                bodyObj?.get("images").asArr().orEmpty().forEach { el ->
                    val img = el.asObj() ?: return@forEach
                    add(
                        FanboxPostBodyBlockDto(
                            type = "image",
                            imageId = img.optStr("id"),
                            imageUrl = img.optStr("originalUrl"),
                            imageThumbnailUrl = img.optStr("thumbnailUrl")
                        )
                    )
                }
                bodyObj?.get("files").asArr().orEmpty().forEach { el ->
                    val file = el.asObj() ?: return@forEach
                    add(
                        FanboxPostBodyBlockDto(
                            type = "file",
                            fileId = file.optStr("id"),
                            fileName = file.optStr("name"),
                            fileExtension = file.optStr("extension"),
                            fileSize = file.longVal("size"),
                            fileUrl = file.optStr("url")
                        )
                    )
                }
            }
        }
        return FanboxPostDto(
            id = obj.str("id"),
            title = obj.str("title"),
            creatorId = obj.str("creatorId"),
            userId = user.str("userId"),
            userName = user.str("name"),
            userIconUrl = user.str("iconUrl"),
            feeRequired = obj.intVal("feeRequired"),
            publishedDatetime = obj.str("publishedDatetime"),
            tags = obj["tags"].asArr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            likeCount = obj.intVal("likeCount"),
            commentCount = obj.intVal("commentCount"),
            isRestricted = obj.boolVal("isRestricted"),
            hasAdultContent = obj.boolVal("hasAdultContent"),
            coverUrl = cover,
            excerpt = obj.str("excerpt"),
            type = obj.optStr("type"),
            bodyText = bodyObj.optStr("text"),
            bodyHtml = bodyObj.optStr("html"),
            blocks = blocks
        )
    }

    fun parseFanboxPostPage(obj: JsonObject): PagedItems<FanboxPostDto> {
        val body = obj["body"].asObj() ?: obj
        val items = body["items"].asArr().orEmpty().mapNotNull { el ->
            el.asObj()?.let(::parseFanboxPost)?.takeIf { it.id.isNotBlank() }
        }
        return PagedItems(items = items, nextCursor = body.optStr("nextUrl"))
    }

    fun parseFanboxComment(obj: JsonObject): FanboxCommentDto {
        val user = obj["user"].asObj()
        val replies = obj["replies"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseFanboxComment) }
        return FanboxCommentDto(
            id = obj.str("id"),
            body = obj.str("body"),
            createdDatetime = obj.str("createdDatetime"),
            likeCount = obj.intVal("likeCount"),
            isLiked = obj.boolVal("isLiked"),
            userId = user.str("userId"),
            userName = user.str("name"),
            userIconUrl = user.str("iconUrl"),
            replies = replies
        )
    }

    fun parseFanboxCommentsPage(obj: JsonObject): PagedItems<FanboxCommentDto> {
        val listObj = obj["body"].asObj()?.get("commentList").asObj() ?: obj["body"].asObj() ?: obj
        val items = listObj["items"].asArr().orEmpty().mapNotNull { el ->
            el.asObj()?.let(::parseFanboxComment)?.takeIf { it.id.isNotBlank() }
        }
        return PagedItems(items = items, nextCursor = listObj.optStr("nextUrl"))
    }

    fun parseFanboxPlans(obj: JsonObject): List<FanboxPlanDto> {
        val body = obj["body"].asObj() ?: obj
        val arr = body["plans"].asArr() ?: obj["body"].asArr() ?: JsonArray(emptyList())
        return arr.mapNotNull { el ->
            val p = el.asObj() ?: return@mapNotNull null
            val id = p.optStr("id") ?: return@mapNotNull null
            FanboxPlanDto(
                id = id,
                title = p.str("title"),
                fee = p.intVal("fee"),
                description = p.str("description"),
                coverImageUrl = p.str("coverImageUrl"),
                creatorId = p.str("creatorId"),
                hasAdultContent = p.boolVal("hasAdultContent")
            )
        }
    }
}
