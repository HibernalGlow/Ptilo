package org.nsh07.pomodoro.ui

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.mp.KoinPlatformTools
import org.nsh07.pomodoro.data.PreferenceRepository
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.listOfficialIllustBookmarks
import org.ptilo.core.application.listOfficialNovelBookmarks
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorRepository
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorIllustPayload
import org.ptilo.core.domain.mirror.MirrorNovelPayload
import org.ptilo.core.domain.mirror.MirrorRestrict
import kotlin.coroutines.coroutineContext

@Serializable
internal data class TagRepresentative(
    val workId: Long?, val title: String, val image: String, val novel: Boolean, val origin: Origin
) {
    enum class Origin(val label: String, val badgeLabel: String, val isUserBookmarked: Boolean) {
        BOOKMARK("我的收藏作品", "我的收藏", true),
        SAVED_FROM("收藏时的作品", "收藏来源", false),
        TRENDING("热门标签封面", "热门", false),
        POPULAR("热门推荐", "热门", false)
    }
}

internal fun IllustSummaryDto.tagRepresentative(origin: TagRepresentative.Origin) =
    TagRepresentative(id, title, previewUrl, false, origin)

internal fun NovelSummaryDto.tagRepresentative(origin: TagRepresentative.Origin) =
    TagRepresentative(id, title, coverUrl, true, origin)

internal data class TagFavoriteSource(val accountId: Long?, val work: TagRepresentative)
internal val LocalTagFavoriteSource = staticCompositionLocalOf<TagFavoriteSource?> { null }

@Serializable
private data class RepresentativeCacheEntry(val item: TagRepresentative?, val writtenAt: Long)

/**
 * Pure resolution pipeline: always prioritizes the user's own bookmarked works first,
 * then captured favorite-source works, and falls back to trending/popular works when none exist.
 */
internal suspend fun resolveTagRepresentativeOrder(
    official: Boolean,
    captured: TagRepresentative?,
    findOfficialBookmark: suspend () -> TagRepresentative?,
    findMirroredBookmark: suspend () -> TagRepresentative?,
    findTrending: () -> TagRepresentative?,
    findPopular: suspend () -> TagRepresentative?
): TagRepresentative? {
    val bookmarked = if (official) {
        findOfficialBookmark() ?: findMirroredBookmark()
    } else {
        findMirroredBookmark() ?: findOfficialBookmark()
    }
    if (bookmarked != null) return bookmarked
    if (!official && captured != null) return captured
    return findTrending() ?: findPopular()
}

/** Stores metadata only. Official private shelves and captures are isolated by Pixiv account. */
internal object PtiloTagRepresentativeStore {
    private const val PREF = "ptilo_tag_representatives_v2"
    private const val DAY_MS = 86_400_000L
    private val payloadJson = Json { ignoreUnknownKeys = true }
    private val storage = Mutex()
    private val requestSemaphore = Semaphore(permits = 3)
    private var entries: Map<String, RepresentativeCacheEntry>? = null
    private val trending = kotlinx.coroutines.flow.MutableStateFlow<Map<String, TrendingTagDto>>(emptyMap())

    fun rememberTrending(tags: List<TrendingTagDto>) {
        trending.value = tags.associateBy { normalizeTagKey(it.tag) }
    }

    private fun preferences() = KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PreferenceRepository>()
    private fun mirrorRepository() = KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<BookmarkMirrorRepository>()

    private suspend fun read(): Map<String, RepresentativeCacheEntry> {
        entries?.let { return it }
        val saved = preferences()?.getStringPreference(PREF)
        return saved?.let { runCatching { Json.decodeFromString<Map<String, RepresentativeCacheEntry>>(it) }.getOrNull() }
            .orEmpty().also { entries = it }
    }

    private suspend fun write(state: Map<String, RepresentativeCacheEntry>) {
        entries = state
        preferences()?.saveStringPreference(PREF, Json.encodeToString(state))
    }

