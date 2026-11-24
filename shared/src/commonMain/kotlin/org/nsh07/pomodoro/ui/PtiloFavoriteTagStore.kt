package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CompletableDeferred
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
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.sync.FavoriteTagSyncStore
import org.ptilo.infrastructure.sync.SyncedFavoriteTag
import org.ptilo.infrastructure.sync.mergeFavoriteTags

private const val FAVORITE_TAGS_PREF = "ptilo_favorite_tags"
private const val FAVORITE_TAGS_SYNC_PREF = "ptilo_favorite_tags_sync_v1"

/** Local tag shortcuts, independent of the tags used to organize Pixiv bookmarks. */
object PtiloFavoriteTagStore : FavoriteTagSyncStore {
    private val _tags = MutableStateFlow<Map<String, String>>(emptyMap())
    val tags = _tags.asStateFlow()
    private sealed interface Command
    private data class Change(val source: TagFavoriteSource?, val apply: (Map<String, String>) -> Map<String, String>) : Command
    private data class Capture(val reply: CompletableDeferred<List<SyncedFavoriteTag>>) : Command
    private data class Merge(val remote: List<SyncedFavoriteTag>, val reply: CompletableDeferred<Unit>) : Command
    private val changes = Channel<Command>(Channel.UNLIMITED)

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val preferences = KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PreferenceRepository>()
            _tags.value = runCatching {
                val saved = preferences?.getStringPreference(FAVORITE_TAGS_PREF) ?: return@runCatching emptyMap()
                updateFavoriteTagNames(emptyMap(), Json.decodeFromString<List<String>>(saved), favorite = true)
            }.getOrDefault(emptyMap())
            var records = runCatching {
                preferences?.getStringPreference(FAVORITE_TAGS_SYNC_PREF)
                    ?.let { Json.decodeFromString<List<SyncedFavoriteTag>>(it) }.orEmpty()
            }.getOrDefault(emptyList())
            val knownKeys = records.mapTo(hashSetOf()) { it.key }
            records = records + _tags.value.filterKeys { it !in knownKeys }.map { (key, name) ->
                SyncedFavoriteTag(key, name, 0L)
            }
            suspend fun persist() {
                preferences?.saveStringPreference(FAVORITE_TAGS_PREF, Json.encodeToString(_tags.value.values.toList()))
                preferences?.saveStringPreference(FAVORITE_TAGS_SYNC_PREF, Json.encodeToString(records))
            }
            for (command in changes) {
                try {
                    when (command) {
                        is Capture -> command.reply.complete(records)
                        is Merge -> {
                            records = mergeFavoriteTags(records, command.remote).orEmpty()
                            _tags.value = records.filterNot { it.deleted }.associate { it.key to it.name }
                            persist()
                            command.reply.complete(Unit)
                        }
                        is Change -> {
                            val current = _tags.value
                            val next = command.apply(current)
                            if (next == current) continue
                            runCatching {
                                command.source?.let { PtiloTagRepresentativeStore.capture(it, next.keys - current.keys) }
                                val removed = current.keys - next.keys
                                if (removed.isNotEmpty()) PtiloTagRepresentativeStore.forgetLocal(removed)
                            }
                            val changed = (current.keys + next.keys).filter { current[it] != next[it] }
                            val previous = records.associateBy { it.key }
                            val updated = changed.map { key ->
                                SyncedFavoriteTag(key, next[key] ?: current.getValue(key),
                                    maxOf(currentTimeMillis(), (previous[key]?.updatedAt ?: 0L) + 1), key !in next)
                            }
                            records = mergeFavoriteTags(records, updated).orEmpty()
                            _tags.value = next
                            persist()
                        }
                    }
                } catch (error: Exception) {
                    when (command) {
                        is Capture -> command.reply.completeExceptionally(error)
                        is Merge -> command.reply.completeExceptionally(error)
                        is Change -> Unit
                    }
                }
            }
        }
    }

    override suspend fun capture(): List<SyncedFavoriteTag> {
        val reply = CompletableDeferred<List<SyncedFavoriteTag>>()
        changes.send(Capture(reply))
        return reply.await()
    }

    override suspend fun merge(remote: List<SyncedFavoriteTag>) {
        val reply = CompletableDeferred<Unit>()
        changes.send(Merge(remote, reply))
        reply.await()
    }

    internal fun toggle(tag: String, source: TagFavoriteSource? = null) {
        changes.trySend(Change(source) { current ->
            updateFavoriteTagNames(current, listOf(tag), favorite = normalizeTagKey(tag) !in current)
        })
    }

    internal fun setFavorite(tags: List<String>, favorite: Boolean, source: TagFavoriteSource? = null) {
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
