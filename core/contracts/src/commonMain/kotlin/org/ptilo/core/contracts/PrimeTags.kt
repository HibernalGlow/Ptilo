package org.ptilo.core.contracts

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val TAG_KEY_RE = Regex("[0-9a-f]{64}")

@Serializable
data class PrimeTagInfo(
    val name: String,
    val translated_name: String? = null
)

@Serializable
data class PrimeTagIndexItem(
    val tag: PrimeTagInfo,
    @SerialName("file_path")
    val filePath: String = "",
    @SerialName("preview_square_urls")
    val previewSquareUrls: List<String> = emptyList()
) {
    val tagKey: String?
        get() = TAG_KEY_RE.find(filePath)?.value

    val displayName: String
        get() = tag.translated_name?.takeIf { it.isNotBlank() } ?: tag.name
}

@Serializable
data class ShaftDiscoverShelvesDto(
    val siteRecommend: List<IllustSummaryDto> = emptyList(),
    val recentHot: List<IllustSummaryDto> = emptyList(),
    val latest: List<IllustSummaryDto> = emptyList(),
    val spotlightArticles: List<SpotlightArticleDto> = emptyList(),
    val primeTags: List<PrimeTagIndexItem> = emptyList()
)

object PrimeTagsParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(rawJson: String): List<PrimeTagIndexItem> {
        return try {
            json.decodeFromString<List<PrimeTagIndexItem>>(rawJson)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
