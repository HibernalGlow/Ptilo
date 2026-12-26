import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart'
    show MediaWork;

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';

enum PtiloMediaLens {
  all('全部', 'all'),
  illust('插画', 'illust'),
  manga('漫画', 'manga'),
  ugoira('动图', 'ugoira'),
  novel('小说', 'novel');

  const PtiloMediaLens(this.label, this.apiValue);
  final String label;
  final String apiValue;
}

/// 19 档 Pixiv 榜单（14 插画 + 5 漫画，与 Rust `RankingDimension::ALL` 及 CMP 1:1 对齐）+ 本地热度榜。
enum PtiloRankingDimension {
  day('今日综合', 'day'),
  week('本周综合', 'week'),
  month('本月综合', 'month'),
  dayMale('男性向', 'day_male'),
  dayFemale('女性向', 'day_female'),
  weekOriginal('本周原创', 'week_original'),
  weekRookie('新人榜', 'week_rookie'),
  dayAi('AI 榜', 'day_ai'),
  dayR18('R-18 日榜', 'day_r18', isR18: true),
  dayMaleR18('男性向 R-18', 'day_male_r18', isR18: true),
  dayFemaleR18('女性向 R-18', 'day_female_r18', isR18: true),
  weekR18('R-18 周榜', 'week_r18', isR18: true),
  dayR18Ai('AI R-18 榜', 'day_r18_ai', isR18: true),
  weekR18g('R-18G 周榜', 'week_r18g', isR18: true),
  dayManga('今日漫画', 'day_manga', isManga: true),
  weekManga('本周漫画', 'week_manga', isManga: true),
  monthManga('本月漫画', 'month_manga', isManga: true),
  weekRookieManga('漫画新人榜', 'week_rookie_manga', isManga: true),
  dayR18Manga('漫画 R-18', 'day_r18_manga', isR18: true, isManga: true),
  localPopularity('本地热度榜', 'day', isLocal: true);

  const PtiloRankingDimension(
    this.label,
    this.apiMode, {
    this.isR18 = false,
    this.isManga = false,
    this.isLocal = false,
  });

  final String label;
  final String apiMode;
  final bool isR18;
  final bool isManga;
  final bool isLocal;

  static List<PtiloRankingDimension> forCategory({
    bool? manga,
    bool includeR18 = true,
    bool includeLocal = true,
  }) => [
    for (final dim in values)
      if ((includeLocal || !dim.isLocal) &&
          (includeR18 || !dim.isR18) &&
          (manga == null || dim.isLocal || dim.isManga == manga))
        dim,
  ];
}

enum PtiloSearchProviderOverride {
  autoFollowWorkspace('自动跟随工作空间'),
  forceShow('强制显示'),
  forceHide('强制隐藏');

  const PtiloSearchProviderOverride(this.label);
  final String label;
}

enum PtiloTranslationDisplayStyle {
  directReplace('直接替换'),
  sideBySide('双语对照');

  const PtiloTranslationDisplayStyle(this.label);
  final String label;
}

/// 1:1 对齐原版 `SearchPreset`：保存关键词、筛选条件、归属站点与更新时间。
final class PtiloSearchPreset {
  const PtiloSearchPreset({
    required this.id,
    required this.name,
    required this.query,
    this.providerId = 'pixiv',
    this._providerIds = const [],
    this.autoCheckEnabled = true,
    this.unreadNewCount = 0,
    this.collectedCount,
    this.hideAi = false,
    this.hideR18 = true,
    this.sort = 'popular_desc',
    this.minBookmarks = 0,
    this.startDate,
    this.endDate,
    this.lastCheckedAt = 0,
    this.lastKnownCount = 0,
    this.updatedAt = 0,
  });

  final String id;
  final String name;
  final String query;

  /// 归属站点 ID（如 `pixiv`、`danbooru`、`yandere`、`gelbooru`），用于按网站隔离。
  final String providerId;
  final List<String> _providerIds;

  /// First site is the default. Older presets only stored providerId.
  List<String> get providerIds => <String>{
    providerId.trim().isEmpty ? 'pixiv' : providerId.trim(),
    for (final site in _providerIds)
      if (site.trim().isNotEmpty) site.trim(),
  }.toList(growable: false);
  final bool autoCheckEnabled;
  final int unreadNewCount;
  final int? collectedCount;
  final bool hideAi;
  final bool hideR18;
  final String sort;
  final int minBookmarks;
  final String? startDate;
  final String? endDate;

