package org.ptilo.core.domain.statistics

import kotlinx.serialization.Serializable
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString

@Serializable
enum class BehaviorEventType {
    WORK_VIEW,
    RECOMMEND_IMPRESSION,
    SEARCH_QUERY,
    BOOKMARK_ADD,
    BOOKMARK_REMOVE,
    DOWNLOAD_COMPLETED,
    FOLLOW_USER,
    UNFOLLOW_USER,
    ARTIST_PROFILE_VISIT,
    SESSION_HEARTBEAT,
    RECALL_READ,
    RECALL_SKIP
}

@Serializable
enum class DiscoverySource(val displayName: String) {
    RECOMMENDED("推荐流"),
    SEARCH("搜索"),
    RANKING("排行榜"),
    FOLLOWING("关注流"),
    ARTIST_PROFILE("画师主页"),
    TAG_SEARCH("标签检索"),
    RELATED("相关作品"),
    HISTORY("浏览历史"),
    WATCH_LATER("稍后再看"),
    LIBRARY("收藏库"),
    DIRECT("直达"),
    UNKNOWN("其他"),
    QUICK_REVIEW("快速回顾"),
    ARTIST_RANKING("画师排行榜")
}

@Serializable
enum class StatisticsRange(val displayName: String, val days: Int?) {
    DAYS_7("7 天", 7),
    DAYS_30("30 天", 30),
    DAYS_90("90 天", 90),
    DAYS_180("半年", 180),
    DAYS_365("全年", 365),
    ALL_TIME("全部", null)
}

@Serializable
enum class ActivityMetricType(val displayName: String) {
    BROWSE("浏览"),
    BOOKMARK("收藏"),
    DOWNLOAD("下载"),
    SEARCH("搜索")
}

@Serializable
data class BehaviorEvent(
    val eventId: String = randomUuidString(),
    val accountId: Long = 0L,
    val eventType: BehaviorEventType,
    val workId: Long = 0L,
    val workType: String = "illust",
    val authorId: Long = 0L,
    val authorName: String = "",
    val tags: List<String> = emptyList(),
    val source: DiscoverySource = DiscoverySource.UNKNOWN,
    val queryText: String = "",
    val pageCount: Int = 1,
    val fileFormat: String = "",
    val fileBytes: Long = 0L,
    val durationMs: Long = 0L,
    val isR18: Boolean = false,
    val isAi: Boolean = false,
    val sessionId: String = "",
    val occurredAt: Long = currentTimeMillis(),
    val sourceId: String = "",
    val recallSessionId: String = ""
)

@Serializable
data class OverviewStats(
    val totalViews: Int = 0,
    val uniqueWorksViewed: Int = 0,
    val totalBookmarks: Int = 0,
    val totalUnbookmarks: Int = 0,
    val uniqueAuthorsViewed: Int = 0,
    val totalDownloads: Int = 0,
    val totalDownloadBytes: Long = 0L,
    val uniqueTagsViewed: Int = 0,
    val totalSearches: Int = 0,
    val totalRecommendImpressions: Int = 0,
    val todayViews: Int = 0,
    val weekViews: Int = 0,
    val monthViews: Int = 0,
    val lastActiveDateIso: String? = null,
    val activeStreakDays: Int = 0
)

@Serializable
data class DailyActivityPoint(
    val dateIso: String,
    val epochDay: Long,
    val views: Int = 0,
    val uniqueWorks: Int = 0,
    val bookmarks: Int = 0,
    val downloads: Int = 0,
    val searches: Int = 0,
    val impressions: Int = 0,
    val activeMinutes: Int = 0
) {
    fun countFor(metric: ActivityMetricType): Int = when (metric) {
        ActivityMetricType.BROWSE -> views
        ActivityMetricType.BOOKMARK -> bookmarks
        ActivityMetricType.DOWNLOAD -> downloads
        ActivityMetricType.SEARCH -> searches
    }
}

@Serializable
data class HourlyHeatmapCell(
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val hour: Int,      // 0 .. 23
    val count: Int
)

@Serializable
data class SessionStats(
    val totalSessions: Int = 0,
    val avgWorksPerSession: Double = 0.0,
    val avgDurationMs: Long = 0L,
    val singlePageViews: Int = 0,
    val multiPageViews: Int = 0,
    val mangaViews: Int = 0,
    val ugoiraViews: Int = 0,
    val novelViews: Int = 0
)

@Serializable
data class TagPreferenceStat(
    val tag: String,
    val views: Int,
    val bookmarks: Int,
    val downloads: Int,
    val bookmarkRate: Double,
    val recentDelta: Int = 0
)

@Serializable
data class ArtistPreferenceStat(
    val authorId: Long,
    val authorName: String,
    val views: Int,
    val bookmarks: Int,
    val downloads: Int,
    val bookmarkRate: Double,
    val profileVisits: Int = 0
)

@Serializable
data class SourceConversionStat(
    val source: DiscoverySource,
    val impressions: Int,
    val opens: Int,
    val bookmarks: Int,
    val downloads: Int,
    val openRate: Double,
    val bookmarkRate: Double
)

@Serializable
data class SearchQueryStat(
    val query: String,
    val searchCount: Int,
    val opens: Int,
    val bookmarks: Int,
    val openRate: Double
)

@Serializable
data class MonthlyGrowthPoint(
    val yearMonth: String,
    val newBookmarks: Int,
    val newDownloads: Int,
    val addedBytes: Long
)

@Serializable
data class LibraryStats(
    val totalCompletedDownloads: Int = 0,
    val totalDownloadBytes: Long = 0L,
    val formatCounts: Map<String, Int> = emptyMap(),
    val singlePageDownloads: Int = 0,
    val multiPageDownloads: Int = 0,
    val mangaDownloads: Int = 0,
    val bookmarkedAndDownloaded: Int = 0,
    val unbookmarkedCount: Int = 0,
    val monthlyGrowth: List<MonthlyGrowthPoint> = emptyList()
)

@Serializable
data class SourceIdConversionStat(
    val sourceId: String,
    val impressions: Int,
    val opens: Int,
    val bookmarks: Int,
    val downloads: Int,
    val openRate: Double,
    val bookmarkRate: Double
)

@Serializable
data class StatisticsSnapshot(
    val accountId: Long,
    val range: StatisticsRange,
    val generatedAt: Long,
    val overview: OverviewStats,
    val dailySeries: List<DailyActivityPoint>,
    val hourlyHeatmap: List<HourlyHeatmapCell>,
    val sessionStats: SessionStats,
    val topTagsByViews: List<TagPreferenceStat>,
    val topTagsByBookmarks: List<TagPreferenceStat>,
    val topTagsByRate: List<TagPreferenceStat>,
    val risingTags: List<TagPreferenceStat>,
    val unbookmarkedViewedTags: List<TagPreferenceStat>,
    val topArtistsByViews: List<ArtistPreferenceStat>,
    val topArtistsByBookmarks: List<ArtistPreferenceStat>,
    val sourceConversions: List<SourceConversionStat>,
    val topSearches: List<SearchQueryStat>,
    val libraryStats: LibraryStats,
    val sourceIdConversions: List<SourceIdConversionStat> = emptyList()
)
