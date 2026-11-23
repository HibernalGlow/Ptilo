package org.nsh07.pomodoro.ui

import kotlinx.coroutines.ensureActive
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getAllIllustBookmarkTags
import org.ptilo.core.application.getAllNovelBookmarkTags
import kotlin.coroutines.coroutineContext

internal suspend fun PixivUseCases.readOfficialTagCatalog(type: String, visibility: String): List<BookmarkTagItem> {
    val types = if (type == "all") listOf("illust", "novel") else listOf(type)
    val visibilities = if (visibility == "all") listOf("public", "private") else listOf(visibility)
    val counts = linkedMapOf<String, Int>()
    for (kind in types) for (restrict in visibilities) {
        var cursor: String? = null
        val seen = mutableSetOf<String>()
        val shelf = mutableMapOf<String, Int>()
        do {
            val response = if (kind == "novel") getAllNovelBookmarkTags(restrict, cursor)
                else getAllIllustBookmarkTags(restrict, cursor)
            coroutineContext.ensureActive()
            val page = response.data ?: error(response.error?.message ?: "加载收藏标签失败")
            page.items.forEach { shelf[it.name] = it.count }
            cursor = page.nextCursor?.also { check(seen.add(it)) { "Pixiv 返回了重复的收藏标签分页位置" } }
        } while (cursor != null)
        shelf.forEach { (name, count) -> counts[name] = (counts[name] ?: 0) + count }
    }
    return counts.map { (name, count) -> BookmarkTagItem(name, count) }
}
