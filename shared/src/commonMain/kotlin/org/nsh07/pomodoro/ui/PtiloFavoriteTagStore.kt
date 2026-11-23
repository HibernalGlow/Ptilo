package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.mp.KoinPlatformTools
import org.nsh07.pomodoro.data.PreferenceRepository

private const val FAVORITE_TAGS_PREF = "ptilo_favorite_tags"

/** Local tag shortcuts, independent of the tags used to organize Pixiv bookmarks. */
internal object PtiloFavoriteTagStore {
    private val _tags = MutableStateFlow<Map<String, String>>(emptyMap())
    val tags = _tags.asStateFlow()
    private data class Change(val source: TagFavoriteSource?, val apply: (Map<String, String>) -> Map<String, String>)
    private val changes = Channel<Change>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val preferences = KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PreferenceRepository>()
            _tags.value = runCatching {
                val saved = preferences?.getStringPreference(FAVORITE_TAGS_PREF) ?: return@runCatching emptyMap()
                updateFavoriteTagNames(emptyMap(), Json.decodeFromString<List<String>>(saved), favorite = true)
            }.getOrDefault(emptyMap())
            // Apply single and bulk mutations in order, after the initial load.
            for (change in changes) {
                val current = _tags.value
                val next = change.apply(current)
                if (next == current) continue
                runCatching {
                    change.source?.let { PtiloTagRepresentativeStore.capture(it, next.keys - current.keys) }
                    val removed = current.keys - next.keys
                    if (removed.isNotEmpty()) PtiloTagRepresentativeStore.forgetLocal(removed)
                }
                _tags.value = next
                runCatching { preferences?.saveStringPreference(FAVORITE_TAGS_PREF, Json.encodeToString(next.values.toList())) }
            }
        }
    }

    fun toggle(tag: String, source: TagFavoriteSource? = null) {
        changes.trySend(Change(source) { current ->
            updateFavoriteTagNames(current, listOf(tag), favorite = normalizeTagKey(tag) !in current)
        })
    }

    fun setFavorite(tags: List<String>, favorite: Boolean, source: TagFavoriteSource? = null) {
        changes.trySend(Change(source) { current -> updateFavoriteTagNames(current, tags, favorite) })
    }
}

/** Keep the original search term; use normalized keys only for identity and matching. */
internal fun updateFavoriteTagNames(
    current: Map<String, String>,
    tags: List<String>,
    favorite: Boolean
): Map<String, String> = current.toMutableMap().apply {
    for (tag in tags) {
        val name = tag.trim().trimStart('#').trim()
        val key = normalizeTagKey(name)
        if (key.isEmpty()) continue
        if (favorite) {
            if (key !in this) put(key, name)
        } else {
            remove(key)
        }
    }
}