  /// 最近一次采集/检查时间（毫秒时间戳），0 表示未知。
  final int lastCheckedAt;
  final int lastKnownCount;

  /// 最近一次创建/修改时间（毫秒时间戳），0 表示未知。
  final int updatedAt;

  /// 时间线展示使用的有效时间戳（优先 `updatedAt`，缺失时回退 `lastCheckedAt`）。
  int get effectiveTimelineAt => updatedAt > 0 ? updatedAt : lastCheckedAt;

  factory PtiloSearchPreset.fromJson(Map<dynamic, dynamic> raw) {
    final rawProvider =
        (raw['providerId'] as String?)?.trim() ??
        (raw['sourceId'] as String?)?.trim() ??
        '';
    return PtiloSearchPreset(
      id: (raw['id'] as String?) ?? '',
      name: (raw['name'] as String?) ?? (raw['query'] as String?) ?? '',
      query: (raw['query'] as String?) ?? '',
      providerId: rawProvider.isEmpty ? 'pixiv' : rawProvider,
      providerIds:
          (raw['providerIds'] as List?)?.whereType<String>().toList() ??
          const [],
      autoCheckEnabled: (raw['autoCheckEnabled'] as bool?) ?? true,
      unreadNewCount: (raw['unreadNewCount'] as num?)?.toInt() ?? 0,
      collectedCount: (raw['collectedCount'] as num?)?.toInt(),
      hideAi: (raw['hideAi'] as bool?) ?? false,
      hideR18: (raw['hideR18'] as bool?) ?? true,
      sort: (raw['sort'] as String?) ?? 'popular_desc',
      minBookmarks: (raw['minBookmarks'] as num?)?.toInt() ?? 0,
      startDate: raw['startDate'] as String?,
      endDate: raw['endDate'] as String?,
      lastCheckedAt: (raw['lastCheckedAt'] as num?)?.toInt() ?? 0,
      lastKnownCount: (raw['lastKnownCount'] as num?)?.toInt() ?? 0,
      updatedAt: (raw['updatedAt'] as num?)?.toInt() ?? 0,
    );
  }

  Map<String, Object?> toJson() => {
    'id': id,
    'name': name,
    'query': query,
    'providerId': providerId.trim().isEmpty ? 'pixiv' : providerId,
    'providerIds': providerIds,
    'autoCheckEnabled': autoCheckEnabled,
    'unreadNewCount': unreadNewCount,
    'collectedCount': collectedCount ?? 0,
    'hideAi': hideAi,
    'hideR18': hideR18,
    'sort': sort,
    'minBookmarks': minBookmarks,
    if (startDate != null) 'startDate': startDate,
    if (endDate != null) 'endDate': endDate,
    'lastCheckedAt': lastCheckedAt,
    'lastKnownCount': lastKnownCount,
    if (updatedAt > 0) 'updatedAt': updatedAt,
  };

  PtiloSearchPreset copyWith({
    String? name,
    String? query,
    String? providerId,
    List<String>? providerIds,
    bool? autoCheckEnabled,
    int? unreadNewCount,
    int? collectedCount,
    bool? hideAi,
    bool? hideR18,
    String? sort,
    int? minBookmarks,
    String? startDate,
    String? endDate,
    bool clearDateRange = false,
    int? lastCheckedAt,
    int? lastKnownCount,
    int? updatedAt,
  }) => PtiloSearchPreset(
    id: id,
    name: name ?? this.name,
    query: query ?? this.query,
    providerId: providerId ?? this.providerId,
    providerIds:
        providerIds ??
        (providerId != null && providerId != this.providerId
            ? const []
            : _providerIds),
    autoCheckEnabled: autoCheckEnabled ?? this.autoCheckEnabled,
    unreadNewCount: unreadNewCount ?? this.unreadNewCount,
    collectedCount: collectedCount ?? this.collectedCount,
    hideAi: hideAi ?? this.hideAi,
    hideR18: hideR18 ?? this.hideR18,
    sort: sort ?? this.sort,
    minBookmarks: minBookmarks ?? this.minBookmarks,
    startDate: startDate ?? (clearDateRange ? null : this.startDate),
    endDate: endDate ?? (clearDateRange ? null : this.endDate),
    lastCheckedAt: lastCheckedAt ?? this.lastCheckedAt,
    lastKnownCount: lastKnownCount ?? this.lastKnownCount,
    updatedAt: updatedAt ?? this.updatedAt,
  );
}

