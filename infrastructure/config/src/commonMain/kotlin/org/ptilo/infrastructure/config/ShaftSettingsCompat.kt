package org.ptilo.infrastructure.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ProxyType
import kotlinx.serialization.builtins.ListSerializer
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.ThemePreset
import org.ptilo.core.domain.ShapeRandomTrigger
import org.ptilo.core.domain.ThemePaletteStyle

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
            themePaletteStyle = desktopObj["themePaletteStyle"]?.jsonPrimitive?.content
                ?.let { name -> ThemePaletteStyle.entries.find { it.name == name } } ?: ThemePaletteStyle.TONAL_SPOT,
            themeContrastLevel = (desktopObj["themeContrastLevel"]?.jsonPrimitive?.floatOrNull ?: 0.0f).coerceIn(-1.0f, 1.0f),
            useSidebarNavigation = desktopObj["useSidebarNavigation"]?.jsonPrimitive?.booleanOrNull ?: false,
            appLanguage = desktopObj["appLanguage"]?.jsonPrimitive?.content ?: "zh",
            shapeRandomTrigger = desktopObj["shapeRandomTrigger"]?.jsonPrimitive?.content
                ?.let { name -> ShapeRandomTrigger.entries.find { it.name == name } } ?: ShapeRandomTrigger.ON_LAUNCH,
            shapeRandomIntervalSeconds = (desktopObj["shapeRandomIntervalSeconds"]?.jsonPrimitive?.intOrNull ?: 30).coerceIn(10, 300),
            shapeMorphEnabled = desktopObj["shapeMorphEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeFixedHeroPreset = desktopObj["shapeFixedHeroPreset"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "COOKIE_12_SIDED",
            shapeApplyAvatars = desktopObj["shapeApplyAvatars"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyHero = desktopObj["shapeApplyHero"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyEmptyStates = desktopObj["shapeApplyEmptyStates"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyBadges = desktopObj["shapeApplyBadges"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyMediaAccents = desktopObj["shapeApplyMediaAccents"]?.jsonPrimitive?.booleanOrNull ?: true,
            dockStyle = desktopObj["dockStyle"]?.jsonPrimitive?.content
                ?.let { name -> DockStyle.entries.find { it.name == name } }
                ?: if (desktopObj["useSidebarNavigation"]?.jsonPrimitive?.booleanOrNull == true) DockStyle.SIDE_RAIL else DockStyle.FLOATING_BOTTOM,
            dockLabelMode = desktopObj["dockLabelMode"]?.jsonPrimitive?.content
                ?.let { name -> DockLabelMode.entries.find { it.name == name } } ?: DockLabelMode.SELECTED_ONLY,
            dockVibrant = desktopObj["dockVibrant"]?.jsonPrimitive?.booleanOrNull ?: true,
            dockTabOrder = (desktopObj["dockTabOrder"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                ?.takeIf { it.isNotEmpty() } ?: listOf("DISCOVER", "RANKING", "FOLLOWING", "ME", "SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS"),
            dockHiddenTabs = (desktopObj["dockHiddenTabs"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                ?: listOf("SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS"),
            searchAsTab = desktopObj["searchAsTab"]?.jsonPrimitive?.booleanOrNull ?: false,
            downloadsAsTab = desktopObj["downloadsAsTab"]?.jsonPrimitive?.booleanOrNull ?: false,
            settingsAsTab = desktopObj["settingsAsTab"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowLogo = desktopObj["topBarShowLogo"]?.jsonPrimitive?.booleanOrNull ?: true,
            topBarShowSearch = desktopObj["topBarShowSearch"]?.jsonPrimitive?.booleanOrNull ?: true,
            topBarShowDownloads = desktopObj["topBarShowDownloads"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowSettings = desktopObj["topBarShowSettings"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowAccount = desktopObj["topBarShowAccount"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowHostBadge = desktopObj["topBarShowHostBadge"]?.jsonPrimitive?.booleanOrNull ?: false,
            tabOrders = (desktopObj["tabOrders"] as? JsonObject)?.mapNotNull { (k, v) ->
                val list = (v as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                if (k.isNotBlank() && !list.isNullOrEmpty()) k to list else null
            }?.toMap() ?: emptyMap(),
            detailPresentationStyle = desktopObj["detailPresentationStyle"]?.jsonPrimitive?.content
                ?.let { name -> DetailPresentationStyle.entries.find { it.name == name } } ?: DetailPresentationStyle.SIDE_PANEL,
            detailSidebarSide = desktopObj["detailSidebarSide"]?.jsonPrimitive?.content
                ?.let { name -> DetailSidebarSide.entries.find { it.name == name } } ?: DetailSidebarSide.RIGHT,
            cardAspectMode = desktopObj["cardAspectMode"]?.jsonPrimitive?.content
                ?.let { name -> CardAspectMode.entries.find { it.name == name } } ?: CardAspectMode.MASONRY,
            cardInfoStyle = desktopObj["cardInfoStyle"]?.jsonPrimitive?.content
                ?.let { name -> CardInfoStyle.entries.find { it.name == name } } ?: CardInfoStyle.BELOW,
            cardMinWidthDp = (desktopObj["cardMinWidthDp"]?.jsonPrimitive?.intOrNull ?: 210).coerceIn(140, 340),
            cardCornerRadiusDp = (desktopObj["cardCornerRadiusDp"]?.jsonPrimitive?.intOrNull ?: 18).coerceIn(8, 28),
            cardShowTitle = desktopObj["cardShowTitle"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowAuthor = desktopObj["cardShowAuthor"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowBookmarks = desktopObj["cardShowBookmarks"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowBadges = desktopObj["cardShowBadges"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowQuickDownload = desktopObj["cardShowQuickDownload"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardGridSpacingDp = (desktopObj["cardGridSpacingDp"]?.jsonPrimitive?.intOrNull ?: 12).coerceIn(4, 24),
            cardBorderWidthDp = (desktopObj["cardBorderWidthDp"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 4),
            cardElevationDp = (desktopObj["cardElevationDp"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(0, 8),
            cardOverlayOpacity = (desktopObj["cardOverlayOpacity"]?.jsonPrimitive?.floatOrNull ?: 0.62f).coerceIn(0.2f, 0.95f),
            cardTitleMaxLines = (desktopObj["cardTitleMaxLines"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 2),
            activeThemePresetId = desktopObj["activeThemePresetId"]?.jsonPrimitive?.content ?: "preset_lavender",
            themePresets = desktopObj["themePresets"]?.let { el ->
                runCatching { json.decodeFromJsonElement(ListSerializer(ThemePreset.serializer()), el) }.getOrNull()
            } ?: emptyList(),
            syncProvider = desktopObj["syncProvider"]?.jsonPrimitive?.content
                ?.let { name -> SyncProviderType.entries.find { it.name == name } } ?: SyncProviderType.NONE,
            syncAutoEnabled = desktopObj["syncAutoEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
            syncIntervalMinutes = (desktopObj["syncIntervalMinutes"]?.jsonPrimitive?.intOrNull ?: 60).coerceIn(15, 720),
            syncConflictPolicy = desktopObj["syncConflictPolicy"]?.jsonPrimitive?.content
                ?.let { name -> SyncConflictPolicy.entries.find { it.name == name } } ?: SyncConflictPolicy.MERGE_THREE_WAY,
            syncWebDavUrl = desktopObj["syncWebDavUrl"]?.jsonPrimitive?.content.orEmpty(),
            syncWebDavRemotePath = desktopObj["syncWebDavRemotePath"]?.jsonPrimitive?.content ?: "/Ptilo/ptilo-sync.json",
            syncGithubRepo = desktopObj["syncGithubRepo"]?.jsonPrimitive?.content.orEmpty(),
            syncGithubBranch = desktopObj["syncGithubBranch"]?.jsonPrimitive?.content ?: "main",
            syncGithubFilePath = desktopObj["syncGithubFilePath"]?.jsonPrimitive?.content ?: "ptilo-sync.json",
            syncIncludeDownloadsInZip = desktopObj["syncIncludeDownloadsInZip"]?.jsonPrimitive?.booleanOrNull ?: false,
            syncIncludeSettings = desktopObj["syncIncludeSettings"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeSearchPresets = desktopObj["syncIncludeSearchPresets"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeHistory = desktopObj["syncIncludeHistory"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeWatchLater = desktopObj["syncIncludeWatchLater"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeMutes = desktopObj["syncIncludeMutes"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncLastTimestamp = desktopObj["syncLastTimestamp"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            syncLastSummary = desktopObj["syncLastSummary"]?.jsonPrimitive?.content.orEmpty(),
            searchHistory = (desktopObj["searchHistory"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } } ?: emptyList(),
            pinnedSearches = (desktopObj["pinnedSearches"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } } ?: emptyList(),
            searchPresets = desktopObj["searchPresets"]?.let { el ->
                runCatching { json.decodeFromJsonElement(ListSerializer(SearchPreset.serializer()), el) }.getOrNull()
            } ?: emptyList(),
            predictiveBackEnabled = desktopObj["predictiveBackEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            confirmExitEnabled = desktopObj["confirmExitEnabled"]?.jsonPrimitive?.booleanOrNull ?: false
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
                    put("themePaletteStyle", settings.themePaletteStyle.name)
                    put("themeContrastLevel", settings.themeContrastLevel)
                    put("useSidebarNavigation", settings.dockStyle == DockStyle.SIDE_RAIL || settings.useSidebarNavigation)
                    put("appLanguage", settings.appLanguage)
                    put("shapeRandomTrigger", settings.shapeRandomTrigger.name)
                    put("shapeRandomIntervalSeconds", settings.shapeRandomIntervalSeconds)
                    put("shapeMorphEnabled", settings.shapeMorphEnabled)
                    put("shapeFixedHeroPreset", settings.shapeFixedHeroPreset)
                    put("shapeApplyAvatars", settings.shapeApplyAvatars)
                    put("shapeApplyHero", settings.shapeApplyHero)
                    put("shapeApplyEmptyStates", settings.shapeApplyEmptyStates)
                    put("shapeApplyBadges", settings.shapeApplyBadges)
                    put("shapeApplyMediaAccents", settings.shapeApplyMediaAccents)
                    put("dockStyle", settings.dockStyle.name)
                    put("dockLabelMode", settings.dockLabelMode.name)
                    put("dockVibrant", settings.dockVibrant)
                    put("dockTabOrder", buildJsonArray { settings.dockTabOrder.forEach { add(JsonPrimitive(it)) } })
                    put("dockHiddenTabs", buildJsonArray { settings.dockHiddenTabs.forEach { add(JsonPrimitive(it)) } })
                    put("searchAsTab", settings.searchAsTab)
                    put("downloadsAsTab", settings.downloadsAsTab)
                    put("settingsAsTab", settings.settingsAsTab)
                    put("topBarShowLogo", settings.topBarShowLogo)
                    put("topBarShowSearch", settings.topBarShowSearch)
                    put("topBarShowDownloads", settings.topBarShowDownloads)
                    put("topBarShowSettings", settings.topBarShowSettings)
                    put("topBarShowAccount", settings.topBarShowAccount)
                    put("topBarShowHostBadge", settings.topBarShowHostBadge)
                    put("tabOrders", buildJsonObject {
                        settings.tabOrders.forEach { (group, order) ->
                            put(group, buildJsonArray { order.forEach { add(JsonPrimitive(it)) } })
                        }
                    })
                    put("detailPresentationStyle", settings.detailPresentationStyle.name)
                    put("detailSidebarSide", settings.detailSidebarSide.name)
                    put("cardAspectMode", settings.cardAspectMode.name)
                    put("cardInfoStyle", settings.cardInfoStyle.name)
                    put("cardMinWidthDp", settings.cardMinWidthDp)
                    put("cardCornerRadiusDp", settings.cardCornerRadiusDp)
                    put("cardShowTitle", settings.cardShowTitle)
                    put("cardShowAuthor", settings.cardShowAuthor)
                    put("cardShowBookmarks", settings.cardShowBookmarks)
                    put("cardShowBadges", settings.cardShowBadges)
                    put("cardShowQuickDownload", settings.cardShowQuickDownload)
                    put("cardGridSpacingDp", settings.cardGridSpacingDp)
                    put("cardBorderWidthDp", settings.cardBorderWidthDp)
                    put("cardElevationDp", settings.cardElevationDp)
                    put("cardOverlayOpacity", settings.cardOverlayOpacity)
                    put("cardTitleMaxLines", settings.cardTitleMaxLines)
                    put("activeThemePresetId", settings.activeThemePresetId)
                    put("themePresets", json.encodeToJsonElement(ListSerializer(ThemePreset.serializer()), settings.themePresets.take(24)))
                    put("syncProvider", settings.syncProvider.name)
                    put("syncAutoEnabled", settings.syncAutoEnabled)
                    put("syncIntervalMinutes", settings.syncIntervalMinutes)
                    put("syncConflictPolicy", settings.syncConflictPolicy.name)
                    put("syncWebDavUrl", settings.syncWebDavUrl)
                    put("syncWebDavRemotePath", settings.syncWebDavRemotePath)
                    put("syncGithubRepo", settings.syncGithubRepo)
                    put("syncGithubBranch", settings.syncGithubBranch)
                    put("syncGithubFilePath", settings.syncGithubFilePath)
                    put("syncIncludeDownloadsInZip", settings.syncIncludeDownloadsInZip)
                    put("syncIncludeSettings", settings.syncIncludeSettings)
                    put("syncIncludeSearchPresets", settings.syncIncludeSearchPresets)
                    put("syncIncludeHistory", settings.syncIncludeHistory)
                    put("syncIncludeWatchLater", settings.syncIncludeWatchLater)
                    put("syncIncludeMutes", settings.syncIncludeMutes)
                    put("syncLastTimestamp", settings.syncLastTimestamp.toString())
                    put("syncLastSummary", settings.syncLastSummary)
                    put("searchHistory", buildJsonArray { settings.searchHistory.take(24).forEach { add(JsonPrimitive(it)) } })
                    put("pinnedSearches", buildJsonArray { settings.pinnedSearches.take(16).forEach { add(JsonPrimitive(it)) } })
                    put("searchPresets", json.encodeToJsonElement(ListSerializer(SearchPreset.serializer()), settings.searchPresets.take(30)))
                    put("predictiveBackEnabled", settings.predictiveBackEnabled)
                    put("confirmExitEnabled", settings.confirmExitEnabled)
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
            "ui.palettestyle" -> settings.themePaletteStyle.name
            "ui.contrast" -> settings.themeContrastLevel.toString()
            "ui.shapetrigger" -> settings.shapeRandomTrigger.name
            "ui.shapeinterval" -> settings.shapeRandomIntervalSeconds.toString()
            "ui.shapemorph" -> settings.shapeMorphEnabled.toString()
            "ui.shapehero" -> settings.shapeFixedHeroPreset
            "ui.sidebar" -> settings.useSidebarNavigation.toString()
            "ui.language" -> settings.appLanguage
            "ui.predictiveback" -> settings.predictiveBackEnabled.toString()
            "ui.confirmexit" -> settings.confirmExitEnabled.toString()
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
            "ui.palettestyle" -> {
                val style = ThemePaletteStyle.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(themePaletteStyle = style)
            }
            "ui.contrast" -> settings.copy(themeContrastLevel = value.toFloatOrNull()?.coerceIn(-1.0f, 1.0f) ?: return null)
            "ui.shapetrigger" -> {
                val trigger = ShapeRandomTrigger.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(shapeRandomTrigger = trigger)
            }
            "ui.shapeinterval" -> settings.copy(shapeRandomIntervalSeconds = value.toIntOrNull()?.coerceIn(10, 300) ?: return null)
            "ui.shapemorph" -> settings.copy(shapeMorphEnabled = value.toBooleanStrictOrNull() ?: return null)
            "ui.shapehero" -> settings.copy(shapeFixedHeroPreset = value.trim().uppercase())
            "ui.sidebar" -> settings.copy(useSidebarNavigation = value.toBooleanStrictOrNull() ?: return null)
            "ui.language" -> {
                val lang = value.trim().lowercase()
                if (lang !in setOf("zh", "en", "ja")) return null
                settings.copy(appLanguage = lang)
            }
            "ui.predictiveback" -> settings.copy(predictiveBackEnabled = value.toBooleanStrictOrNull() ?: return null)
            "ui.confirmexit" -> settings.copy(confirmExitEnabled = value.toBooleanStrictOrNull() ?: return null)
            else -> null
        }
    }
}
