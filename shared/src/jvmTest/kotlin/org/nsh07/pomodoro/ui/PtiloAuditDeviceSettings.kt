package org.nsh07.pomodoro.ui

import kotlinx.coroutines.runBlocking
import org.ptilo.core.application.mirror.BookmarkMirrorMapper
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.BookmarkSettings
import org.ptilo.core.domain.CloudSyncSettings
import org.ptilo.core.domain.DownloadSettings
import org.ptilo.core.domain.PixivConnectionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSettings
import org.ptilo.core.domain.TranslationSettings
import org.ptilo.core.domain.mirror.BookmarkMirrorState
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorPhase
import org.ptilo.core.domain.mirror.MirrorRestrict
import org.ptilo.core.domain.mirror.MirrorTagPayload
import org.ptilo.infrastructure.storage.JvmPtiloStorageProvider
import java.io.File

private const val PROP_USE_FACTORY_DEFAULTS = "ptilo.audit.useFactoryDefaults"

private object AuditDeviceSettingsCache {
    val syncedRaw: PtiloSettings? by lazy {
        if (System.getProperty(PROP_USE_FACTORY_DEFAULTS)?.equals("true", ignoreCase = true) == true) {
            return@lazy null
        }
        val cliDir = File(System.getProperty("user.home"), ".ptilo")
        if (!cliDir.resolve("ptilo_room.db").exists() && !cliDir.resolve("ptilo.db").exists()) {
            return@lazy null
        }
        runCatching {
            JvmPtiloStorageProvider(cliDir).use { storage ->
                storage.settingsRepository.load()
            }
        }.getOrNull()
    }
}

internal fun loadAuditDeviceSettings(
    defaultPresets: List<SearchPreset>,
    preserveWidgetBoards: Boolean = true
): PtiloSettings {
    val raw = AuditDeviceSettingsCache.syncedRaw ?: return PtiloSettings(
        search = SearchSettings(searchPresets = defaultPresets)
    )
    return sanitizeSettingsForAudit(
        raw = raw,
        defaultPresets = defaultPresets,
        preserveWidgetBoards = preserveWidgetBoards
    )
}

internal fun sanitizeSettingsForAudit(
    raw: PtiloSettings,
    defaultPresets: List<SearchPreset>,
    preserveWidgetBoards: Boolean
): PtiloSettings = raw.copy(
    network = PixivConnectionSettings(),
    browsing = raw.browsing.copy(
        aiBlockExemptAuthorIds = emptyList(),
        aiBlockExemptDisabledIds = emptyList(),
        aiTagUserTags = emptyList(),
        aiTagDisabledTags = emptyList(),
        aiTagCustomTags = emptyList()
    ),
    bookmarks = BookmarkSettings(
        privateStar = raw.bookmarks.privateStar,
        privateFollow = raw.bookmarks.privateFollow,
        showPixivDialog = raw.bookmarks.showPixivDialog,
        showLikeButton = raw.bookmarks.showLikeButton,
        likeHapticEnable = raw.bookmarks.likeHapticEnable,
        showIllustCardBookmarkButton = raw.bookmarks.showIllustCardBookmarkButton,
        hideStarButtonAtMyCollection = raw.bookmarks.hideStarButtonAtMyCollection,
        starWithTagSelectAll = raw.bookmarks.starWithTagSelectAll,
        filterComment = raw.bookmarks.filterComment,
        showRelatedWhenStar = raw.bookmarks.showRelatedWhenStar,
        autoFollowAfterStar = raw.bookmarks.autoFollowAfterStar,
        autoDownloadAfterStar = raw.bookmarks.autoDownloadAfterStar,
        pinnedAuthors = emptyList()
    ),
    download = DownloadSettings(),
    search = SearchSettings(searchPresets = defaultPresets),
    translation = TranslationSettings(),
    sync = CloudSyncSettings(),
    shaftNative = raw.shaftNative.copy(aiTranslatePrompt = ""),
    ptiloExtensions = raw.ptiloExtensions.copy(
        desktopDownloadDir = "",
        desktopProxyHost = "127.0.0.1",
        externalImageProgram = "",
        externalNovelProgram = "",
        shaftCommunityBaseUrl = "",
        widgetBoards = if (preserveWidgetBoards) raw.ptiloExtensions.widgetBoards else emptyMap()
    )
)

internal fun seedVisualAuditMirrorRows(
    storage: JvmPtiloStorageProvider,
    illusts: List<IllustSummaryDto>,
    accountId: Long = 1L
) = runBlocking {
    val now = 1_700_000_600_000L
    val publicShelf = BookmarkShelf(accountId, MirrorContentType.ILLUST, MirrorRestrict.PUBLIC)
    val rows = illusts.mapIndexed { idx, dto ->
        BookmarkMirrorMapper.fromIllust(
            shelf = publicShelf,
            illust = MirrorIllustPayload(
                id = dto.id,
                title = dto.title,
                type = dto.type,
                authorId = dto.authorId,
                authorName = dto.authorName,
                authorAvatarUrl = dto.authorAvatarUrl,
                width = dto.width,
                height = dto.height,
                pageCount = dto.pageCount,
                totalBookmarks = dto.totalBookmarks,
                totalViews = dto.totalViews,
                isBookmarked = true,
                aiType = if (dto.isAi) 2 else 0,
                xRestrict = if (dto.isR18) 1 else 0,
                sanityLevel = if (dto.isR18) 6 else 2,
                visible = true,
                isMuted = false,
                seriesId = dto.seriesId,
                seriesTitle = dto.seriesTitle,
                previewUrl = dto.previewUrl,
                pageUrls = dto.pageUrls,
                createDate = dto.createDate.ifBlank { "2026-04-01T12:00:00+09:00" },
                tags = if (dto.tagDetails.isNotEmpty()) {
                    dto.tagDetails.map {
                        MirrorTagPayload(name = it.name, translatedName = it.translatedName.orEmpty())
                    }
                } else {
                    dto.tags.map { MirrorTagPayload(name = it, translatedName = "") }
                }
            ),
            bookmarkSeq = (illusts.size - idx).toLong() * 100L,
            generation = 1,
            now = now
        )
    }
    storage.bookmarkMirrorRepository.writePage(
        rows = rows.map { it.row },
        tags = rows.flatMap { it.tags }
    )
    storage.bookmarkMirrorRepository.upsertState(
        BookmarkMirrorState(
            shelfKey = publicShelf.key,
            ownerUid = accountId,
            contentType = publicShelf.contentType.code,
            restrictCode = publicShelf.restrict.code,
            phase = MirrorPhase.SYNCED,
            nextUrl = null,
            generation = 1,
            nextBackfillSeq = 0L,
            headSeqCursor = rows.firstOrNull()?.row?.bookmarkSeq ?: 0L,
            headBlockCeiling = 0L,
            pagesThisRun = 1,
            itemsThisRun = rows.size,
            firstCompletedAt = now,
            lastSyncedAt = now,
            lastFullSweepAt = now,
            lastErrorAt = 0L,
            lastError = null,
            consecutiveFailures = 0,
            cooldownUntil = 0L,
            updatedAt = now
        )
    )
}