/// 通用媒体附件槽位（用于信息流多图/视频/动图网格与详情页索引定位）。
final class PtiloMediaSlot {
  const PtiloMediaSlot({
    required this.index,
    required this.previewUrl,
    required this.mediaUrl,
    this.isVideo = false,
    this.isAnimatedGif = false,
    this.durationMs,
  });

  final int index;
  final String previewUrl;
  final String mediaUrl;
  final bool isVideo;
  final bool isAnimatedGif;
  final int? durationMs;
}

final class PtiloArtworkItem {
  const PtiloArtworkItem({
    required this.id,
    required this.title,
    required this.translatedTitle,
    required this.artistId,
    required this.artistName,
    required this.translatedArtistName,
    required this.width,
    required this.height,
    required this.pageCount,
    required this.bookmarkCount,
    required this.tags,
    required this.topColor,
    required this.bottomColor,
    required this.artistStatus,
    this.artistStatusAccountId,
    this.tagTranslations = const {},
    this.previewUrl = '',
    this.sampleUrl = '',
    this.pageUrls = const [],
    this.pagePreviewUrls = const [],
    this.authorAvatarUrl = '',
    this.authorHandle = '',
    this.totalViews = 0,
    this.replyCount,
    this.repostCount,
    this.createDate = '',
    this.caption = '',
    this.seriesId,
    this.seriesTitle,
    this.mediaType = PtiloMediaLens.illust,
    this.isAi = false,
    this.isR18 = false,
    this.initialBookmarked = false,
    this.sourceId = 'pixiv',
    this.mediaHeaders = const {},
    this.videoUrls = const {},
    this.animatedGifUrls = const {},
    this.mediaDurationsMs = const {},
    this.externalWork,
  });

