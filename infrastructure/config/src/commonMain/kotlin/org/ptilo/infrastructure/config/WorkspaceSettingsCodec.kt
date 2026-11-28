package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import org.ptilo.core.domain.workspace.WorkspacePresets
import org.ptilo.core.domain.workspace.WorkspaceSettings

private val workspaceSettingsJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

internal fun readWorkspaceSettings(extensions: JsonObject): WorkspaceSettings {
    val element = extensions["workspaces"] ?: return WorkspaceSettings()
    val decoded = runCatching {
        workspaceSettingsJson.decodeFromJsonElement(WorkspaceSettings.serializer(), element)
    }.getOrNull() ?: return WorkspaceSettings()
    val sanitized = decoded.workspaces
        .filter { it.id.isNotBlank() && it.name.isNotBlank() }
        .distinctBy { it.id }
        .ifEmpty { WorkspacePresets.defaults() }
    val activeId = decoded.activeWorkspaceId.takeIf { id -> sanitized.any { it.id == id } }
        ?: sanitized.first().id
    return decoded.copy(activeWorkspaceId = activeId, workspaces = sanitized)
}

internal fun JsonObjectBuilder.putWorkspaceSettings(settings: WorkspaceSettings) {
    put("workspaces", workspaceSettingsJson.encodeToJsonElement(WorkspaceSettings.serializer(), settings))
}
