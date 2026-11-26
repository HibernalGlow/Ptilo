package org.ptilo.core.domain.mirror

import kotlinx.coroutines.flow.Flow
import org.ptilo.core.domain.PtiloSettings

interface BookmarkMirrorRepository {
    suspend fun writePage(rows: List<BookmarkMirrorItem>, tags: List<BookmarkMirrorTag>)
    suspend fun existingSeqs(shelfKey: String, targetIds: List<Long>): List<MirrorIdSeq>
    suspend fun deleteStaleRows(shelfKey: String, generation: Int): Int
    suspend fun deleteOrphanTags(shelfKey: String): Int
    suspend fun reconcileHeadWindow(
        shelfKey: String,
        maxRemoteSeq: Long?,
        minRemoteSeq: Long?,
        ceilingSeq: Long,
        retainedIds: List<Long>
    ): Int
    suspend fun deleteTarget(ownerUid: Long, contentType: Int, targetId: Long): Int
    suspend fun deleteTargetTags(shelfKeys: List<String>, targetId: Long): Int
    suspend fun clearShelf(shelfKey: String)
    suspend fun purgeOwner(ownerUid: Long)

    suspend fun upsertState(state: BookmarkMirrorState)
    suspend fun findState(shelfKey: String): BookmarkMirrorState?
    suspend fun allStates(): List<BookmarkMirrorState>
    suspend fun deleteState(shelfKey: String)

    fun observeStates(ownerUid: Long): Flow<List<BookmarkMirrorState>>
    fun observeOwnerCount(ownerUid: Long): Flow<Int>

    suspend fun countOf(shelfKey: String): Int
    suspend fun findRow(shelfKey: String, targetId: Long): BookmarkMirrorItem?
    suspend fun followedUserIds(publicKey: String, privateKey: String): List<Long>
    suspend fun mirroredAmong(ownerUid: Long, contentType: Int, targetIds: List<Long>): List<Long>

    suspend fun queryRows(filter: BookmarkFilter, limit: Int, offset: Int): List<BookmarkMirrorItem>
    suspend fun queryCount(filter: BookmarkFilter): Int
    suspend fun queryTagFacets(filter: BookmarkFilter, limit: Int): List<BookmarkTagFacet>
    suspend fun queryAuthorFacets(filter: BookmarkFilter, limit: Int): List<BookmarkAuthorFacet>
    suspend fun queryYearFacets(shelfKey: String): List<BookmarkYearFacet>
}

class MirrorHttpException(
    val httpCode: Int,
    val retryAfterMs: Long? = null,
    override val message: String = "HTTP $httpCode"
) : Exception(message)

data class MirrorFetchedPage<T>(
    val items: List<T>,
    val nextUrl: String?
)

interface BookmarkMirrorGateway {
    suspend fun fetchIllustBookmarksPage(
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: MirrorRestrict,
        nextUrl: String?
    ): MirrorFetchedPage<MirrorIllustPayload>

    suspend fun fetchNovelBookmarksPage(
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: MirrorRestrict,
        nextUrl: String?
    ): MirrorFetchedPage<MirrorNovelPayload>

    suspend fun fetchFollowingUsersPage(
        settings: PtiloSettings,
        ownerUid: Long,
        restrict: MirrorRestrict,
        nextUrl: String?
    ): MirrorFetchedPage<MirrorUserPreviewPayload>
}
