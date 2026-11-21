package org.ptilo.infrastructure.storage

import kotlinx.serialization.json.*
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString

data class ShaftRecommendationCacheRecord(
    val cacheKey: String, val schemaVersion: Int, val payloadJson: String,
    val nextCursor: String?, val savedAt: Long
)

enum class ShaftCacheImportResult { IMPORTED, ALREADY_IMPORTED, IGNORED }

/** Read-only compatibility, not a writer and not a claim that Shaft understands Ptilo history. */
class ShaftRecommendationCacheAdapter(
    private val repository: RecommendationHistoryRepository,
    private val now: () -> Long = ::currentTimeMillis
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Current file format, or a JSON export of a former feed_cache_table row. */
    fun decode(fileName: String, text: String): ShaftRecommendationCacheRecord? {
        if (text.length > MAX_ROW_CHARACTERS) return null
        return try {
            val nl = text.indexOf('\n')
            val header = if (nl > 0) runCatching { json.parseToJsonElement(text.substring(0, nl)).jsonObject }.getOrNull() else null
            if (header?.get("v") != null && nl > 0) {
                if (text.length > MAX_PAYLOAD_CHARACTERS + ENVELOPE_ALLOWANCE) return null
                ShaftRecommendationCacheRecord(fileName, header.int("v"), text.substring(nl + 1), header.string("cursor"), header.long("savedAt"))
            } else {
                // Parse the entire row as it can be pretty printed across multiple lines.
                val row = json.parseToJsonElement(text).jsonObject
                ShaftRecommendationCacheRecord(
                    row.string("cacheKey") ?: return null, row.int("schemaVersion"),
                    row.string("payloadJson") ?: return null, row.string("nextCursor"), row.long("savedAt")
                )
            }
        } catch (_: Exception) { null }
    }

    suspend fun import(record: ShaftRecommendationCacheRecord, accountId: Long): ShaftCacheImportResult {
        val parts = record.cacheKey.split('#')
        if (parts.size != 3 || parts[1].toLongOrNull() != accountId || parts[2] !in RESPONSE_TYPES) return ShaftCacheImportResult.IGNORED
        val type = when (parts[0]) {
            "recmd-illust" -> "illust"
            "recmd-manga" -> "manga"
            else -> return ShaftCacheImportResult.IGNORED
        }
        val age = now() - record.savedAt
        if (record.schemaVersion != 1 || record.savedAt <= 0 || age < 0 || age > MAX_AGE || record.payloadJson.length > MAX_PAYLOAD_CHARACTERS) {
            return ShaftCacheImportResult.IGNORED
        }
        val items = try {
            val payload = json.parseToJsonElement(record.payloadJson).jsonObject
            // ranking_illusts is a separate ranking preview, not part of the ordered recommendation stream.
            (payload["illusts"] as? JsonArray)?.map { mapIllust(it.jsonObject) } ?: return ShaftCacheImportResult.IGNORED
        } catch (_: Exception) { return ShaftCacheImportResult.IGNORED }
        if (items.isEmpty()) return ShaftCacheImportResult.IGNORED
        val cursor = record.nextCursor?.takeIf { it.isNotBlank() }
        val created = repository.createBatch(
            RecommendationBatch(
                id = randomUuidString(), accountId = accountId, recommendationType = type,
                createdAt = record.savedAt, updatedAt = record.savedAt,
                // Cache save time is known, actual network fetch time is not.
                lastFetchedAt = null, status = if (cursor == null) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL,
                nextCursor = cursor, source = "shaft-first-page"
            ), items, importKey = "${record.cacheKey}:${record.savedAt}"
        )
        return if (created == null) ShaftCacheImportResult.ALREADY_IMPORTED else ShaftCacheImportResult.IMPORTED
    }

    private fun mapIllust(o: JsonObject): IllustSummaryDto {
        val id = o.long("id")
        require(id > 0)
        val user = o["user"] as? JsonObject ?: JsonObject(emptyMap())
        val urls = o["image_urls"] as? JsonObject ?: JsonObject(emptyMap())
        val series = o["series"] as? JsonObject
        val tags = (o["tags"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        val tagDetails = tags.mapNotNull { tag ->
            val name = tag.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            WorkTagDto(name, tag.string("translated_name"))
        }
        return IllustSummaryDto(
            id = id, title = o.string("title").orEmpty(), authorId = user.long("id"), authorName = user.string("name").orEmpty(),
            width = o.int("width"), height = o.int("height"), pageCount = o.int("page_count", 1),
            totalBookmarks = o.int("total_bookmarks"), totalViews = o.int("total_view"),
            isBookmarked = o["is_bookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
            isAi = o.int("illust_ai_type") == 2, isR18 = o.int("x_restrict") > 0,
            tags = tags.mapNotNull { it.string("translated_name") ?: it.string("name") },
            tagDetails = tagDetails,
            previewUrl = urls.string("medium") ?: urls.string("square_medium") ?: urls.string("large").orEmpty(),
            pageUrls = parsePageUrls(o),
            seriesId = series?.long("id")?.takeIf { it > 0 }, seriesTitle = series?.string("title"),
            type = o.string("type") ?: "illust"
        )
    }

    private fun parsePageUrls(obj: JsonObject): List<String> {
        val pages = obj["meta_pages"]?.jsonArray.orEmpty().mapNotNull { page ->
            val images = page.jsonObject["image_urls"]?.jsonObject
            images?.string("medium") ?: images?.string("large") ?: images?.string("original")
        }
        if (pages.isNotEmpty()) return pages
        return listOfNotNull(obj["meta_single_page"]?.jsonObject?.string("original_image_url"))
    }

    private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.long(key: String) = (get(key) as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.int(key: String, default: Int = 0) = (get(key) as? JsonPrimitive)?.intOrNull ?: default

    companion object {
        private const val MAX_PAYLOAD_CHARACTERS = 1_000_000
        private const val ENVELOPE_ALLOWANCE = 100_000
        // A row export may encode each payload character as a six-character Unicode escape.
        private const val MAX_ROW_CHARACTERS = MAX_PAYLOAD_CHARACTERS * 6 + ENVELOPE_ALLOWANCE
        const val MAX_AGE = 7 * 86_400_000L
        val RESPONSE_TYPES = setOf("ceui.pixiv.api.model.HomeIllustResponse", "ceui.pixiv.api.model.IllustResponse")
    }
}