    private fun localKey(accountId: Long?, name: String) = "local:${accountId ?: 0}:${normalizeTagKey(name)}"
    private fun cacheKey(accountId: Long?, name: String, official: Boolean, novel: Boolean, restrict: String) =
        if (official) "pixiv:$accountId:$novel:$restrict:$name"
        else "local:${accountId ?: 0}:$novel:$restrict:${normalizeTagKey(name)}"

    /** Synchronous in-memory cache lookup for flicker-free first-frame previews. */
    fun peek(accountId: Long?, name: String, official: Boolean, novel: Boolean, restrict: String): TagRepresentative? {
        val current = entries ?: return null
        return current[cacheKey(accountId, name, official, novel, restrict)]?.item
            ?: if (!official) current[localKey(accountId, name)]?.item else null
    }

    suspend fun capture(source: TagFavoriteSource, keys: Set<String>) = storage.withLock {
        val next = read().toMutableMap()
        for (key in keys) next[localKey(source.accountId, key)] = RepresentativeCacheEntry(source.work, currentTimeMillis())
        write(next)
    }

    suspend fun forgetLocal(keys: Set<String>) = storage.withLock {
        write(read().filterKeys { !it.startsWith("local:") || it.substringAfterLast(':') !in keys })
    }

    suspend fun resolve(
        pixiv: PixivUseCases?, accountId: Long?, name: String, official: Boolean, novel: Boolean, restrict: String
    ): TagRepresentative? {
        val key = cacheKey(accountId, name, official, novel, restrict)
        val capturedKey = if (official) null else localKey(accountId, name)
        val (cached, captured) = storage.withLock {
            val state = read()
            state[key] to capturedKey?.let { state[it]?.item?.takeIf { item -> item.origin == TagRepresentative.Origin.SAVED_FROM } }
        }
        val now = currentTimeMillis()
        if (cached != null) {
            val ttl = when (cached.item?.origin) {
                TagRepresentative.Origin.BOOKMARK -> if (official) DAY_MS else 7 * DAY_MS
                TagRepresentative.Origin.SAVED_FROM -> 7 * DAY_MS
                else -> DAY_MS
            }
            if (now - cached.writtenAt < ttl) {
                if (cached.item?.origin?.isUserBookmarked != true) {
                    val freshMirror = findFromMirror(mirrorRepository(), accountId, name, novel, restrict)
                    if (freshMirror != null) {
                        storage.withLock {
                            val state = read()
                            write(state + (key to RepresentativeCacheEntry(freshMirror, now)))
                        }
                        return freshMirror
                    }
                }
                return cached.item
            }
        }

        return requestSemaphore.withPermit {
            val resolved = resolveTagRepresentativeOrder(
                official = official,
                captured = captured,
                findOfficialBookmark = { findFromOfficialBookmarks(pixiv, accountId, name, official, novel, restrict) },
                findMirroredBookmark = { findFromMirror(mirrorRepository(), accountId, name, novel, restrict) },
                findTrending = {
                    if (novel) null
                    else trending.value[normalizeTagKey(name)]?.takeIf { it.previewUrl.isNotBlank() }?.let { hit ->
                        TagRepresentative(
                            hit.workId, hit.workTitle.ifBlank { hit.tag }, hit.previewUrl, false,
                            TagRepresentative.Origin.TRENDING
                        )
                    }
                },
                findPopular = { findFromPopular(pixiv, name, novel) }
            )
            coroutineContext.ensureActive()
            storage.withLock {
                val state = read()
                val chosen = resolved ?: cached?.item
                val stamped = (state + (key to RepresentativeCacheEntry(chosen, currentTimeMillis())))
                val (captures, other) = stamped.entries.partition { it.value.item?.origin == TagRepresentative.Origin.SAVED_FROM }
                write((captures + other.sortedByDescending { it.value.writtenAt }.take(400)).associate { it.key to it.value })
                chosen
            }
        }
    }

