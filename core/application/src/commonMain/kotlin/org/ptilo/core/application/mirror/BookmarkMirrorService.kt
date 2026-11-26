package org.ptilo.core.application.mirror

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.mirror.BookmarkAuthorFacet
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorGateway
import org.ptilo.core.domain.mirror.BookmarkMirrorItem
import org.ptilo.core.domain.mirror.BookmarkMirrorRepository
import org.ptilo.core.domain.mirror.BookmarkMirrorState
import org.ptilo.core.domain.mirror.BookmarkMirrorTag
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.BookmarkTagFacet
import org.ptilo.core.domain.mirror.BookmarkYearFacet
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorHttpException
import org.ptilo.core.domain.mirror.MirrorPhase
import org.ptilo.core.domain.mirror.MirrorRestrict
import org.ptilo.core.domain.mirror.MirrorRow
import org.ptilo.core.domain.mirror.MirrorUserPreviewPayload
import kotlin.concurrent.Volatile
import kotlin.math.min
import kotlin.random.Random

/**
 * 跨平台本地镜像引擎，完整移植自 Shaft `BookmarkMirrorService`：
 * - 单循环全局串行限速（默认 5 秒/页 ±15% 抖动；撞 429 后阶梯冷却并永久放大本次会话间隔）
 * - 每页事务落库 + 续传游标持久化（杀进程/断网可无缝续传）
 * - 首次全量回填 → 增量表头维护（滑窗对账 + 序号倒挂保护 + 连续空响应双确认）→ 14 天全量重扫
 * - 本地收藏/取消收藏/关注/取关即时更新镜像表，零额外请求
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BookmarkMirrorService(
    private val repository: BookmarkMirrorRepository,
    private val gateway: BookmarkMirrorGateway,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val nowProvider: () -> Long = ::currentTimeMillis,
    private val pageIntervalMs: Long = PAGE_INTERVAL_MS
) {
    private val engineDispatcher = Dispatchers.Default.limitedParallelism(1)

    private val scope = CoroutineScope(
        SupervisorJob() + engineDispatcher + CoroutineExceptionHandler { _, _ -> }
    )

    private val wakeup = Channel<Unit>(Channel.CONFLATED)
    private var loopJob: Job? = null

    private val maintenanceRequested = LinkedHashSet<String>()
    private val emptyShelfStreak = HashMap<String, Int>()
    private var activeRun: MirrorRun? = null

    @Volatile
    private var intervalMultiplier: Double = 1.0

    @Volatile
    private var lastRequestFinishedAt: Long = 0L

    private val _activeShelfKey = MutableStateFlow<String?>(null)
    val activeShelfKey: StateFlow<String?> = _activeShelfKey.asStateFlow()

    private val _reconcilePruneVersions = MutableStateFlow<Map<String, Long>>(emptyMap())
    val reconcilePruneVersions: StateFlow<Map<String, Long>> = _reconcilePruneVersions.asStateFlow()

    fun start() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch { loop() }
        kick()
    }

    fun ensureShelf(shelf: BookmarkShelf) {
        if (!isFeatureEnabled() || shelf.ownerUid <= 0L) return
        start()
        scope.launch {
            val existing = repository.findState(shelf.key)
            val now = nowProvider()
            if (existing == null) {
                repository.upsertState(newState(shelf, now))
            }
            val state = existing ?: repository.findState(shelf.key)
            val syncedAgo = state?.lastSyncedAt?.takeIf { it > 0L }?.let { now - it }
            if (syncedAgo != null && syncedAgo < MIN_MAINTENANCE_GAP_MS) {
                return@launch
            }
            maintenanceRequested += shelf.key
            kick()
        }
    }

    fun syncNow(shelf: BookmarkShelf) {
        if (!isFeatureEnabled() || shelf.ownerUid <= 0L) return
        start()
        scope.launch {
            if (repository.findState(shelf.key) == null) {
                repository.upsertState(newState(shelf, nowProvider()))
            }
            maintenanceRequested += shelf.key
            kick()
        }
    }

    fun kick() {
        wakeup.trySend(Unit)
    }

    fun observeStates(ownerUid: Long): Flow<List<BookmarkMirrorState>> = repository.observeStates(ownerUid)

    fun observeOwnerCount(ownerUid: Long): Flow<Int> = repository.observeOwnerCount(ownerUid)

    suspend fun readState(shelf: BookmarkShelf): BookmarkMirrorState? = repository.findState(shelf.key)

    suspend fun countOf(shelf: BookmarkShelf): Int = repository.countOf(shelf.key)

    suspend fun queryRows(filter: BookmarkFilter, limit: Int, offset: Int): List<BookmarkMirrorItem> =
        repository.queryRows(filter, limit, offset)

    suspend fun queryCount(filter: BookmarkFilter): Int = repository.queryCount(filter)

    suspend fun queryTagFacets(filter: BookmarkFilter, limit: Int = 60): List<BookmarkTagFacet> =
        repository.queryTagFacets(filter, limit)

    suspend fun queryAuthorFacets(filter: BookmarkFilter, limit: Int = 40): List<BookmarkAuthorFacet> =
        repository.queryAuthorFacets(filter, limit)

    suspend fun queryYearFacets(shelfKey: String): List<BookmarkYearFacet> =
        repository.queryYearFacets(shelfKey)

    suspend fun bookmarkedAmong(contentType: MirrorContentType, targetIds: List<Long>): Set<Long> {
        if (targetIds.isEmpty() || !isFeatureEnabled()) return emptySet()
        val uid = activeUid()
        if (uid <= 0L) return emptySet()
        return runCatching { repository.mirroredAmong(uid, contentType.code, targetIds).toSet() }
            .getOrDefault(emptySet())
    }

    suspend fun followedUserIds(ownerUid: Long = activeUid()): Set<Long> {
        if (ownerUid <= 0L || !isFeatureEnabled()) return emptySet()
        val pub = BookmarkShelf(ownerUid, MirrorContentType.USER, MirrorRestrict.PUBLIC).key
        val pri = BookmarkShelf(ownerUid, MirrorContentType.USER, MirrorRestrict.PRIVATE).key
        return runCatching { repository.followedUserIds(pub, pri).toSet() }.getOrDefault(emptySet())
    }

    fun rebuildShelf(shelf: BookmarkShelf) {
        start()
        scope.launch {
            repository.clearShelf(shelf.key)
            repository.upsertState(newState(shelf, nowProvider()))
            emptyShelfStreak -= shelf.key
            if (activeRun?.shelf == shelf) activeRun = null
            kick()
        }
    }

    fun dropShelf(shelf: BookmarkShelf): Job = scope.launch {
        repository.clearShelf(shelf.key)
        repository.deleteState(shelf.key)
        maintenanceRequested -= shelf.key
        emptyShelfStreak -= shelf.key
        if (activeRun?.shelf == shelf) activeRun = null
        if (_activeShelfKey.value == shelf.key) _activeShelfKey.value = null
    }

    suspend fun dropOwner(ownerUid: Long) {
        if (ownerUid <= 0L) return
        withContext(engineDispatcher) {
            BookmarkShelf.allOf(ownerUid).forEach { shelf ->
                maintenanceRequested -= shelf.key
                emptyShelfStreak -= shelf.key
                if (activeRun?.shelf == shelf) activeRun = null
            }
            repository.purgeOwner(ownerUid)
        }
    }

    // ─────────────────── 本地即时维护 ───────────────────

    fun onIllustBookmarked(illust: IllustSummaryDto, restrict: MirrorRestrict = MirrorRestrict.PUBLIC) {
        upsertLocally(MirrorContentType.ILLUST, illust.id, restrict) { shelf, seq, generation, now ->
            BookmarkMirrorMapper.fromIllust(shelf, BookmarkMirrorMapper.illustSummaryToPayload(illust), seq, generation, now)
        }
    }

    fun onNovelBookmarked(novel: NovelSummaryDto, restrict: MirrorRestrict = MirrorRestrict.PUBLIC) {
        upsertLocally(MirrorContentType.NOVEL, novel.id, restrict) { shelf, seq, generation, now ->
            BookmarkMirrorMapper.fromNovel(shelf, BookmarkMirrorMapper.novelSummaryToPayload(novel), seq, generation, now)
        }
    }

    fun onUserFollowed(
        userId: Long,
        name: String,
        account: String = "",
        avatarUrl: String = "",
        restrict: MirrorRestrict = MirrorRestrict.PUBLIC
    ) {
        if (userId <= 0L) return
        upsertLocally(MirrorContentType.USER, userId, restrict) { shelf, seq, generation, now ->
            val payload = MirrorUserPreviewPayload(
                userId = userId,
                name = name,
                account = account,
                avatarUrl = avatarUrl,
                isFollowed = true
            )
            BookmarkMirrorMapper.fromUserPreview(shelf, payload, seq, generation, now)
        }
    }

    fun onUnbookmarked(contentType: MirrorContentType, targetId: Long) {
        val uid = activeUid()
        if (uid <= 0L || targetId <= 0L) return
        scope.launch {
            val removed = repository.deleteTarget(uid, contentType.code, targetId)
            if (removed > 0) {
                repository.deleteTargetTags(shelfKeysOf(uid, contentType), targetId)
            }
        }
    }

    private fun upsertLocally(
        contentType: MirrorContentType,
        targetId: Long,
        restrict: MirrorRestrict,
        build: (BookmarkShelf, Long, Int, Long) -> MirrorRow
    ) {
        if (!isFeatureEnabled() || targetId <= 0L) return
        val uid = activeUid()
        if (uid <= 0L) return
        val shelf = BookmarkShelf(uid, contentType, restrict)
        scope.launch {
            val shelfKeys = shelfKeysOf(uid, contentType)
            if (shelfKeys.none { repository.findState(it) != null }) return@launch

            repository.deleteTarget(uid, contentType.code, targetId)
            repository.deleteTargetTags(shelfKeys, targetId)

            val state = repository.findState(shelf.key) ?: return@launch
            val now = nowProvider()
            val top = state.headBlockCeiling + HEAD_SEQ_BLOCK
            repository.upsertState(state.copy(headBlockCeiling = top, headSeqCursor = top, updatedAt = now))
            val built = build(shelf, top, state.generation, now)
            repository.writePage(listOf(built.row), built.tags)
        }
    }

    // ─────────────────── 主循环 ───────────────────

    private suspend fun loop() {
        while (currentCoroutineContext().isActive) {
            val outcome = try {
                tick()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                Tick.Wait(UNEXPECTED_ERROR_BACKOFF_MS)
            }
            when (outcome) {
                is Tick.Fetched -> Unit
                is Tick.Wait -> awaitWakeup(outcome.ms)
                Tick.Idle -> awaitWakeup(IDLE_POLL_MS)
            }
        }
    }

    private suspend fun awaitWakeup(timeoutMs: Long) {
        if (_activeShelfKey.value != null) _activeShelfKey.value = null
        select {
            wakeup.onReceive { }
            onTimeout(timeoutMs.coerceAtLeast(1_000L)) { }
        }
    }

    /** 单步心跳（暴露 internal 以便单元测试直接驱动状态机）。 */
    internal suspend fun tick(): Tick {
        if (!isFeatureEnabled()) return Tick.Idle
        val uid = activeUid()
        if (uid <= 0L) return Tick.Idle

        val now = nowProvider()
        val states = repository.allStates().filter { it.ownerUid == uid }
        if (states.isEmpty()) return Tick.Idle

        val cooldownUntil = states.maxOf { it.cooldownUntil }
        if (cooldownUntil > now) {
            return Tick.Wait(min(cooldownUntil - now, MAX_SINGLE_WAIT_MS))
        }

        val job = pickJob(states, now) ?: run {
            activeRun = null
            return Tick.Idle
        }
        return runOnePage(job)
    }

    private fun pickJob(states: List<BookmarkMirrorState>, now: Long): MirrorJob? {
        activeRun?.let { run ->
            val state = states.firstOrNull { it.shelfKey == run.shelf.key }
            if (state != null && state.generation == run.generation) {
                return MirrorJob(run.shelf, state, run.mode)
            }
            activeRun = null
        }

        states.firstOrNull { it.phase == MirrorPhase.BACKFILLING }?.let { s ->
            s.shelf?.let { return MirrorJob(it, s, MirrorMode.BACKFILL) }
        }
        states.firstOrNull { it.phase == MirrorPhase.RESWEEPING }?.let { s ->
            s.shelf?.let { return MirrorJob(it, s, MirrorMode.SWEEP) }
        }
        states.firstOrNull { it.phase == MirrorPhase.NEVER }?.let { s ->
            s.shelf?.let { return MirrorJob(it, s, MirrorMode.BACKFILL) }
        }
        states.firstOrNull { it.phase == MirrorPhase.SYNCED && maintenanceRequested.contains(it.shelfKey) }?.let { s ->
            s.shelf?.let { return MirrorJob(it, s, MirrorMode.MAINTAIN) }
        }
        states.firstOrNull {
            it.phase == MirrorPhase.SYNCED && now - it.lastSyncedAt > MAINTENANCE_INTERVAL_MS
        }?.let { s ->
            s.shelf?.let { return MirrorJob(it, s, MirrorMode.MAINTAIN) }
        }
        states.firstOrNull {
            it.phase == MirrorPhase.SYNCED && now - it.lastFullSweepAt > FULL_SWEEP_INTERVAL_MS
        }?.let { s ->
            s.shelf?.let { return MirrorJob(it, s, MirrorMode.SWEEP) }
        }
        return null
    }

    private suspend fun runOnePage(job: MirrorJob): Tick {
        val shelf = job.shelf
        var state = job.state

        val run = activeRun?.takeIf { it.shelf == shelf && it.mode == job.mode } ?: run {
            val started = onRunStart(shelf, state, job.mode)
            state = started.state
            MirrorRun(
                shelf = shelf,
                mode = job.mode,
                generation = started.state.generation,
                cursor = started.cursor,
                headCursor = started.state.headSeqCursor,
                backfillSeq = started.state.nextBackfillSeq,
                headBlockCeiling = started.state.headBlockCeiling
            ).also {
                it.pagesDone = started.state.pagesThisRun
                it.itemsSeen = started.state.itemsThisRun
                activeRun = it
            }
        }

        _activeShelfKey.value = shelf.key
        val pageNo = run.pagesDone + 1

        awaitRateLimitWindow()

        val fetched: Result<FetchedMirrorPage> = try {
            Result.success(fetchPage(shelf, run.cursor))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
        lastRequestFinishedAt = nowProvider()

        val latest = repository.findState(shelf.key)
        if (latest == null || latest.generation != state.generation) {
            activeRun = null
            _activeShelfKey.value = null
            return Tick.Idle
        }
        state = latest
        val page = fetched.getOrElse { return onPageFailed(state, it) }

        val now = nowProvider()
        val written = writePage(shelf, state, run, page, now)

        run.pagesDone = pageNo
        run.itemsSeen += page.items.size
        run.newItems += written.newCount
        run.knownStreak = if (written.newCount == 0) run.knownStreak + page.items.size else 0
        val stuckCursor = page.nextUrl != null && page.nextUrl == run.cursor
        run.cursor = if (stuckCursor) null else page.nextUrl
        run.headCursor = written.headCursor
        run.backfillSeq = written.backfillSeq

        state = persistProgress(state, run, now)

        val finished = when {
            run.cursor == null -> FinishReason.REACHED_END
            job.mode == MirrorMode.MAINTAIN && run.knownStreak >= KNOWN_STREAK_STOP -> FinishReason.KNOWN_STREAK
            job.mode == MirrorMode.MAINTAIN && run.pagesDone >= MAINTAIN_MAX_PAGES -> FinishReason.PAGE_BUDGET
            else -> null
        }
        if (finished != null) {
            onRunFinished(shelf, state, job.mode, run, finished, now)
            activeRun = null
            _activeShelfKey.value = null
            return Tick.Idle
        }
        return Tick.Fetched
    }

    private suspend fun fetchPage(shelf: BookmarkShelf, nextUrl: String?): FetchedMirrorPage {
        val settings = settingsRepository.load()
        return when (shelf.contentType) {
            MirrorContentType.ILLUST -> {
                val page = gateway.fetchIllustBookmarksPage(settings, shelf.ownerUid, shelf.restrict, nextUrl)
                FetchedMirrorPage(
                    items = page.items.map { illust ->
                        FetchedMirrorItem(illust.id) { seq, gen, now ->
                            BookmarkMirrorMapper.fromIllust(shelf, illust, seq, gen, now)
                        }
                    },
                    nextUrl = page.nextUrl?.takeIf { it.isNotBlank() }
                )
            }
            MirrorContentType.NOVEL -> {
                val page = gateway.fetchNovelBookmarksPage(settings, shelf.ownerUid, shelf.restrict, nextUrl)
                FetchedMirrorPage(
                    items = page.items.map { novel ->
                        FetchedMirrorItem(novel.id) { seq, gen, now ->
                            BookmarkMirrorMapper.fromNovel(shelf, novel, seq, gen, now)
                        }
                    },
                    nextUrl = page.nextUrl?.takeIf { it.isNotBlank() }
                )
            }
            MirrorContentType.USER -> {
                val page = gateway.fetchFollowingUsersPage(settings, shelf.ownerUid, shelf.restrict, nextUrl)
                FetchedMirrorPage(
                    items = page.items.filter { it.userId > 0L }.map { preview ->
                        FetchedMirrorItem(preview.userId) { seq, gen, now ->
                            BookmarkMirrorMapper.fromUserPreview(shelf, preview, seq, gen, now)
                        }
                    },
                    nextUrl = page.nextUrl?.takeIf { it.isNotBlank() }
                )
            }
        }
    }

    private suspend fun writePage(
        shelf: BookmarkShelf,
        state: BookmarkMirrorState,
        run: MirrorRun,
        page: FetchedMirrorPage,
        now: Long
    ): PageWriteResult {
        if (page.items.isEmpty()) return PageWriteResult(0, run.headCursor, run.backfillSeq)

        val ids = page.items.map { it.id }
        val existing = repository.existingSeqs(shelf.key, ids).associate { it.targetId to it.bookmarkSeq }
        val preserved = page.items.map { existing[it.id] }
        val suffixMax = arrayOfNulls<Long>(preserved.size)
        var running: Long? = null
        for (i in preserved.indices.reversed()) {
            suffixMax[i] = running
            preserved[i]?.let { running = maxOf(running ?: it, it) }
        }

        var backfillSeq = run.backfillSeq
        var headCursor = run.headCursor
        var newCount = 0
        val rows = ArrayList<BookmarkMirrorItem>(page.items.size)
        val tags = ArrayList<BookmarkMirrorTag>(page.items.size * 8)

        page.items.forEachIndexed { index, item ->
            val known = preserved[index]
            val later = suffixMax[index]
            val staleSeq = known != null && later != null && known < later
            val seq = when {
                known != null && !staleSeq -> known
                run.mode == MirrorMode.BACKFILL -> backfillSeq--
                else -> headCursor--
            }
            if (known == null) newCount++
            if (run.mode == MirrorMode.MAINTAIN) run.recordItem(item.id, seq)
            val built = item.toRow(seq, state.generation, now)
            rows += built.row
            tags += built.tags
        }

        repository.writePage(rows, tags)
        return PageWriteResult(newCount, headCursor, backfillSeq)
    }

    private suspend fun persistProgress(
        state: BookmarkMirrorState,
        run: MirrorRun,
        now: Long
    ): BookmarkMirrorState {
        val next = state.copy(
            nextUrl = run.cursor,
            nextBackfillSeq = if (run.mode == MirrorMode.BACKFILL) run.backfillSeq else state.nextBackfillSeq,
            headSeqCursor = run.headCursor,
            pagesThisRun = run.pagesDone,
            itemsThisRun = run.itemsSeen,
            consecutiveFailures = 0,
            lastError = null,
            updatedAt = now
        )
        repository.upsertState(next)
        return next
    }

    private suspend fun onRunStart(
        shelf: BookmarkShelf,
        state: BookmarkMirrorState,
        mode: MirrorMode
    ): RunStart {
        val now = nowProvider()
        return when (mode) {
            MirrorMode.BACKFILL -> {
                if (state.phase == MirrorPhase.BACKFILLING) {
                    RunStart(state, state.nextUrl)
                } else {
                    val next = state.copy(
                        phase = MirrorPhase.BACKFILLING,
                        nextUrl = null,
                        generation = state.generation + 1,
                        nextBackfillSeq = 0L,
                        pagesThisRun = 0,
                        itemsThisRun = 0,
                        updatedAt = now
                    )
                    repository.upsertState(next)
                    RunStart(next, null)
                }
            }
            MirrorMode.SWEEP -> {
                if (state.phase == MirrorPhase.RESWEEPING) {
                    RunStart(state, state.nextUrl)
                } else {
                    val block = state.headBlockCeiling + HEAD_SEQ_BLOCK
                    val next = state.copy(
                        phase = MirrorPhase.RESWEEPING,
                        nextUrl = null,
                        generation = state.generation + 1,
                        headBlockCeiling = block,
                        headSeqCursor = block,
                        pagesThisRun = 0,
                        itemsThisRun = 0,
                        updatedAt = now
                    )
                    repository.upsertState(next)
                    RunStart(next, null)
                }
            }
            MirrorMode.MAINTAIN -> {
                val block = state.headBlockCeiling + HEAD_SEQ_BLOCK
                val next = state.copy(
                    headBlockCeiling = block,
                    headSeqCursor = block,
                    pagesThisRun = 0,
                    itemsThisRun = 0,
                    updatedAt = now
                )
                repository.upsertState(next)
                maintenanceRequested -= shelf.key
                RunStart(next, null)
            }
        }
    }

    private suspend fun onRunFinished(
        shelf: BookmarkShelf,
        state: BookmarkMirrorState,
        mode: MirrorMode,
        run: MirrorRun,
        reason: FinishReason,
        now: Long
    ) {
        var next = state.copy(
            phase = MirrorPhase.SYNCED,
            nextUrl = null,
            lastSyncedAt = now,
            consecutiveFailures = 0,
            lastError = null,
            updatedAt = now
        )
        if (state.firstCompletedAt == 0L && mode == MirrorMode.BACKFILL && reason == FinishReason.REACHED_END) {
            next = next.copy(firstCompletedAt = now)
        }

        val isCompleteSweep = reason == FinishReason.REACHED_END &&
            (mode == MirrorMode.SWEEP || mode == MirrorMode.BACKFILL)
        if (isCompleteSweep) {
            val removed = repository.deleteStaleRows(shelf.key, state.generation)
            if (removed > 0) {
                repository.deleteOrphanTags(shelf.key)
                notifyIncrementalPrune(shelf.key)
            }
            next = next.copy(lastFullSweepAt = now)
        }

        if (mode == MirrorMode.MAINTAIN) {
            val emptyHead = run.itemsSeen == 0 && run.pagesDone > 0 && run.cursor == null
            if (!emptyHead) emptyShelfStreak -= shelf.key
            when {
                emptyHead -> {
                    val streak = (emptyShelfStreak[shelf.key] ?: 0) + 1
                    emptyShelfStreak[shelf.key] = streak
                    if (streak >= EMPTY_HEAD_CONFIRMATIONS && repository.countOf(shelf.key) > 0) {
                        repository.clearShelf(shelf.key)
                        notifyIncrementalPrune(shelf.key)
                    }
                }
                !run.seqInverted && run.seenItemIds.isNotEmpty() -> {
                    val removed = repository.reconcileHeadWindow(
                        shelfKey = shelf.key,
                        maxRemoteSeq = run.highestSeq,
                        minRemoteSeq = run.lowestSeq,
                        ceilingSeq = run.headBlockCeiling,
                        retainedIds = run.seenItemIds.toList()
                    )
                    if (removed > 0) notifyIncrementalPrune(shelf.key)
                }
            }
        }

        repository.upsertState(next)
        maintenanceRequested -= shelf.key
    }

    private suspend fun onPageFailed(state: BookmarkMirrorState, error: Throwable): Tick {
        val now = nowProvider()
        val failures = state.consecutiveFailures + 1
        val httpError = error as? MirrorHttpException
        val httpCode = httpError?.httpCode

        if (httpCode == 429) {
            val backoff = rateLimitCooldownMs(failures, httpError.retryAfterMs)
            intervalMultiplier = min(intervalMultiplier * RATE_LIMIT_SLOWDOWN, MAX_INTERVAL_MULTIPLIER)
            repository.upsertState(
                state.copy(
                    cooldownUntil = now + backoff,
                    consecutiveFailures = failures,
                    lastError = "429 rate limited",
                    lastErrorAt = now,
                    updatedAt = now
                )
            )
            return Tick.Wait(min(backoff, MAX_SINGLE_WAIT_MS))
        }

        val retryable = httpCode == null || httpCode in 500..599 || httpCode == 408
        if (retryable && failures <= MAX_CONSECUTIVE_FAILURES) {
            val backoff = transientBackoffMs(failures)
            repository.upsertState(
                state.copy(
                    consecutiveFailures = failures,
                    lastError = error.message?.take(160) ?: error::class.simpleName,
                    lastErrorAt = now,
                    updatedAt = now
                )
            )
            return Tick.Wait(min(backoff, MAX_SINGLE_WAIT_MS))
        }

        if (activeRun?.mode == MirrorMode.MAINTAIN) maintenanceRequested += state.shelfKey
        repository.upsertState(
            state.copy(
                consecutiveFailures = failures,
                lastError = error.message?.take(160) ?: error::class.simpleName,
                lastErrorAt = now,
                updatedAt = now
            )
        )
        activeRun = null
        _activeShelfKey.value = null
        return Tick.Wait(PARKED_RETRY_MS)
    }

    private fun notifyIncrementalPrune(shelfKey: String) {
        val current = _reconcilePruneVersions.value[shelfKey] ?: 0L
        _reconcilePruneVersions.value = _reconcilePruneVersions.value + (shelfKey to (current + 1L))
    }

    private fun shelfKeysOf(uid: Long, contentType: MirrorContentType): List<String> =
        MirrorRestrict.entries.map { BookmarkShelf(uid, contentType, it).key }

    private fun newState(shelf: BookmarkShelf, now: Long) = BookmarkMirrorState(
        shelfKey = shelf.key,
        ownerUid = shelf.ownerUid,
        contentType = shelf.contentType.code,
        restrictCode = shelf.restrict.code,
        phase = MirrorPhase.NEVER,
        nextUrl = null,
        generation = 0,
        nextBackfillSeq = 0L,
        headSeqCursor = 0L,
        headBlockCeiling = 0L,
        pagesThisRun = 0,
        itemsThisRun = 0,
        firstCompletedAt = 0L,
        lastSyncedAt = 0L,
        lastFullSweepAt = 0L,
        lastErrorAt = 0L,
        lastError = null,
        consecutiveFailures = 0,
        cooldownUntil = 0L,
        updatedAt = now
    )

    private suspend fun awaitRateLimitWindow() {
        if (pageIntervalMs <= 0L) return
        val gap = nowProvider() - lastRequestFinishedAt
        val required = nextPageDelayMs()
        if (lastRequestFinishedAt > 0L && gap < required) {
            delay(required - gap)
        }
    }

    private fun nextPageDelayMs(): Long {
        val base = pageIntervalMs * intervalMultiplier
        val jitter = base * JITTER_RATIO
        return (base + Random.nextDouble(-jitter, jitter)).toLong().coerceAtLeast(1_000L)
    }

    private fun rateLimitCooldownMs(failures: Int, retryAfterMs: Long?): Long {
        val stepped = RATE_LIMIT_COOLDOWNS[min(failures - 1, RATE_LIMIT_COOLDOWNS.lastIndex)]
        val serverAsked = (retryAfterMs ?: 0L).coerceIn(0L, MAX_RETRY_AFTER_MS)
        return maxOf(stepped, serverAsked)
    }

    private fun transientBackoffMs(failures: Int): Long =
        min(TRANSIENT_BASE_BACKOFF_MS shl min(failures - 1, 5), MAX_TRANSIENT_BACKOFF_MS)

    private fun isFeatureEnabled(): Boolean =
        runCatching { settingsRepository.load().shaftNative.bookmarkMirrorEnabled }.getOrDefault(true)

    private fun activeUid(): Long =
        runCatching { accountRepository.getActiveAccount()?.userId ?: 0L }.getOrDefault(0L)

    internal sealed interface Tick {
        data object Fetched : Tick
        data object Idle : Tick
        data class Wait(val ms: Long) : Tick
    }

    private enum class MirrorMode { BACKFILL, MAINTAIN, SWEEP }
    private enum class FinishReason { REACHED_END, KNOWN_STREAK, PAGE_BUDGET }

    private class FetchedMirrorItem(
        val id: Long,
        private val build: (seq: Long, generation: Int, now: Long) -> MirrorRow
    ) {
        fun toRow(seq: Long, generation: Int, now: Long): MirrorRow = build(seq, generation, now)
    }

    private class FetchedMirrorPage(val items: List<FetchedMirrorItem>, val nextUrl: String?)
    private class MirrorJob(val shelf: BookmarkShelf, val state: BookmarkMirrorState, val mode: MirrorMode)
    private class RunStart(val state: BookmarkMirrorState, val cursor: String?)
    private class PageWriteResult(val newCount: Int, val headCursor: Long, val backfillSeq: Long)

    private class MirrorRun(
        val shelf: BookmarkShelf,
        val mode: MirrorMode,
        val generation: Int,
        var cursor: String?,
        var headCursor: Long,
        var backfillSeq: Long,
        val headBlockCeiling: Long = 0L
    ) {
        var pagesDone: Int = 0
        var itemsSeen: Int = 0
        var newItems: Int = 0
        var knownStreak: Int = 0
        val seenItemIds = LinkedHashSet<Long>()
        var highestSeq: Long? = null
        var lowestSeq: Long? = null
        var seqInverted: Boolean = false
        private var lastSeq: Long? = null

        fun recordItem(id: Long, seq: Long) {
            seenItemIds.add(id)
            highestSeq = maxOf(highestSeq ?: seq, seq)
            lowestSeq = minOf(lowestSeq ?: seq, seq)
            lastSeq?.let { if (seq >= it) seqInverted = true }
            lastSeq = seq
        }
    }

    companion object {
        const val PAGE_INTERVAL_MS: Long = 5_000L
        private const val JITTER_RATIO = 0.15
        private const val RATE_LIMIT_SLOWDOWN = 1.6
        private const val MAX_INTERVAL_MULTIPLIER = 4.0
        private val RATE_LIMIT_COOLDOWNS = longArrayOf(2 * 60_000L, 5 * 60_000L, 15 * 60_000L, 30 * 60_000L)
        private const val MAX_RETRY_AFTER_MS = 30 * 60_000L
        private const val TRANSIENT_BASE_BACKOFF_MS = 30_000L
        private const val MAX_TRANSIENT_BACKOFF_MS = 15 * 60_000L
        private const val MAX_CONSECUTIVE_FAILURES = 8
        private const val MAX_SINGLE_WAIT_MS = 10 * 60_000L
        private const val PARKED_RETRY_MS = 30 * 60_000L
        private const val UNEXPECTED_ERROR_BACKOFF_MS = 60_000L
        private const val IDLE_POLL_MS = 15 * 60_000L
        private const val MAINTENANCE_INTERVAL_MS = 6 * 60 * 60_000L
        private const val MIN_MAINTENANCE_GAP_MS = 30_000L
        private const val FULL_SWEEP_INTERVAL_MS = 14L * 24 * 60 * 60_000L
        private const val KNOWN_STREAK_STOP = 60
        private const val EMPTY_HEAD_CONFIRMATIONS = 2
        private const val MAINTAIN_MAX_PAGES = 20
        private const val HEAD_SEQ_BLOCK = 1_000_000L
    }
}
