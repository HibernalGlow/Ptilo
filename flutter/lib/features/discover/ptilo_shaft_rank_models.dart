import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';

/// Pure-Rust Shaft Discover ranking channels (1:1 parity with CMP
/// `PtiloDiscoverShelfModels.kt` / `ShaftDiscoverClient.kt`).
enum PtiloShaftRankChannel {
  artistTotal(
    id: 'artist_total',
    label: '画师总榜',
    shortLabel: '画师总榜',
    subtitle: '全站画师累计收藏排行',
    icon: Icons.emoji_events_rounded,
    isArtistRank: true,
    apiChannel: 'artists_total',
  ),
  artistAvg(
    id: 'artist_avg',
    label: '画师均赞榜',
    shortLabel: '画师均赞',
    subtitle: '高平均收藏率实力画师',
    icon: Icons.auto_graph_rounded,
    isArtistRank: true,
    apiChannel: 'artists_avg',
  ),
  trendingArtist(
    id: 'trending_artist',
    label: '人气画师',
    shortLabel: '人气画师',
    subtitle: '近期关注增速飙升画师',
    icon: Icons.trending_up_rounded,
    isTrendingArtist: true,
    apiChannel: 'trending_artists',
  ),
  mostBookmarked(
    id: 'most_bookmarked',
    label: '全站收藏榜',
    shortLabel: '全站收藏',
    subtitle: '全站历史高收藏殿堂作品',
    icon: Icons.favorite_rounded,
    apiChannel: 'bookmark_rank',
    supportsTypeFilter: true,
    supportsSearch: true,
  ),
  mostViewed(
    id: 'most_viewed',
    label: '浏览榜',
    shortLabel: '浏览榜',
    subtitle: '全站高浏览人气作品',
    icon: Icons.visibility_rounded,
    apiChannel: 'view_rank',
    supportsTypeFilter: true,
  ),
  series(
    id: 'series',
    label: '系列榜',
    shortLabel: '系列榜',
    subtitle: '热门连载漫画与小说系列',
    icon: Icons.collections_bookmark_rounded,
    isSeriesRank: true,
    apiChannel: 'series',
  ),
  era(
    id: 'era',
    label: '年代榜',
    shortLabel: '年代榜',
    subtitle: '按年份与月份回溯精选佳作',
    icon: Icons.calendar_month_rounded,
    apiChannel: 'year_rank',
    supportsTypeFilter: true,
    supportsEraPicker: true,
  ),
  tag(
    id: 'tag',
    label: '标签榜',
    shortLabel: '标签榜',
    subtitle: '按全站热门标签精选高收藏作品',
    icon: Icons.local_offer_rounded,
    apiChannel: 'tag_rank',
    supportsTypeFilter: true,
    supportsTagPicker: true,
  ),
  wallpaper(
    id: 'wallpaper',
    label: '壁纸榜',
    shortLabel: '壁纸榜',
    subtitle: '竖屏手机与横屏桌面高画质壁纸',
    icon: Icons.wallpaper_rounded,
    apiChannel: 'wallpaper_rank',
    supportsScreenFilter: true,
  ),
  ai(
    id: 'ai',
    label: 'AI 榜',
    shortLabel: 'AI 榜',
    subtitle: '高收藏 AI 辅助创作排行',
    icon: Icons.auto_awesome_rounded,
    apiChannel: 'ai_rank',
    supportsTypeFilter: true,
  ),
  recentWorks(
    id: 'recent_works',
    label: '新作榜',
    shortLabel: '新作榜',
    subtitle: '近期新投稿热度蹿升作品',
    icon: Icons.bolt_rounded,
    apiChannel: 'recent_hot',
    supportsTypeFilter: true,
    supportsWindowFilter: true,
  ),
  monthlyTrending(
    id: 'monthly_trending',
    label: '本月热门',
    shortLabel: '本月热门',
    subtitle: '按时间窗统计的站内趋势作品',
    icon: Icons.local_fire_department_rounded,
    apiChannel: 'site_recommend',
    supportsTypeFilter: true,
    supportsWindowFilter: true,
  ),
  allAges(
    id: 'all_ages',
    label: '全年龄榜',
    shortLabel: '全年龄榜',
    subtitle: '全年龄向精选高收藏作品',
    icon: Icons.verified_user_rounded,
    apiChannel: 'sfw_rank',
    supportsTypeFilter: true,
  ),
  ugoira(
    id: 'ugoira',
    label: '动图榜',
    shortLabel: '动图榜',
    subtitle: 'うごイラ 精选动态插画排行',
    icon: Icons.animation_rounded,
    apiChannel: 'ugoira_rank',
  ),
  longNovel(
    id: 'long_novel',
    label: '长篇小说榜',
    shortLabel: '长篇小说',
    subtitle: '高口碑长篇轻小说与连载佳作',
    icon: Icons.menu_book_rounded,
    apiChannel: 'novel_length_rank',
  );

