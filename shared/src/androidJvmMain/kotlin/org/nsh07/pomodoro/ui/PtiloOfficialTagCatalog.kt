package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getAllIllustBookmarkTags
import org.ptilo.core.application.getAllNovelBookmarkTags
import kotlin.coroutines.coroutineContext

internal data class OfficialTagShelf(val accountId: Long, val novel: Boolean, val visibility: String)

private val catalogVersions = MutableStateFlow<Map<OfficialTagShelf, Int>>(emptyMap())

internal fun invalidateOfficialTagShelf(shelf: OfficialTagShelf) {
    catalogVersions.update { it + (shelf to ((it[shelf] ?: 0) + 1)) }
}

internal data class OfficialTagCatalogState(
    val tags: List<BookmarkTagItem> = emptyList(),
    val loading: Boolean = false,
    val retry: (() -> Unit)? = null
)

@Composable
internal fun rememberOfficialTagShelf(
    pixiv: PixivUseCases?,
    shelf: OfficialTagShelf?,
    enabled: Boolean
): OfficialTagCatalogState {
    val versions by catalogVersions.collectAsState()
    val version = shelf?.let { versions[it] }
    var retry by remember(pixiv, shelf) { mutableIntStateOf(0) }
    var state by remember(pixiv, shelf) {
        mutableStateOf(OfficialTagCatalogState(loading = pixiv != null && shelf != null))
    }
    LaunchedEffect(pixiv, shelf, enabled, version, retry) {
        if (!enabled || pixiv == null || shelf == null) return@LaunchedEffect
        state = state.copy(loading = true, retry = null)
        try {
            state = OfficialTagCatalogState(pixiv.readOfficialTagCatalog(shelf))
        } catch (e: Exception) {
            ensureActive()
            state = state.copy(loading = false, retry = { retry++ })
        }
    }
    return state
}

internal suspend fun PixivUseCases.readOfficialTagCatalog(shelf: OfficialTagShelf): List<BookmarkTagItem> {
    var cursor: String? = null
    val seen = mutableSetOf<String>()
    val tags = linkedMapOf<String, BookmarkTagItem>()
    do {
        val response = if (shelf.novel) getAllNovelBookmarkTags(shelf.visibility, cursor)
            else getAllIllustBookmarkTags(shelf.visibility, cursor)
        coroutineContext.ensureActive()
        val page = response.data ?: error(response.error?.message ?: "加载收藏标签失败")
        // A page may finish just after the user switches accounts; never show it under the old account.
        check(response.meta?.activeUserId == shelf.accountId) { "Pixiv 账号已切换" }
        page.items.forEach { tags[it.name] = BookmarkTagItem(it.name, it.count) }
        cursor = page.nextCursor?.also { check(seen.add(it)) { "Pixiv 返回了重复的收藏标签分页位置" } }
    } while (cursor != null)
    return tags.values.toList()
}

internal fun mergeOfficialTagShelves(vararg shelves: List<BookmarkTagItem>): List<BookmarkTagItem> {
    val counts = mutableMapOf<String, Int>()
    for (tags in shelves) for (tag in tags) {
        counts[tag.name] = (counts[tag.name] ?: 0) + tag.count
    }
    return counts.map { (name, count) -> BookmarkTagItem(name, count) }
        .sortedWith(compareByDescending<BookmarkTagItem> { it.count }.thenBy { it.name })
}
