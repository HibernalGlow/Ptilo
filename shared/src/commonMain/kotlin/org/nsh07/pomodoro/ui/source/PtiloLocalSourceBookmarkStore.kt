package org.nsh07.pomodoro.ui.source

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PtiloBookmarkStore
import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.source.LocalSourceBookmark
import org.ptilo.core.domain.source.LocalSourceBookmarkCodec
import org.ptilo.core.domain.source.extractPixivIllustId
import org.ptilo.core.domain.workspace.ProviderCapabilityRegistry

/**
 * 全站点本地收藏中心（适用于所有 Booru / 非 Pixiv 图源）：
 * - 统一以 [MediaKey] 为主键持久化到本地配置目录 `ptilo_local_source_bookmarks.json`；
 * - 同步把确定性负展示 ID 写入 [PtiloBookmarkStore]，让瀑布流卡片、社交信息流、详情侧栏与右键菜单全部零缝联动；
 * - 后续接入各站云端收藏后，可在保留本地收藏的前提下增量同步。
 */
object PtiloLocalSourceBookmarkStore {
    private const val FILE_NAME = "ptilo_local_source_bookmarks.json"
    private const val MAX_ACTIVE_CACHE = 400

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private val activeByPresentationId = LinkedHashMap<Long, PtiloArtworkItem>()

    @Volatile
    private var fileSystem: PlatformFileSystem = defaultPlatformFileSystem()

    @Volatile
    private var customStoragePath: String? = null

    private val _bookmarks = MutableStateFlow<List<LocalSourceBookmark>>(emptyList())
    val bookmarks: StateFlow<List<LocalSourceBookmark>> = _bookmarks.asStateFlow()

    private val _bookmarkedKeys = MutableStateFlow<Set<String>>(emptySet())
    val bookmarkedKeys: StateFlow<Set<String>> = _bookmarkedKeys.asStateFlow()

    init {
        reloadFromDiskSync()
    }

    private fun resolveStoragePath(): String {
        customStoragePath?.let { return it }
        val configDir = fileSystem.ensureDirectory(fileSystem.defaultConfigDir())
        return fileSystem.joinPath(configDir, FILE_NAME)
    }

    fun reloadFromDiskSync() {
        val loaded = runCatching {
            val path = resolveStoragePath()
            if (!fileSystem.exists(path)) emptyList()
            else LocalSourceBookmarkCodec.decode(fileSystem.readText(path))
        }.getOrDefault(emptyList())
        applyLoadedState(loaded)
    }

    private fun applyLoadedState(items: List<LocalSourceBookmark>) {
        val deduped = items.distinctBy { it.canonicalKey }.sortedByDescending { it.savedAtEpochMs }
        _bookmarks.value = deduped
        _bookmarkedKeys.value = deduped.map { it.canonicalKey }.toSet()
        val presentationStates = deduped.associate {
            PtiloArtworkItem.stablePresentationId(it.canonicalKey) to true
        }
        PtiloBookmarkStore.replaceAllLocalPresentationStates(presentationStates)
    }

    private fun persistAsync(snapshot: List<LocalSourceBookmark>) {
        scope.launch {
            persistSync(snapshot)
        }
    }

    private fun persistSync(snapshot: List<LocalSourceBookmark>) {
        runCatching {
            val path = resolveStoragePath()
            fileSystem.parentPath(path)?.let { fileSystem.ensureDirectory(it) }
            fileSystem.writeText(path, LocalSourceBookmarkCodec.encode(snapshot))
        }
    }

    fun rememberActiveItems(items: List<PtiloArtworkItem>) {
        val nonPixiv = items.filterNot { it.isPixiv }
        if (nonPixiv.isEmpty()) return
        synchronized(lock) {
            for (item in nonPixiv) {
                val pid = PtiloArtworkItem.stablePresentationId(item.canonicalKey)
                activeByPresentationId[pid] = item
            }
            while (activeByPresentationId.size > MAX_ACTIVE_CACHE) {
                val oldestKey = activeByPresentationId.keys.firstOrNull() ?: break
                activeByPresentationId.remove(oldestKey)
            }
        }
    }

    fun isBookmarked(key: MediaKey): Boolean =
        key.toCanonicalString() in _bookmarkedKeys.value