  const PtiloShaftRankChannel({
    required this.id,
    required this.label,
    required this.shortLabel,
    required this.subtitle,
    required this.icon,
    required this.apiChannel,
    this.isArtistRank = false,
    this.isTrendingArtist = false,
    this.isSeriesRank = false,
    this.supportsTypeFilter = false,
    this.supportsWindowFilter = false,
    this.supportsScreenFilter = false,
    this.supportsEraPicker = false,
    this.supportsTagPicker = false,
    this.supportsSearch = false,
  });

  final String id;
  final String label;
  final String shortLabel;
  final String subtitle;
  final IconData icon;
  final String apiChannel;
  final bool isArtistRank;
  final bool isTrendingArtist;
  final bool isSeriesRank;
  final bool supportsTypeFilter;
  final bool supportsWindowFilter;
  final bool supportsScreenFilter;
  final bool supportsEraPicker;
  final bool supportsTagPicker;
  final bool supportsSearch;

  bool get isWorkFeed => !isArtistRank && !isTrendingArtist && !isSeriesRank;

  static PtiloShaftRankChannel? byId(String? id) {
    if (id == null) return null;
    for (final value in values) {
      if (value.id == id) return value;
    }
    return null;
  }
}

/// Highlighted channels surfaced directly on the Discover Bento card.
const List<PtiloShaftRankChannel> kFeaturedShaftRankChannels = [
  PtiloShaftRankChannel.artistTotal,
  PtiloShaftRankChannel.artistAvg,
  PtiloShaftRankChannel.trendingArtist,
  PtiloShaftRankChannel.mostBookmarked,
  PtiloShaftRankChannel.series,
  PtiloShaftRankChannel.era,
  PtiloShaftRankChannel.tag,
  PtiloShaftRankChannel.wallpaper,
  PtiloShaftRankChannel.ai,
  PtiloShaftRankChannel.ugoira,
];

final class PtiloShaftArtistRankItem {
  const PtiloShaftArtistRankItem({
    required this.userId,
    required this.name,
    required this.account,
    required this.avatarUrl,
    required this.totalBookmarks,
    required this.workCount,
    required this.previewWorks,
  });

  final int userId;
  final String name;
  final String account;
  final String avatarUrl;
  final int totalBookmarks;
  final int workCount;
  final List<PtiloArtworkItem> previewWorks;

  String get artistKey => 'artist:$userId';

  double get averageBookmarks =>
      workCount > 0 ? totalBookmarks / workCount : 0.0;

  factory PtiloShaftArtistRankItem.fromJson(
    Map<String, Object?> raw, {
    required Set<String> followedArtistIds,
    required Set<String> bookmarkedIds,
    required Set<String> mutedTags,
    int? accountId,
  }) {
    final user = raw['user'] is Map
        ? (raw['user']! as Map).cast<String, Object?>()
        : raw;
    final rawPreviews =
        (raw['previews'] ?? raw['previewWorks']) as List<Object?>? ?? const [];
    final previews = <PtiloArtworkItem>[
      for (final item in rawPreviews.whereType<Map<Object?, Object?>>())
        parseShaftArtworkItem(
          item.cast<String, Object?>(),
          followedArtistIds: followedArtistIds,
          bookmarkedIds: bookmarkedIds,
          mutedTags: mutedTags,
          accountId: accountId,
        ),
    ];
    return PtiloShaftArtistRankItem(
      userId: ((user['id'] ?? raw['userId']) as num?)?.toInt() ?? 0,
      name: (user['name'] as String?) ?? '',
      account: (user['account'] as String?) ?? '',
      avatarUrl: (user['avatarUrl'] as String?) ?? '',
      totalBookmarks: (raw['totalBookmarks'] as num?)?.toInt() ?? 0,
      workCount: (raw['workCount'] as num?)?.toInt() ?? 0,
      previewWorks: previews,
    );
  }
}

final class PtiloShaftTrendingArtistItem {
  const PtiloShaftTrendingArtistItem({
    required this.userId,
    required this.name,
    required this.account,
    required this.avatarUrl,
    required this.followCount,
  });

  final int userId;
  final String name;
  final String account;
  final String avatarUrl;
  final int followCount;

  String get artistKey => 'artist:$userId';

  factory PtiloShaftTrendingArtistItem.fromJson(Map<String, Object?> raw) {
    final user = raw['user'] is Map
        ? (raw['user']! as Map).cast<String, Object?>()
        : raw;
    return PtiloShaftTrendingArtistItem(
      userId: ((user['id'] ?? raw['userId']) as num?)?.toInt() ?? 0,
      name: (user['name'] as String?) ?? '',
      account: (user['account'] as String?) ?? '',
      avatarUrl: (user['avatarUrl'] as String?) ?? '',
      followCount: (raw['followCount'] as num?)?.toInt() ?? 0,
    );
  }
}

