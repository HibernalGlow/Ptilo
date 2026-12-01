package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.quickreview.recordBookmarkedWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatformTools
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.BookmarkStateRepository

/**
 * 跨平台「收藏」状态中心（Pixiv 云端收藏）：
 * - 卡片上的收藏按钮统一读写这里，保证同一作品在所有页面、所有卡片实例上的收藏态一致
 * - 乐观更新：点击立即翻转图标，网络失败时自动回滚
 * - 收藏结论按账号持久化到本地（Android Room / Desktop SQLite），推荐历史等本地快照
 *   冷启动后仍能显示用户最后一次操作的结果，而不是保存快照时的旧值
 * - 未登录 / 接口失败时静默回滚（详情面板仍保留带提示的收藏开关）
 */
object PtiloBookmarkStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // illustId -> 是否已收藏，仅记录用户在本机操作过的覆盖值；未记录时回落到 DTO 的 isBookmarked
    private val _overrides = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val overrides: StateFlow<Map<Long, Boolean>> = _overrides.asStateFlow()

    // 用户主动收藏成功事件流，用于触发推荐流原地插入相关推荐并同步推荐历史
    private val _bookmarkedEvents = MutableSharedFlow<IllustSummaryDto>(extraBufferCapacity = 16)
    val bookmarkedEvents: SharedFlow<IllustSummaryDto> = _bookmarkedEvents.asSharedFlow()

    fun notifyBookmarked(illust: IllustSummaryDto) {
        _bookmarkedEvents.tryEmit(illust)
    }

    @Volatile
    private var activeAccountId: Long? = null

    @Volatile
    private var loadedAccountId: Long? = null

    // 账号数据尚未载入完成时收到的服务端结论；载入后只补本地确实没有记录的作品。
    private val _pendingSeeds = MutableStateFlow<Map<Long, Boolean>>(emptyMap())

    private fun useCases(): PixivUseCases? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivUseCases>() }.getOrNull()

    private fun bookmarkRepository(): BookmarkStateRepository? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<BookmarkStateRepository>() }.getOrNull()

    private fun accountRepository(): AccountRepository? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<AccountRepository>() }.getOrNull()

    private fun currentAccountId(): Long? =
        activeAccountId ?: runCatching { accountRepository()?.getActiveAccount()?.userId }.getOrNull()

    /**
     * 切换账号时重新载入该账号的收藏结论。账号未变化时重复调用是空操作。
     * 页面恢复前先清空旧账号的覆盖值，避免把一个账号的收藏态显示到另一个账号。
     */
    fun refresh(accountId: Long?) {
        if (accountId == activeAccountId && (accountId == null || loadedAccountId == accountId)) return
        activeAccountId = accountId
        loadedAccountId = null
        _pendingSeeds.value = emptyMap()
        _overrides.value = _overrides.value.filterKeys { it < 0L }
        if (accountId == null) return
        val repository = bookmarkRepository() ?: return
        scope.launch {
            val loaded = runCatching { repository.list(accountId) }.getOrNull() ?: return@launch
            if (activeAccountId == accountId) {
                // 载入期间用户可能已经点了收藏，内存中的新结论优先。
                _overrides.value = loaded + _overrides.value
                loadedAccountId = accountId
                applyPendingSeeds(accountId, loaded, repository)
            }
        }
    }

    private suspend fun applyPendingSeeds(
        accountId: Long,
        persisted: Map<Long, Boolean>,
        repository: BookmarkStateRepository
    ) {
        val pending = _pendingSeeds.value
        _pendingSeeds.value = emptyMap()
        for ((illustId, bookmarked) in pending) {
            // 已有持久化结论时以账号数据为准，不拿可能过期的列表/快照覆盖它。
            if (persisted.containsKey(illustId) || _overrides.value.containsKey(illustId)) continue
            _overrides.value = _overrides.value + (illustId to bookmarked)
            runCatching { repository.set(accountId, illustId, bookmarked) }
        }
    }

    fun isBookmarked(illust: IllustSummaryDto): Boolean =
        if (illust.id < 0L) {
            _overrides.value[illust.id]
                ?: org.nsh07.pomodoro.ui.source.PtiloLocalSourceBookmarkStore.isBookmarkedByPresentationId(illust.id)
        } else {
            _overrides.value[illust.id] ?: illust.isBookmarked
        }

    internal fun setLocalPresentationState(presentationId: Long, bookmarked: Boolean) {
        if (presentationId >= 0L) return
        _overrides.update { current ->
            if (bookmarked) current + (presentationId to true) else current - presentationId
        }
    }

    internal fun replaceAllLocalPresentationStates(localStates: Map<Long, Boolean>) {
        _overrides.update { current ->
            current.filterKeys { it >= 0L } + localStates.filterKeys { it < 0L }
        }
    }

    /**
     * 记录详情页等入口拿到的服务端权威收藏态。用于修正本地旧快照里的过期值。
     */
    fun recordServerState(illustId: Long, bookmarked: Boolean) {
        _overrides.value = _overrides.value + (illustId to bookmarked)
        val accountId = currentAccountId() ?: return
        scope.launch { runCatching { bookmarkRepository()?.set(accountId, illustId, bookmarked) } }
    }

    /**
     * 用服务端数据补全本地尚未记录的收藏态（详情接口、列表的 isBookmarked=true）。
     * 已有本地结论时跳过，避免一个更早发出的请求覆盖用户刚刚做出的操作。
     */
    fun seedServerState(illustId: Long, bookmarked: Boolean) {
        val accountId = currentAccountId()
        if (accountId != null && loadedAccountId != accountId) {
            // 账号数据还没载入，先挂起；载入后若本地已有结论则丢弃这条种子。
            _pendingSeeds.update { it + (illustId to bookmarked) }
            return
        }
        if (_overrides.value.containsKey(illustId)) return
        _overrides.value = _overrides.value + (illustId to bookmarked)
        if (accountId == null) return
        scope.launch { runCatching { bookmarkRepository()?.set(accountId, illustId, bookmarked) } }
    }

    /**
     * 列表已经明确告诉我们某作品收藏着时，把这条正向结论补进本地快照。
     * 只补 `true`：快照里的 `false` 可能只是保存时还没收藏，不能当成用户取消过收藏。
     */
    fun seedBookmarked(illustId: Long, bookmarked: Boolean) {
        if (!bookmarked) return
        seedServerState(illustId, true)
    }

    fun toggle(
        illust: IllustSummaryDto,
        onMessage: ((String?) -> Unit)? = null,
        onRequireAuth: (() -> Unit)? = null,
        onRollback: (() -> Unit)? = null
    ) {
        if (illust.id < 0L) {
            org.nsh07.pomodoro.ui.source.PtiloLocalSourceBookmarkStore.toggleByPresentationId(
                presentationId = illust.id,
                fallbackIllust = illust,
                onMessage = onMessage
            )
            return
        }
        val accountId = currentAccountId()
        val previousOverride = _overrides.value[illust.id]
        val target = !(_overrides.value[illust.id] ?: illust.isBookmarked)
        // 乐观更新：立刻更新内存覆盖值，UI 毫秒级即刻翻转响应
        _overrides.value = _overrides.value + (illust.id to target)
        scope.launch {
            val useCases = useCases()
            if (useCases == null) {
                rollback(accountId, illust.id, target, previousOverride)
                onRollback?.invoke()
                onMessage?.invoke("未连接到服务")
                return@launch
            }
            val res = if (target) useCases.addBookmark(illust.id) else useCases.removeBookmark(illust.id)
            if (!res.ok) {
                rollback(accountId, illust.id, target, previousOverride)
                onRollback?.invoke()
                onMessage?.invoke(res.error?.message ?: "操作失败，请重试")
                if (res.error?.code?.name == "UNAUTHORIZED") {
                    onRequireAuth?.invoke()
                }
                return@launch
            }
            // 服务端确认后再落盘：若用户未在此期间再次点击翻转，以最新状态为准落盘并通知
            if (_overrides.value[illust.id] == target) {
                accountId?.let { runCatching { bookmarkRepository()?.set(it, illust.id, target) } }
                val mirrorService = runCatching {
                    KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<org.ptilo.core.application.mirror.BookmarkMirrorService>()
                }.getOrNull()
                if (target) {
                    PtiloArtistStatusStore.recordBookmarkedAuthor(illust.authorId)
                    recordBookmarkedWork(res.meta?.activeUserId, illust.id)
                    mirrorService?.onIllustBookmarked(illust.copy(isBookmarked = true))
                    _bookmarkedEvents.tryEmit(illust.copy(isBookmarked = true))
                } else {
                    mirrorService?.onUnbookmarked(org.ptilo.core.domain.mirror.MirrorContentType.ILLUST, illust.id)
                }
            }
            onMessage?.invoke(if (target) "已收藏 #${illust.id}" else "已取消收藏")
        }
    }

    private suspend fun rollback(accountId: Long?, illustId: Long, failedTarget: Boolean, previousOverride: Boolean?) {
        // 只有当前内存值仍是失败请求所设的目标值时才回滚，避免把用户后续的操作给冲掉
        if (_overrides.value[illustId] != failedTarget) return
        _overrides.value = if (previousOverride == null) {
            _overrides.value - illustId
        } else {
            _overrides.value + (illustId to previousOverride)
        }
        if (accountId == null) return
        runCatching {
            val repository = bookmarkRepository() ?: return@runCatching
            if (previousOverride == null) repository.remove(accountId, illustId)
            else repository.set(accountId, illustId, previousOverride)
        }
    }
}
