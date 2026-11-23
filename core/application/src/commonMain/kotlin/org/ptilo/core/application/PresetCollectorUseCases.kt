package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.ptilo.core.domain.*
import kotlin.random.Random
import kotlin.uuid.Uuid

class PresetCollectorUseCases(
    val repository: PresetCollectionRepository,
    private val gateway: PresetCollectionGateway,
    private val accounts: AccountRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Long = ::currentTimeMillis,
    private val pace: suspend () -> Unit = { delay(Random.nextLong(600L, 1_201L)) },
    private val mute: MuteRepository? = null
) {
    suspend fun activeRevision(preset: SearchPreset): PresetCollectionRevision? {
        val id = accounts.getActiveAccount()?.userId ?: return null
        return repository.activate(id, preset.id, preset.collectionFingerprint(settings.load()), clock())
    }

    suspend fun collect(preset: SearchPreset, mode: PresetCollectionMode, trigger: PresetCollectionTrigger,
                        window: PresetDateWindow? = null, resume: Boolean = false, allowed: () -> Boolean = { true }): PresetCollectionRun? {
        val revision = activeRevision(preset) ?: return null
        val now = clock()
        val day = pixivPublicationDay(now)
        val filter = filterFromSearchPreset(preset)
        val config = preset.collectionConfig
        val effectiveFilter = if (config.unrestrictedTimeRange) {
            filter.copy(durationBucket = null, startDate = null, endDate = null)
        } else filter
        require(preset.query.isNotBlank()) { "搜索关键词不能为空" }
        if (resume) {
            repository.lastRun(revision.accountId, revision.id, mode)?.let { old ->
                if (old.status == PresetRunStatus.PAUSED && old.retryAt?.let { it > now } != true) {
                    repository.control(old.accountId, old.id, PresetRunStatus.QUEUED, now)
                }
            }
        }
        val old = repository.lastRun(revision.accountId, revision.id, mode)
        val windows = if (old?.status in resumable && old?.reason != "coverage_incomplete" && old != null) old.checkpoint.windows
        else presetCollectionWindows(effectiveFilter, mode, day, window, revision.watermark, unrestricted = config.unrestrictedTimeRange)
        var run = repository.start(PresetCollectionRun(
            Uuid.random().toString(), revision.id, revision.accountId, mode, trigger, PresetRunStatus.QUEUED,
            PresetCollectionCheckpoint(day.toString(), windows), now, now
        ))
        val token = Uuid.random().toString()
        if (!allowed() || !repository.claim(run, token, now, now + LEASE_MS)) return run
        if (run.status == PresetRunStatus.PAUSED) run = run.copy(status = PresetRunStatus.QUEUED)
        try {
            repeat(config.maxPages.coerceIn(1, 200)) {
                val piece = run.checkpoint.windows.firstOrNull() ?: return@repeat
                if (!renew(run, token)) return current(run)
                if (!allowed() || shouldYield(run)) return finish(run, token, PresetRunStatus.PARTIAL, "yielded")
                val accountSettings = settings.load()
                if (!samePreset(preset, accountSettings)) return pause(run, token, "preset_changed", null)
                val actual = effectiveFilter.copy(sort = ShaftSortType.DATE_DESC, durationBucket = null, startDate = piece.from, endDate = piece.to)
                val page = gateway.searchCollectionPage(run.accountId, accountSettings, preset.query, actual, run.checkpoint.anchorDay, run.checkpoint.cursor)
                val works = page.works.filter { work ->
                    val publishedDay = work.publishedDay
                    val from = piece.from
                    val to = piece.to
                    work.id > 0 &&
                        (from == null || publishedDay == null || publishedDay >= from) &&
                        (to == null || publishedDay == null || publishedDay <= to)
                }.let { if (accountSettings.filterMutedInFeeds) filterMuted(it) else it }
                val linked = repository.linkedIds(run, works.mapTo(mutableSetOf()) { it.id })
                val checkpoint = run.checkpoint.advanceDiscovery(mode, works, linked, revision.watermark, page.nextCursor)
                run = repository.savePage(
                    run.copy(checkpoint = checkpoint, status = PresetRunStatus.DISCOVERING, updatedAt = clock(), pages = run.pages + 1),
                    token, works, config.captureSnapshots, discover = mode != PresetCollectionMode.SNAPSHOT_REFRESH
                ) ?: return current(run)
                pace()
            }
            if (run.checkpoint.windows.isNotEmpty()) return finish(run, token, PresetRunStatus.PARTIAL, "page_budget")
            val discoveryWatermark = run.checkpoint.observedWatermark?.takeIf { mode == PresetCollectionMode.INCREMENTAL && !run.checkpoint.coverageIncomplete }
            if (discoveryWatermark != null && !repository.finish(run, token, discoveryWatermark)) return current(run)
            run = updateDetails(preset, run.copy(reason = null), token, allowed)
            if (!renew(run, token)) return current(run)
            return when {
                run.reason == "detail_budget" || run.reason == "yielded" -> finish(run, token, PresetRunStatus.PARTIAL, run.reason)
                run.checkpoint.retryWorkIds.isNotEmpty() -> {
                    val reset = run.checkpoint.copy(detailAfterId = 0)
                    finish(run.copy(checkpoint = reset), token, PresetRunStatus.PARTIAL, "detail_retry", clock() + 60_000)
                }
                run.checkpoint.coverageIncomplete -> finish(run, token, PresetRunStatus.PARTIAL, "coverage_incomplete")
                else -> finish(run, token, PresetRunStatus.COMPLETED, null, watermark =
                    discoveryWatermark)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: PresetCollectionNetworkException) {
            run = current(run)
            val wait = maxOf(error.retryAfterMs ?: 0, (30_000L shl minOf(run.attempts, 8)))
            return if (error.status in setOf(401, 403)) pause(run, token, "check_account", null)
            else if (error.status in setOf(400, 404, 410, 422)) finish(run, token, PresetRunStatus.FAILED, "search_rejected")
            else pause(run, token, if (error.status == 429) "rate_limit" else "network", clock() + wait)
        } finally {
            withContext(NonCancellable) { repository.release(run, token) }
        }
    }

    private suspend fun updateDetails(preset: SearchPreset, initial: PresetCollectionRun, token: String,
                                      allowed: () -> Boolean): PresetCollectionRun {
        var run = initial
        var requests = 0
        val budget = preset.collectionConfig.maxDetailsPerRun.coerceIn(1, 220)
        val retry = run.checkpoint.retryWorkIds.toMutableSet()
        val unavailable = run.checkpoint.unavailableWorkIds.toMutableSet()
        var after = run.checkpoint.detailAfterId
        val batch = mutableListOf<CollectedPresetWork>()
        var dirty = false

        suspend fun flushBatch(): Boolean {
            if (!dirty && batch.isEmpty()) return true
            val checkpoint = run.checkpoint.copy(
                retryWorkIds = retry.toList(),
                unavailableWorkIds = unavailable.toList(),
                detailAfterId = after
            )
            val saved = repository.savePage(
                run.copy(checkpoint = checkpoint, status = PresetRunStatus.UPDATING, updatedAt = clock()),
                token,
                batch.toList(),
                preset.collectionConfig.captureSnapshots,
                discover = false
            )
            batch.clear()
            dirty = false
            if (saved == null) {
                run = current(run)
                return false
            }
            run = saved
            return true
        }

        do {
            val candidates = repository.pendingWorks(run, 200, after)
            if (candidates.isEmpty()) break
            for (candidate in candidates) {
                after = candidate.work.id
                val forced = candidate.work.id in retry
                if (candidate.work.id in unavailable || !forced && !needsDetails(candidate, preset.collectionConfig, run.mode, clock())) continue
                if (requests >= budget) {
                    flushBatch()
                    return run.copy(reason = "detail_budget")
                }
                requests++
                if (!renew(run, token)) {
                    flushBatch()
                    return current(run)
                }
                if (!allowed() || shouldYield(run)) {
                    flushBatch()
                    return run.copy(reason = "yielded")
                }
                val accountSettings = settings.load()
                if (!samePreset(preset, accountSettings)) {
                    flushBatch()
                    return pause(run, token, "preset_changed", null)
                }
                val work = try {
                    gateway.collectionWork(run.accountId, accountSettings, candidate.work.id)
                } catch (error: PresetCollectionNetworkException) {
                    if (error.status != 404 && error.status != 410) {
                        flushBatch()
                        throw error
                    }
                    null
                }
                if (work != null && (work.bookmarks == null || work.views == null)) retry += candidate.work.id
                else retry -= candidate.work.id
                if (work == null) {
                    // A removed work stays in its historical pool and does not block other detail requests.
                    unavailable += candidate.work.id
                    run = run.copy(checkpoint = run.checkpoint.copy(detailFailures = run.checkpoint.detailFailures + 1))
                } else {
                    batch += work
                }
                dirty = true
                if (batch.size >= DETAIL_SAVE_BATCH_SIZE) {
                    if (!flushBatch()) return run
                }
                pace()
            }
        } while (candidates.size == 200)
        flushBatch()
        return run
    }

    private fun filterMuted(works: List<CollectedPresetWork>): List<CollectedPresetWork> {
        val muted = mute ?: return works
        val users = muted.getMutedUsers().mapTo(hashSetOf()) { it.userId }
        val tags = muted.getMutedTags().mapTo(hashSetOf()) { it.tagName.lowercase() }
        val ids = muted.getMutedWorks().mapTo(hashSetOf()) { it.workId }
        return works.filterNot { it.id in ids || it.authorId in users || it.tags.any { tag -> tag.lowercase() in tags } }
    }

    private suspend fun shouldYield(run: PresetCollectionRun) = run.trigger != PresetCollectionTrigger.MANUAL && repository.manualWorkWaiting(run)

    private suspend fun renew(run: PresetCollectionRun, token: String): Boolean {
        val now = clock()
        return accounts.getActiveAccount()?.userId == run.accountId && repository.renew(run, token, now, now + LEASE_MS)
    }

    private fun samePreset(preset: SearchPreset, settings: PtiloSettings): Boolean = settings.searchPresets.any {
        it.id == preset.id && it.collectionFingerprint(settings) == preset.collectionFingerprint(settings)
    }

    private suspend fun current(run: PresetCollectionRun) = repository.lastRun(run.accountId, run.revisionId, run.mode) ?: run

    private suspend fun pause(run: PresetCollectionRun, token: String, reason: String, until: Long?) =
        finish(run.copy(attempts = run.attempts + 1), token, PresetRunStatus.PAUSED, reason, until)

    private suspend fun finish(run: PresetCollectionRun, token: String, status: PresetRunStatus,
                               reason: String?, retryAt: Long? = null, watermark: PresetWatermark? = null): PresetCollectionRun {
        val result = run.copy(status = status, reason = reason, retryAt = retryAt, updatedAt = clock())
        return if (repository.finish(result, token, watermark)) result else current(run)
    }

    companion object {
        private const val LEASE_MS = 120_000L
        private const val DETAIL_SAVE_BATCH_SIZE = 20
        internal val resumable = setOf(PresetRunStatus.QUEUED, PresetRunStatus.DISCOVERING, PresetRunStatus.UPDATING, PresetRunStatus.PAUSED, PresetRunStatus.PARTIAL)
    }
}

private const val THIRTY_DAYS_MS = 30L * 86_400_000L
private const val HALF_YEAR_MS = 180L * 86_400_000L

internal fun needsDetails(work: PresetWorkUpdate, config: PresetCollectionConfig, mode: PresetCollectionMode, now: Long): Boolean {
    val observedAt = work.observedAt ?: return true
    if (work.work.bookmarks == null || work.work.views == null) return true
    if (mode != PresetCollectionMode.INCREMENTAL && mode != PresetCollectionMode.SNAPSHOT_REFRESH) return false
    val age = work.work.publishedAt?.let { (now - it).coerceAtLeast(0) } ?: Long.MAX_VALUE
    val minutes = when {
        age < THIRTY_DAYS_MS -> config.newestMinutes
        age < HALF_YEAR_MS -> config.recentMinutes
        else -> config.olderMinutes
    }.coerceAtLeast(1)
    val maxInterval = maxOf(43_200L, minutes.toLong())
    val interval = minOf(maxInterval, minutes.toLong() shl ((work.unchangedCount / 3).coerceIn(0, 6)))
    return now - observedAt >= interval * 60_000L
}