    private suspend fun findFromOfficialBookmarks(
        pixiv: PixivUseCases?, accountId: Long?, name: String, official: Boolean, novel: Boolean, restrict: String
    ): TagRepresentative? {
        if (pixiv == null || accountId == null) return null
        val restricts = if (official) {
            listOf(restrict)
        } else {
            val other = if (restrict == "private") "public" else "private"
            listOf(restrict, other)
        }
        for (targetRestrict in restricts) {
            val hit = if (novel) {
                pixiv.listOfficialNovelBookmarks(targetRestrict, name, limit = 1).data
                    ?.items?.firstOrNull { it.coverUrl.isNotBlank() }
                    ?.tagRepresentative(TagRepresentative.Origin.BOOKMARK)
            } else {
                pixiv.listOfficialIllustBookmarks(targetRestrict, name, limit = 1).data
                    ?.items?.firstOrNull { it.previewUrl.isNotBlank() }
                    ?.tagRepresentative(TagRepresentative.Origin.BOOKMARK)
            }
            if (hit != null) return hit
        }
        return null
    }

    private suspend fun findFromMirror(
        mirror: BookmarkMirrorRepository?, accountId: Long?, name: String, novel: Boolean, restrict: String
    ): TagRepresentative? {
        if (mirror == null || accountId == null) return null
        val contentType = if (novel) MirrorContentType.NOVEL else MirrorContentType.ILLUST
        val primaryRestrict = MirrorRestrict.ofApiValue(restrict)
        val secondaryRestrict = if (primaryRestrict == MirrorRestrict.PUBLIC) MirrorRestrict.PRIVATE else MirrorRestrict.PUBLIC
        for (shelfRestrict in listOf(primaryRestrict, secondaryRestrict)) {
            val shelf = BookmarkShelf(accountId, contentType, shelfRestrict)
            val row = runCatching {
                mirror.queryRows(
                    BookmarkFilter(shelfKey = shelf.key, tagNames = listOf(name), sort = BookmarkSort.BOOKMARK_NEWEST),
                    limit = 1,
                    offset = 0
                ).firstOrNull()
            }.getOrNull() ?: continue
            if (novel) {
                val payload = runCatching { payloadJson.decodeFromString<MirrorNovelPayload>(row.payloadJson) }.getOrNull()
                val image = payload?.coverUrl.orEmpty()
                if (image.isNotBlank()) {
                    return TagRepresentative(row.targetId, row.title.ifBlank { name }, image, true, TagRepresentative.Origin.BOOKMARK)
                }
            } else {
                val payload = runCatching { payloadJson.decodeFromString<MirrorIllustPayload>(row.payloadJson) }.getOrNull()
                val image = payload?.previewUrl?.ifBlank { payload.pageUrls.firstOrNull().orEmpty() }.orEmpty()
                if (image.isNotBlank()) {
                    return TagRepresentative(row.targetId, row.title.ifBlank { name }, image, false, TagRepresentative.Origin.BOOKMARK)
                }
            }
        }
        return null
    }

    private suspend fun findFromPopular(
        pixiv: PixivUseCases?, name: String, novel: Boolean
    ): TagRepresentative? {
        if (pixiv == null) return null
        return if (novel) {
            pixiv.searchNovels(name, sort = SearchSortType.POPULAR_DESC, limit = 1, filterMuted = true)
                .data?.items?.firstOrNull { it.coverUrl.isNotBlank() }
                ?.tagRepresentative(TagRepresentative.Origin.POPULAR)
        } else {
            val exact = pixiv.searchIllustrations(
                name, sort = SearchSortType.POPULAR_DESC,
                searchTarget = SearchTargetType.EXACT_MATCH_FOR_TAGS, limit = 1, filterMuted = true
            ).data?.items?.firstOrNull { it.previewUrl.isNotBlank() }
            val chosen = exact ?: pixiv.searchIllustrations(
                name, sort = SearchSortType.POPULAR_DESC,
                searchTarget = SearchTargetType.PARTIAL_MATCH_FOR_TAGS, limit = 1, filterMuted = true
            ).data?.items?.firstOrNull { it.previewUrl.isNotBlank() }
            chosen?.tagRepresentative(TagRepresentative.Origin.POPULAR)
        }
    }

    suspend fun forgetOfficial(accountId: Long, novel: Boolean, restrict: String, name: String) = storage.withLock {
        write(read() - cacheKey(accountId, name, official = true, novel = novel, restrict = restrict))
    }
}
