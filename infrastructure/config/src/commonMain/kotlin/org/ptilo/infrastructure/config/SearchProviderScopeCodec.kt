package org.ptilo.infrastructure.config

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchProviderVisibilityMode

private val searchScopeCodecJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

private val providerTermMapSerializer = MapSerializer(
    String.serializer(),
    ListSerializer(String.serializer())
)

internal fun readSearchHistoryByProvider(
    extensions: JsonObject,
    legacyHistory: List<String>
): Map<String, List<String>> {
    val decoded = extensions["searchHistoryByProvider"]?.let { el ->
        runCatching { searchScopeCodecJson.decodeFromJsonElement(providerTermMapSerializer, el) }.getOrNull()
    }?.mapValues { (_, list) -> list.filter { it.isNotBlank() }.distinct().take(24) }
    if (decoded == null) {
        return if (legacyHistory.isNotEmpty()) mapOf(SourceIds.PIXIV to legacyHistory) else emptyMap()
    }
    if (SourceIds.PIXIV !in decoded && legacyHistory.isNotEmpty()) {
        return decoded + (SourceIds.PIXIV to legacyHistory)
    }
    return decoded
}

internal fun readPinnedSearchesByProvider(
    extensions: JsonObject,
    legacyPinned: List<String>
): Map<String, List<String>> {
    val decoded = extensions["pinnedSearchesByProvider"]?.let { el ->
        runCatching { searchScopeCodecJson.decodeFromJsonElement(providerTermMapSerializer, el) }.getOrNull()
    }?.mapValues { (_, list) -> list.filter { it.isNotBlank() }.distinct().take(16) }
    if (decoded == null) {
        return if (legacyPinned.isNotEmpty()) mapOf(SourceIds.PIXIV to legacyPinned) else emptyMap()
    }
    if (SourceIds.PIXIV !in decoded && legacyPinned.isNotEmpty()) {
        return decoded + (SourceIds.PIXIV to legacyPinned)
    }
    return decoded
}

internal fun readSearchVisibilityOverrides(
    extensions: JsonObject,
    key: String
): Map<String, SearchProviderVisibilityMode> {
    val obj = extensions[key] as? JsonObject ?: return emptyMap()
    return obj.mapNotNull { (providerId, element) ->
        val modeName = (element as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        val mode = SearchProviderVisibilityMode.entries.firstOrNull { it.name == modeName }
            ?: return@mapNotNull null
        if (providerId.isBlank() || mode == SearchProviderVisibilityMode.FOLLOW_WORKSPACE) null
        else providerId to mode
    }.toMap()
}

internal fun JsonObjectBuilder.putSearchProviderScopeSettings(settings: PtiloSettings) {
    val historyMap = settings.search.searchHistoryByProvider
        .mapValues { (_, list) -> list.take(24) }
    val pinnedMap = settings.search.pinnedSearchesByProvider
        .mapValues { (_, list) -> list.take(16) }
    put(
        "searchHistoryByProvider",
        searchScopeCodecJson.encodeToJsonElement(providerTermMapSerializer, historyMap)
    )
    put(
        "pinnedSearchesByProvider",
        searchScopeCodecJson.encodeToJsonElement(providerTermMapSerializer, pinnedMap)
    )
    val entryVisMap = settings.search.searchEntryVisibilityByProvider
        .filterValues { it != SearchProviderVisibilityMode.FOLLOW_WORKSPACE }
        .mapValues { (_, v) -> v.name }
    val historyVisMap = settings.search.searchHistoryVisibilityByProvider
        .filterValues { it != SearchProviderVisibilityMode.FOLLOW_WORKSPACE }
        .mapValues { (_, v) -> v.name }
    put(
        "searchEntryVisibilityByProvider",
        searchScopeCodecJson.encodeToJsonElement(
            MapSerializer(String.serializer(), String.serializer()),
            entryVisMap
        )
    )
    put(
        "searchHistoryVisibilityByProvider",
        searchScopeCodecJson.encodeToJsonElement(
            MapSerializer(String.serializer(), String.serializer()),
            historyVisMap
        )
    )
}

internal fun PtiloSettings.withSearchProviderScopeSettings(extensions: JsonObject): PtiloSettings {
    val legacyHistory = search.searchHistory
    val legacyPinned = search.pinnedSearches
    return copy(
        search = search.copy(
            searchHistoryByProvider = readSearchHistoryByProvider(extensions, legacyHistory),
            pinnedSearchesByProvider = readPinnedSearchesByProvider(extensions, legacyPinned),
            searchEntryVisibilityByProvider = readSearchVisibilityOverrides(extensions, "searchEntryVisibilityByProvider"),
            searchHistoryVisibilityByProvider = readSearchVisibilityOverrides(extensions, "searchHistoryVisibilityByProvider"),
        )
    )
}
