package org.ptilo.core.domain

enum class PresetRankSort { BOOKMARKS, VIEWS, PUBLISHED, RATE, BOOKMARK_GROWTH, VIEW_GROWTH, FORMULA }

data class PresetRankWeights(val bookmarks: Double = 1.0, val views: Double = 0.01, val rate: Double = 100.0)

data class PresetRankQuery(
    val fromDay: String? = null,
    val toDay: String? = null,
    val fromEpochMs: Long? = null,
    val toEpochMs: Long? = null,
    val sort: PresetRankSort = PresetRankSort.BOOKMARKS,
    val periodMs: Long = 86_400_000,
    val minimumViews: Long = 200,
    val weights: PresetRankWeights = PresetRankWeights(),
    val limit: Int = 50,
    val offset: Int = 0
)

data class PresetRankRow(val work: CollectedPresetWork, val observedAt: Long?, val score: Double?,
                         val sampleFrom: Long?, val sampleTo: Long?)

data class PresetRankTotals(val count: Long, val measured: Long, val medianBookmarks: Double?, val totalViews: Long,
                            val lastObservedAt: Long?, val unread: Long)

data class PresetWorkSample(val capturedAt: Long, val bookmarks: Long, val views: Long)
data class PresetRankOverlap(val shared: Long, val firstOnly: Long, val secondOnly: Long)
data class PresetRankBucket(val label: String, val count: Long)

data class PresetRankInsights(val publications: List<PresetRankBucket>, val distribution: List<PresetRankBucket>,
                              val tags: List<PresetRankBucket>, val artists: List<PresetRankBucket>)

interface PresetCollectionRepository {
    suspend fun activate(accountId: Long, presetId: String, fingerprint: String, now: Long): PresetCollectionRevision
    suspend fun versions(accountId: Long, presetId: String): List<PresetCollectionRevision>
    suspend fun deleteMissing(accountId: Long, presetIds: Set<String>, now: Long)
    suspend fun markSeen(accountId: Long, revisionId: String, now: Long)
    suspend fun start(run: PresetCollectionRun): PresetCollectionRun
    suspend fun lastRun(accountId: Long, revisionId: String, mode: PresetCollectionMode? = null): PresetCollectionRun?
    suspend fun claim(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long): Boolean
    suspend fun renew(run: PresetCollectionRun, token: String, now: Long, expiresAt: Long): Boolean
    suspend fun manualWorkWaiting(run: PresetCollectionRun): Boolean
    suspend fun release(run: PresetCollectionRun, token: String)
    suspend fun control(accountId: Long, runId: String, status: PresetRunStatus, now: Long)
    suspend fun linkedIds(run: PresetCollectionRun, ids: Set<Long>): Set<Long>
    suspend fun savePage(run: PresetCollectionRun, token: String, works: List<CollectedPresetWork>, capture: Boolean,
                         discover: Boolean): PresetCollectionRun?
    suspend fun finish(run: PresetCollectionRun, token: String, watermark: PresetWatermark? = null): Boolean
    suspend fun pendingWorks(run: PresetCollectionRun, limit: Int, afterId: Long = 0L): List<PresetWorkUpdate>
    suspend fun rank(accountId: Long, revisionId: String, query: PresetRankQuery, now: Long): List<PresetRankRow>
    suspend fun totals(accountId: Long, revisionId: String, query: PresetRankQuery): PresetRankTotals
    suspend fun samples(accountId: Long, revisionId: String, workId: Long): List<PresetWorkSample>
    suspend fun insights(accountId: Long, revisionId: String): PresetRankInsights
    suspend fun overlap(accountId: Long, first: String, second: String): PresetRankOverlap
}
