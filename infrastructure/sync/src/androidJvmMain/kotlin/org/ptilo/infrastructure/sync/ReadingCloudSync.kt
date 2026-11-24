package org.ptilo.infrastructure.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.RecommendationSyncArchive
import java.security.MessageDigest

interface ReadingSyncLocal {
    suspend fun mergeMarks(accountId: Long, remote: ReadingMarks): ReadingMarks
    suspend fun mergeReview(accountId: Long, remote: ReadingReviewState): ReadingReviewState
    suspend fun mergeRecommendations(accountId: Long, remote: RecommendationSyncArchive): RecommendationSyncArchive
    suspend fun mergeReader(accountId: Long, remote: ReaderSyncArchive): ReaderSyncArchive
    suspend fun mergeComicReader(accountId: Long, remote: ComicReaderSyncArchive): ComicReaderSyncArchive = remote
    suspend fun mergeStatistics(accountId: Long, remote: StatisticsSyncArchive): StatisticsSyncArchive
    suspend fun mergeCollections(accountId: Long, remote: PresetCollectionSyncArchive): PresetCollectionSyncArchive = remote
    suspend fun mergeFeedProgress(accountId: Long, remote: FeedProgressSyncArchive): FeedProgressSyncArchive = remote

    /** Items each side contributed since the previous call; zero when unsupported. */
    fun takeMergeDelta(): MergeDelta = MergeDelta()
}

/** Independently merged resources keep recommendation, reader, statistics and collection traffic separate from page turns. */
class ReadingCloudSync internal constructor(
    private val codec: ReadingSyncCodec,
    private val transport: ReadingWebDavClient,
    private val local: ReadingSyncLocal
) {
    constructor(baseUrl: String, remotePath: String, credentials: PtiloSyncCredentials, local: ReadingSyncLocal) : this(
        ReadingSyncCodec(credentials.readingSyncKey),
        ReadingWebDavClient(baseUrl, remotePath, credentials.webDavUsername, credentials.webDavPassword),
        local
    )

    suspend fun sync(
        accountId: Long,
        recommendations: Boolean,
        collections: Boolean = true,
        feedProgress: Boolean = true,
        stillActive: () -> Boolean
    ): MergeDelta = withContext(Dispatchers.IO) {
        require(accountId > 0)
        var delta = MergeDelta()
        val namespace = MessageDigest.getInstance("SHA-256").digest("ptilo-reading-v1/$accountId".encodeToByteArray())
            .take(16).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        suspend fun <T> syncResource(kind: String, serializer: KSerializer<T>, empty: T, merge: suspend (Long, T) -> T) {
            val name = "$namespace-$kind.bin"
            repeat(3) {
                ensureActive()
                check(stillActive()) { "同步账号或设置已变更，请重新同步" }
                val remote = transport.pull(name)
                val before = remote.bytes?.let { codec.decode(serializer, it, accountId, kind) } ?: empty
                ensureActive()
                check(stillActive()) { "同步账号或设置已变更，请重新同步" }
                val result = merge(accountId, before)
                delta += local.takeMergeDelta()
                if (result == before) return
                val bytes = codec.encode(serializer, result, accountId, kind)
                ensureActive()
                check(stillActive()) { "同步账号或设置已变更，请重新同步" }
                if (transport.push(name, bytes, remote.etag)) return
            }
            throw ReadingSyncFailure("其他设备正在更新阅读记录，已保留本机变更，请稍后重试")
        }
        syncResource("marks", ReadingMarks.serializer(), ReadingMarks(), local::mergeMarks)
        syncResource("review", ReadingReviewState.serializer(), ReadingReviewState(), local::mergeReview)
        syncResource("reader", ReaderSyncArchive.serializer(), ReaderSyncArchive(), local::mergeReader)
        syncResource("comic_reader", ComicReaderSyncArchive.serializer(), ComicReaderSyncArchive(), local::mergeComicReader)
        syncResource("statistics", StatisticsSyncArchive.serializer(), StatisticsSyncArchive(), local::mergeStatistics)
        if (recommendations) syncResource("recommendations", RecommendationSyncArchive.serializer(), RecommendationSyncArchive(), local::mergeRecommendations)
        if (collections) syncResource("collections", PresetCollectionSyncArchive.serializer(), PresetCollectionSyncArchive(), local::mergeCollections)
        if (feedProgress) syncResource("feed_progress", FeedProgressSyncArchive.serializer(), FeedProgressSyncArchive(), local::mergeFeedProgress)
        delta
    }
}