  factory PtiloArtworkItem.fromSummary(
    PtiloIllustSummary dto, {
    int? artistStatusAccountId,
    required Set<String> followedArtistIds,
    required Set<String> bookmarkedIds,
    required Set<String> mutedTags,
  }) {
    final artistKey = 'artist:${dto.authorId}';
    final isFollowed =
        followedArtistIds.contains(artistKey) || dto.authorFollowed == true;
    final lowerMuted = {for (final m in mutedTags) m.trim().toLowerCase()};
    final isMuted = dto.tags.any(
      (t) => lowerMuted.contains(t.trim().toLowerCase()),
    );
    final isBookmarked =
        dto.isBookmarked || bookmarkedIds.contains(dto.id.toString());
    final status = isMuted
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.blockedOrHasBlockedWorks,
            isArtistMuted: true,
          )
        : isFollowed
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.followed,
            isFollowed: true,
          )
        : isBookmarked
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.hasBookmarkedWorks,
            hasBookmarkedWorks: true,
          )
        : const ArtistStatusSnapshot(state: ArtistRelationshipState.neutral);

    final palette = _paletteForId(dto.id);
    final lens = switch (dto.type.toLowerCase()) {
      'manga' => PtiloMediaLens.manga,
      'ugoira' => PtiloMediaLens.ugoira,
      'novel' => PtiloMediaLens.novel,
      _ => PtiloMediaLens.illust,
    };
    final urls = dto.pageUrls
        .where((u) => u.isNotEmpty)
        .toList(growable: false);
    return PtiloArtworkItem(
      id: dto.id.toString(),
      title: dto.title,
      translatedTitle: dto.title,
      artistId: artistKey,
      artistName: dto.authorName,
      translatedArtistName: dto.authorName,
      width: dto.width > 0 ? dto.width : 0,
      height: dto.height > 0 ? dto.height : 0,
      pageCount: dto.pageCount > 0 ? dto.pageCount : 1,
      bookmarkCount: dto.totalBookmarks,
      tags: dto.tags,
      topColor: palette.$1,
      bottomColor: palette.$2,
      artistStatus: status,
      artistStatusAccountId: artistStatusAccountId,
      tagTranslations: {
        for (final tag in dto.tagDetails)
          if (tag.translatedName?.trim() case final name?
              when name.isNotEmpty && name != tag.name)
            tag.name: name,
      },
      previewUrl: dto.previewUrl,
      pagePreviewUrls: dto.pagePreviewUrls,
      pageUrls: urls.isNotEmpty
          ? urls
          : (dto.previewUrl.isNotEmpty ? [dto.previewUrl] : const []),
      authorAvatarUrl: dto.authorAvatarUrl,
      totalViews: dto.totalViews,
      createDate: dto.createDate,
      seriesId: dto.seriesId,
      seriesTitle: dto.seriesTitle,
      mediaType: lens,
      isAi: dto.isAi,
      isR18: dto.isR18,
      initialBookmarked: isBookmarked,
    );
  }

  factory PtiloArtworkItem.fromNovelSummary(
    PtiloNovelSummary dto, {
    int? artistStatusAccountId,
    required Set<String> followedArtistIds,
    required Set<String> bookmarkedIds,
    required Set<String> mutedTags,
  }) {
    final artistKey = 'artist:${dto.authorId}';
    final itemKey = 'novel:${dto.id}';
    final isFollowed =
        followedArtistIds.contains(artistKey) || dto.authorFollowed == true;
    final lowerMuted = {for (final m in mutedTags) m.trim().toLowerCase()};
    final isMuted = dto.tags.any(
      (t) => lowerMuted.contains(t.trim().toLowerCase()),
    );
    final isBookmarked = dto.isBookmarked || bookmarkedIds.contains(itemKey);
    final status = isMuted
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.blockedOrHasBlockedWorks,
            isArtistMuted: true,
          )
        : isFollowed
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.followed,
            isFollowed: true,
          )
        : isBookmarked
        ? const ArtistStatusSnapshot(
            state: ArtistRelationshipState.hasBookmarkedWorks,
            hasBookmarkedWorks: true,
          )
        : const ArtistStatusSnapshot(state: ArtistRelationshipState.neutral);
    final palette = _paletteForId(dto.id);
    return PtiloArtworkItem(
      id: itemKey,
      title: dto.title,
      translatedTitle: dto.title,
      artistId: artistKey,
      artistName: dto.authorName,
      translatedArtistName: dto.authorName,
      width: 0,
      height: 0,
      pageCount: 1,
      bookmarkCount: dto.totalBookmarks,
      tags: dto.tags,
      topColor: palette.$1,
      bottomColor: palette.$2,
      artistStatus: status,
      artistStatusAccountId: artistStatusAccountId,
      tagTranslations: {
        for (final tag in dto.tagDetails)
          if (tag.translatedName?.trim() case final name?
              when name.isNotEmpty && name != tag.name)
            tag.name: name,
      },
      previewUrl: dto.coverUrl,
      pageUrls: dto.coverUrl.isNotEmpty ? [dto.coverUrl] : const [],
      authorAvatarUrl: dto.authorAvatarUrl,
      caption: dto.caption,
      seriesId: dto.seriesId,
      seriesTitle: dto.seriesTitle,
      mediaType: PtiloMediaLens.novel,
      initialBookmarked: isBookmarked,
    );
  }

  static (Color, Color) _paletteForId(int id) {
    const pairs = [
      (Color(0xFF4A6648), Color(0xFF222E21)),
      (Color(0xFF1F6366), Color(0xFF102E31)),
      (Color(0xFF4A6B1A), Color(0xFF1E2D0F)),
      (Color(0xFF566B36), Color(0xFF232C18)),
      (Color(0xFF2D6C70), Color(0xFF143235)),
      (Color(0xFF4F5D75), Color(0xFF212836)),
    ];
    return pairs[id.abs() % pairs.length];
  }

  final String id;
  final String title;
  final String translatedTitle;
  final String artistId;
  final String artistName;
  final String translatedArtistName;
  final MediaWork? externalWork;
  final int width;
  final int height;
  final int pageCount;
  final int bookmarkCount;
  final List<String> tags;
  final Color topColor;
  final Color bottomColor;
  final ArtistStatusSnapshot artistStatus;
  final int? artistStatusAccountId;
  final Map<String, String> tagTranslations;
  final String previewUrl;
  final String sampleUrl;
  final List<String> pageUrls;
  final List<String> pagePreviewUrls;
  final String authorAvatarUrl;
  final String authorHandle;
  final int totalViews;
  final int? replyCount;
  final int? repostCount;
  final String createDate;
  final String caption;
  final int? seriesId;
  final String? seriesTitle;
  final PtiloMediaLens mediaType;
  final bool isAi;
  final bool isR18;
  final bool initialBookmarked;
  final String sourceId;

  String get detailCacheKey => sourceId == 'pixiv' ? id : '$sourceId:$id';
  final Map<String, String> mediaHeaders;
  final Set<String> videoUrls;
  final Set<String> animatedGifUrls;
  final Map<String, int> mediaDurationsMs;

  bool get hasSocialMetrics => replyCount != null || repostCount != null;

  /// 统一媒体槽位列表：同时保留图片、视频与动图附件及其预览图与时长，供信息流与瀑布流共用。
  List<PtiloMediaSlot> get resolvedMediaSlots {
    final media = resolvedMediaUrls;
    if (media.isEmpty) return const [];
    return List<PtiloMediaSlot>.generate(media.length, (i) {
      final mediaUrl = media[i];
      final rawPreview = pagePreviewUrls.elementAtOrNull(i)?.trim() ?? '';
      final isVid = videoUrls.contains(mediaUrl);
      final isGif =
          animatedGifUrls.contains(mediaUrl) ||
          mediaUrl
              .split('?')
              .first
              .split('#')
              .first
              .toLowerCase()
              .endsWith('.gif');
      final fallbackPreview = (i == 0 && previewUrl.trim().isNotEmpty)
          ? previewUrl.trim()
          : (isVid ? '' : mediaUrl);
      return PtiloMediaSlot(
        index: i,
        previewUrl: rawPreview.isNotEmpty ? rawPreview : fallbackPreview,
        mediaUrl: mediaUrl,
        isVideo: isVid,
        isAnimatedGif: isGif,
        durationMs: mediaDurationsMs[mediaUrl] ?? mediaDurationsMs['$i'],
      );
    }, growable: false);
  }

  int get numericId {
    final raw = id.startsWith('novel:') ? id.substring('novel:'.length) : id;
    return int.tryParse(raw) ?? 0;
  }

  int get numericArtistId {
    final raw = artistId.startsWith('artist:')
        ? artistId.substring('artist:'.length)
        : artistId;
    return int.tryParse(raw) ?? 0;
  }

  bool get hasKnownDimensions => width > 0 && height > 0;

  double? get intrinsicAspectRatio =>
      hasKnownDimensions ? width / height : null;

  double get aspectRatio => intrinsicAspectRatio ?? 0.78;

  /// 是否为动图作品（Pixiv Ugoira 或外站 `.gif` 动图）。
  bool get isAnimatedGif {
    if (mediaType == PtiloMediaLens.ugoira) return true;
    bool hasGifExt(String raw) {
      final trimmed = raw.trim().toLowerCase();
      if (trimmed.isEmpty) return false;
      final withoutQuery = trimmed.split('?').first.split('#').first;
      return withoutQuery.endsWith('.gif');
    }

    if (hasGifExt(previewUrl)) return true;
    return pageUrls.any(hasGifExt);
  }

  static bool _isGifUrl(String raw) {
    final withoutQuery = raw
        .trim()
        .toLowerCase()
        .split('?')
        .first
        .split('#')
        .first;
    return withoutQuery.endsWith('.gif');
  }

  /// 识别历史缓存或旧版 SQLite 收藏中保存的极小 Booru 缩略图（如 180×180）。
  static bool _isTinyBooruThumbnailUrl(String raw) {
    final path = raw.trim().toLowerCase().split('?').first.split('#').first;
    if (path.isEmpty) return false;
    return path.contains('/180x180/') ||
        path.contains('/data/preview/') ||
        (path.contains('/thumbnails/') && path.contains('/thumbnail_'));
  }

  /// 按清晰度偏好解析卡片缩略图 URL：
  /// - 默认（`preferSample == false`）：优先轻量 `previewUrl`（Danbooru 已自动优先取 `720x720` WebP
  ///   中间档，其余 Booru 取站点轻量缩略图），兼顾清晰度与列表加载速度；
  /// - 可选高清模式（`preferSample == true`）：优先使用 `sampleUrl`（约 850–1500px）；
  ///   若历史收藏仅存了 180px 极小缩略图且缺少 `sampleUrl`，再回退静态图 URL。
  String cardThumbnailUrlFor({bool preferSample = false}) {
    final sample = sampleUrl.trim();
    final usableSample =
        sample.isNotEmpty && !videoUrls.contains(sample) && !_isGifUrl(sample);
    if (preferSample && usableSample) {
      return sample;
    }
    final preview = previewUrl.trim();
    if (preview.isNotEmpty && !videoUrls.contains(preview)) {
      if (preferSample && !isAnimatedGif && _isTinyBooruThumbnailUrl(preview)) {
        final hdFallback = resolvedMediaUrls.firstWhere(
          (url) => !videoUrls.contains(url) && !_isGifUrl(url),
          orElse: () => '',
        );
        if (hdFallback.isNotEmpty) return hdFallback;
      }
      return preview;
    }
    if (usableSample) {
      return sample;
    }
    final first = pagePreviewUrls.firstOrNull?.trim();
    if (first != null && first.isNotEmpty && !videoUrls.contains(first)) {
      return first;
    }
    return resolvedMediaUrls.firstWhere(
      (url) => !videoUrls.contains(url),
      orElse: () => '',
    );
  }

  /// 默认卡片缩略图 URL（快速轻量模式，不强制拉取 `sampleUrl` 或原图）。
  String get cardThumbnailUrl => cardThumbnailUrlFor();

  /// Keep originals for the reader. Older summaries may lack page previews.
  List<String> cardCarouselUrlsFor({bool preferSample = false}) {
    final media = resolvedMediaUrls;
    final thumb = cardThumbnailUrlFor(preferSample: preferSample);
    final cards = <String>[];
    for (var i = 0; i < media.length; i++) {
      if (videoUrls.contains(media[i])) continue;
      final preview = pagePreviewUrls.elementAtOrNull(i)?.trim() ?? '';
      if (cards.isEmpty && thumb.isNotEmpty) {
        cards.add(thumb);
      } else if (preview.isNotEmpty && !videoUrls.contains(preview)) {
        cards.add(preview);
      } else {
        cards.add(media[i]);
      }
    }
    return cards.isEmpty && thumb.isNotEmpty ? [thumb] : cards;
  }

  List<String> get cardCarouselUrls => cardCarouselUrlsFor();

  /// 详情页预览展示使用的媒体 URL 列表：
  /// 对 Booru 等带有 `sampleUrl` 的单图外站优先展示次一级高清预览图（无需在详情页拉取超大无损原图），
  /// 进入 Rossi 阅读器或触发下载时仍使用 [resolvedMediaUrls] 原图。
  List<String> get resolvedDetailMediaUrls {
    final media = resolvedMediaUrls;
    final sample = sampleUrl.trim();
    if (sample.isNotEmpty &&
        !videoUrls.contains(sample) &&
        media.length <= 1 &&
        (media.isEmpty || !videoUrls.contains(media.first))) {
      return [sample];
    }
    return media;
  }

  /// 阅读器与原图下载使用的完整媒体 URL 列表（优先 `pageUrls`，缺失时回退 `previewUrl`）。
  List<String> get resolvedMediaUrls {
    final valid = pageUrls
        .map((u) => u.trim())
        .where((u) => u.isNotEmpty)
        .toList(growable: false);
    if (valid.isNotEmpty) return valid;
    final preview = previewUrl.trim();
    if (preview.isNotEmpty) return [preview];
    return const [];
  }

  String displayTitle(PtiloTranslationDisplayStyle style, bool enabled) {
    if (!enabled || translatedTitle == title) return title;
    return style == PtiloTranslationDisplayStyle.directReplace
        ? translatedTitle
        : '$title / $translatedTitle';
  }

  String displayArtist(PtiloTranslationDisplayStyle style, bool enabled) {
    if (!enabled || translatedArtistName == artistName) return artistName;
    return style == PtiloTranslationDisplayStyle.directReplace
        ? translatedArtistName
        : '$artistName ($translatedArtistName)';
  }
}

