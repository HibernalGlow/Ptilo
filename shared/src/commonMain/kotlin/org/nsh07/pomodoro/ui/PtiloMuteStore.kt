package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatformTools
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis

sealed class MuteReason {
    abstract val description: String

    data class TagMuted(val tag: String) : MuteReason() {
        override val description: String = "标签「$tag」"
    }

    data class UserMuted(val userId: Long, val userName: String) : MuteReason() {
        override val description: String = "画师「$userName」(UID: $userId)"
    }

    data class WorkMuted(val workId: Long, val title: String) : MuteReason() {
        override val description: String = "作品「${title.ifBlank { "ID: $workId" }}」"
    }
}

data class MutedTag(
    val tag: String,
    val createdAt: Long = currentTimeMillis()
)

data class MutedUser(
    val userId: Long,
    val userName: String,
    val createdAt: Long = currentTimeMillis()
)

data class MutedWork(
    val workId: Long,
    val title: String,
    val createdAt: Long = currentTimeMillis()
)

/**
 * 跨平台统一屏蔽状态中心（Android 走 Room 3 KMP，Desktop 走 `~/.ptilo/ptilo.db`）：
 * 通过 Koin 中的 `MuteRepository` 持久化，不直接耦合 JDBC。
 */
object PtiloMuteStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _mutedTags = MutableStateFlow<List<MutedTag>>(emptyList())
    val mutedTags: StateFlow<List<MutedTag>> = _mutedTags.asStateFlow()

    private val _mutedUsers = MutableStateFlow<List<MutedUser>>(emptyList())
    val mutedUsers: StateFlow<List<MutedUser>> = _mutedUsers.asStateFlow()

    private val _mutedWorks = MutableStateFlow<List<MutedWork>>(emptyList())
    val mutedWorks: StateFlow<List<MutedWork>> = _mutedWorks.asStateFlow()

    private fun repo(): MuteRepository? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<MuteRepository>() }.getOrNull()

    init {
        reloadAll()
    }

    fun reloadAll() {
        scope.launch {
            val r = repo() ?: return@launch
            runCatching {
                _mutedTags.value = r.getMutedTags().map { MutedTag(it.tagName, it.createdAt) }
                _mutedUsers.value = r.getMutedUsers().map { MutedUser(it.userId, it.userName, it.createdAt) }
                _mutedWorks.value = r.getMutedWorks().map { MutedWork(it.workId, it.title, it.createdAt) }
            }
        }
    }

    fun isTagMuted(tag: String): Boolean {
        val trimmed = tag.trim().lowercase()
        if (trimmed.isEmpty()) return false
        return _mutedTags.value.any { it.tag.trim().lowercase() == trimmed }
    }

    fun isUserMuted(userId: Long): Boolean = _mutedUsers.value.any { it.userId == userId }

    fun isWorkMuted(workId: Long): Boolean = _mutedWorks.value.any { it.workId == workId }

    fun checkMuteReason(illust: IllustSummaryDto): MuteReason? {
        if (isWorkMuted(illust.id)) {
            PtiloArtistStatusStore.recordMutedWorkAuthor(illust.authorId)
            val title = _mutedWorks.value.find { it.workId == illust.id }?.title ?: illust.title
            return MuteReason.WorkMuted(illust.id, title)
        }
        if (isUserMuted(illust.authorId)) {
            val name = _mutedUsers.value.find { it.userId == illust.authorId }?.userName ?: illust.authorName
            return MuteReason.UserMuted(illust.authorId, name)
        }
        for (tag in illust.tags) {
            if (isTagMuted(tag)) {
                PtiloArtistStatusStore.recordMutedWorkAuthor(illust.authorId)
                return MuteReason.TagMuted(tag)
            }
        }
        for (detail in illust.tagDetails) {
            if (isTagMuted(detail.name)) {
                PtiloArtistStatusStore.recordMutedWorkAuthor(illust.authorId)
                return MuteReason.TagMuted(detail.name)
            }
            val translated = detail.translatedName
            if (!translated.isNullOrBlank() && isTagMuted(translated)) {
                PtiloArtistStatusStore.recordMutedWorkAuthor(illust.authorId)
                return MuteReason.TagMuted(translated)
            }
        }
        return null
    }

    fun checkNovelMuteReason(novel: NovelSummaryDto): MuteReason? {
        if (isWorkMuted(novel.id)) {
            val title = _mutedWorks.value.find { it.workId == novel.id }?.title ?: novel.title
            return MuteReason.WorkMuted(novel.id, title)
        }
        if (isUserMuted(novel.authorId)) {
            val name = _mutedUsers.value.find { it.userId == novel.authorId }?.userName ?: novel.authorName
            return MuteReason.UserMuted(novel.authorId, name)
        }
        for (tag in novel.tags) {
            if (isTagMuted(tag)) {
                return MuteReason.TagMuted(tag)
            }
        }
        return null
    }

    fun muteTag(tag: String) {
        val cleanTag = tag.trim()
        if (cleanTag.isBlank()) return
        _mutedTags.value = (listOf(MutedTag(cleanTag)) + _mutedTags.value.filterNot { it.tag.equals(cleanTag, ignoreCase = true) })
        scope.launch { runCatching { repo()?.addMuteTag(cleanTag) } }
    }

    fun unmuteTag(tag: String) {
        val cleanTag = tag.trim()
        _mutedTags.value = _mutedTags.value.filterNot { it.tag.equals(cleanTag, ignoreCase = true) }
        scope.launch { runCatching { repo()?.removeMuteTag(cleanTag) } }
    }

    fun muteUser(userId: Long, userName: String) {
        _mutedUsers.value = (listOf(MutedUser(userId, userName)) + _mutedUsers.value.filterNot { it.userId == userId })
        scope.launch { runCatching { repo()?.addMuteUser(userId, userName) } }
    }

    fun unmuteUser(userId: Long) {
        _mutedUsers.value = _mutedUsers.value.filterNot { it.userId == userId }
        scope.launch { runCatching { repo()?.removeMuteUser(userId) } }
    }

    fun muteWork(workId: Long, title: String) {
        _mutedWorks.value = (listOf(MutedWork(workId, title)) + _mutedWorks.value.filterNot { it.workId == workId })
        scope.launch { runCatching { repo()?.addMuteWork(workId, "illust", title) } }
    }

    fun unmuteWork(workId: Long) {
        _mutedWorks.value = _mutedWorks.value.filterNot { it.workId == workId }
        scope.launch { runCatching { repo()?.removeMuteWork(workId, "illust") } }
    }

    fun clearAllTags() {
        val snapshot = _mutedTags.value
        _mutedTags.value = emptyList()
        scope.launch { snapshot.forEach { runCatching { repo()?.removeMuteTag(it.tag) } } }
    }

    fun clearAllUsers() {
        val snapshot = _mutedUsers.value
        _mutedUsers.value = emptyList()
        scope.launch { snapshot.forEach { runCatching { repo()?.removeMuteUser(it.userId) } } }
    }

    fun clearAllWorks() {
        val snapshot = _mutedWorks.value
        _mutedWorks.value = emptyList()
        scope.launch { snapshot.forEach { runCatching { repo()?.removeMuteWork(it.workId, "illust") } } }
    }
}

