package org.ptilo.infrastructure.config

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PinnedAuthor
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.ShaftNativeSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShapeRandomTrigger
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.SyncProviderType
import org.ptilo.core.domain.ThemePaletteStyle
import org.ptilo.core.domain.ThemePreset
import org.ptilo.core.domain.TranslateEngineType
import org.ptilo.core.domain.download.OverwritePolicy

data class SettingsImportResult(
    val settings: PtiloSettings,
    val preservedUnknownFields: Int,
    val strippedSensitiveKeys: Int,
    val account: AccountSession? = null
)

/**
 * Clean-room Shaft Settings JSON 兼容与点路径读写工具：
 * - 根 JSON 100% 对齐上游 `ceui.lisa.utils.Settings` 全部字段名与语义（`autoFuckChina`, `imageReadTimeoutSeconds`, `maxConcurrentDownloads`, `aiBlockStrength`, ...）
 * - Ptilo 专属拓展设置全部隔离在 `"ptiloExtensions"` 拓展字段中（兼容读取历史 `"ptiloDesktop"`），确保与原项目字段零重叠
 * - 导入/导出自动剔除凭据字段（token, cookie, password, secret 等）；
 *   仅显式开启账号备份时，通过独立 `ptiloAccount` 段携带并恢复当前账号凭据
 * - 支持 CLI 点路径查询/修改（如 `network.imageHostMode`）
 */
object ShaftSettingsCompat {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val sensitiveKeyFragments = listOf(
        "token", "cookie", "phpsessid", "secret", "password", "hmac", "keystore", "authorization"
    )

    private val shaftRootKeys = setOf(
        "autoFuckChina", "directConnect", "useSecureDns", "imageHostMode",
        "customImageHost", "appApiProxy", "githubProxy", "imageReadTimeout",
        "imageReadTimeoutSeconds", "imageLoadRetryOnStall",
        "mainViewR18", "privateStar", "privateFollow", "deleteStarIllust",
        "filterRankBookmarked", "searchFilterBookmarked", "filterRecmdBookmarked",
        "deleteAIIllust", "aiBlockStrength", "aiBlockExemptAuthorIds",
        "aiBlockExemptDisabledIds", "aiBlockExemptFollowedAuthors",
        "aiTagUserTags", "aiTagDisabledTags",
        "showLargeThumbnailImage", "showOriginalPreviewImage", "showPixivDialog",
        "showLikeButton", "likeHapticEnable", "scrollEdgeHapticEnable",
        "showIllustCardBookmarkButton", "showNovelCardTags",
        "showNovelCardTagTranslations", "collapseNovelCardTags",
        "directDownloadAllImage", "writeTagsToImageExif", "silentDownload",
        "saveViewHistory", "cloudHistorySync", "cloudHistoryConsentShown",
        "cloudHistoryBackfillDoneUid", "r18DivideSave", "AIDivideSave",
        "hideStarButtonAtMyCollection", "starWithTagSelectAll", "hasP0",
        "useArtworkV3", "novelListDirectToReader", "detailPanelCollapsedByDefault",
        "novelFilterMinTextLength", "novelFilterMaxTextLength", "novelFilterMaxTagNameLength",
        "illustPath", "novelPath", "gifResultPath", "gifZipPath", "gifUnzipPath",
        "webDownloadPath", "novelHolderColor", "novelHolderTextColor", "novelHolderTextSize",
        "bottomBarOrder", "reverseDialogNeverShowAgain", "appLanguage",
        "fileNameJson", "rootPathUri", "downloadWay", "filterComment",
        "transformerType", "showRelatedWhenStar", "illustLongPressDownload",
        "saveForSeparateAuthorStatus", "autoPostLikeWhenDownload",
        "autoFollowAfterStar", "autoDownloadAfterStar",
        "autoSnapshotOnBookmark", "autoSnapshotOnIllustManga",
        "autoSnapshotPreferCachedOriginal", "autoSnapshotMaxMb",
        "imageCacheMaxMb", "originalImageCacheMaxMb",
        "r18FilterDefaultEnable", "toastDownloadResult", "mutedDownloadToasts",
        "downloadToastsMigrated", "autoExportIllustCaption", "autoExportCaptionMinLength",
        "searchDefaultSortType", "searchExitConfirm", "feedBackToTopFab",
        "searchRememberedAiMode", "searchRememberedBookmarkFilter",
        "searchRememberedR18Mode", "searchRememberedPotentialViolation",
        "navigationInitPosition", "downloadLimitType", "maxConcurrentDownloads",
        "widgetRefreshIntervalMinutes", "tabletLayout", "tabletDetailSwapSides",
        "bottomBarHideOnScroll", "topBarHideOnScroll", "useAccountAvatarAsDrawerIcon",
        "widgetHideBookmarkButton", "widgetHideRefreshButton",
        "aria2Enabled", "aria2RpcUrl", "aria2RpcSecret", "aria2RemoteDir",
        "aiTranslateEnabled", "aiTranslateBaseUrl", "aiTranslateApiKey",
        "aiTranslateModel", "aiTranslatePrompt", "aiTranslateThinkingMode",
        "aiTranslateStreaming", "aiTranslateReadTimeoutSeconds", "cloudTranslateEnabled",
        "doneListLayoutMode", "illustDetailKeepScreenOn", "keepStatusBarWhenViewImage",
        "immersiveWhenViewImage", "filterInvalidBookmarks", "bookmarkMirrorEnabled",
        "synonymDictEnabled", "autoPlayUgoira", "ugoiraPlayButtonPosition",
        "viewerViewportLinkMode", "ugoiraSaveFormat", "autoRefreshHomeFeed",
        "recommendHotTagsFirst", "doubleTapZoomMode", "customZoomAddScale",
        "longPressBehavior", "viewerDismissDistance", "viewerDismissVelocity",
        "viewerDismissScaleShrink", "viewerDismissOnlyAtMinScale",
        "artworkV3FabDownloadOnLeft", "artworkV3ShowComments",
        "artworkV3ShowCommentJumpFab", "artworkV3AutoExpandMultiPage", "artworkV3FabPosition",
        "defaultUpscaleModel", "defaultRembgModel", "defaultNovelExportFormat",
        "defaultNovelExportEpubOnImages", "defaultImageResolution", "showChatRoomPushBanner",
        "lineCount", "useStaggeredLayout", "illustListLayout", "themeIndex",
        "customThemeColor", "tagTranslationColorIndex", "tagTranslationColorCustomHex",
        "relatedIllustNoLimit", "trendsForPrivate", "viewHistoryAnimate",
        "settingsAnimate", "moonAppliedVersions",
        "ptiloExtensions", "ptiloDesktop", "ptiloAccount"
    )