final class PtiloShaftSeriesRankItem {
  const PtiloShaftSeriesRankItem({
    required this.seriesId,
    required this.title,
    required this.type,
    required this.workCount,
    required this.totalBookmarks,
    required this.userId,
    required this.userName,
    required this.avatarUrl,
    required this.coverUrl,
    this.coverWork,
  });

  final int seriesId;
  final String title;
  final String type;
  final int workCount;
  final int totalBookmarks;
  final int userId;
  final String userName;
  final String avatarUrl;
  final String coverUrl;
  final PtiloArtworkItem? coverWork;

  String get artistKey => 'artist:$userId';

  factory PtiloShaftSeriesRankItem.fromJson(
    Map<String, Object?> raw, {
    required Set<String> followedArtistIds,
    required Set<String> bookmarkedIds,
    required Set<String> mutedTags,
    int? accountId,
  }) {
    final coverRaw = raw['coverWork'];
    final coverWork = coverRaw is Map
        ? parseShaftArtworkItem(
            coverRaw.cast<String, Object?>(),
            followedArtistIds: followedArtistIds,
            bookmarkedIds: bookmarkedIds,
            mutedTags: mutedTags,
            accountId: accountId,
          )
        : null;
    return PtiloShaftSeriesRankItem(
      seriesId: (raw['seriesId'] as num?)?.toInt() ?? 0,
      title: (raw['title'] as String?) ?? '',
      type: (raw['type'] as String?) ?? 'manga',
      workCount: (raw['workCount'] as num?)?.toInt() ?? 0,
      totalBookmarks: (raw['totalBookmarks'] as num?)?.toInt() ?? 0,
      userId: (raw['userId'] as num?)?.toInt() ?? 0,
      userName: (raw['userName'] as String?) ?? '',
      avatarUrl:
          (raw['userAvatarUrl'] as String?) ??
          (raw['avatarUrl'] as String?) ??
          '',
      coverUrl: (raw['coverUrl'] as String?) ?? coverWork?.previewUrl ?? '',
      coverWork: coverWork,
    );
  }
}

final class PtiloShaftEraBucket {
  const PtiloShaftEraBucket({required this.value, required this.count});

  final String value;
  final int count;

  factory PtiloShaftEraBucket.fromJson(
    Map<String, Object?> raw, {
    required String key,
  }) {
    return PtiloShaftEraBucket(
      value: (raw[key]?.toString()) ?? '',
      count: (raw['count'] as num?)?.toInt() ?? 0,
    );
  }
}

final class PtiloShaftTagBucket {
  const PtiloShaftTagBucket({
    required this.tag,
    required this.translated,
    required this.count,
  });

  final String tag;
  final String translated;
  final int count;

  String get displayLabel => translated.isNotEmpty ? translated : tag;

  factory PtiloShaftTagBucket.fromJson(Map<String, Object?> raw) {
    return PtiloShaftTagBucket(
      tag: (raw['tag'] as String?) ?? '',
      translated:
          (raw['translated'] as String?) ??
          (raw['displayName'] as String?) ??
          '',
      count: (raw['count'] as num?)?.toInt() ?? 0,
    );
  }
}

/// Converts a Rust `shaft_discover.*` mapped work JSON object into [PtiloArtworkItem].
PtiloArtworkItem parseShaftArtworkItem(
  Map<String, Object?> raw, {
  required Set<String> followedArtistIds,
  required Set<String> bookmarkedIds,
  required Set<String> mutedTags,
  int? accountId,
}) {
  final type = ((raw['type'] as String?) ?? 'illust').toLowerCase();
  if (type == 'novel') {
    final novel = PtiloNovelSummary.fromJson(raw);
    return PtiloArtworkItem.fromNovelSummary(
      novel,
      artistStatusAccountId: accountId,
      followedArtistIds: followedArtistIds,
      bookmarkedIds: bookmarkedIds,
      mutedTags: mutedTags,
    );
  }
  final illust = PtiloIllustSummary.fromJson(raw);
  return PtiloArtworkItem.fromSummary(
    illust,
    artistStatusAccountId: accountId,
    followedArtistIds: followedArtistIds,
    bookmarkedIds: bookmarkedIds,
    mutedTags: mutedTags,
  );
}

String formatShaftCompactCount(int value) {
  if (value >= 10000) {
    final w = value / 10000.0;
    return w >= 100 ? '${w.toStringAsFixed(0)}万' : '${w.toStringAsFixed(1)}万';
  }
  if (value >= 1000) {
    return '${(value / 1000.0).toStringAsFixed(1)}k';
  }
  return '$value';
}
