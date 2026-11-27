package org.ptilo.infrastructure.network.shaft

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.ptilo.core.contracts.CommentPageDto
import org.ptilo.core.contracts.CommentReplyBranchDto
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustLikerDto
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PixivisionArticleDetailDto
import org.ptilo.core.contracts.PixivisionArticleWorkDto
import org.ptilo.core.contracts.ReportTopicDto
import org.ptilo.core.contracts.RequestPlanDetailDto
import org.ptilo.core.contracts.RequestPlanDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.contracts.UserWorkTagDto
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivNovel
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser

internal object ShaftExtendedResponseParsers {

    private const val WEB_ORIGIN = "https://www.pixiv.net"

    private fun JsonObject?.str(key: String): String =
        (this?.get(key) as? JsonPrimitive)?.contentOrNull?.takeUnless { it == "null" }.orEmpty()

    private fun JsonObject?.optStr(key: String): String? =
        (this?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject?.intVal(key: String, default: Int = 0): Int =
        (this?.get(key) as? JsonPrimitive)?.intOrNull ?: default

    private fun JsonObject?.longVal(key: String, default: Long = 0L): Long =
        (this?.get(key) as? JsonPrimitive)?.longOrNull ?: default

    private fun JsonObject?.boolVal(key: String, default: Boolean = false): Boolean =
        (this?.get(key) as? JsonPrimitive)?.booleanOrNull ?: default

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray

    private fun parseUser(obj: JsonObject): PixivUser {
        val avatar = obj["profile_image_urls"].asObj().optStr("medium")
            ?: obj["profile_image_urls"].asObj().optStr("px_170x170")
            ?: obj.optStr("profileImageUrl")
            ?: ""
        return PixivUser(
            id = obj.longVal("id"),
            name = obj.str("name"),
            account = obj.str("account"),
            avatarUrl = avatar,
            isFollowed = obj.boolVal("is_followed")
        )
    }

    fun parseUserWorkTags(obj: JsonObject): List<UserWorkTagDto> {
        val body = obj["body"].asArr() ?: return emptyList()
        return body.mapNotNull { el ->
            val item = el.asObj() ?: return@mapNotNull null
            val tag = item.optStr("tag") ?: return@mapNotNull null
            UserWorkTagDto(
                tag = tag,
                translatedName = item.optStr("tag_translation"),
                yomigana = item.optStr("tag_yomigana"),
                count = item.intVal("cnt")
            )
        }
    }

    fun parseWebUserIllustsByTag(obj: JsonObject, offset: Int, limit: Int): PagedItems<PixivIllust> {
        val body = obj["body"].asObj() ?: return PagedItems(emptyList())
        val works = body["works"].asArr().orEmpty()
        val total = body.intVal("total")
        val items = works.mapNotNull { el ->
            val w = el.asObj() ?: return@mapNotNull null
            val id = w.optStr("id")?.toLongOrNull() ?: w.longVal("id")
            if (id <= 0L) return@mapNotNull null
            val typeStr = when (w.intVal("illustType")) {
                1 -> "manga"
                2 -> "ugoira"
                else -> "illust"
            }
            val tags = w["tags"].asArr().orEmpty().mapNotNull { tagEl ->
                (tagEl as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { PixivTag(it) }
            }
            val url = w.str("url")
            val userId = w.optStr("userId")?.toLongOrNull() ?: w.longVal("userId")
            PixivIllust(
                id = id,
                title = w.str("title"),
                type = typeStr,
                caption = w.str("description"),
                user = PixivUser(id = userId, name = w.str("userName"), avatarUrl = w.str("profileImageUrl")),
                tags = tags,
                previewUrl = url,
                largeUrl = url,
                pageUrls = listOfNotNull(url.takeIf { it.isNotBlank() }),
                width = w.intVal("width"),
                height = w.intVal("height"),
                pageCount = w.intVal("pageCount", 1).coerceAtLeast(1),
                totalBookmarks = w.intVal("bookmarkCount"),
                isBookmarked = w["bookmarkData"] != null && w["bookmarkData"].toString() != "null",
                xRestrict = w.intVal("xRestrict"),
                illustAiType = w.intVal("aiType"),
                createDate = w.str("createDate")
            )
        }
        val nextOffset = offset + items.size
        val nextCursor = if (items.isNotEmpty() && ((total <= 0 && items.size >= limit) || nextOffset < total)) {
            nextOffset.toString()
        } else null
        return PagedItems(items = items, nextCursor = nextCursor)
    }

    fun parseWebUserNovelsByTag(obj: JsonObject, offset: Int, limit: Int): PagedItems<PixivNovel> {
        val body = obj["body"].asObj() ?: return PagedItems(emptyList())
        val works = body["works"].asArr().orEmpty()
        val total = body.intVal("total")
        val items = works.mapNotNull { el ->
            val w = el.asObj() ?: return@mapNotNull null
            val id = w.optStr("id")?.toLongOrNull() ?: w.longVal("id")
            if (id <= 0L) return@mapNotNull null
            val tags = w["tags"].asArr().orEmpty().mapNotNull { tagEl ->
                (tagEl as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { PixivTag(it) }
            }
            val userId = w.optStr("userId")?.toLongOrNull() ?: w.longVal("userId")
            PixivNovel(
                id = id,
                title = w.str("title"),
                caption = w.str("description"),
                user = PixivUser(id = userId, name = w.str("userName"), avatarUrl = w.str("profileImageUrl")),
                tags = tags,
                coverUrl = w.str("url"),
                textLength = w.intVal("textCount"),
                totalBookmarks = w.intVal("bookmarkCount"),
                isBookmarked = w["bookmarkData"] != null && w["bookmarkData"].toString() != "null",
                seriesId = w.optStr("seriesId")?.toLongOrNull(),
                seriesTitle = w.optStr("seriesTitle")
            )
        }
        val nextOffset = offset + items.size
        val nextCursor = if (items.isNotEmpty() && ((total <= 0 && items.size >= limit) || nextOffset < total)) {
            nextOffset.toString()
        } else null
        return PagedItems(items = items, nextCursor = nextCursor)
    }

    fun parsePixivisionArticleHtml(articleId: Long, html: String, articleUrl: String): PixivisionArticleDetailDto {
        val title = extractMetaProperty(html, "og:title")
            ?: extractTagText(html, "title")
            ?: "Pixivision #$articleId"
        val description = extractMetaProperty(html, "og:description").orEmpty()
        val thumbnail = extractMetaProperty(html, "og:image").orEmpty()
        val publishDate = Regex("datetime=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1).orEmpty()
        val seenWorkIds = LinkedHashSet<Long>()
        val works = Regex("artworks/(\\d+)")
            .findAll(html)
            .mapNotNull { match ->
                val workId = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                if (!seenWorkIds.add(workId)) return@mapNotNull null
                PixivisionArticleWorkDto(workId = workId, workUrl = "$WEB_ORIGIN/artworks/$workId")
            }
            .toList()
        return PixivisionArticleDetailDto(
            id = articleId,
            title = title,
            pureTitle = title.substringBefore(" - pixivision").trim(),
            publishDate = publishDate,
            thumbnailUrl = thumbnail,
            articleUrl = articleUrl,
            description = description,
            bodyHtml = html,
            tags = emptyList(),
            works = works
        )
    }

    fun parseLikersPage(obj: JsonObject): PagedItems<IllustLikerDto> {
        val arr = obj["users"].asArr() ?: obj["user_previews"].asArr() ?: JsonArray(emptyList())
        val items = arr.mapNotNull { el ->
            val raw = el.asObj() ?: return@mapNotNull null
            val u = raw["user"].asObj() ?: raw
            val id = u.longVal("id")
            if (id <= 0L) return@mapNotNull null
            val avatar = u["profile_image_urls"].asObj().optStr("medium")
                ?: u["profile_image_urls"].asObj().optStr("px_170x170")
                ?: ""
            IllustLikerDto(
                userId = id,
                userName = u.str("name"),
                userAccount = u.str("account"),
                avatarUrl = avatar,
                isFollowed = u.boolVal("is_followed"),
                comment = u.str("comment")
            )
        }
        return PagedItems(items = items, nextCursor = obj.optStr("next_url"))
    }

    fun parseRequestPlans(obj: JsonObject, fallbackUserId: Long): List<RequestPlanDetailDto> {
        val plansArr = obj["request_plans"].asArr() ?: obj["plans"].asArr() ?: return emptyList()
        val creator = obj["user"].asObj()?.let {
            val u = parseUser(it)
            UserSummaryDto(u.id, u.name, u.account, u.avatarUrl, u.isFollowed)
        }
        val creatorBg = obj["profile"].asObj().optStr("background_image_url")
        return plansArr.mapNotNull { el ->
            val p = el.asObj() ?: return@mapNotNull null
            val planId = p.longVal("id")
            if (planId <= 0L) return@mapNotNull null
            val titleObj = p["plan_title"].asObj()
            val descObj = p["plan_description"].asObj()
            val acceptObj = p["plan_accept_request_types"].asObj() ?: p
            val dto = RequestPlanDto(
                id = planId,
                standardPrice = p.intVal("plan_standard_price", p.intVal("standard_price")),
                aiType = p.intVal("plan_ai_type", p.intVal("ai_type")),
                titleOriginal = titleObj.optStr("original") ?: p.optStr("title"),
                titleTranslation = titleObj.optStr("translation"),
                titleLang = titleObj.optStr("lang"),
                descriptionOriginal = descObj.optStr("original") ?: p.optStr("description"),
                descriptionTranslation = descObj.optStr("translation"),
                descriptionLang = descObj.optStr("lang"),
                coverImageUrl = p["plan_cover_image"].asObj().optStr("url") ?: p.optStr("cover_image_url"),
                cardImageUrl = p["plan_card_image"].asObj().optStr("url") ?: p.optStr("card_image_url"),
                acceptAdult = p.boolVal("plan_accept_adult_content", p.boolVal("accept_adult")),
                acceptAnonymous = p.boolVal("plan_accept_anonymous", p.boolVal("accept_anonymous")),
                acceptIllust = acceptObj.boolVal("illust", p.boolVal("accept_illust")),
                acceptUgoira = acceptObj.boolVal("ugoira", p.boolVal("accept_ugoira")),
                acceptManga = acceptObj.boolVal("manga", p.boolVal("accept_manga")),
                acceptNovel = acceptObj.boolVal("novel", p.boolVal("accept_novel"))
            )
            val authorId = creator?.id?.takeIf { it > 0L } ?: fallbackUserId
            RequestPlanDetailDto(
                plan = dto,
                author = creator,
                authorBackgroundImageUrl = creatorBg,
                commissionWebUrl = "$WEB_ORIGIN/request/plans/$planId?user_id=$authorId"
            )
        }
    }

    fun parseRichComment(obj: JsonObject): IllustCommentDto {
        val userObj = obj["user"].asObj()
        val avatar = userObj?.get("profile_image_urls").asObj().optStr("medium").orEmpty()
        val stampObj = obj["stamp"].asObj()
        val parentObj = obj["parent_comment"].asObj()
        return IllustCommentDto(
            id = obj.longVal("id"),
            comment = obj.str("comment"),
            date = obj.str("date"),
            userId = userObj.longVal("id"),
            userName = userObj.str("name"),
            userAvatarUrl = avatar,
            parentCommentId = parentObj?.longVal("id")?.takeIf { it > 0L }
                ?: obj.longVal("parent_comment_id").takeIf { it > 0L },
            hasReplies = obj.boolVal("has_replies"),
            replyCount = obj.intVal("reply_count"),
            stampId = stampObj?.longVal("stamp_id")?.takeIf { it > 0L },
            stampUrl = stampObj.optStr("stamp_url")
        )
    }

    fun parseCommentPageV3(obj: JsonObject): CommentPageDto {
        val comments = obj["comments"].asArr().orEmpty().mapNotNull { it.asObj()?.let(::parseRichComment) }
        val branches = comments.filter { it.hasReplies }.map {
            CommentReplyBranchDto(parentCommentId = it.id, loaded = false)
        }
        return CommentPageDto(comments = comments, nextCursor = obj.optStr("next_url"), replyBranches = branches)
    }

    fun parseReportTopics(obj: JsonObject): List<ReportTopicDto> {
        val arr = obj["topic_list"].asArr() ?: obj["topics"].asArr() ?: return emptyList()
        return arr.mapNotNull { el ->
            val item = el.asObj() ?: return@mapNotNull null
            val id = item.intVal("topic_id", item.intVal("id"))
            if (id <= 0) return@mapNotNull null
            ReportTopicDto(topicId = id, name = item.optStr("name") ?: item.str("title"), description = item.str("description"))
        }
    }

    fun parseNovelPage(obj: JsonObject): PagedItems<PixivNovel> {
        val items = obj["novels"].asArr().orEmpty().mapNotNull { el ->
            val n = el.asObj() ?: return@mapNotNull null
            val id = n.longVal("id")
            if (id <= 0L) return@mapNotNull null
            val imgs = n["image_urls"].asObj()
            val cover = imgs.optStr("large") ?: imgs.optStr("medium") ?: imgs.optStr("square_medium") ?: ""
            val tags = n["tags"].asArr().orEmpty().mapNotNull { tEl ->
                val t = tEl.asObj() ?: return@mapNotNull null
                t.optStr("name")?.let { PixivTag(name = it, translatedName = t.optStr("translated_name")) }
            }
            val seriesObj = n["series"].asObj()
            PixivNovel(
                id = id,
                title = n.str("title"),
                caption = n.str("caption"),
                user = n["user"].asObj()?.let(::parseUser) ?: PixivUser(),
                tags = tags,
                coverUrl = cover,
                textLength = n.intVal("text_length"),
                totalBookmarks = n.intVal("total_bookmarks"),
                isBookmarked = n.boolVal("is_bookmarked"),
                seriesId = seriesObj?.longVal("id")?.takeIf { it > 0L },
                seriesTitle = seriesObj.optStr("title")
            )
        }
        return PagedItems(items = items, nextCursor = obj.optStr("next_url"))
    }

    fun parseNovelsGroupedBySeries(obj: JsonObject, currentPage: Int): PagedItems<NovelSeriesDetailDto> {
        val novelObj = obj["body"].asObj()?.get("novel").asObj() ?: return PagedItems(emptyList())
        val lastPage = novelObj.intVal("lastPage", currentPage)
        val items = novelObj["data"].asArr().orEmpty().mapNotNull { el ->
            val w = el.asObj() ?: return@mapNotNull null
            val seriesId = w.optStr("seriesId")?.toLongOrNull() ?: w.optStr("id")?.toLongOrNull() ?: return@mapNotNull null
            val title = w.optStr("seriesTitle") ?: w.str("title")
            val userId = w.optStr("userId")?.toLongOrNull() ?: 0L
            val userName = w.str("userName")
            val tags = w["tags"].asArr().orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            val sampleNovel = NovelSummaryDto(
                id = w.optStr("id")?.toLongOrNull() ?: seriesId,
                title = w.str("title"),
                authorId = userId,
                authorName = userName,
                textLength = w.intVal("textCount"),
                totalBookmarks = w.intVal("bookmarkCount"),
                isBookmarked = w["bookmarkData"] != null && w["bookmarkData"].toString() != "null",
                seriesId = seriesId,
                seriesTitle = title,
                tags = tags,
                coverUrl = w.str("url"),
                caption = w.str("description"),
                authorAvatarUrl = w.str("profileImageUrl")
            )
            NovelSeriesDetailDto(
                id = seriesId,
                title = title,
                caption = w.str("description"),
                total = w.intVal("seriesContentCount", 1).coerceAtLeast(1),
                totalCharacters = w.intVal("textCount"),
                authorId = userId,
                authorName = userName,
                novels = listOf(sampleNovel)
            )
        }
        val nextCursor = if (items.isNotEmpty() && currentPage < lastPage) (currentPage + 1).toString() else null
        return PagedItems(items = items, nextCursor = nextCursor)
    }

    private fun extractMetaProperty(html: String, property: String): String? {
        val pattern = Regex("property=[\"']${Regex.escape(property)}[\"'][^>]*?content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        return pattern.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeHtml)
    }

    private fun extractTagText(html: String, tagName: String): String? {
        val open = "<$tagName>"
        val close = "</$tagName>"
        val start = html.indexOf(open, ignoreCase = true)
        if (start < 0) return null
        val end = html.indexOf(close, start + open.length, ignoreCase = true)
        if (end <= start) return null
        return unescapeHtml(html.substring(start + open.length, end).trim())
    }

    private fun unescapeHtml(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
}
