package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import org.ptilo.core.domain.source.DiscoverySettings
import org.ptilo.core.domain.source.SubscriptionSettings

private val discoverySettingsJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

internal fun readSubscriptionSettings(extensions: JsonObject): SubscriptionSettings {
    val element = extensions["subscriptions"] ?: return SubscriptionSettings()
    val decoded = runCatching {
        discoverySettingsJson.decodeFromJsonElement(SubscriptionSettings.serializer(), element)
    }.getOrNull() ?: return SubscriptionSettings()
    return decoded.copy(
        subscriptions = decoded.subscriptions
            .filter { it.id.isNotBlank() && it.name.isNotBlank() && it.query.isNotBlank() }
            .distinctBy { it.id }
    )
}

internal fun JsonObjectBuilder.putSubscriptionSettings(settings: SubscriptionSettings?) {
    val safeSettings = settings ?: SubscriptionSettings()
    put("subscriptions", discoverySettingsJson.encodeToJsonElement(SubscriptionSettings.serializer(), safeSettings))
}

internal fun readDiscoverySettings(extensions: JsonObject): DiscoverySettings {
    val element = extensions["discovery"] ?: return DiscoverySettings()
    val decoded = runCatching {
        discoverySettingsJson.decodeFromJsonElement(DiscoverySettings.serializer(), element)
    }.getOrNull() ?: return DiscoverySettings()
    return decoded.copy(
        smartTasks = decoded.smartTasks
            .filter { it.id.isNotBlank() && it.name.isNotBlank() && it.query.isNotBlank() }
            .distinctBy { it.id },
        diversityPenaltyPerRepeat = decoded.diversityPenaltyPerRepeat.coerceIn(0f, 10f)
    )
}

internal fun JsonObjectBuilder.putDiscoverySettings(settings: DiscoverySettings?) {
    val safeSettings = settings ?: DiscoverySettings()
    put("discovery", discoverySettingsJson.encodeToJsonElement(DiscoverySettings.serializer(), safeSettings))
}