    fun isBookmarkedByPresentationId(presentationId: Long): Boolean {
        if (presentationId >= 0L) return false
        return _bookmarks.value.any { PtiloArtworkItem.stablePresentationId(it.canonicalKey) == presentationId }
    }

    fun toggle(
        item: PtiloArtworkItem,
        onMessage: ((String?) -> Unit)? = null,
        persistImmediately: Boolean = false
    ): Boolean {
        val canonical = item.canonicalKey
        val pid = PtiloArtworkItem.stablePresentationId(canonical)
        val currentlySaved = canonical in _bookmarkedKeys.value
        val nextSaved = !currentlySaved
        val nextList = if (nextSaved) {
            val record = item.toLocalSourceBookmark()
            listOf(record) + _bookmarks.value.filterNot { it.canonicalKey == canonical }
        } else {
            _bookmarks.value.filterNot { it.canonicalKey == canonical }
        }
        _bookmarks.value = nextList
        _bookmarkedKeys.value = nextList.map { it.canonicalKey }.toSet()
        PtiloBookmarkStore.setLocalPresentationState(pid, nextSaved)
        if (persistImmediately) persistSync(nextList) else persistAsync(nextList)
        val label = item.sourceDisplayName.ifBlank { item.sourceId }
        onMessage?.invoke(
            if (nextSaved) "已本地收藏 $label #${item.key.nativeId}"
            else "已取消本地收藏 $label #${item.key.nativeId}"
        )
        return nextSaved
    }

    fun toggleByPresentationId(
        presentationId: Long,
        fallbackIllust: IllustSummaryDto,
        onMessage: ((String?) -> Unit)? = null,
        persistImmediately: Boolean = false
    ): Boolean {
        val cached = synchronized(lock) { activeByPresentationId[presentationId] }
        if (cached != null) {
            return toggle(cached, onMessage = onMessage, persistImmediately = persistImmediately)
        }
        val existing = _bookmarks.value.firstOrNull {
            PtiloArtworkItem.stablePresentationId(it.canonicalKey) == presentationId
        }
        if (existing != null) {
            remove(existing.key, onMessage = onMessage, persistImmediately = persistImmediately)
            return false
        }
        val syntheticKey = MediaKey(sourceId = "local_booru", nativeId = (-presentationId).toString())
        val fallbackRecord = LocalSourceBookmark(
            key = syntheticKey,
            sourceDisplayName = fallbackIllust.authorName.ifBlank { "外部图源" },
            title = fallbackIllust.title.ifBlank { "#${-presentationId}" },
            authorName = fallbackIllust.authorName,
            width = fallbackIllust.width.coerceAtLeast(1),
            height = fallbackIllust.height.coerceAtLeast(1),
            pageCount = fallbackIllust.pageCount.coerceAtLeast(1),
            previewUrl = fallbackIllust.previewUrl,
            pageUrls = fallbackIllust.pageUrls,
            tags = fallbackIllust.tags.map { NormalizedTag(name = it) },
            mediaType = fallbackIllust.type.ifBlank { "illust" },
            savedAtEpochMs = currentTimeMillis()
        )
        val nextList = listOf(fallbackRecord) + _bookmarks.value
        _bookmarks.value = nextList
        _bookmarkedKeys.value = nextList.map { it.canonicalKey }.toSet()
        PtiloBookmarkStore.setLocalPresentationState(presentationId, true)
        if (persistImmediately) persistSync(nextList) else persistAsync(nextList)
        onMessage?.invoke("已添加到本地收藏")
        return true
    }

    fun remove(
        key: MediaKey,
        onMessage: ((String?) -> Unit)? = null,
        persistImmediately: Boolean = false
    ) {
        val canonical = key.toCanonicalString()
        val pid = PtiloArtworkItem.stablePresentationId(canonical)
        val nextList = _bookmarks.value.filterNot { it.canonicalKey == canonical }
        if (nextList.size == _bookmarks.value.size) return
        _bookmarks.value = nextList
        _bookmarkedKeys.value = nextList.map { it.canonicalKey }.toSet()
        PtiloBookmarkStore.setLocalPresentationState(pid, false)
        if (persistImmediately) persistSync(nextList) else persistAsync(nextList)
        onMessage?.invoke("已取消本地收藏")
    }