/// 仅供无 JVM 离线测试/回环预览使用；桌面端连接 Kotlin 守护进程后主列表 100% 来自后端。
const List<PtiloArtworkItem> ptiloOfflineFallbackCatalog = [
  PtiloArtworkItem(
    id: '120001',
    title: '抚云间 · 晨雾中的白面鸮',
    translatedTitle: 'Fuyunjian · Ptilopsis in Morning Mist',
    artistId: 'artist:ptilopsis',
    artistName: '白面鸮画师',
    translatedArtistName: 'Ptilopsis Atelier',
    width: 900,
    height: 1250,
    pageCount: 3,
    bookmarkCount: 4180,
    tags: ['白面鸮', '抚云间', '明日方舟', '厚涂'],
    topColor: Color(0xFF4A6648),
    bottomColor: Color(0xFF222E21),
    artistStatus: ArtistStatusSnapshot(
      state: ArtistRelationshipState.followed,
      isFollowed: true,
    ),
    mediaType: PtiloMediaLens.illust,
    initialBookmarked: false,
  ),
  PtiloArtworkItem(
    id: '120002',
    title: '小游戏与雨夜霓虹站台',
    translatedTitle: 'Mini-Game & Rainy Neon Platform',
    artistId: 'artist:night_rail',
    artistName: '夜轨',
    translatedArtistName: 'Night Rail',
    width: 1140,
    height: 1500,
    pageCount: 4,
    bookmarkCount: 3300,
    tags: ['风景', '赛博', '雨夜', '霓虹'],
    topColor: Color(0xFF4A6B1A),
    bottomColor: Color(0xFF1E2D0F),
    artistStatus: ArtistStatusSnapshot(
      state: ArtistRelationshipState.hasBookmarkedWorks,
      hasBookmarkedWorks: true,
    ),
    mediaType: PtiloMediaLens.ugoira,
    initialBookmarked: true,
  ),
  PtiloArtworkItem(
    id: '120003',
    title: '海岸物语 第4话 漫画特辑',
    translatedTitle: 'Seaside Story Ch.4 Manga Special',
    artistId: 'artist:ink_leaf',
    artistName: '墨叶',
    translatedArtistName: 'Ink Leaf',
    width: 980,
    height: 1260,
    pageCount: 12,
    bookmarkCount: 5120,
    tags: ['漫画', '日常', '海岸'],
    topColor: Color(0xFF1F6366),
    bottomColor: Color(0xFF102E31),
    artistStatus: ArtistStatusSnapshot(
      state: ArtistRelationshipState.followed,
      isFollowed: true,
    ),
    mediaType: PtiloMediaLens.manga,
    initialBookmarked: true,
  ),
  PtiloArtworkItem(
    id: '120004',
    title: '玻璃花房里的微风与白昼',
    translatedTitle: 'Breeze & Daylight in the Glass Conservatory',
    artistId: 'artist:sakura',
    artistName: '汐月',
    translatedArtistName: 'Shizuki',
    width: 1600,
    height: 1100,
    pageCount: 2,
    bookmarkCount: 1850,
    tags: ['原创', '厚涂', '花房'],
    topColor: Color(0xFF566B36),
    bottomColor: Color(0xFF232C18),
    artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
    mediaType: PtiloMediaLens.illust,
    initialBookmarked: false,
  ),
  PtiloArtworkItem(
    id: '120005',
    title: '夏きあちゃん · 海风中的白色草帽',
    translatedTitle: '夏希亚 · 海风中的白色草帽',
    artistId: 'artist:maki',
    artistName: '街子まき',
    translatedArtistName: '街子真希',
    width: 920,
    height: 1240,
    pageCount: 3,
    bookmarkCount: 2400,
    tags: ['水着', '海边', '青髪'],
    topColor: Color(0xFF2D6C70),
    bottomColor: Color(0xFF143235),
    artistStatus: ArtistStatusSnapshot(
      state: ArtistRelationshipState.followed,
      isFollowed: true,
    ),
    mediaType: PtiloMediaLens.illust,
    initialBookmarked: true,
  ),
  PtiloArtworkItem(
    id: '120006',
    title: 'たまご寿司と朝ごはん',
    translatedTitle: '玉子寿司与清晨早餐',
    artistId: 'artist:chai',
    artistName: 'チャイ',
    translatedArtistName: 'Chai',
    width: 1000,
    height: 1250,
    pageCount: 1,
    bookmarkCount: 940,
    tags: ['オリジナル', '日常'],
    topColor: Color(0xFF5B634E),
    bottomColor: Color(0xFF272B21),
    artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
    mediaType: PtiloMediaLens.novel,
    initialBookmarked: false,
  ),
];
