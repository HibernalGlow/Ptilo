package org.ptilo.core.domain

/**
 * 当前账号已知作品的收藏态快照（按账号隔离）。
 *
 * 推荐历史恢复的是本地快照，快照里的 `isBookmarked` 只代表保存当时的状态；
 * 用户之后在任意卡片上收藏/取消收藏时，这里记录最新值，冷启动后仍能显示正确状态。
 * 只保存明确的本地结论，未记录的作品继续回落到接口返回的 DTO 值。
 */
interface BookmarkStateRepository {
    fun get(accountId: Long, illustId: Long): Boolean?

    fun list(accountId: Long): Map<Long, Boolean>

    fun set(accountId: Long, illustId: Long, bookmarked: Boolean)

    fun remove(accountId: Long, illustId: Long): Boolean

    fun clearAccount(accountId: Long)
}
