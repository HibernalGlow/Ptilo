package org.ptilo.infrastructure.network

import kotlinx.serialization.json.*
import org.ptilo.core.domain.PixivIllust
import org.ptilo.core.domain.PixivTag
import org.ptilo.core.domain.PixivUser

internal fun parseIllust(obj: JsonObject, parseUser: (JsonObject) -> PixivUser): PixivIllust {
    val imgs = obj["image_urls"]?.jsonObject
    val preview = imgs?.get("medium")?.jsonPrimitive?.content ?: imgs?.get("square_medium")?.jsonPrimitive?.content ?: ""
    val large = imgs?.get("large")?.jsonPrimitive?.content ?: preview
    val metaPages = obj["meta_pages"]?.jsonArray
    val pages = if (metaPages != null && metaPages.isNotEmpty()) {
        metaPages.mapNotNull { page ->
            val pImgs = page.jsonObject["image_urls"]?.jsonObject
            pImgs?.get("original")?.jsonPrimitive?.content ?: pImgs?.get("large")?.jsonPrimitive?.content
        }
    } else {
        val single = obj["meta_single_page"]?.jsonObject?.get("original_image_url")?.jsonPrimitive?.content
        listOfNotNull(single ?: large.takeIf { it.isNotBlank() })
    }
    val pagePreviews = metaPages.orEmpty().mapNotNull { page ->
        val images = page.jsonObject["image_urls"]?.jsonObject ?: return@mapNotNull null
        sequenceOf("medium", "large", "original").firstNotNullOfOrNull { key ->
            images[key]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        }
    }
    val tags = obj["tags"]?.jsonArray?.map {
        val t = it.jsonObject
        PixivTag(t["name"]?.jsonPrimitive?.content.orEmpty(), t["translated_name"]?.jsonPrimitive?.content?.takeIf { s -> s != "null" })
    } ?: emptyList()
    val series = obj["series"]?.let { el -> runCatching { el.jsonObject }.getOrNull() }

    return PixivIllust(
        id = obj["id"]?.jsonPrimitive?.longOrNull ?: 0L,
        title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
        type = obj["type"]?.jsonPrimitive?.content ?: "illust",
        caption = obj["caption"]?.jsonPrimitive?.content.orEmpty(),
        user = obj["user"]?.jsonObject?.let(parseUser) ?: PixivUser(),
        tags = tags,
        previewUrl = preview,
        largeUrl = large,
        pageUrls = pages,
        pagePreviewUrls = pagePreviews,
        width = obj["width"]?.jsonPrimitive?.intOrNull ?: 0,
        height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0,
        pageCount = obj["page_count"]?.jsonPrimitive?.intOrNull ?: 1,
        totalBookmarks = obj["total_bookmarks"]?.jsonPrimitive?.intOrNull ?: 0,
        totalViews = obj["total_view"]?.jsonPrimitive?.intOrNull ?: 0,
        isBookmarked = obj["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
        xRestrict = obj["x_restrict"]?.jsonPrimitive?.intOrNull ?: 0,
        illustAiType = obj["illust_ai_type"]?.jsonPrimitive?.intOrNull ?: 0,
        seriesId = series?.get("id")?.jsonPrimitive?.longOrNull,
        seriesTitle = series?.get("title")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" },
        createDate = obj["create_date"]?.jsonPrimitive?.contentOrNull.orEmpty()
    )
}

