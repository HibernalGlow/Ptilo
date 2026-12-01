package org.ptilo.core.domain.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.UnifiedArtwork

@Serializable
enum class BooruProxyMode(val displayName: String) {
    FOLLOW_GLOBAL("跟随全局代理"),
    DIRECT("直连"),
    HTTP("独立 HTTP 代理"),
    SOCKS5("独立 SOCKS5 代理")
}

@Serializable
data class BooruProxyConfig(
    val mode: BooruProxyMode = BooruProxyMode.FOLLOW_GLOBAL,
    val host: String = "",
    val port: Int = 7890,
    val username: String = "",
    val password: String = ""
) {
    fun hasAuth(): Boolean = username.isNotBlank() && password.isNotBlank()
}

@Serializable
enum class DanbooruAccountTier(val maxTags: Int?) {
    ANONYMOUS(2),
    MEMBER(3),
    GOLD_OR_HIGHER(null)
}

@Serializable
data class BooruSiteConfig(
    val id: String,
    val displayName: String,
    val engineType: BooruEngineType,
    val baseUrl: String,
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val username: String = "",
    val apiKey: String = "",
    val userId: String = "",
    val passwordHash: String = "",
    val authToken: String = "",
    val accountDisplayName: String = "",
    val customUserAgent: String = "",
    val cookieHeader: String = "",
    val customReferer: String = "",
    val imageProxyPrefix: String = "",
    val customHeaders: Map<String, String> = emptyMap(),
    val connectTimeoutSeconds: Int = 15,
    val readTimeoutSeconds: Int = 20,
    val minRequestIntervalMs: Long = 250L,
    val maxRating: ContentRating = ContentRating.SENSITIVE,
    val proxy: BooruProxyConfig = BooruProxyConfig(),
    val blacklistTags: List<String> = emptyList()
) {
    fun normalizedBaseUrl(): String = baseUrl.trim().trimEnd('/')

    fun effectiveMinRequestIntervalMs(): Long = when (engineType) {
        BooruEngineType.E621 -> minRequestIntervalMs.coerceAtLeast(1000L)
        BooruEngineType.WALLHAVEN -> minRequestIntervalMs.coerceAtLeast(1400L)
        else -> minRequestIntervalMs.coerceAtLeast(100L)
    }

    fun danbooruAccountTier(): DanbooruAccountTier {
        if (!hasAccountCredentials()) return DanbooruAccountTier.ANONYMOUS
        val label = accountDisplayName.lowercase()
        val highTiers = listOf(
            "gold", "platinum", "builder", "contributor",
            "approver", "moderator", "admin", "owner"
        )
        return if (highTiers.any { tier -> label.contains(tier) }) {
            DanbooruAccountTier.GOLD_OR_HIGHER
        } else {
            DanbooruAccountTier.MEMBER
        }
    }

    fun effectiveUserAgent(globalDefaultUa: String = ""): String =
        customUserAgent.trim()
            .ifEmpty { globalDefaultUa.trim() }
            .ifEmpty { DEFAULT_BOORU_USER_AGENT }

    fun effectiveReferer(): String =
        customReferer.trim().ifEmpty { "${normalizedBaseUrl()}/" }

    fun effectiveConnectTimeoutSeconds(globalDefault: Int = 15): Int =
        (if (connectTimeoutSeconds > 0) connectTimeoutSeconds else globalDefault).coerceIn(5, 120)

    fun effectiveReadTimeoutSeconds(globalDefault: Int = 20): Int =
        (if (readTimeoutSeconds > 0) readTimeoutSeconds else globalDefault).coerceIn(5, 180)

    fun effectiveMediaUrl(rawUrl: String): String {
        val cleanPrefix = imageProxyPrefix.trim()
        if (cleanPrefix.isEmpty() || rawUrl.isBlank()) return rawUrl
        return if (cleanPrefix.endsWith("/") || cleanPrefix.endsWith("=")) {
            "$cleanPrefix$rawUrl"
        } else {
            "$cleanPrefix/$rawUrl"
        }
    }

    fun hasAccountCredentials(): Boolean = when (engineType) {
        BooruEngineType.DANBOORU_V2, BooruEngineType.E621 ->
            (username.isNotBlank() && apiKey.isNotBlank()) || cookieHeader.isNotBlank()
        BooruEngineType.GELBOORU_DAPI ->
            (userId.isNotBlank() && apiKey.isNotBlank()) || cookieHeader.isNotBlank()
        BooruEngineType.MOEBOORU ->
            (username.isNotBlank() && (passwordHash.isNotBlank() || apiKey.isNotBlank())) || cookieHeader.isNotBlank()
        BooruEngineType.WALLHAVEN ->
            apiKey.isNotBlank() || cookieHeader.isNotBlank()
        BooruEngineType.ANIME_PICTURES ->
            authToken.isNotBlank() || cookieHeader.isNotBlank() || (username.isNotBlank() && passwordHash.isNotBlank())
    }

    fun credentialStatusSummary(): String {
        val verified = accountDisplayName.trim()
        return when {
            verified.isNotEmpty() -> "已验证 · $verified"
            hasAccountCredentials() && username.isNotBlank() -> "已配置账号 · ${username.trim()}"
            hasAccountCredentials() && apiKey.isNotBlank() -> "已配置 API Key"
            authToken.isNotBlank() -> "已配置 Token"
            cookieHeader.isNotBlank() -> "已同步 Cookie"
            engineType == BooruEngineType.MOEBOORU -> "无需账号"
            else -> "尚未配置"
        }
    }

    companion object {
        const val DEFAULT_BOORU_USER_AGENT = "Ptilo/2.0 (Compose Multiplatform Image Client)"
    }
}

