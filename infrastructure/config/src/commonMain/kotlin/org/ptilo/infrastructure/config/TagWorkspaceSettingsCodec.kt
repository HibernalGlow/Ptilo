package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import org.ptilo.core.domain.source.TagWorkspaceSettings
import org.ptilo.core.domain.source.UnifiedSearchSettings

private val tagWorkspaceJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

internal fun readTagWorkspaceSettings(extensions: JsonObject): TagWorkspaceSettings {
    val element = extensions["tagWorkspace"] ?: return TagWorkspaceSettings()
    val decoded = runCatching {
        tagWorkspaceJson.decodeFromJsonElement(TagWorkspaceSettings.serializer(), element)
    }.getOrNull() ?: return TagWorkspaceSettings()
    return decoded.copy(
        favoriteTags = decoded.favoriteTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        tagGroups = decoded.tagGroups
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .distinctBy { it.id },
        recentTagHistory = decoded.recentTagHistory.take(120)
    )
}

internal fun JsonObjectBuilder.putTagWorkspaceSettings(settings: TagWorkspaceSettings) {
    put("tagWorkspace", tagWorkspaceJson.encodeToJsonElement(TagWorkspaceSettings.serializer(), settings))
}

internal fun readUnifiedSearchSettings(extensions: JsonObject): UnifiedSearchSettings {
    val element = extensions["unifiedSearch"] ?: return UnifiedSearchSettings()
    val decoded = runCatching {
        tagWorkspaceJson.decodeFromJsonElement(UnifiedSearchSettings.serializer(), element)
    }.getOrNull() ?: return UnifiedSearchSettings()
    return decoded.copy(
        enabledSourceIds = decoded.enabledSourceIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        recentQueries = decoded.recentQueries.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(30)
    )
}

internal fun JsonObjectBuilder.putUnifiedSearchSettings(settings: UnifiedSearchSettings) {
    put("unifiedSearch", tagWorkspaceJson.encodeToJsonElement(UnifiedSearchSettings.serializer(), settings))
}
