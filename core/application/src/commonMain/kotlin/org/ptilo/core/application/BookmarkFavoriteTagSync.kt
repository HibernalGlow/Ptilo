package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloError
import org.ptilo.core.contracts.PtiloResponse

@Serializable
data class FavoriteBookmarkChange(
    val type: String,
    val id: Long,
    val title: String,
    val restrict: String,
    val addTags: List<String>
)

@Serializable
data class FavoriteBookmarkSyncResult(
    val applied: Boolean,
    val scanned: Int,
    val changes: List<FavoriteBookmarkChange>,
    val unmatchedTags: List<String>,
    val updated: Int = 0,
    val failures: List<String> = emptyList()
)

private fun favoriteTagKey(tag: String) = tag.trim().trimStart('#').trim().lowercase()

/** Matches original work tag names, not translations or partial substrings. */
internal fun matchFavoriteTags(favorites: List<String>, workTags: List<String>): List<String> {
    val workKeys = workTags.mapTo(hashSetOf(), ::favoriteTagKey)
    return favorites.distinctBy(::favoriteTagKey).filter { favoriteTagKey(it).isNotEmpty() && favoriteTagKey(it) in workKeys }
}

/** Preview the complete scan before writing. On apply, read existing tags again before every update. */
suspend fun PixivUseCases.syncFavoriteTagsToBookmarks(
    favorites: List<String>, type: String, restrict: String, apply: Boolean, delayMs: Long = 200
): PtiloResponse<FavoriteBookmarkSyncResult> {
    if (type !in listOf("all", "illust", "novel") || restrict !in listOf("all", "public", "private") || delayMs < 0) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "无效的作品类型、公开范围或请求间隔")
    }
    val account = accountRepository.getActiveAccount()
        ?: return PtiloResponse.failure(ErrorCode.UNAUTHORIZED, "请先登录 Pixiv 账号")
    val settings = settingsRepository.load()
    val cleanFavorites = favorites.map { it.trim().trimStart('#').trim() }.filter { it.isNotEmpty() }.distinctBy(::favoriteTagKey)
    if (cleanFavorites.isEmpty()) return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "本地没有收藏标签")
    val changes = mutableListOf<FavoriteBookmarkChange>()
    val matchedKeys = mutableSetOf<String>()
    var scanned = 0
    try {
        for (workType in if (type == "all") listOf("illust", "novel") else listOf(type)) {
            for (scope in if (restrict == "all") listOf("public", "private") else listOf(restrict)) {
                var cursor: String? = null
                val seenCursors = mutableSetOf<String>()
                val seenWorks = mutableSetOf<Long>()
                var pages = 0
                do {
                    check(++pages <= 500) { "收藏分页超过 500 页，未执行任何写入" }
                    val page = if (workType == "illust") {
                        val p = pixivGateway.getUserBookmarkIllustsByTag(settings, account.userId, scope, "", cursor)
                        p.items.map { Triple(it.id, it.title, it.tags.map { tag -> tag.name }) } to p.nextCursor
                    } else {
                        val p = pixivGateway.getUserBookmarkNovelsByTag(settings, account.userId, scope, "", cursor)
                        p.items.map { Triple(it.id, it.title, it.tags.map { tag -> tag.name }) } to p.nextCursor
                    }
                    for ((id, title, tags) in page.first) {
                        if (!seenWorks.add(id)) continue
                        scanned++
                        val matches = matchFavoriteTags(cleanFavorites, tags)
                        matchedKeys += matches.map(::favoriteTagKey)
                        if (matches.isEmpty()) continue
                        val current = pixivGateway.getBookmarkSyncState(settings, workType, id)
                        check(current.restrict == scope) { "作品 $id 的收藏公开范围已改变" }
                        val existing = current.registeredTags.mapTo(hashSetOf(), ::favoriteTagKey)
                        val added = matches.filter { favoriteTagKey(it) !in existing }
                        if (added.isNotEmpty()) changes += FavoriteBookmarkChange(workType, id, title, scope, added)
                        if (delayMs > 0) delay(delayMs)
                    }
                    cursor = page.second?.takeIf { it.isNotBlank() }
                    if (cursor != null) check(seenCursors.add(cursor)) { "收藏分页游标循环，未执行任何写入" }
                } while (cursor != null)
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        return PtiloResponse.failure(ErrorCode.NETWORK_ERROR, "扫描失败，未执行任何写入：${error.message}", retryable = true)
    }
    val unmatched = cleanFavorites.filter { favoriteTagKey(it) !in matchedKeys }
    if (!apply) return PtiloResponse.success(FavoriteBookmarkSyncResult(false, scanned, changes, unmatched))
    var updated = 0
    val failures = mutableListOf<String>()
    for (change in changes) {
        try {
            val current = pixivGateway.getBookmarkSyncState(settings, change.type, change.id)
            check(current.restrict == change.restrict) { "收藏公开范围已改变，未更新" }
            val names = current.registeredTags
            val existing = names.mapTo(hashSetOf(), ::favoriteTagKey)
            val newTags = change.addTags.filter { favoriteTagKey(it) !in existing }
            if (newTags.isEmpty()) continue
            if (change.type == "illust") pixivGateway.addIllustBookmarkWithTags(settings, change.id, change.restrict, names + newTags)
            else pixivGateway.addNovelBookmarkWithTags(settings, change.id, change.restrict, names + newTags)
            updated++
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            failures += "${change.type}/${change.restrict}/${change.id}: ${error.message ?: "未知错误"}"
        }
        if (delayMs > 0) delay(delayMs)
    }
    val result = FavoriteBookmarkSyncResult(true, scanned, changes, unmatched, updated, failures)
    return if (failures.isEmpty()) PtiloResponse.success(result) else PtiloResponse(
        ok = false, data = result, error = PtiloError(ErrorCode.NETWORK_ERROR, "部分作品更新失败，可重新预览后重试", retryable = true)
    )
}