@Serializable
data class BooruSourcesSettings(
    val enabled: Boolean = true,
    val activeSourceId: String = SourceIds.PIXIV,
    val globalBlacklistTags: List<String> = emptyList(),
    val defaultMaxRating: ContentRating = ContentRating.SENSITIVE,
    val sites: List<BooruSiteConfig> = BooruPresetSites.defaults(),
    val customTagTranslations: Map<String, String> = emptyMap(),
    val defaultUserAgent: String = "",
    val defaultConnectTimeoutSeconds: Int = 15,
    val defaultReadTimeoutSeconds: Int = 20,
    val retryCount: Int = 1
) {
    fun enabledSites(): List<BooruSiteConfig> =
        if (!enabled) emptyList() else sites.filter { it.enabled && it.baseUrl.isNotBlank() }

    fun findSite(sourceId: String): BooruSiteConfig? =
        sites.firstOrNull { it.id == sourceId }
}

/**
 * 客户端侧 Booru 黑名单与内容分级过滤器：
 * - 每条黑名单规则支持多标签空格分隔（AND 关系）与 `-tag` 否定条件；
 * - 同时支持 `rating:e` / `rating:q` / `rating:s` / `rating:g` 元标签。
 */
object BooruFilterEvaluator {
    fun matchesBlacklist(artwork: UnifiedArtwork, rules: List<String>): Boolean {
        if (rules.isEmpty()) return false
        val tagSet = artwork.tags.mapTo(HashSet(artwork.tags.size)) { it.name.lowercase() }
        val ratingCode = artwork.rating.shortCode.lowercase()
        return rules.any { rawRule ->
            val tokens = rawRule.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return@any false
            tokens.all { token ->
                val negated = token.startsWith("-")
                val clean = (if (negated) token.substring(1) else token).lowercase()
                if (clean.isEmpty()) return@all true
                val matched = if (clean.startsWith("rating:")) {
                    val target = clean.removePrefix("rating:")
                    ratingCode == target || artwork.rating.name.equals(target, ignoreCase = true)
                } else {
                    clean in tagSet
                }
                if (negated) !matched else matched
            }
        }
    }

    fun filterArtworks(
        items: List<UnifiedArtwork>,
        maxRating: ContentRating?,
        blacklistRules: List<String>
    ): List<UnifiedArtwork> {
        if (maxRating == null && blacklistRules.isEmpty()) return items
        return items.filter { item ->
            val ratingOk = maxRating == null || item.rating.isAllowedUnder(maxRating)
            ratingOk && !matchesBlacklist(item, blacklistRules)
        }
    }
}