    private fun JsonElement?.stringList(): List<String> =
        (this as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } } ?: emptyList()

    private fun JsonElement?.longList(): List<Long> =
        (this as? JsonArray)?.mapNotNull { it.jsonPrimitive.longOrNull } ?: emptyList()

    private fun JsonElement?.dockProfileOrNull(): DockProfile? = (this as? JsonObject)?.let { profile ->
        runCatching { json.decodeFromJsonElement(DockProfile.serializer(), profile) }.getOrNull()
    }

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

        val unknownCount = sanitized.keys.count { it !in shaftRootKeys }

        // 可选账号备份段：仅在明确导出账号时存在，凭据随该段落盘
        val account = (sanitized["ptiloAccount"] as? JsonObject)?.let { acc ->
            val refresh = acc["refreshToken"]?.jsonPrimitive?.content.orEmpty()
            val access = acc["accessToken"]?.jsonPrimitive?.content.orEmpty()
            val uid = acc["userId"]?.jsonPrimitive?.longOrNull ?: 0L
            if (uid <= 0L || (refresh.isBlank() && access.isBlank())) {
                null
            } else {
                AccountSession(
                    userId = uid,
                    userName = acc["userName"]?.jsonPrimitive?.content.orEmpty(),
                    userAccount = acc["userAccount"]?.jsonPrimitive?.content.orEmpty(),
                    avatarUrl = acc["avatarUrl"]?.jsonPrimitive?.content.orEmpty(),
                    accessToken = access,
                    refreshToken = refresh,
                    expiresAt = acc["expiresAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                    isPremium = acc["isPremium"]?.jsonPrimitive?.booleanOrNull ?: false
                )
            }
        }

        // 优先读取新命名空间 `ptiloExtensions`，并兼容历史 `ptiloDesktop`
        val extObj = (sanitized["ptiloExtensions"] as? JsonObject)
            ?: (sanitized["ptiloDesktop"] as? JsonObject)
            ?: JsonObject(emptyMap())

        val direct = sanitized["autoFuckChina"]?.jsonPrimitive?.booleanOrNull
            ?: sanitized["directConnect"]?.jsonPrimitive?.booleanOrNull
            ?: false
        val readTimeoutSec = sanitized["imageReadTimeoutSeconds"]?.jsonPrimitive?.intOrNull ?: 0
        val legacyReadTimeout = sanitized["imageReadTimeout"]?.jsonPrimitive?.intOrNull
            ?: if (readTimeoutSec > 0) readTimeoutSec else 15
        val maxConcurrent = (sanitized["maxConcurrentDownloads"]?.jsonPrimitive?.intOrNull
            ?: extObj["downloadConcurrentTasks"]?.jsonPrimitive?.intOrNull
            ?: sanitized["downloadConcurrentTasks"]?.jsonPrimitive?.intOrNull
            ?: 3).coerceIn(1, 5)
        val aiTags = sanitized["aiTagUserTags"].stringList()
            .ifEmpty { extObj["aiTagCustomTags"].stringList() }
        val aiDisabled = sanitized["aiTagDisabledTags"].stringList()
            .ifEmpty { extObj["aiTagDisabledTags"].stringList() }

        val ptiloLang = extObj["languageCode"]?.jsonPrimitive?.content
            ?: extObj["appLanguage"]?.jsonPrimitive?.content
            ?: "zh"
        val desktopDownloadDir = extObj["desktopDownloadDir"]?.jsonPrimitive?.content.orEmpty()
        val desktopProxyType = extObj["desktopProxyType"]?.jsonPrimitive?.content
            ?.let { name -> ProxyType.entries.find { it.name == name } }
            ?: ProxyType.SYSTEM
        val desktopProxyHost = extObj["desktopProxyHost"]?.jsonPrimitive?.content ?: "127.0.0.1"
        val desktopProxyPort = extObj["desktopProxyPort"]?.jsonPrimitive?.intOrNull ?: 7890
        val allowInsecureNoSni = extObj["allowInsecureNoSniImageTls"]?.jsonPrimitive?.booleanOrNull ?: false

        val settings = PtiloSettings(
            // Shaft 原生根字段
            directConnect = direct,
            useSecureDns = sanitized["useSecureDns"]?.jsonPrimitive?.booleanOrNull ?: true,
            imageHostMode = sanitized["imageHostMode"]?.jsonPrimitive?.intOrNull
                ?.let { ImageHostMode.fromOrdinal(it) } ?: ImageHostMode.PIXIV,
            customImageHost = sanitized["customImageHost"]?.jsonPrimitive?.content.orEmpty(),
            appApiProxy = sanitized["appApiProxy"]?.jsonPrimitive?.content.orEmpty(),
            githubProxy = sanitized["githubProxy"]?.jsonPrimitive?.content.orEmpty(),
            imageReadTimeout = legacyReadTimeout,
            imageReadTimeoutSeconds = readTimeoutSec,
            imageLoadRetryOnStall = sanitized["imageLoadRetryOnStall"]?.jsonPrimitive?.booleanOrNull ?: false,

            mainViewR18 = sanitized["mainViewR18"]?.jsonPrimitive?.booleanOrNull ?: false,
            privateStar = sanitized["privateStar"]?.jsonPrimitive?.booleanOrNull ?: false,
            privateFollow = sanitized["privateFollow"]?.jsonPrimitive?.booleanOrNull ?: false,
            deleteStarIllust = sanitized["deleteStarIllust"]?.jsonPrimitive?.booleanOrNull ?: false,
            filterRankBookmarked = sanitized["filterRankBookmarked"]?.jsonPrimitive?.booleanOrNull ?: true,
            searchFilterBookmarked = sanitized["searchFilterBookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
            filterRecmdBookmarked = sanitized["filterRecmdBookmarked"]?.jsonPrimitive?.booleanOrNull ?: false,
            deleteAIIllust = sanitized["deleteAIIllust"]?.jsonPrimitive?.booleanOrNull ?: false,
            aiBlockStrength = sanitized["aiBlockStrength"]?.jsonPrimitive?.intOrNull ?: 0,
            aiBlockExemptAuthorIds = sanitized["aiBlockExemptAuthorIds"].longList(),
            aiBlockExemptDisabledIds = sanitized["aiBlockExemptDisabledIds"].longList(),
            aiBlockExemptFollowedAuthors = sanitized["aiBlockExemptFollowedAuthors"]?.jsonPrimitive?.booleanOrNull ?: true,
            aiTagUserTags = aiTags,
            aiTagDisabledTags = aiDisabled,
            showLargeThumbnailImage = sanitized["showLargeThumbnailImage"]?.jsonPrimitive?.booleanOrNull ?: false,
            showOriginalPreviewImage = sanitized["showOriginalPreviewImage"]?.jsonPrimitive?.booleanOrNull ?: false,
            showPixivDialog = sanitized["showPixivDialog"]?.jsonPrimitive?.booleanOrNull ?: true,
            showLikeButton = sanitized["showLikeButton"]?.jsonPrimitive?.booleanOrNull ?: true,
            likeHapticEnable = sanitized["likeHapticEnable"]?.jsonPrimitive?.booleanOrNull ?: true,
            scrollEdgeHapticEnable = sanitized["scrollEdgeHapticEnable"]?.jsonPrimitive?.booleanOrNull ?: true,
            showIllustCardBookmarkButton = sanitized["showIllustCardBookmarkButton"]?.jsonPrimitive?.booleanOrNull ?: true,
            showNovelCardTags = sanitized["showNovelCardTags"]?.jsonPrimitive?.booleanOrNull ?: true,
            showNovelCardTagTranslations = sanitized["showNovelCardTagTranslations"]?.jsonPrimitive?.booleanOrNull ?: false,
            collapseNovelCardTags = sanitized["collapseNovelCardTags"]?.jsonPrimitive?.booleanOrNull ?: true,
            directDownloadAllImage = sanitized["directDownloadAllImage"]?.jsonPrimitive?.booleanOrNull ?: true,
            writeTagsToImageExif = sanitized["writeTagsToImageExif"]?.jsonPrimitive?.booleanOrNull ?: false,
            silentDownload = sanitized["silentDownload"]?.jsonPrimitive?.booleanOrNull ?: false,
            saveViewHistory = sanitized["saveViewHistory"]?.jsonPrimitive?.booleanOrNull ?: true,
            cloudHistorySync = sanitized["cloudHistorySync"]?.jsonPrimitive?.booleanOrNull ?: true,
            cloudHistoryConsentShown = sanitized["cloudHistoryConsentShown"]?.jsonPrimitive?.booleanOrNull ?: false,
            cloudHistoryBackfillDoneUid = sanitized["cloudHistoryBackfillDoneUid"]?.jsonPrimitive?.longOrNull ?: 0L,
            r18DivideSave = sanitized["r18DivideSave"]?.jsonPrimitive?.booleanOrNull ?: false,
            AIDivideSave = sanitized["AIDivideSave"]?.jsonPrimitive?.booleanOrNull ?: false,
            hideStarButtonAtMyCollection = sanitized["hideStarButtonAtMyCollection"]?.jsonPrimitive?.booleanOrNull ?: false,
            starWithTagSelectAll = sanitized["starWithTagSelectAll"]?.jsonPrimitive?.booleanOrNull ?: false,
            hasP0 = sanitized["hasP0"]?.jsonPrimitive?.booleanOrNull ?: false,
            useArtworkV3 = sanitized["useArtworkV3"]?.jsonPrimitive?.booleanOrNull ?: false,
            novelListDirectToReader = sanitized["novelListDirectToReader"]?.jsonPrimitive?.booleanOrNull ?: false,
            detailPanelCollapsedByDefault = sanitized["detailPanelCollapsedByDefault"]?.jsonPrimitive?.booleanOrNull ?: false,
            novelFilterMinTextLength = sanitized["novelFilterMinTextLength"]?.jsonPrimitive?.intOrNull ?: 0,
            novelFilterMaxTextLength = sanitized["novelFilterMaxTextLength"]?.jsonPrimitive?.intOrNull ?: 0,
            novelFilterMaxTagNameLength = sanitized["novelFilterMaxTagNameLength"]?.jsonPrimitive?.intOrNull ?: 0,
            illustPath = sanitized["illustPath"]?.jsonPrimitive?.content.orEmpty(),
            novelPath = sanitized["novelPath"]?.jsonPrimitive?.content.orEmpty(),
            gifResultPath = sanitized["gifResultPath"]?.jsonPrimitive?.content.orEmpty(),
            gifZipPath = sanitized["gifZipPath"]?.jsonPrimitive?.content.orEmpty(),
            ugoiraSaveFormat = sanitized["ugoiraSaveFormat"]?.jsonPrimitive?.intOrNull ?: 1,
            gifUnzipPath = sanitized["gifUnzipPath"]?.jsonPrimitive?.content.orEmpty(),
            webDownloadPath = sanitized["webDownloadPath"]?.jsonPrimitive?.content.orEmpty(),
            novelHolderColor = sanitized["novelHolderColor"]?.jsonPrimitive?.intOrNull ?: 0,
            novelHolderTextColor = sanitized["novelHolderTextColor"]?.jsonPrimitive?.intOrNull ?: 0,
            novelHolderTextSize = sanitized["novelHolderTextSize"]?.jsonPrimitive?.intOrNull ?: 16,
            bottomBarOrder = sanitized["bottomBarOrder"]?.jsonPrimitive?.intOrNull ?: 0,
            reverseDialogNeverShowAgain = sanitized["reverseDialogNeverShowAgain"]?.jsonPrimitive?.booleanOrNull ?: false,
            legacyShaftAppLanguage = sanitized["appLanguage"]?.jsonPrimitive?.content.orEmpty(),
            fileNameJson = sanitized["fileNameJson"]?.jsonPrimitive?.content.orEmpty(),
            rootPathUri = sanitized["rootPathUri"]?.jsonPrimitive?.content.orEmpty(),
            downloadWay = sanitized["downloadWay"]?.jsonPrimitive?.intOrNull ?: 0,
            filterComment = sanitized["filterComment"]?.jsonPrimitive?.booleanOrNull ?: false,
            transformerType = sanitized["transformerType"]?.jsonPrimitive?.intOrNull ?: 5,
            showRelatedWhenStar = sanitized["showRelatedWhenStar"]?.jsonPrimitive?.booleanOrNull ?: true,
            illustLongPressDownload = sanitized["illustLongPressDownload"]?.jsonPrimitive?.booleanOrNull ?: false,
            saveForSeparateAuthorStatus = sanitized["saveForSeparateAuthorStatus"]?.jsonPrimitive?.intOrNull ?: 0,
            autoPostLikeWhenDownload = sanitized["autoPostLikeWhenDownload"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoFollowAfterStar = sanitized["autoFollowAfterStar"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoDownloadAfterStar = sanitized["autoDownloadAfterStar"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoSnapshotOnBookmark = sanitized["autoSnapshotOnBookmark"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoSnapshotOnIllustManga = sanitized["autoSnapshotOnIllustManga"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoSnapshotPreferCachedOriginal = sanitized["autoSnapshotPreferCachedOriginal"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoSnapshotMaxMb = sanitized["autoSnapshotMaxMb"]?.jsonPrimitive?.intOrNull ?: 200,
            imageCacheMaxMb = sanitized["imageCacheMaxMb"]?.jsonPrimitive?.intOrNull ?: 250,
            originalImageCacheMaxMb = sanitized["originalImageCacheMaxMb"]?.jsonPrimitive?.intOrNull ?: 1024,
            r18FilterDefaultEnable = sanitized["r18FilterDefaultEnable"]?.jsonPrimitive?.booleanOrNull ?: false,
            toastDownloadResult = sanitized["toastDownloadResult"]?.jsonPrimitive?.booleanOrNull ?: true,
            mutedDownloadToasts = sanitized["mutedDownloadToasts"].stringList(),
            downloadToastsMigrated = sanitized["downloadToastsMigrated"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoExportIllustCaption = sanitized["autoExportIllustCaption"]?.jsonPrimitive?.booleanOrNull ?: false,
            autoExportCaptionMinLength = sanitized["autoExportCaptionMinLength"]?.jsonPrimitive?.intOrNull ?: 1,
            searchDefaultSortType = sanitized["searchDefaultSortType"]?.jsonPrimitive?.content.orEmpty(),
            searchExitConfirm = sanitized["searchExitConfirm"]?.jsonPrimitive?.booleanOrNull ?: false,
            feedBackToTopFab = sanitized["feedBackToTopFab"]?.jsonPrimitive?.booleanOrNull ?: false,
            searchRememberedAiMode = sanitized["searchRememberedAiMode"]?.jsonPrimitive?.content,
            searchRememberedBookmarkFilter = sanitized["searchRememberedBookmarkFilter"]?.jsonPrimitive?.content,
            searchRememberedR18Mode = sanitized["searchRememberedR18Mode"]?.jsonPrimitive?.content,
            searchRememberedPotentialViolation = sanitized["searchRememberedPotentialViolation"]?.jsonPrimitive?.content,
            navigationInitPosition = sanitized["navigationInitPosition"]?.jsonPrimitive?.content ?: "TUIJIAN",
            downloadLimitType = sanitized["downloadLimitType"]?.jsonPrimitive?.intOrNull ?: 0,
            maxConcurrentDownloads = maxConcurrent,
            widgetRefreshIntervalMinutes = sanitized["widgetRefreshIntervalMinutes"]?.jsonPrimitive?.intOrNull ?: 30,
            tabletLayout = sanitized["tabletLayout"]?.jsonPrimitive?.booleanOrNull ?: false,
            tabletDetailSwapSides = sanitized["tabletDetailSwapSides"]?.jsonPrimitive?.booleanOrNull ?: false,
            bottomBarHideOnScroll = sanitized["bottomBarHideOnScroll"]?.jsonPrimitive?.booleanOrNull ?: true,
            topBarHideOnScroll = sanitized["topBarHideOnScroll"]?.jsonPrimitive?.booleanOrNull ?: true,
            useAccountAvatarAsDrawerIcon = sanitized["useAccountAvatarAsDrawerIcon"]?.jsonPrimitive?.booleanOrNull ?: false,
            widgetHideBookmarkButton = sanitized["widgetHideBookmarkButton"]?.jsonPrimitive?.booleanOrNull ?: false,
            widgetHideRefreshButton = sanitized["widgetHideRefreshButton"]?.jsonPrimitive?.booleanOrNull ?: false,
            aria2Enabled = sanitized["aria2Enabled"]?.jsonPrimitive?.booleanOrNull ?: false,
            aria2RpcUrl = sanitized["aria2RpcUrl"]?.jsonPrimitive?.content.orEmpty(),
            aria2RemoteDir = sanitized["aria2RemoteDir"]?.jsonPrimitive?.content.orEmpty(),
            aiTranslateEnabled = sanitized["aiTranslateEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
            aiTranslateBaseUrl = sanitized["aiTranslateBaseUrl"]?.jsonPrimitive?.content
                ?: extObj["aiTranslateBaseUrl"]?.jsonPrimitive?.content ?: "https://api.openai.com/v1",
            aiTranslateModel = sanitized["aiTranslateModel"]?.jsonPrimitive?.content
                ?: extObj["aiTranslateModel"]?.jsonPrimitive?.content ?: "gpt-4o-mini",
            shaftNative = ShaftNativeSettings(
                aiTranslatePrompt = sanitized["aiTranslatePrompt"]?.jsonPrimitive?.content.orEmpty(),
                aiTranslateThinkingMode = sanitized["aiTranslateThinkingMode"]?.jsonPrimitive?.intOrNull ?: 0,
                aiTranslateStreaming = sanitized["aiTranslateStreaming"]?.jsonPrimitive?.booleanOrNull ?: true,
                aiTranslateReadTimeoutSeconds = sanitized["aiTranslateReadTimeoutSeconds"]?.jsonPrimitive?.intOrNull ?: 120,
                cloudTranslateEnabled = sanitized["cloudTranslateEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                doneListLayoutMode = sanitized["doneListLayoutMode"]?.jsonPrimitive?.intOrNull ?: 1,
                illustDetailKeepScreenOn = sanitized["illustDetailKeepScreenOn"]?.jsonPrimitive?.booleanOrNull ?: false,
                keepStatusBarWhenViewImage = sanitized["keepStatusBarWhenViewImage"]?.jsonPrimitive?.booleanOrNull ?: false,
                immersiveWhenViewImage = sanitized["immersiveWhenViewImage"]?.jsonPrimitive?.booleanOrNull ?: false,
                filterInvalidBookmarks = sanitized["filterInvalidBookmarks"]?.jsonPrimitive?.booleanOrNull ?: false,
                bookmarkMirrorEnabled = sanitized["bookmarkMirrorEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                synonymDictEnabled = sanitized["synonymDictEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
                autoPlayUgoira = sanitized["autoPlayUgoira"]?.jsonPrimitive?.booleanOrNull ?: true,
                ugoiraPlayButtonPosition = sanitized["ugoiraPlayButtonPosition"]?.jsonPrimitive?.intOrNull ?: 0,
                viewerViewportLinkMode = sanitized["viewerViewportLinkMode"]?.jsonPrimitive?.intOrNull ?: 0,
                ugoiraSaveFormat = sanitized["ugoiraSaveFormat"]?.jsonPrimitive?.intOrNull ?: 1,
                autoRefreshHomeFeed = sanitized["autoRefreshHomeFeed"]?.jsonPrimitive?.booleanOrNull ?: true,
                recommendHotTagsFirst = sanitized["recommendHotTagsFirst"]?.jsonPrimitive?.booleanOrNull ?: false,
                doubleTapZoomMode = sanitized["doubleTapZoomMode"]?.jsonPrimitive?.intOrNull ?: 0,
                customZoomAddScale = sanitized["customZoomAddScale"]?.jsonPrimitive?.floatOrNull ?: 1.8f,
                longPressBehavior = sanitized["longPressBehavior"]?.jsonPrimitive?.intOrNull ?: 0,
                viewerDismissDistance = sanitized["viewerDismissDistance"]?.jsonPrimitive?.floatOrNull ?: 0.18f,
                viewerDismissVelocity = sanitized["viewerDismissVelocity"]?.jsonPrimitive?.floatOrNull ?: 1200f,
                viewerDismissScaleShrink = sanitized["viewerDismissScaleShrink"]?.jsonPrimitive?.floatOrNull ?: 0.3f,
                viewerDismissOnlyAtMinScale = sanitized["viewerDismissOnlyAtMinScale"]?.jsonPrimitive?.booleanOrNull ?: false,
                artworkV3FabDownloadOnLeft = sanitized["artworkV3FabDownloadOnLeft"]?.jsonPrimitive?.booleanOrNull ?: true,
                artworkV3ShowComments = sanitized["artworkV3ShowComments"]?.jsonPrimitive?.booleanOrNull ?: true,
                artworkV3ShowCommentJumpFab = sanitized["artworkV3ShowCommentJumpFab"]?.jsonPrimitive?.booleanOrNull ?: false,
                artworkV3AutoExpandMultiPage = sanitized["artworkV3AutoExpandMultiPage"]?.jsonPrimitive?.booleanOrNull ?: false,
                artworkV3FabPosition = sanitized["artworkV3FabPosition"]?.jsonPrimitive?.intOrNull ?: 0,
                defaultUpscaleModel = sanitized["defaultUpscaleModel"]?.jsonPrimitive?.content.orEmpty(),
                defaultRembgModel = sanitized["defaultRembgModel"]?.jsonPrimitive?.content.orEmpty(),
                defaultNovelExportFormat = sanitized["defaultNovelExportFormat"]?.jsonPrimitive?.content.orEmpty(),
                defaultNovelExportEpubOnImages = sanitized["defaultNovelExportEpubOnImages"]?.jsonPrimitive?.booleanOrNull ?: false,
                defaultImageResolution = sanitized["defaultImageResolution"]?.jsonPrimitive?.content.orEmpty(),
                showChatRoomPushBanner = sanitized["showChatRoomPushBanner"]?.jsonPrimitive?.booleanOrNull ?: false,
                lineCount = sanitized["lineCount"]?.jsonPrimitive?.intOrNull ?: 2,
                useStaggeredLayout = sanitized["useStaggeredLayout"]?.jsonPrimitive?.booleanOrNull ?: true,
                illustListLayout = sanitized["illustListLayout"]?.jsonPrimitive?.intOrNull ?: 0,
                themeIndex = sanitized["themeIndex"]?.jsonPrimitive?.intOrNull ?: 0,
                customThemeColor = sanitized["customThemeColor"]?.jsonPrimitive?.content,
                tagTranslationColorIndex = sanitized["tagTranslationColorIndex"]?.jsonPrimitive?.intOrNull,
                tagTranslationColorCustomHex = sanitized["tagTranslationColorCustomHex"]?.jsonPrimitive?.content,
                relatedIllustNoLimit = sanitized["relatedIllustNoLimit"]?.jsonPrimitive?.booleanOrNull ?: true,
                trendsForPrivate = sanitized["trendsForPrivate"]?.jsonPrimitive?.booleanOrNull ?: false,
                viewHistoryAnimate = sanitized["viewHistoryAnimate"]?.jsonPrimitive?.booleanOrNull ?: true,
                settingsAnimate = sanitized["settingsAnimate"]?.jsonPrimitive?.booleanOrNull ?: true,
                moonAppliedVersions = (sanitized["moonAppliedVersions"] as? JsonObject)?.let {
                    runCatching { json.decodeFromJsonElement(MapSerializer(String.serializer(), Int.serializer()), it) }.getOrNull()
                } ?: emptyMap(),
            ),

            // Ptilo 拓展字段（读取自 `ptiloExtensions` / 兼容 `ptiloDesktop`）
            novelFontSize = extObj["novelFontSize"]?.jsonPrimitive?.intOrNull
                ?: sanitized["novelFontSize"]?.jsonPrimitive?.intOrNull ?: 18,
            novelLineSpacing = extObj["novelLineSpacing"]?.jsonPrimitive?.floatOrNull
                ?: sanitized["novelLineSpacing"]?.jsonPrimitive?.floatOrNull ?: 1.6f,
            downloadConcurrentTasks = maxConcurrent,
            fileNameTemplate = extObj["fileNameTemplate"]?.jsonPrimitive?.content
                ?: sanitized["fileNameTemplate"]?.jsonPrimitive?.content ?: "{id}_{title}_p{page}",
            downloadOverwritePolicy = downloadOverwritePolicy(extObj["downloadOverwritePolicy"]?.jsonPrimitive?.content)
                ?: OverwritePolicy.Replace,
            downloadPageIndexFrom1 = extObj["downloadPageIndexFrom1"]?.jsonPrimitive?.booleanOrNull ?: true,
            downloadPadPageNumber = extObj["downloadPadPageNumber"]?.jsonPrimitive?.booleanOrNull ?: false,
            desktopDownloadDir = desktopDownloadDir,
            desktopProxyType = desktopProxyType,
            desktopProxyHost = desktopProxyHost,
            desktopProxyPort = desktopProxyPort,
            allowInsecureNoSniImageTls = allowInsecureNoSni,
            pixivNetworkPolicy = readPixivNetworkPolicy(extObj["pixivNetworkPolicy"]),
            appTheme = extObj["appTheme"]?.jsonPrimitive?.content ?: "auto",
            seedColorArgb = extObj["seedColorArgb"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0xFF6B5CE7L,
            blackTheme = extObj["blackTheme"]?.jsonPrimitive?.booleanOrNull ?: false,
            themePaletteStyle = extObj["themePaletteStyle"]?.jsonPrimitive?.content
                ?.let { name -> ThemePaletteStyle.entries.find { it.name == name } } ?: ThemePaletteStyle.TONAL_SPOT,
            themeContrastLevel = (extObj["themeContrastLevel"]?.jsonPrimitive?.floatOrNull ?: 0.0f).coerceIn(-1.0f, 1.0f),
            useSidebarNavigation = extObj["useSidebarNavigation"]?.jsonPrimitive?.booleanOrNull ?: false,
            appLanguage = ptiloLang,
            shapeRandomTrigger = extObj["shapeRandomTrigger"]?.jsonPrimitive?.content
                ?.let { name -> ShapeRandomTrigger.entries.find { it.name == name } } ?: ShapeRandomTrigger.ON_LAUNCH,
            shapeRandomIntervalSeconds = (extObj["shapeRandomIntervalSeconds"]?.jsonPrimitive?.intOrNull ?: 30).coerceIn(10, 300),
            shapeMorphEnabled = extObj["shapeMorphEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeFixedHeroPreset = extObj["shapeFixedHeroPreset"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "COOKIE_12_SIDED",
            shapeApplyAvatars = extObj["shapeApplyAvatars"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyHero = extObj["shapeApplyHero"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyEmptyStates = extObj["shapeApplyEmptyStates"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyBadges = extObj["shapeApplyBadges"]?.jsonPrimitive?.booleanOrNull ?: true,
            shapeApplyMediaAccents = extObj["shapeApplyMediaAccents"]?.jsonPrimitive?.booleanOrNull ?: true,
            mobileDockProfile = extObj["mobileDockProfile"].dockProfileOrNull(),
            desktopDockProfile = extObj["desktopDockProfile"].dockProfileOrNull(),
            workspaceBubblesInBottomDockMobile = extObj["workspaceBubblesInBottomDockMobile"]?.jsonPrimitive?.booleanOrNull ?: true,
            workspaceBubblesInBottomDockDesktop = extObj["workspaceBubblesInBottomDockDesktop"]?.jsonPrimitive?.booleanOrNull ?: false,
            dockStyle = extObj["dockStyle"]?.jsonPrimitive?.content
                ?.let { name -> DockStyle.entries.find { it.name == name } }
                ?: if (extObj["useSidebarNavigation"]?.jsonPrimitive?.booleanOrNull == true) DockStyle.SIDE_RAIL else DockStyle.FLOATING_BOTTOM,
            dockLabelMode = extObj["dockLabelMode"]?.jsonPrimitive?.content
                ?.let { name -> DockLabelMode.entries.find { it.name == name } } ?: DockLabelMode.SELECTED_ONLY,
            dockVibrant = extObj["dockVibrant"]?.jsonPrimitive?.booleanOrNull ?: true,
            dockTabOrder = extObj["dockTabOrder"].stringList()
                .ifEmpty { listOf("DISCOVER", "RANKING", "FOLLOWING", "ME", "SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS") },
            dockHiddenTabs = if ("dockHiddenTabs" in extObj) extObj["dockHiddenTabs"].stringList()
                else listOf("SEARCH", "LIBRARY", "NOVELS", "DOWNLOADS", "SETTINGS"),
            sidebarExpanded = extObj["sidebarExpanded"]?.jsonPrimitive?.booleanOrNull ?: false,
            searchAsTab = extObj["searchAsTab"]?.jsonPrimitive?.booleanOrNull ?: false,
            downloadsAsTab = extObj["downloadsAsTab"]?.jsonPrimitive?.booleanOrNull ?: false,
            settingsAsTab = extObj["settingsAsTab"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowLogo = extObj["topBarShowLogo"]?.jsonPrimitive?.booleanOrNull ?: true,
            topBarShowSearch = extObj["topBarShowSearch"]?.jsonPrimitive?.booleanOrNull ?: true,
            topBarShowDownloads = extObj["topBarShowDownloads"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowSettings = extObj["topBarShowSettings"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowAccount = extObj["topBarShowAccount"]?.jsonPrimitive?.booleanOrNull ?: false,
            topBarShowHostBadge = extObj["topBarShowHostBadge"]?.jsonPrimitive?.booleanOrNull ?: false,
            tabOrders = (extObj["tabOrders"] as? JsonObject)?.mapNotNull { (k, v) ->
                val list = v.stringList()
                if (k.isNotBlank() && list.isNotEmpty()) k to list else null
            }?.toMap() ?: emptyMap(),
            detailPresentationStyle = extObj["detailPresentationStyle"]?.jsonPrimitive?.content
                ?.let { name -> DetailPresentationStyle.entries.find { it.name == name } } ?: DetailPresentationStyle.SIDE_PANEL,
            detailSidebarSide = extObj["detailSidebarSide"]?.jsonPrimitive?.content
                ?.let { name -> DetailSidebarSide.entries.find { it.name == name } } ?: DetailSidebarSide.RIGHT,
            detailSidebarPinned = extObj["detailSidebarPinned"]?.jsonPrimitive?.booleanOrNull ?: true,
            detailSidebarWidthDp = (extObj["detailSidebarWidthDp"]?.jsonPrimitive?.intOrNull ?: 360).coerceIn(280, 640),
            detailSidebarPlaceholderEnabled = extObj["detailSidebarPlaceholderEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
            hideSingleArtworkTab = extObj["hideSingleArtworkTab"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardAspectMode = extObj["cardAspectMode"]?.jsonPrimitive?.content
                ?.let { name -> CardAspectMode.entries.find { it.name == name } } ?: CardAspectMode.MASONRY,
            cardInfoStyle = extObj["cardInfoStyle"]?.jsonPrimitive?.content
                ?.let { name -> CardInfoStyle.entries.find { it.name == name } } ?: CardInfoStyle.BELOW,
            recommendationHistoryMaxBatches = (extObj["recommendationHistoryMaxBatches"]?.jsonPrimitive?.intOrNull ?: 100).coerceIn(1, 5000),
            recommendationHistoryMaxAgeDays = (extObj["recommendationHistoryMaxAgeDays"]?.jsonPrimitive?.intOrNull ?: 30).coerceIn(0, 3650),
            autoLoadMoreRecommendations = extObj["autoLoadMoreRecommendations"]?.jsonPrimitive?.booleanOrNull ?: false,
            cardMinWidthDp = (extObj["cardMinWidthDp"]?.jsonPrimitive?.intOrNull ?: 210).coerceIn(140, 340),
            cardCornerRadiusDp = (extObj["cardCornerRadiusDp"]?.jsonPrimitive?.intOrNull ?: 18).coerceIn(8, 28),
            cardShowTitle = extObj["cardShowTitle"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowAuthor = extObj["cardShowAuthor"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowAuthorAvatar = extObj["cardShowAuthorAvatar"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowBookmarks = extObj["cardShowBookmarks"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowBadges = extObj["cardShowBadges"]?.jsonPrimitive?.booleanOrNull ?: true,
            cardShowQuickDownload = extObj["cardShowQuickDownload"]?.jsonPrimitive?.booleanOrNull ?: false,
            cardGridSpacingDp = (extObj["cardGridSpacingDp"]?.jsonPrimitive?.intOrNull ?: 12).coerceIn(4, 24),
            cardBorderWidthDp = (extObj["cardBorderWidthDp"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 4),
            cardElevationDp = (extObj["cardElevationDp"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(0, 8),
            cardOverlayOpacity = (extObj["cardOverlayOpacity"]?.jsonPrimitive?.floatOrNull ?: 0.62f).coerceIn(0.2f, 0.95f),
            cardTitleMaxLines = (extObj["cardTitleMaxLines"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 2),
            activeThemePresetId = extObj["activeThemePresetId"]?.jsonPrimitive?.content ?: "preset_lavender",
            themePresets = extObj["themePresets"]?.let { el ->
                runCatching { json.decodeFromJsonElement(ListSerializer(ThemePreset.serializer()), el) }.getOrNull()
            } ?: emptyList(),
            syncProvider = extObj["syncProvider"]?.jsonPrimitive?.content
                ?.let { name -> SyncProviderType.entries.find { it.name == name } } ?: SyncProviderType.NONE,
            syncAutoEnabled = extObj["syncAutoEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
            syncIntervalMinutes = (extObj["syncIntervalMinutes"]?.jsonPrimitive?.intOrNull ?: 60).coerceIn(15, 720),
            syncConflictPolicy = extObj["syncConflictPolicy"]?.jsonPrimitive?.content
                ?.let { name -> SyncConflictPolicy.entries.find { it.name == name } } ?: SyncConflictPolicy.MERGE_THREE_WAY,
            syncWebDavUrl = extObj["syncWebDavUrl"]?.jsonPrimitive?.content.orEmpty(),
            syncWebDavRemotePath = extObj["syncWebDavRemotePath"]?.jsonPrimitive?.content ?: "/Ptilo/ptilo-sync.json",
            syncGithubRepo = extObj["syncGithubRepo"]?.jsonPrimitive?.content.orEmpty(),
            syncGithubBranch = extObj["syncGithubBranch"]?.jsonPrimitive?.content ?: "main",
            syncGithubFilePath = extObj["syncGithubFilePath"]?.jsonPrimitive?.content ?: "ptilo-sync.json",
            syncIncludeDownloadsInZip = extObj["syncIncludeDownloadsInZip"]?.jsonPrimitive?.booleanOrNull ?: false,
            syncIncludeAccount = extObj["syncIncludeAccount"]?.jsonPrimitive?.booleanOrNull ?: false,
            syncIncludeSettings = extObj["syncIncludeSettings"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeSearchPresets = extObj["syncIncludeSearchPresets"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeHistory = extObj["syncIncludeHistory"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeWatchLater = extObj["syncIncludeWatchLater"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncIncludeMutes = extObj["syncIncludeMutes"]?.jsonPrimitive?.booleanOrNull ?: true,
            syncLastTimestamp = extObj["syncLastTimestamp"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
            syncLastSummary = extObj["syncLastSummary"]?.jsonPrimitive?.content.orEmpty(),
            aiTagAssistEnabled = extObj["aiTagAssistEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            aiTagCustomTags = aiTags,
            hideBookmarkedInFeeds = extObj["hideBookmarkedInFeeds"]?.jsonPrimitive?.booleanOrNull ?: false,
            hideSearchObstruction = extObj["hideSearchObstruction"]?.jsonPrimitive?.booleanOrNull ?: false,
            translateEngine = extObj["translateEngine"]?.jsonPrimitive?.content
                ?.let { name -> TranslateEngineType.entries.find { it.name == name } } ?: TranslateEngineType.GOOGLE_WEB,
            translateTargetLang = extObj["translateTargetLang"]?.jsonPrimitive?.content ?: "zh-CN",
            pinnedAuthors = extObj["pinnedAuthors"]?.let { el ->
                runCatching { json.decodeFromJsonElement(ListSerializer(PinnedAuthor.serializer()), el) }.getOrNull()
            } ?: emptyList(),
            searchHistory = extObj["searchHistory"].stringList(),
            pinnedSearches = extObj["pinnedSearches"].stringList(),
            searchPresets = extObj["searchPresets"]?.let { el ->
                runCatching { json.decodeFromJsonElement(ListSerializer(SearchPreset.serializer()), el) }.getOrNull()
            } ?: emptyList(),
            predictiveBackEnabled = extObj["predictiveBackEnabled"]?.jsonPrimitive?.booleanOrNull ?: true,
            confirmExitEnabled = extObj["confirmExitEnabled"]?.jsonPrimitive?.booleanOrNull ?: false,
            ptiloExtensions = PtiloExtensionSettings(
                languageCode = ptiloLang,
                desktopDownloadDir = desktopDownloadDir,
                desktopProxyType = desktopProxyType,
                desktopProxyHost = desktopProxyHost,
                desktopProxyPort = desktopProxyPort,
                allowInsecureNoSniImageTls = allowInsecureNoSni
            )
        )

        return SettingsImportResult(
            settings = settings.withFeedPresentationSettings(extObj, JsonObject(sanitized)),
            preservedUnknownFields = unknownCount,
            strippedSensitiveKeys = strippedCount,
            account = account
        )
    }

    fun exportToJson(
        settings: PtiloSettings,
        includeDesktopSection: Boolean = true,
        account: AccountSession? = null
    ): String {
        val mergedAiTags = (settings.aiTagUserTags + settings.aiTagCustomTags).distinct()
        val concurrent = settings.maxConcurrentDownloads.coerceIn(1, 5)
        val obj = buildJsonObject {
            // ── 上游 Shaft 原生根字段（1:1 保持字段一致） ──
            put("autoFuckChina", settings.directConnect)
            put("useSecureDns", settings.useSecureDns)
            put("imageHostMode", settings.imageHostMode.ordinalValue)
            put("customImageHost", settings.customImageHost)
            put("appApiProxy", settings.appApiProxy)
            put("githubProxy", settings.githubProxy)
            put("imageReadTimeoutSeconds", settings.imageReadTimeoutSeconds)
            put("imageLoadRetryOnStall", settings.imageLoadRetryOnStall)

            put("mainViewR18", settings.mainViewR18)
            put("privateStar", settings.privateStar)
            put("privateFollow", settings.privateFollow)
            put("deleteStarIllust", settings.deleteStarIllust)
            put("filterRankBookmarked", settings.filterRankBookmarked)
            put("searchFilterBookmarked", settings.searchFilterBookmarked)
            put("filterRecmdBookmarked", settings.filterRecmdBookmarked)
            put("deleteAIIllust", settings.deleteAIIllust)
            put("aiBlockStrength", settings.aiBlockStrength)
            put("aiBlockExemptAuthorIds", buildJsonArray { settings.aiBlockExemptAuthorIds.forEach { add(JsonPrimitive(it)) } })
            put("aiBlockExemptDisabledIds", buildJsonArray { settings.aiBlockExemptDisabledIds.forEach { add(JsonPrimitive(it)) } })
            put("aiBlockExemptFollowedAuthors", settings.aiBlockExemptFollowedAuthors)
            put("aiTagUserTags", buildJsonArray { mergedAiTags.forEach { add(JsonPrimitive(it)) } })
            put("aiTagDisabledTags", buildJsonArray { settings.aiTagDisabledTags.forEach { add(JsonPrimitive(it)) } })
            put("showLargeThumbnailImage", settings.showLargeThumbnailImage)
            put("showOriginalPreviewImage", settings.showOriginalPreviewImage)
            put("showPixivDialog", settings.showPixivDialog)
            put("showLikeButton", settings.showLikeButton)
            put("likeHapticEnable", settings.likeHapticEnable)
            put("scrollEdgeHapticEnable", settings.scrollEdgeHapticEnable)
            put("showIllustCardBookmarkButton", settings.showIllustCardBookmarkButton)
            put("showNovelCardTags", settings.showNovelCardTags)
            put("showNovelCardTagTranslations", settings.showNovelCardTagTranslations)
            put("collapseNovelCardTags", settings.collapseNovelCardTags)
            put("directDownloadAllImage", settings.directDownloadAllImage)
            put("writeTagsToImageExif", settings.writeTagsToImageExif)
            put("silentDownload", settings.silentDownload)
            put("saveViewHistory", settings.saveViewHistory)
            put("cloudHistorySync", settings.cloudHistorySync)
            put("cloudHistoryConsentShown", settings.cloudHistoryConsentShown)
            put("cloudHistoryBackfillDoneUid", settings.cloudHistoryBackfillDoneUid)
            put("r18DivideSave", settings.r18DivideSave)
            put("AIDivideSave", settings.AIDivideSave)
            put("hideStarButtonAtMyCollection", settings.hideStarButtonAtMyCollection)
            put("starWithTagSelectAll", settings.starWithTagSelectAll)
            put("hasP0", settings.hasP0)
            put("useArtworkV3", settings.useArtworkV3)
            put("novelListDirectToReader", settings.novelListDirectToReader)
            put("detailPanelCollapsedByDefault", settings.detailPanelCollapsedByDefault)
            put("novelFilterMinTextLength", settings.novelFilterMinTextLength)
            put("novelFilterMaxTextLength", settings.novelFilterMaxTextLength)
            put("novelFilterMaxTagNameLength", settings.novelFilterMaxTagNameLength)
            put("illustPath", settings.illustPath)
            put("novelPath", settings.novelPath)
            put("gifResultPath", settings.gifResultPath)
            put("gifZipPath", settings.gifZipPath)
            put("gifUnzipPath", settings.gifUnzipPath)
            put("webDownloadPath", settings.webDownloadPath)
            put("novelHolderColor", settings.novelHolderColor)
            put("novelHolderTextColor", settings.novelHolderTextColor)
            put("novelHolderTextSize", settings.novelHolderTextSize)
            put("bottomBarOrder", settings.bottomBarOrder)
            put("reverseDialogNeverShowAgain", settings.reverseDialogNeverShowAgain)
            put("appLanguage", settings.legacyShaftAppLanguage)
            put("fileNameJson", settings.fileNameJson)
            put("rootPathUri", settings.rootPathUri)
            put("downloadWay", settings.downloadWay)
            put("filterComment", settings.filterComment)
            put("transformerType", settings.transformerType)
            put("showRelatedWhenStar", settings.showRelatedWhenStar)
            put("illustLongPressDownload", settings.illustLongPressDownload)
            put("saveForSeparateAuthorStatus", settings.saveForSeparateAuthorStatus)
            put("autoPostLikeWhenDownload", settings.autoPostLikeWhenDownload)
            put("autoFollowAfterStar", settings.autoFollowAfterStar)
            put("autoDownloadAfterStar", settings.autoDownloadAfterStar)
            put("autoSnapshotOnBookmark", settings.autoSnapshotOnBookmark)
            put("autoSnapshotOnIllustManga", settings.autoSnapshotOnIllustManga)
            put("autoSnapshotPreferCachedOriginal", settings.autoSnapshotPreferCachedOriginal)
            put("autoSnapshotMaxMb", settings.autoSnapshotMaxMb)
            put("imageCacheMaxMb", settings.imageCacheMaxMb)
            put("originalImageCacheMaxMb", settings.originalImageCacheMaxMb)
            put("r18FilterDefaultEnable", settings.r18FilterDefaultEnable)
            put("toastDownloadResult", settings.toastDownloadResult)
            put("mutedDownloadToasts", buildJsonArray { settings.mutedDownloadToasts.forEach { add(JsonPrimitive(it)) } })
            put("downloadToastsMigrated", settings.downloadToastsMigrated)
            put("autoExportIllustCaption", settings.autoExportIllustCaption)
            put("autoExportCaptionMinLength", settings.autoExportCaptionMinLength)
            put("searchDefaultSortType", settings.searchDefaultSortType)
            put("searchExitConfirm", settings.searchExitConfirm)
            put("feedBackToTopFab", settings.feedBackToTopFab)
            settings.searchRememberedAiMode?.let { put("searchRememberedAiMode", it) }
            settings.searchRememberedBookmarkFilter?.let { put("searchRememberedBookmarkFilter", it) }
            settings.searchRememberedR18Mode?.let { put("searchRememberedR18Mode", it) }
            settings.searchRememberedPotentialViolation?.let { put("searchRememberedPotentialViolation", it) }
            put("navigationInitPosition", settings.navigationInitPosition)
            put("downloadLimitType", settings.downloadLimitType)
            put("maxConcurrentDownloads", concurrent)
            put("widgetRefreshIntervalMinutes", settings.widgetRefreshIntervalMinutes)
            put("tabletLayout", settings.tabletLayout)
            put("tabletDetailSwapSides", settings.tabletDetailSwapSides)
            put("bottomBarHideOnScroll", settings.bottomBarHideOnScroll)
            put("topBarHideOnScroll", settings.topBarHideOnScroll)
            put("useAccountAvatarAsDrawerIcon", settings.useAccountAvatarAsDrawerIcon)
            put("widgetHideBookmarkButton", settings.widgetHideBookmarkButton)
            put("widgetHideRefreshButton", settings.widgetHideRefreshButton)

            put("aria2Enabled", settings.aria2Enabled)
            put("aria2RpcUrl", settings.aria2RpcUrl)
            put("aria2RemoteDir", settings.aria2RemoteDir)

            put("aiTranslateEnabled", settings.aiTranslateEnabled)
            put("aiTranslateBaseUrl", settings.aiTranslateBaseUrl)
            put("aiTranslateModel", settings.aiTranslateModel)
            put("aiTranslatePrompt", settings.shaftNative.aiTranslatePrompt)
            put("aiTranslateThinkingMode", settings.shaftNative.aiTranslateThinkingMode)
            put("aiTranslateStreaming", settings.shaftNative.aiTranslateStreaming)
            put("aiTranslateReadTimeoutSeconds", settings.shaftNative.aiTranslateReadTimeoutSeconds)
            put("cloudTranslateEnabled", settings.shaftNative.cloudTranslateEnabled)

            put("doneListLayoutMode", settings.shaftNative.doneListLayoutMode)
            put("illustDetailKeepScreenOn", settings.shaftNative.illustDetailKeepScreenOn)
            put("keepStatusBarWhenViewImage", settings.shaftNative.keepStatusBarWhenViewImage)
            put("immersiveWhenViewImage", settings.shaftNative.immersiveWhenViewImage)
            put("filterInvalidBookmarks", settings.shaftNative.filterInvalidBookmarks)
            put("bookmarkMirrorEnabled", settings.shaftNative.bookmarkMirrorEnabled)
            put("synonymDictEnabled", settings.shaftNative.synonymDictEnabled)
            put("autoPlayUgoira", settings.shaftNative.autoPlayUgoira)
            put("ugoiraPlayButtonPosition", settings.shaftNative.ugoiraPlayButtonPosition)
            put("viewerViewportLinkMode", settings.shaftNative.viewerViewportLinkMode)
            put("ugoiraSaveFormat", settings.ugoiraSaveFormat)
            put("autoRefreshHomeFeed", settings.shaftNative.autoRefreshHomeFeed)
            put("recommendHotTagsFirst", settings.shaftNative.recommendHotTagsFirst)
            put("doubleTapZoomMode", settings.shaftNative.doubleTapZoomMode)
            put("customZoomAddScale", settings.shaftNative.customZoomAddScale)
            put("longPressBehavior", settings.shaftNative.longPressBehavior)
            put("viewerDismissDistance", settings.shaftNative.viewerDismissDistance)
            put("viewerDismissVelocity", settings.shaftNative.viewerDismissVelocity)
            put("viewerDismissScaleShrink", settings.shaftNative.viewerDismissScaleShrink)
            put("viewerDismissOnlyAtMinScale", settings.shaftNative.viewerDismissOnlyAtMinScale)
            put("artworkV3FabDownloadOnLeft", settings.shaftNative.artworkV3FabDownloadOnLeft)
            put("artworkV3ShowComments", settings.shaftNative.artworkV3ShowComments)
            put("artworkV3ShowCommentJumpFab", settings.shaftNative.artworkV3ShowCommentJumpFab)
            put("artworkV3AutoExpandMultiPage", settings.shaftNative.artworkV3AutoExpandMultiPage)
            put("artworkV3FabPosition", settings.shaftNative.artworkV3FabPosition)
            put("defaultUpscaleModel", settings.shaftNative.defaultUpscaleModel)
            put("defaultRembgModel", settings.shaftNative.defaultRembgModel)
            put("defaultNovelExportFormat", settings.shaftNative.defaultNovelExportFormat)
            put("defaultNovelExportEpubOnImages", settings.shaftNative.defaultNovelExportEpubOnImages)
            put("defaultImageResolution", settings.shaftNative.defaultImageResolution)
            put("showChatRoomPushBanner", settings.shaftNative.showChatRoomPushBanner)
            put("lineCount", settings.shaftNative.lineCount)
            put("useStaggeredLayout", settings.shaftNative.useStaggeredLayout)
            put("illustListLayout", settings.shaftNative.illustListLayout)
            put("themeIndex", settings.shaftNative.themeIndex)
            settings.shaftNative.customThemeColor?.let { put("customThemeColor", it) }
            settings.shaftNative.tagTranslationColorIndex?.let { put("tagTranslationColorIndex", it) }
            settings.shaftNative.tagTranslationColorCustomHex?.let { put("tagTranslationColorCustomHex", it) }
            put("relatedIllustNoLimit", settings.shaftNative.relatedIllustNoLimit)
            put("trendsForPrivate", settings.shaftNative.trendsForPrivate)
            put("viewHistoryAnimate", settings.shaftNative.viewHistoryAnimate)
            put("settingsAnimate", settings.shaftNative.settingsAnimate)
            put("moonAppliedVersions", json.encodeToJsonElement(MapSerializer(String.serializer(), Int.serializer()), settings.shaftNative.moonAppliedVersions))

            // ── Ptilo 专属额外设置全部放入 `ptiloExtensions`（与 Shaft 根字段零重叠） ──
            if (includeDesktopSection) {
                put("ptiloExtensions", buildJsonObject {
                    put("languageCode", settings.appLanguage)
                    put("desktopDownloadDir", settings.desktopDownloadDir)
                    put("desktopProxyType", settings.desktopProxyType.name)
                    put("desktopProxyHost", settings.desktopProxyHost)
                    put("desktopProxyPort", settings.desktopProxyPort)
                    put("allowInsecureNoSniImageTls", settings.allowInsecureNoSniImageTls)
                    put("pixivNetworkPolicy", writePixivNetworkPolicy(settings.pixivNetworkPolicy))
                    put("novelFontSize", settings.novelFontSize)
                    put("novelLineSpacing", settings.novelLineSpacing)
                    put("fileNameTemplate", settings.fileNameTemplate)
                    put("downloadOverwritePolicy", settings.downloadOverwritePolicy.name)
                    put("downloadPageIndexFrom1", settings.downloadPageIndexFrom1)
                    put("downloadPadPageNumber", settings.downloadPadPageNumber)
                    put("appTheme", settings.appTheme)
                    put("seedColorArgb", settings.seedColorArgb.toString())
                    put("blackTheme", settings.blackTheme)
                    put("themePaletteStyle", settings.themePaletteStyle.name)
                    put("themeContrastLevel", settings.themeContrastLevel)
                    put("useSidebarNavigation", settings.dockStyle == DockStyle.SIDE_RAIL || settings.useSidebarNavigation)
                    put("shapeRandomTrigger", settings.shapeRandomTrigger.name)
                    put("shapeRandomIntervalSeconds", settings.shapeRandomIntervalSeconds)
                    put("shapeMorphEnabled", settings.shapeMorphEnabled)
                    put("shapeFixedHeroPreset", settings.shapeFixedHeroPreset)
                    put("shapeApplyAvatars", settings.shapeApplyAvatars)
                    put("shapeApplyHero", settings.shapeApplyHero)
                    put("shapeApplyEmptyStates", settings.shapeApplyEmptyStates)
                    put("shapeApplyBadges", settings.shapeApplyBadges)
                    put("shapeApplyMediaAccents", settings.shapeApplyMediaAccents)
                    settings.mobileDockProfile?.let { put("mobileDockProfile", json.encodeToJsonElement(DockProfile.serializer(), it)) }
                    settings.desktopDockProfile?.let { put("desktopDockProfile", json.encodeToJsonElement(DockProfile.serializer(), it)) }
                    put("workspaceBubblesInBottomDockMobile", settings.workspaceBubblesInBottomDockMobile)
                    put("workspaceBubblesInBottomDockDesktop", settings.workspaceBubblesInBottomDockDesktop)
                    put("dockStyle", settings.dockStyle.name)
                    put("dockLabelMode", settings.dockLabelMode.name)
                    put("dockVibrant", settings.dockVibrant)
                    put("dockTabOrder", buildJsonArray { settings.dockTabOrder.forEach { add(JsonPrimitive(it)) } })
                    put("dockHiddenTabs", buildJsonArray { settings.dockHiddenTabs.forEach { add(JsonPrimitive(it)) } })
                    put("sidebarExpanded", settings.sidebarExpanded)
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
                    put("detailSidebarPinned", settings.detailSidebarPinned)
                    put("detailSidebarWidthDp", settings.detailSidebarWidthDp)
                    put("detailSidebarPlaceholderEnabled", settings.detailSidebarPlaceholderEnabled)
                    put("hideSingleArtworkTab", settings.hideSingleArtworkTab)
                    putFeedPresentationSettings(settings)
                    put("cardAspectMode", settings.cardAspectMode.name)
                    put("cardInfoStyle", settings.cardInfoStyle.name)
                    put("recommendationHistoryMaxBatches", settings.recommendationHistoryMaxBatches)
                    put("recommendationHistoryMaxAgeDays", settings.recommendationHistoryMaxAgeDays)
                    put("autoLoadMoreRecommendations", settings.autoLoadMoreRecommendations)
                    put("cardMinWidthDp", settings.cardMinWidthDp)
                    put("cardCornerRadiusDp", settings.cardCornerRadiusDp)
                    put("cardShowTitle", settings.cardShowTitle)
                    put("cardShowAuthor", settings.cardShowAuthor)
                    put("cardShowAuthorAvatar", settings.cardShowAuthorAvatar)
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
                    put("syncIncludeAccount", settings.syncIncludeAccount)
                    put("syncIncludeSettings", settings.syncIncludeSettings)
                    put("syncIncludeSearchPresets", settings.syncIncludeSearchPresets)
                    put("syncIncludeHistory", settings.syncIncludeHistory)
                    put("syncIncludeWatchLater", settings.syncIncludeWatchLater)
                    put("syncIncludeMutes", settings.syncIncludeMutes)
                    put("syncLastTimestamp", settings.syncLastTimestamp.toString())
                    put("syncLastSummary", settings.syncLastSummary)
                    put("aiTagAssistEnabled", settings.aiTagAssistEnabled)
                    put("hideBookmarkedInFeeds", settings.hideBookmarkedInFeeds)
                    put("hideSearchObstruction", settings.hideSearchObstruction)
                    put("translateEngine", settings.translateEngine.name)
                    put("translateTargetLang", settings.translateTargetLang)
                    put("pinnedAuthors", json.encodeToJsonElement(ListSerializer(PinnedAuthor.serializer()), settings.pinnedAuthors.take(60)))
                    put("searchHistory", buildJsonArray { settings.searchHistory.take(24).forEach { add(JsonPrimitive(it)) } })
                    put("pinnedSearches", buildJsonArray { settings.pinnedSearches.take(16).forEach { add(JsonPrimitive(it)) } })
                    put("searchPresets", json.encodeToJsonElement(ListSerializer(SearchPreset.serializer()), settings.searchPresets.take(30)))
                    put("predictiveBackEnabled", settings.predictiveBackEnabled)
                    put("confirmExitEnabled", settings.confirmExitEnabled)
                })
            }

            // ── 可选账号备份段（默认不导出，需显式开启） ──
            if (account != null) {
                put("ptiloAccount", buildJsonObject {
                    put("userId", account.userId)
                    put("userName", account.userName)
                    put("userAccount", account.userAccount)
                    put("avatarUrl", account.avatarUrl)
                    put("accessToken", account.accessToken)
                    put("refreshToken", account.refreshToken)
                    put("expiresAt", account.expiresAt)
                    put("isPremium", account.isPremium)
                })
            }
        }
        return json.encodeToString(JsonObject.serializer(), obj)
    }

    fun getByKey(settings: PtiloSettings, key: String): String? {
        pixivNetworkTargetForKey(key)?.let { return settings.pixivNetworkPolicy.modeFor(it).name }
        return when (key.lowercase()) {
            "network.directconnect", "autofuckchina" -> settings.directConnect.toString()
            "network.usesecuredns", "usesecuredns" -> settings.useSecureDns.toString()
            "network.imagehostmode", "imagehostmode" -> settings.imageHostMode.name
            "network.customimagehost", "customimagehost" -> settings.customImageHost
            "network.appapiproxy", "appapiproxy" -> settings.appApiProxy
            "network.githubproxy", "githubproxy" -> settings.githubProxy
            "network.imagereadtimeout", "imagereadtimeout", "imagereadtimeoutseconds" -> settings.imageReadTimeoutSeconds.toString()
            "network.proxytype" -> settings.desktopProxyType.name
            "network.proxyhost" -> settings.desktopProxyHost
            "network.proxyport" -> settings.desktopProxyPort.toString()
            "network.allowinsecurenosni" -> settings.allowInsecureNoSniImageTls.toString()
            "download.dir" -> settings.desktopDownloadDir
            "download.concurrent", "maxconcurrentdownloads" -> settings.maxConcurrentDownloads.toString()
            "download.template" -> settings.fileNameTemplate
            "download.overwrite" -> settings.downloadOverwritePolicy.name
            "download.pageindexfrom1" -> settings.downloadPageIndexFrom1.toString()
            "download.padpagenumber" -> settings.downloadPadPageNumber.toString()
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
        pixivNetworkTargetForKey(key)?.let { return setPixivNetworkMode(settings, it, value) }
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
            "network.imagereadtimeout", "imagereadtimeout", "imagereadtimeoutseconds" -> {
                val sec = value.toIntOrNull() ?: return null
                settings.copy(imageReadTimeout = sec, imageReadTimeoutSeconds = sec)
            }
            "network.proxytype" -> {
                val type = ProxyType.entries.find { it.name.equals(value, ignoreCase = true) } ?: return null
                settings.copy(desktopProxyType = type)
            }
            "network.proxyhost" -> settings.copy(desktopProxyHost = value.trim())
            "network.proxyport" -> settings.copy(desktopProxyPort = value.toIntOrNull() ?: return null)
            "network.allowinsecurenosni" -> settings.copy(allowInsecureNoSniImageTls = value.toBooleanStrictOrNull() ?: return null)
            "download.dir" -> settings.copy(desktopDownloadDir = value.trim())
            "download.concurrent", "maxconcurrentdownloads" -> {
                val n = value.toIntOrNull()?.coerceIn(1, 5) ?: return null
                settings.copy(downloadConcurrentTasks = n, maxConcurrentDownloads = n)
            }
            "download.template" -> settings.copy(fileNameTemplate = value.trim())
            "download.overwrite" -> settings.copy(downloadOverwritePolicy = downloadOverwritePolicy(value) ?: return null)
            "download.pageindexfrom1" -> settings.copy(downloadPageIndexFrom1 = value.toBooleanStrictOrNull() ?: return null)
            "download.padpagenumber" -> settings.copy(downloadPadPageNumber = value.toBooleanStrictOrNull() ?: return null)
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

private fun downloadOverwritePolicy(value: String?): OverwritePolicy? =
    OverwritePolicy.entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
