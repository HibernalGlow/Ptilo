package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.source.BooruSourcesSettings

private val booruSettingsJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

internal fun readBooruSourcesSettings(extensions: JsonObject): BooruSourcesSettings {
    val element = extensions["booru"] ?: return BooruSourcesSettings()
    val decoded = runCatching {
        booruSettingsJson.decodeFromJsonElement(BooruSourcesSettings.serializer(), element)
    }.getOrNull() ?: return BooruSourcesSettings()
    val rawSites = decoded.sites
        .filter { it.id.isNotBlank() && it.baseUrl.isNotBlank() }
        .distinctBy { it.id }
        .ifEmpty { BooruPresetSites.defaults() }
    val sanitizedSites = if (rawSites.any { it.builtIn }) {
        BooruPresetSites.mergeMissingBuiltIns(rawSites)
    } else {
        rawSites
    }
    return decoded.copy(
        activeSourceId = decoded.activeSourceId.trim().ifEmpty { org.ptilo.core.contracts.SourceIds.PIXIV },
        globalBlacklistTags = decoded.globalBlacklistTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        sites = sanitizedSites
    )
}

internal fun JsonObjectBuilder.putBooruSourcesSettings(settings: BooruSourcesSettings) {
    put("booru", booruSettingsJson.encodeToJsonElement(BooruSourcesSettings.serializer(), settings))
}
