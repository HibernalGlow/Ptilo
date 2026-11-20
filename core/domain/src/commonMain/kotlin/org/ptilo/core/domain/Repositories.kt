package org.ptilo.core.domain

import org.ptilo.core.contracts.DiagnosticReportDto

interface AuthGateway {
    fun createPkceSession(): Pair<String, String> // (loginUrl, codeVerifier)
    fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String): Result<AccountSession>
    fun refreshToken(settings: PtiloSettings, refreshToken: String): Result<AccountSession>
}

interface PixivGateway {
    suspend fun getWalkthroughIllusts(settings: PtiloSettings): PagedItems<PixivIllust>
    suspend fun getRecommendedIllusts(settings: PtiloSettings, cursor: String? = null): PagedItems<PixivIllust>
    suspend fun getFollowingIllusts(settings: PtiloSettings, restrict: String = "all", cursor: String? = null): PagedItems<PixivIllust>
    suspend fun getRelatedIllusts(settings: PtiloSettings, illustId: Long, cursor: String? = null): PagedItems<PixivIllust>
    suspend fun getIllustRanking(
        settings: PtiloSettings,
        mode: String = "day",
        date: String? = null,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivIllust>
    suspend fun getIllustDetail(settings: PtiloSettings, illustId: Long): PixivIllust
    suspend fun getUgoiraMetadata(settings: PtiloSettings, illustId: Long): UgoiraMetadata
    suspend fun searchIllusts(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType = SearchSortType.DATE_DESC,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivIllust>

    suspend fun searchIllustsAdvanced(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType = SearchSortType.DATE_DESC,
        searchTarget: SearchTargetType = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
        startDate: String? = null,
        endDate: String? = null,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivIllust> = searchIllusts(settings, query, sort, offset, cursor)

    suspend fun searchNovels(
        settings: PtiloSettings,
        query: String,
        sort: SearchSortType = SearchSortType.DATE_DESC,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivNovel>

    suspend fun searchUsers(
        settings: PtiloSettings,
        query: String,
        offset: Int = 0
    ): PagedItems<PixivUser>

    suspend fun getUserDetail(settings: PtiloSettings, userId: Long): org.ptilo.core.contracts.UserDetailDto
    suspend fun followUser(settings: PtiloSettings, userId: Long, restrict: String = "public")
    suspend fun unfollowUser(settings: PtiloSettings, userId: Long)
    suspend fun getUserIllusts(settings: PtiloSettings, userId: Long, offset: Int = 0, cursor: String? = null): PagedItems<PixivIllust>

    suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String = "public")
    suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long)
    suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long? = null): PagedItems<PixivIllust>

    suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long): PixivNovel
    suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent
    suspend fun addNovelBookmark(settings: PtiloSettings, novelId: Long, restrict: String = "public") = Unit
    suspend fun deleteNovelBookmark(settings: PtiloSettings, novelId: Long) = Unit
    suspend fun getUserBookmarkNovels(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<PixivNovel> = PagedItems(emptyList())
    suspend fun getIllustSeries(settings: PtiloSettings, seriesId: Long, cursor: String? = null): org.ptilo.core.contracts.IllustSeriesDetailDto =
        org.ptilo.core.contracts.IllustSeriesDetailDto(id = seriesId, title = "")
    suspend fun getNovelSeries(settings: PtiloSettings, seriesId: Long, cursor: String? = null): org.ptilo.core.contracts.NovelSeriesDetailDto =
        org.ptilo.core.contracts.NovelSeriesDetailDto(id = seriesId, title = "")

    suspend fun getTrendingIllustTags(settings: PtiloSettings): List<org.ptilo.core.contracts.TrendingTagDto>
    suspend fun getIllustComments(settings: PtiloSettings, illustId: Long): List<org.ptilo.core.contracts.IllustCommentDto>
    suspend fun postIllustComment(settings: PtiloSettings, illustId: Long, comment: String)

    suspend fun getUserFollowing(
        settings: PtiloSettings,
        userId: Long,
        restrict: String = "public",
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivUser>

    suspend fun getNovelMarkers(settings: PtiloSettings, cursor: String? = null): PagedItems<MarkedNovel> =
        PagedItems(emptyList())
    suspend fun addNovelMarker(settings: PtiloSettings, novelId: Long, page: Int) = Unit
    suspend fun deleteNovelMarker(settings: PtiloSettings, novelId: Long) = Unit
}

interface MuteRepository {
    fun addMuteTag(tag: String)
    fun removeMuteTag(tag: String): Boolean
    fun getMutedTags(): List<MutedTag>
    fun isTagMuted(tag: String): Boolean

    fun addMuteUser(userId: Long, userName: String = "")
    fun removeMuteUser(userId: Long): Boolean
    fun getMutedUsers(): List<MutedUser>
    fun isUserMuted(userId: Long): Boolean

    fun addMuteWork(workId: Long, workType: String = "illust", title: String = "")
    fun removeMuteWork(workId: Long, workType: String = "illust"): Boolean
    fun getMutedWorks(workType: String? = null): List<MutedWork>
    fun isWorkMuted(workId: Long, workType: String = "illust"): Boolean
}

interface WatchLaterRepository {
    fun addWatchLater(entry: WatchLaterEntry)
    fun removeWatchLater(workId: Long, workType: String = "illust"): Boolean
    fun listWatchLater(limit: Int = 100, offset: Int = 0): List<WatchLaterEntry>
    fun isWatchLater(workId: Long, workType: String = "illust"): Boolean
    fun clearAll()
}

interface DownloadGateway {
    suspend fun downloadFile(
        url: String,
        destPath: String,
        settings: PtiloSettings,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Long>
}

interface NetworkDiagnosticsGateway {
    suspend fun runDiagnostics(settings: PtiloSettings): DiagnosticReportDto
}

interface AccountRepository {
    fun getActiveAccount(): AccountSession?
    fun getAllAccounts(): List<AccountSession>
    fun saveAndActivate(account: AccountSession)
    fun switchAccount(userId: Long): Boolean
    fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long)
    fun removeAccount(userId: Long): Boolean
}

interface TaskRepository {
    fun saveTask(task: DownloadTask)
    fun getTask(taskId: String): DownloadTask?
    fun listTasks(limit: Int = 100, offset: Int = 0): List<DownloadTask>
    fun deleteTask(taskId: String): Boolean
}

interface SettingsRepository {
    fun load(): PtiloSettings
    fun save(settings: PtiloSettings)
}

interface HistoryRepository {
    fun recordVisit(entry: BrowseHistoryEntry)
    fun listRecent(limit: Int = 100): List<BrowseHistoryEntry>
    fun clearAll()
}
