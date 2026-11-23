package org.nsh07.pomodoro.ui

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

@Serializable
internal data class TagRepresentative(
    val workId: Long?, val title: String, val image: String, val novel: Boolean, val origin: Origin
) {
    enum class Origin(val label: String) {
        SAVED_FROM("收藏时的作品"), TRENDING("热门标签封面"), POPULAR("热度推荐"), BOOKMARK("分类内的收藏作品")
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

/** Stores metadata only. Official private shelves and captures are isolated by Pixiv account. */
internal object PtiloTagRepresentativeStore {
    private const val PREF = "ptilo_tag_representatives_v1"
    private const val DAY_MS = 86_400_000L
    private val storage = Mutex()
    private val requests = Mutex()
    private var entries: Map<String, RepresentativeCacheEntry>? = null
    private val trending = kotlinx.coroutines.flow.MutableStateFlow<Map<String, TrendingTagDto>>(emptyMap())

    fun rememberTrending(tags: List<TrendingTagDto>) {
        trending.value = tags.associateBy { normalizeTagKey(it.tag) }
    }

    private fun preferences() = KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PreferenceRepository>()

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

    suspend fun capture(source: TagFavoriteSource, keys: Set<String>) = storage.withLock {
        val next = read().toMutableMap()
        for (key in keys) next[localKey(source.accountId, key)] = RepresentativeCacheEntry(source.work, currentTimeMillis())
        write(next)
    }

    suspend fun forgetLocal(keys: Set<String>) = storage.withLock {
        write(read().filterKeys { !it.startsWith("local:") || it.substringAfter(':').substringAfter(':') !in keys })
    }

    suspend fun resolve(
        pixiv: PixivUseCases?, accountId: Long?, name: String, official: Boolean, novel: Boolean, restrict: String
    ): TagRepresentative? = requests.withLock {
        val key = if (official) "pixiv:$accountId:$novel:$restrict:$name" else localKey(accountId, name)
        val cached = storage.withLock { read()[key] }
        if (cached != null && (cached.item?.origin == TagRepresentative.Origin.SAVED_FROM ||
                    currentTimeMillis() - cached.writtenAt < if (cached.item == null || official) DAY_MS else 30 * DAY_MS)) {
            return@withLock cached.item
        }
        if (pixiv == null || accountId == null) return@withLock cached?.item
        val item = if (official) {
            if (novel) pixiv.listOfficialNovelBookmarks(restrict, name, limit = 1).data
                ?.items?.firstOrNull()?.tagRepresentative(TagRepresentative.Origin.BOOKMARK)
            else pixiv.listOfficialIllustBookmarks(restrict, name, limit = 1).data
                ?.items?.firstOrNull()?.tagRepresentative(TagRepresentative.Origin.BOOKMARK)
        } else {
            val hit = trending.value[normalizeTagKey(name)]?.takeIf { it.previewUrl.isNotBlank() }
            if (hit != null) TagRepresentative(
                hit.workId, hit.workTitle.ifBlank { hit.tag }, hit.previewUrl, false, TagRepresentative.Origin.TRENDING
            )
            else pixiv.searchIllustrations(name, sort = SearchSortType.POPULAR_DESC,
                searchTarget = SearchTargetType.EXACT_MATCH_FOR_TAGS, limit = 1, filterMuted = true)
                .data?.items?.firstOrNull()?.tagRepresentative(TagRepresentative.Origin.POPULAR)
        }
        coroutineContext.ensureActive()
        storage.withLock {
            val state = read()
            val capture = state[key]?.item?.takeIf { it.origin == TagRepresentative.Origin.SAVED_FROM }
            if (capture != null) capture else {
                val chosen = item ?: cached?.item
                val stamped = (state + (key to RepresentativeCacheEntry(chosen, currentTimeMillis())))
                val (captures, other) = stamped.entries.partition { it.value.item?.origin == TagRepresentative.Origin.SAVED_FROM }
                write((captures + other.sortedByDescending { it.value.writtenAt }.take(400)).associate { it.key to it.value })
                chosen
            }
        }
    }

    suspend fun forgetOfficial(accountId: Long, novel: Boolean, restrict: String, name: String) = storage.withLock {
        write(read() - "pixiv:$accountId:$novel:$restrict:$name")
    }
}