internal fun filterMutedIllusts(
    items: List<IllustSummaryDto>,
    settings: PtiloSettings,
    context: MuteFilterContext?,
    mutedTags: List<MutedTag> = PtiloMuteStore.mutedTags.value,
    mutedUsers: List<MutedUser> = PtiloMuteStore.mutedUsers.value,
    mutedWorks: List<MutedWork> = PtiloMuteStore.mutedWorks.value
): List<IllustSummaryDto> {
    if (context == null || items.isEmpty() || !settings.browsing.muteFilter.isEnabledFor(context)) return items
    if (mutedTags.isEmpty() && mutedUsers.isEmpty() && mutedWorks.isEmpty()) return items
    val tagSet = mutedTags.mapTo(hashSetOf()) { it.tag.trim().lowercase() }
    val userSet = mutedUsers.mapTo(hashSetOf()) { it.userId }
    val workSet = mutedWorks.mapTo(hashSetOf()) { it.workId }
    return items.filterNot { illust ->
        illust.id in workSet ||
            illust.authorId in userSet ||
            illust.tags.any { it.trim().lowercase() in tagSet } ||
            illust.tagDetails.any { detail ->
                detail.name.trim().lowercase() in tagSet ||
                    (!detail.translatedName.isNullOrBlank() && detail.translatedName!!.trim().lowercase() in tagSet)
            }
    }
}

internal fun filterMutedNovels(
    items: List<NovelSummaryDto>,
    settings: PtiloSettings,
    context: MuteFilterContext?,
    mutedTags: List<MutedTag> = PtiloMuteStore.mutedTags.value,
    mutedUsers: List<MutedUser> = PtiloMuteStore.mutedUsers.value,
    mutedWorks: List<MutedWork> = PtiloMuteStore.mutedWorks.value
): List<NovelSummaryDto> {
    if (context == null || items.isEmpty() || !settings.browsing.muteFilter.isEnabledFor(context)) return items
    if (mutedTags.isEmpty() && mutedUsers.isEmpty() && mutedWorks.isEmpty()) return items
    val tagSet = mutedTags.mapTo(hashSetOf()) { it.tag.trim().lowercase() }
    val userSet = mutedUsers.mapTo(hashSetOf()) { it.userId }
    val workSet = mutedWorks.mapTo(hashSetOf()) { it.workId }
    return items.filterNot { novel ->
        novel.id in workSet ||
            novel.authorId in userSet ||
            novel.tags.any { it.trim().lowercase() in tagSet }
    }
}

@Composable
internal fun rememberFilteredIllusts(
    items: List<IllustSummaryDto>,
    settings: PtiloSettings,
    context: MuteFilterContext?
): List<IllustSummaryDto> {
    if (context == null || !settings.browsing.muteFilter.isEnabledFor(context)) return items
    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    val mutedWorks by PtiloMuteStore.mutedWorks.collectAsState()
    return remember(items, settings.browsing.muteFilter, context, mutedTags, mutedUsers, mutedWorks) {
        filterMutedIllusts(items, settings, context, mutedTags, mutedUsers, mutedWorks)
    }
}

@Composable
internal fun rememberFilteredNovelEntries(
    entries: List<org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry>,
    settings: PtiloSettings,
    context: MuteFilterContext?
): List<org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry> {
    if (context == null || !settings.browsing.muteFilter.isEnabledFor(context)) return entries
    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    val mutedWorks by PtiloMuteStore.mutedWorks.collectAsState()
    return remember(entries, settings.browsing.muteFilter, context, mutedTags, mutedUsers, mutedWorks) {
        if (mutedTags.isEmpty() && mutedUsers.isEmpty() && mutedWorks.isEmpty()) entries
        else {
            val allowedIds = filterMutedNovels(entries.map { it.novel }, settings, context, mutedTags, mutedUsers, mutedWorks)
                .mapTo(hashSetOf()) { it.id }
            entries.filter { it.novel.id in allowedIds }
        }
    }
}
