package org.ptilo.infrastructure.config

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkPolicy
import org.ptilo.core.domain.network.PixivNetworkTarget

private val targetKeys = mapOf(
    "appApi" to PixivNetworkTarget.APP_API,
    "oauth" to PixivNetworkTarget.OAUTH,
    "web" to PixivNetworkTarget.WEB,
    "image" to PixivNetworkTarget.IMAGE
)

private fun parseMode(value: String): PixivNetworkMode? =
    PixivNetworkMode.entries.find { it.name.equals(value.trim(), ignoreCase = true) }

internal fun readPixivNetworkPolicy(element: JsonElement?): PixivNetworkPolicy {
    val obj = element as? JsonObject ?: return PixivNetworkPolicy()
    return targetKeys.entries.fold(PixivNetworkPolicy()) { policy, (key, target) ->
        val mode = (obj[key] as? JsonPrimitive)?.content?.let(::parseMode)
        if (mode == null) policy else policy.withMode(target, mode)
    }
}

internal fun writePixivNetworkPolicy(policy: PixivNetworkPolicy): JsonObject = buildJsonObject {
    targetKeys.forEach { (key, target) -> put(key, policy.modeFor(target).name) }
}

internal fun pixivNetworkTargetForKey(key: String): PixivNetworkTarget? =
    targetKeys.entries.firstOrNull { (name, _) -> key.equals("network.${name}Mode", ignoreCase = true) }?.value

internal fun setPixivNetworkMode(settings: PtiloSettings, target: PixivNetworkTarget, value: String): PtiloSettings? =
    parseMode(value)?.let { settings.copy(
        network = settings.network.copy(pixivNetworkPolicy = settings.pixivNetworkPolicy.withMode(target, it)),
    ) }