    fun clearAll(persistImmediately: Boolean = false) {
        _bookmarks.value = emptyList()
        _bookmarkedKeys.value = emptySet()
        PtiloBookmarkStore.replaceAllLocalPresentationStates(emptyMap())
        if (persistImmediately) persistSync(emptyList()) else persistAsync(emptyList())
    }

    /** 仅供单元测试注入隔离存储路径与文件系统。 */
    internal fun configureForTesting(
        fs: PlatformFileSystem,
        storagePath: String
    ) {
        fileSystem = fs
        customStoragePath = storagePath
        synchronized(lock) { activeByPresentationId.clear() }
        reloadFromDiskSync()
    }
}

fun PtiloArtworkItem.toLocalSourceBookmark(): LocalSourceBookmark = LocalSourceBookmark(
    key = key,
    sourceDisplayName = sourceDisplayName,
    title = title,
    authorName = author?.name.orEmpty(),
    authorTag = author?.tag.orEmpty(),
    width = width.coerceAtLeast(1),
    height = height.coerceAtLeast(1),
    pageCount = pageCount.coerceAtLeast(1),
    previewUrl = previewUrl,
    pageUrls = pageUrls,
    tags = tags,
    rating = booruMeta?.rating ?: org.ptilo.core.contracts.ContentRating.UNKNOWN,
    score = booruMeta?.score ?: 0,
    favoriteCount = booruMeta?.favoriteCount ?: 0,
    sourceUrl = booruMeta?.sourceUrl,
    mediaType = mediaType,
    mediaHeaders = mediaHeaders,
    savedAtEpochMs = currentTimeMillis()
)

fun LocalSourceBookmark.toPtiloArtworkItem(settings: PtiloSettings): PtiloArtworkItem {
    val siteConfig = settings.ptiloExtensions.booru.findSite(key.sourceId)
    val capabilities = siteConfig?.let { ProviderCapabilityRegistry.forBooruSite(it) }
        ?: ProviderCapabilityRegistry.forProvider(key.sourceId)
    val authorRef = if (authorTag.isNotBlank() || authorName.isNotBlank()) {
        SharedAuthorRef.booru(
            sourceId = key.sourceId,
            artistTag = authorTag.ifBlank { authorName },
            displayName = authorName.ifBlank { authorTag.replace('_', ' ') }
        )
    } else null
    val assets = buildList {
        if (previewUrl.isNotBlank()) {
            add(MediaVariant(MediaVariantRole.PREVIEW, previewUrl, width, height))
        }
        pageUrls.firstOrNull()?.takeIf { it.isNotBlank() }?.let { sample ->
            add(MediaVariant(MediaVariantRole.SAMPLE, sample, width, height))
        }
        pageUrls.lastOrNull()?.takeIf { it.isNotBlank() }?.let { orig ->
            add(MediaVariant(MediaVariantRole.ORIGINAL, orig, width, height))
        }
    }
    val unified = UnifiedArtwork(
        key = key,
        title = title,
        authors = listOfNotNull(authorRef?.let { ArtworkAuthorRef(name = it.effectiveQueryTag()) }),
        mediaAssets = assets,
        tags = tags,
        rating = rating,
        score = score,
        favoriteCount = favoriteCount,
        sourceUrl = sourceUrl,
        pageCount = pageCount
    )
    return PtiloArtworkItem(
        key = key,
        title = title.ifBlank { "$sourceDisplayName #${key.nativeId}" },
        author = authorRef,
        width = width.coerceAtLeast(1),
        height = height.coerceAtLeast(1),
        pageCount = pageCount.coerceAtLeast(1),
        previewUrl = previewUrl,
        pageUrls = pageUrls.ifEmpty { listOfNotNull(previewUrl.takeIf { it.isNotBlank() }) },
        tags = tags,
        mediaType = mediaType.ifBlank { "illust" },
        capabilities = capabilities,
        pixivMeta = null,
        booruMeta = PtiloBooruMeta(
            sourceDisplayName = sourceDisplayName.ifBlank { siteConfig?.displayName ?: key.sourceId },
            rating = rating,
            score = score,
            favoriteCount = favoriteCount,
            sourceUrl = sourceUrl,
            pixivOriginIllustId = unified.extractPixivIllustId(),
            siteConfig = siteConfig,
            unifiedArtwork = unified
        ),
        mediaHeaders = mediaHeaders,
        isBookmarked = true
    )
}
