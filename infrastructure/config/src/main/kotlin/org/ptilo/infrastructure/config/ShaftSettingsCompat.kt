package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType

data class SettingsImportResult(
    val settings: PtiloSettings,
    val preservedUnknownFields: Int,
    val strippedSensitiveKeys: Int
)

/**
 * Clean-room Shaft Settings JSON 兼容与点路径读写工具。
 * - 兼容 Shaft 字段命名与枚举序号（autoFuckChina, useSecureDns, imageHostMode 等）
 * - 导入/导出自动剔除凭据字段（token, cookie, password, secret 等）
 * - 支持 CLI 点路径查询/修改（如 network.imageHostMode）
 */
object ShaftSettingsCompat {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val sensitiveKeyFragments = listOf(
        "token", "cookie", "phpsessid", "secret", "password", "hmac", "keystore", "auth"
    )

    fun importFromJson(rawJson: String): SettingsImportResult {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrElse { JsonObject(emptyMap()) }
        var strippedCount = 0
        val sanitized = mutableMapOf<String, JsonElement>()
        for ((k, v) in root) {
            if (sensitiveKeyFragments.any { k.lowercase().contains(it) }) {
                strippedCount++
            } else {
                sanitized[k] = v
            }
        }

        val knownKeys = setOf(
            "autoFuckChina", "directConnect", "useSecureDns", "imageHostMode",
            "customImageHost", "appApiProxy", "githubProxy", "imageReadTimeout",
            "searchSortType", "novelFontSize", "novelLineSpacing",
            "downloadConcurrentTasks", "fileNameTemplate", "ptiloDesktop"
        )
        val unknownCount = sanitized.keys.count { it !in knownKeys }

        val desktopObj = (sanitized["ptiloDesktop"] as? JsonObject) ?: JsonObject(emptyMap())

        val settings = PtiloSettings(
            directConnect = sanitized["autoFuckChina"]?.jsonPrimitive?.booleanOrNull
                ?: sanitized["directConnect"]?.jsonPrimitive?.booleanOrNull
                ?: false,
            useSecureDns = sanitized["useSecureDns"]?.jsonPrimitive?.booleanOrNull ?: true,
            imageHostMode = sanitized["imageHostMode"]?.jsonPrimitive?.intOrNull
                ?.let { ImageHostMode.fromOrdinal(it) }
                ?: ImageHostMode.PIXIV,
            customImageHost = sanitized["customImageHost"]?.jsonPrimitive?.content.orEmpty(),
            appApiProxy = sanitized["appApiProxy"]?.jsonPrimitive?.content.orEmpty(),
            githubProxy = sanitized["githubProxy"]?.jsonPrimitive?.content.orEmpty(),
            imageReadTimeout = sanitized["imageReadTimeout"]?.jsonPrimitive?.intOrNull ?: 15,
            novelFontSize = sanitized["novelFontSize"]?.jsonPrimitive?.intOrNull ?: 18,
            novelLineSpacing = sanitized["novelLineSpacing"]?.jsonPrimitive?.floatOrNull ?: 1.6f,
            downloadConcurrentTasks = sanitized["downloadConcurrentTasks"]?.jsonPrimitive?.intOrNull ?: 3,
            fileNameTemplate = sanitized["fileNameTemplate"]?.jsonPrimitive?.content ?: "{id}_{title}_p{page}",
            desktopDownloadDir = desktopObj["desktopDownloadDir"]?.jsonPrimitive?.content.orEmpty(),
            desktopProxyType = desktopObj["desktopProxyType"]?.jsonPrimitive?.content
                ?.let { name -> ProxyType.entries.find { it.name == name } }
                ?: ProxyType.SYSTEM,
            desktopProxyHost = desktopObj["desktopProxyHost"]?.jsonPrimitive?.content ?: "127.0.0.1",
            desktopProxyPort = desktopObj["desktopProxyPort"]?.jsonPrimitive?.intOrNull ?: 7890,
            allowInsecureNoSniImageTls = desktopObj["allowInsecureNoSniImageTls"]?.jsonPrimitive?.booleanOrNull ?: false,
            appTheme = desktopObj["appTheme"]?.jsonPrimitive?.content ?: "auto",
            seedColorArgb = desktopObj["seedColorArgb"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0xFF6B5CE7L,
            blackTheme = desktopObj["blackTheme"]?.jsonPrimitive?.booleanOrNull ?: false,
            useSidebarNavigation = desktopObj["useSidebarNavigation"]?.jsonPrimitive?.booleanOrNull ?: false,
            appLanguage = desktopObj["appLanguage"]?.jsonPrimitive?.content ?: "zh"
        )

        return SettingsImportResult(
            settings = settings,
            preservedUnknownFields = unknownCount,
            strippedSensitiveKeys = strippedCount
        )
    }

    fun exportToJson(settings: PtiloSettings, includeDesktopSection: Boolean = true): String {
        val obj = buildJsonObject {
            put("autoFuckChina", settings.directConnect)
            put("useSecureDns", settings.useSecureDns)
            put("imageHostMode", settings.imageHostMode.ordinalValue)
            put("customImageHost", settings.customImageHost)
            put("appApiProxy", settings.appApiProxy)
            put("githubProxy", settings.githubProxy)
            put("imageReadTimeout", settings.imageReadTimeout)
            put("novelFontSize", settings.novelFontSize)
            put("novelLineSpacing", settings.novelLineSpacing)
            put("downloadConcurrentTasks", settings.downloadConcurrentTasks)
            put("fileNameTemplate", settings.fileNameTemplate)
            if (includeDesktopSection) {
                put("ptiloDesktop", buildJsonObject {
                    put("desktopDownloadDir", settings.desktopDownloadDir)
                    put("desktopProxyType", settings.desktopProxyType.name)
                    put("desktopProxyHost", settings.desktopProxyHost)
                    put("desktopProxyPort", settings.desktopProxyPort)
                    put("allowInsecureNoSniImageTls", settings.allowInsecureNoSniImageTls)
                    put("appTheme", settings.appTheme)
                    put("seedColorArgb", settings.seedColorArgb.toString())
                    put("blackTheme", settings.blackTheme)
                    put("useSidebarNavigation", settings.useSidebarNavigation)
                    put("appLanguage", settings.appLanguage)
                })
            }
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    fun getByKey(settings: PtiloSettings, key: String): String? {
        return when (key.lowercase()) {
            "network.directconnect", "autofuckchina" -> settings.directConnect.toString()
            "network.usesecuredns", "usesecuredns" -> settings.useSecureDns.toString()
            "network.imagehostmode", "imagehostmode" -> settings.imageHostMode.name
            "network.customimagehost", "customimagehost" -> settings.customImageHost
            "network.appapiproxy", "appapiproxy" -> settings.appApiProxy
            "network.githubproxy", "githubproxy" -> settings.githubProxy
            "network.imagereadtimeout", "imagereadtimeout" -> settings.imageReadTimeout.toString()
            "network.proxytype" -> settings.desktopProxyType.name
            "network.proxyhost" -> settings.desktopProxyHost
            "network.proxyport" -> settings.desktopProxyPort.toString()
            "network.allowinsecurenosni" -> settings.allowInsecureNoSniImageTls.toString()
            "download.dir" -> settings.desktopDownloadDir
            "download.concurrent" -> settings.downloadConcurrentTasks.toString()
            "download.template" -> settings.fileNameTemplate
            "search.sort" -> settings.searchSortType.name
            "search.ai" -> settings.aiFilter.name
            "search.r18" -> settings.r18Filter.name
            "search.size" -> settings.searchSizeFilter.name
            "ui.theme" -> settings.appTheme
            "ui.seedcolor" -> "0x${settings.seedColorArgb.toString(16).uppercase()}"
            "ui.blacktheme" -> settings.blackTheme.toString()
            "ui.sidebar" -> settings.useSidebarNavigation.toString()
            "ui.language" -> settings.appLanguage
            else -> null
        }
    }

    fun setByKey(settings: PtiloSettings, key: String, value: String): PtiloSettings? {
        return when (key.lowercase()) {
            "network.directconnect", "autofuckchina" -> settings.copy(directConnect = value.toBooleanStrictOrNull() ?: return null)
            "network.usesecuredns", "usesecuredns" -> settings.copy(useSecureDns = value.toBooleanStrictOrNull() ?: return null)
            "network.imagehostmode", "imagehostmode" -> {
                val mode = value.toIntOrNull()?.let { ImageHostMode.fromOrdinal(it) }
                    ?: ImageHostMode.entries.find { it.name.equals(value, ignoreCase = true) }
                    ?: return null
                settings.copy(imageHostMode = mode)
            }
            "network.customimagehost", "customimagehost" -> settings.copy(customImageHost = value.trim())
            "network.appapiproxy", "appapiproxy" -> settings.copy(appApiProxy = value.trim())
            "network.githubproxy", "githubproxy" -> settings.copy(githubProxy = value.trim())
            "network.imagereadtimeout", "imagereadtimeout" -> settings.copy(imageReadTimeout = value.toIntOrNull() ?: return null)
            "network.proxytype" -> {
                val type = ProxyType.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(desktopProxyType = type)
            }
            "network.proxyhost" -> settings.copy(desktopProxyHost = value.trim())
            "network.proxyport" -> settings.copy(desktopProxyPort = value.toIntOrNull() ?: return null)
            "network.allowinsecurenosni" -> settings.copy(allowInsecureNoSniImageTls = value.toBooleanStrictOrNull() ?: return null)
            "download.dir" -> settings.copy(desktopDownloadDir = value.trim())
            "download.concurrent" -> settings.copy(downloadConcurrentTasks = value.toIntOrNull()?.coerceIn(1, 8) ?: return null)
            "download.template" -> settings.copy(fileNameTemplate = value.trim())
            "search.sort" -> {
                val sort = SearchSortType.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(searchSortType = sort)
            }
            "search.ai" -> {
                val ai = AiFilterMode.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(aiFilter = ai)
            }
            "search.r18" -> {
                val r18 = R18FilterMode.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(r18Filter = r18)
            }
            "search.size" -> {
                val size = SearchSizeFilter.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(searchSizeFilter = size)
            }
            "ui.theme" -> {
                val norm = value.trim().lowercase()
                if (norm !in setOf("auto", "light", "dark")) return null
                settings.copy(appTheme = norm)
            }
            "ui.seedcolor" -> {
                val cleaned = value.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
                val parsed = cleaned.toLongOrNull(16) ?: value.trim().toLongOrNull() ?: return null
                settings.copy(seedColorArgb = parsed)
            }
            "ui.blacktheme" -> settings.copy(blackTheme = value.toBooleanStrictOrNull() ?: return null)
            "ui.sidebar" -> settings.copy(useSidebarNavigation = value.toBooleanStrictOrNull() ?: return null)
            "ui.language" -> {
                val lang = value.trim().lowercase()
                if (lang !in setOf("zh", "en", "ja")) return null
                settings.copy(appLanguage = lang)
            }
            else -> null
        }
    }
}
