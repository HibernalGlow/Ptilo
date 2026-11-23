package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import kotlinx.coroutines.ensureActive
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.nsh07.pomodoro.ui.pages.PtiloBookmarkTagManagerSheet
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getAllIllustBookmarkTags
import org.ptilo.core.application.getAllNovelBookmarkTags
import org.ptilo.core.application.migrateBookmarkTag
import kotlin.coroutines.coroutineContext

@Composable
internal fun PtiloManageOfficialTagsSheet(
    pixiv: PixivUseCases,
    isPhone: Boolean,
    novel: Boolean,
    restrict: String,
    onDismiss: () -> Unit
) {
    PtiloBookmarkTagManagerSheet(
        isPhone = isPhone,
        initialWorkType = if (novel) "novel" else "illust",
        initialRestrict = restrict,
        loadTags = { workType, visibility -> pixiv.readOfficialTagCatalog(workType, visibility) },
        migrate = { tag, newTag, workType, visibility, onProgress ->
            val response = pixiv.migrateBookmarkTag(tag, newTag, visibility.takeUnless { it == "all" },
                workType = workType, requestDelayMs = 200L, onProgress = onProgress)
            response.data ?: error(response.error?.message ?: "更新收藏标签失败")
        },
        onDismiss = onDismiss
    )
}

private suspend fun PixivUseCases.readOfficialTagCatalog(type: String, visibility: String): List<BookmarkTagItem> {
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
