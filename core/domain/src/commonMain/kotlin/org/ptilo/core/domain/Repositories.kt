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

    suspend fun searchIllustsV3(
        settings: PtiloSettings,
        query: String,
        filter: ShaftSearchFilterV3,
        todayIso: String,
        offset: Int = 0,
        cursor: String? = null
    ): PagedItems<PixivIllust> {
        val (resolvedStart, resolvedEnd) = filter.resolvedDateRange(todayIso)
        val legacyTarget = when (filter.searchTarget) {
            ShaftSearchTarget.ExactMatchForTags -> SearchTargetType.EXACT_MATCH_FOR_TAGS
            ShaftSearchTarget.TitleAndCaption -> SearchTargetType.TITLE_AND_CAPTION
            else -> SearchTargetType.PARTIAL_MATCH_FOR_TAGS
        }
        return searchIllustsAdvanced(
            settings = settings,
            query = filter.effectiveWord(query),
            sort = ShaftSortType.toLegacy(filter.sort),
            searchTarget = legacyTarget,
            startDate = resolvedStart,
            endDate = resolvedEnd,
            offset = offset,
            cursor = cursor
        )
    }

    suspend fun getSearchOptions(
        settings: PtiloSettings,
        word: String = "pixiv"
    ): ShaftSearchOptionsResponse? = null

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
    suspend fun getUserManga(settings: PtiloSettings, userId: Long, offset: Int = 0, cursor: String? = null): PagedItems<PixivIllust> =
        PagedItems(emptyList())
    suspend fun getUserMangaSeries(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<org.ptilo.core.contracts.UserMangaSeriesItemDto> =
        PagedItems(emptyList())
    suspend fun getUserNovelSeries(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<org.ptilo.core.contracts.UserNovelSeriesItemDto> =
        PagedItems(emptyList())

    suspend fun addIllustBookmark(settings: PtiloSettings, illustId: Long, restrict: String = "public")
    suspend fun deleteIllustBookmark(settings: PtiloSettings, illustId: Long)
    suspend fun postLike(settings: PtiloSettings, illustId: Long) = Unit
    suspend fun getUserBookmarkIllusts(settings: PtiloSettings, userId: Long, maxBookmarkId: Long? = null): PagedItems<PixivIllust>

    suspend fun getNovelDetail(settings: PtiloSettings, novelId: Long): PixivNovel
    suspend fun getNovelContent(settings: PtiloSettings, novelId: Long): NovelContent
    suspend fun addNovelBookmark(settings: PtiloSettings, novelId: Long, restrict: String = "public") = Unit
    suspend fun deleteNovelBookmark(settings: PtiloSettings, novelId: Long) = Unit
    suspend fun getUserBookmarkNovels(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<PixivNovel> = PagedItems(emptyList())

    /**
     * 按收藏标签分页枚举收藏作品，`cursor` 为服务端返回的 next_url（已含 restrict/tag）。
     * 默认实现退化为不带标签的基础分页，保持既有 Mock/测试零破坏；真实网关必须覆写。
     */
    suspend fun getUserBookmarkIllustsByTag(
        settings: PtiloSettings,
        userId: Long,
        restrict: String = "public",
        tag: String,
        cursor: String? = null
    ): PagedItems<PixivIllust> = getUserBookmarkIllusts(settings, userId)

    suspend fun getUserBookmarkNovelsByTag(
        settings: PtiloSettings,
        userId: Long,
        restrict: String = "public",
        tag: String,
        cursor: String? = null
    ): PagedItems<PixivNovel> = getUserBookmarkNovels(settings, userId, cursor)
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

    // ── 上游 Shaft 完整迁移扩展接口（提供默认空实现以保持现有 Mock/测试零破坏） ──
    suspend fun getNewIllusts(settings: PtiloSettings, contentType: String = "illust", cursor: String? = null): PagedItems<PixivIllust> =
        PagedItems(emptyList())
    suspend fun getNewNovels(settings: PtiloSettings, cursor: String? = null): PagedItems<PixivNovel> =
        PagedItems(emptyList())
    suspend fun getRecommendedNovels(settings: PtiloSettings, cursor: String? = null): PagedItems<PixivNovel> =
        PagedItems(emptyList())
    suspend fun getNovelRecommendations(settings: PtiloSettings, cursor: String? = null): NovelRecommendations =
        NovelRecommendations(getRecommendedNovels(settings, cursor))
    suspend fun getFollowingNovels(settings: PtiloSettings, restrict: String = "all", cursor: String? = null): PagedItems<PixivNovel> =
        PagedItems(emptyList())
    suspend fun getNovelRanking(settings: PtiloSettings, mode: String = "day", date: String? = null, cursor: String? = null): PagedItems<PixivNovel> =
        PagedItems(emptyList())
    suspend fun getNiceFriendIllusts(settings: PtiloSettings, cursor: String? = null): PagedItems<PixivIllust> =
        PagedItems(emptyList())
    suspend fun getSpotlightArticles(settings: PtiloSettings, category: String = "all", cursor: String? = null): PagedItems<org.ptilo.core.contracts.SpotlightArticleDto> =
        PagedItems(emptyList())
    suspend fun searchAutocomplete(settings: PtiloSettings, word: String): List<org.ptilo.core.contracts.SearchAutocompleteTagDto> =
        emptyList()
    suspend fun getTrendingNovelTags(settings: PtiloSettings): List<org.ptilo.core.contracts.TrendingTagDto> =
        emptyList()
    suspend fun getUserFans(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<PixivUser> =
        PagedItems(emptyList())
    suspend fun getUserPixivFriends(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<PixivUser> =
        PagedItems(emptyList())
    suspend fun getRecommendedUsers(settings: PtiloSettings, cursor: String? = null): PagedItems<PixivUser> =
        PagedItems(emptyList())
    suspend fun getRelatedUsers(settings: PtiloSettings, seedUserId: Long, cursor: String? = null): PagedItems<PixivUser> =
        PagedItems(emptyList())
    suspend fun getUserNovels(settings: PtiloSettings, userId: Long, cursor: String? = null): PagedItems<PixivNovel> =
        PagedItems(emptyList())
    suspend fun addIllustBookmarkWithTags(settings: PtiloSettings, illustId: Long, restrict: String = "public", tags: List<String> = emptyList()) =
        addIllustBookmark(settings, illustId, restrict)
    suspend fun addNovelBookmarkWithTags(settings: PtiloSettings, novelId: Long, restrict: String = "public", tags: List<String> = emptyList()) =
        addNovelBookmark(settings, novelId, restrict)
    suspend fun getAllIllustBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String = "public", cursor: String? = null): PagedItems<org.ptilo.core.contracts.BookmarkTagDto> =
        PagedItems(emptyList())
    suspend fun getAllNovelBookmarkTags(settings: PtiloSettings, userId: Long, restrict: String = "public", cursor: String? = null): PagedItems<org.ptilo.core.contracts.BookmarkTagDto> =
        PagedItems(emptyList())
    suspend fun getIllustBookmarkDetailTags(settings: PtiloSettings, illustId: Long): List<org.ptilo.core.contracts.BookmarkTagDto> =
        emptyList()
    suspend fun getNovelBookmarkDetailTags(settings: PtiloSettings, novelId: Long): List<org.ptilo.core.contracts.BookmarkTagDto> =
        emptyList()
    suspend fun getBookmarkSyncState(settings: PtiloSettings, type: String, id: Long): BookmarkSyncState =
        error("当前 Pixiv 网关不支持安全读取收藏状态")
    suspend fun getWatchlistManga(settings: PtiloSettings, cursor: String? = null): PagedItems<org.ptilo.core.contracts.WatchlistSeriesDto> =
        PagedItems(emptyList())
    suspend fun getWatchlistNovel(settings: PtiloSettings, cursor: String? = null): PagedItems<org.ptilo.core.contracts.WatchlistSeriesDto> =
        PagedItems(emptyList())
    suspend fun addWatchlistManga(settings: PtiloSettings, seriesId: Long) = Unit
    suspend fun deleteWatchlistManga(settings: PtiloSettings, seriesId: Long) = Unit
    suspend fun addWatchlistNovel(settings: PtiloSettings, seriesId: Long) = Unit
    suspend fun deleteWatchlistNovel(settings: PtiloSettings, seriesId: Long) = Unit
    suspend fun getNovelComments(settings: PtiloSettings, novelId: Long, cursor: String? = null): PagedItems<org.ptilo.core.contracts.IllustCommentDto> =
        PagedItems(emptyList())
    suspend fun postNovelComment(settings: PtiloSettings, novelId: Long, comment: String, parentCommentId: Long? = null, stampId: Long? = null) = Unit
    suspend fun getCommentReplies(settings: PtiloSettings, type: String = "illust", commentId: Long, cursor: String? = null): PagedItems<org.ptilo.core.contracts.IllustCommentDto> =
        PagedItems(emptyList())
    suspend fun deleteComment(settings: PtiloSettings, type: String = "illust", commentId: Long) = Unit
    suspend fun getCommentStamps(settings: PtiloSettings): List<org.ptilo.core.contracts.CommentStampDto> =
        emptyList()
    suspend fun getIllustReportTopics(settings: PtiloSettings): List<org.ptilo.core.contracts.ReportTopicDto> =
        emptyList()
    suspend fun postIllustReport(settings: PtiloSettings, illustId: Long, topicId: Int, description: String) = Unit
    suspend fun getNotifications(settings: PtiloSettings, cursor: String? = null): PagedItems<org.ptilo.core.contracts.NotificationItemDto> =
        PagedItems(emptyList())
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
    suspend fun findSharedAsset(
        source: String,
        workId: String,
        slot: String,
        preferredFormats: List<String> = emptyList(),
    ): String? = null

    suspend fun registerSharedAsset(
        source: String,
        workId: String,
        slot: String,
        variant: String,
        kind: String,
        format: String,
        path: String,
        sourceUrl: String? = null,
    ) = Unit

    suspend fun findSharedIllustrationPage(illustId: Long, pageIndex: Int, url: String): String? =
        findSharedAsset(
            source = "pixiv",
            workId = illustId.toString(),
            slot = "p$pageIndex",
        )

    suspend fun registerSharedIllustrationPage(illustId: Long, pageIndex: Int, path: String) {
        val ext = path.substringAfterLast('.', "jpg").lowercase()
        registerSharedAsset(
            source = "pixiv",
            workId = illustId.toString(),
            slot = "p$pageIndex",
            variant = "original",
            kind = "image",
            format = ext,
            path = path,
        )
    }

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
