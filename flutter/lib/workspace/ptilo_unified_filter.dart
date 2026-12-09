import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 统一的集合筛选模型：与搜索筛选完全共享全部维度，适用于搜索结果二次筛选、
/// 画师作品、本地热度榜、Pixiv 榜单、收藏/镜像/留存/稍后再看、关注动态、推荐流等所有局部集合。
final class PtiloUnifiedFilter {
  const PtiloUnifiedFilter({
    this.query = '',
    this.tag,
    this.sort = 'default',
    this.usersThreshold = 'none',
    this.minBookmarks,
    this.maxBookmarks,
    this.timeRange = 'all',
    this.startDate,
    this.endDate,
    this.ratioPattern = 'all',
    this.resolutionBucket = 'all',
    this.workType = 'all',
    this.aiMode = 'all',
    this.r18Mode = 'all',
    this.hideBookmarked = false,
    this.applyMutes = false,
  });

  static const empty = PtiloUnifiedFilter();

  /// 集合内关键词或布尔表达式（支持 `tagA -tagB`、`a OR b`、`artist:xxx`）。
  final String query;

  /// 单标签快速筛选（如画师页/稍后再看高频标签胶囊）。
  final String? tag;

  /// 排序：`default`（保持原序）| `popular_desc` | `date_desc` | `date_asc` | `views_desc` | `bookmark_rate_desc` | `pages_desc` | `title_asc`。
  final String sort;

  /// users入り 热度门槛：`none` | `1000` | `5000` | `10000` | `50000` | `100000`。
  final String usersThreshold;

  /// 最低/最高收藏数。
  final int? minBookmarks;
  final int? maxBookmarks;

  /// 投稿时间：`all` | `24h` | `7d` | `1m` | `6m` | `1y` | `custom`。
  final String timeRange;
  final String? startDate;
  final String? endDate;

  /// 画幅：`all` | `landscape` | `portrait` | `square`。
  final String ratioPattern;

  /// 清晰度：`all` | `gt3000` | `1k_3k` | `le999`。
  final String resolutionBucket;

  /// 作品类别：`all` | `illust_ugoira` | `illust` | `ugoira` | `manga` | `novel`。
  final String workType;

  /// AI 过滤：`all` | `hide_ai` | `only_ai`。
  final String aiMode;

  /// 分级过滤：`all` | `safe` | `r18`。
  final String r18Mode;

  final bool hideBookmarked;
  final bool applyMutes;

  bool get isActive => activeCount > 0;

  int get activeCount => summaryChips.length;

  /// 已激活维度的 `(dimKey, label)` 列表，用于筛选条展示与单项清除。
  List<(String, String)> get summaryChips {
    final chips = <(String, String)>[];
    if (query.trim().isNotEmpty) {
      chips.add(('query', '词: ${query.trim()}'));
    }
    if (tag != null && tag!.trim().isNotEmpty) {
      chips.add(('tag', '#${tag!.trim()}'));
    }
    if (sort != 'default' && sort.isNotEmpty) {
      final label = switch (sort) {
        'popular_desc' || 'bookmarks_desc' || 'bookmarks' => '按收藏热度',
        'date_desc' || 'published' || 'recent' => '最新排序',
        'date_asc' || 'oldest' => '最早排序',
        'views_desc' || 'views' => '按浏览量',
        'bookmark_rate_desc' || 'rate' => '按收藏率',
        'pages_desc' || 'pages' => '按页数',
        'title_asc' || 'title' => '按标题',
        _ => sort,
      };
      chips.add(('sort', label));
    }
    if (usersThreshold != 'none' && usersThreshold.isNotEmpty) {
      chips.add(('users', '${usersThreshold}users入り'));
    }
    if ((minBookmarks != null && minBookmarks! > 0) ||
        (maxBookmarks != null && maxBookmarks! > 0)) {
      final min = minBookmarks ?? 0;
      final max = maxBookmarks;
      final label = max != null && max > 0
          ? '收藏 $min~$max'
          : '收藏≥$min';
      chips.add(('bookmarks', label));
    }
    if (timeRange != 'all' && timeRange.isNotEmpty) {
      final label = switch (timeRange) {
        '24h' => '24小时内',
        '7d' => '1周内',
        '1m' => '1月内',
        '6m' => '半年内',
        '1y' => '1年内',
        'custom' =>
          '${startDate ?? '...'} ~ ${endDate ?? '...'}',
        _ => timeRange,
      };
      chips.add(('time', label));
    } else if ((startDate != null && startDate!.isNotEmpty) ||
        (endDate != null && endDate!.isNotEmpty)) {
      chips.add(('time', '${startDate ?? '...'} ~ ${endDate ?? '...'}'));
    }
    if (ratioPattern != 'all' && ratioPattern.isNotEmpty) {
      final label = switch (ratioPattern) {
        'landscape' => '横图',
        'portrait' => '竖图',
        'square' => '方图',
        _ => ratioPattern,
      };
      chips.add(('ratio', label));
    }
    if (resolutionBucket != 'all' && resolutionBucket.isNotEmpty) {
      final label = switch (resolutionBucket) {
        'gt3000' => '≥ 3000px',
        '1k_3k' => '1k~3k',
        'le999' => '≤ 999px',
        _ => resolutionBucket,
      };
      chips.add(('resolution', label));
    }
    if (workType != 'all' && workType.isNotEmpty) {
      final label = switch (workType) {
        'illust_ugoira' => '插画+动图',
        'illust' => '仅插画',
        'ugoira' => '仅动图',
        'manga' => '仅漫画',
        'novel' => '仅小说',
        _ => workType,
      };
      chips.add(('workType', label));
    }
    if (aiMode == 'hide_ai' || aiMode == 'EXCLUDE_AI') {
      chips.add(('ai', t.ptilo.hide_ai));
    } else if (aiMode == 'only_ai' || aiMode == 'ONLY_AI') {
      chips.add(('ai', '仅看 AI'));
    }
    if (r18Mode == 'safe' || r18Mode == 'SAFE') {
      chips.add(('r18', t.ptilo.all_ages_only));
    } else if (r18Mode == 'r18' || r18Mode == 'R18') {
      chips.add(('r18', '仅 R-18'));
    }
    if (hideBookmarked) {
      chips.add(('bookmarked', '隐藏已收藏'));
    }
    if (applyMutes) {
      chips.add(('mutes', '应用屏蔽规则'));
    }
    return chips;
  }

  PtiloUnifiedFilter clearDimension(String dimKey) => switch (dimKey) {
    'query' => copyWith(query: ''),
    'tag' => copyWith(clearTag: true),
    'sort' => copyWith(sort: 'default'),
    'users' => copyWith(usersThreshold: 'none'),
    'bookmarks' => copyWith(clearMinBookmarks: true, clearMaxBookmarks: true),
    'time' => copyWith(
      timeRange: 'all',
      clearStartDate: true,
      clearEndDate: true,
    ),
    'ratio' => copyWith(ratioPattern: 'all'),
    'resolution' => copyWith(resolutionBucket: 'all'),
    'workType' => copyWith(workType: 'all'),
    'ai' => copyWith(aiMode: 'all'),
    'r18' => copyWith(r18Mode: 'all'),
    'bookmarked' => copyWith(hideBookmarked: false),
    'mutes' => copyWith(applyMutes: false),
    _ => this,
  };

  PtiloUnifiedFilter copyWith({
    String? query,
    String? tag,
    bool clearTag = false,
    String? sort,
    String? usersThreshold,
    int? minBookmarks,
    bool clearMinBookmarks = false,
    int? maxBookmarks,
    bool clearMaxBookmarks = false,
    String? timeRange,
    String? startDate,
    bool clearStartDate = false,
    String? endDate,
    bool clearEndDate = false,
    String? ratioPattern,
    String? resolutionBucket,
    String? workType,
    String? aiMode,
    String? r18Mode,
    bool? hideBookmarked,
    bool? applyMutes,
  }) => PtiloUnifiedFilter(
    query: query ?? this.query,
    tag: clearTag ? null : (tag ?? this.tag),
    sort: sort ?? this.sort,
    usersThreshold: usersThreshold ?? this.usersThreshold,
    minBookmarks: clearMinBookmarks
        ? null
        : (minBookmarks ?? this.minBookmarks),
    maxBookmarks: clearMaxBookmarks
        ? null
        : (maxBookmarks ?? this.maxBookmarks),
    timeRange: timeRange ?? this.timeRange,
    startDate: clearStartDate ? null : (startDate ?? this.startDate),
    endDate: clearEndDate ? null : (endDate ?? this.endDate),
    ratioPattern: ratioPattern ?? this.ratioPattern,
    resolutionBucket: resolutionBucket ?? this.resolutionBucket,
    workType: workType ?? this.workType,
    aiMode: aiMode ?? this.aiMode,
    r18Mode: r18Mode ?? this.r18Mode,
    hideBookmarked: hideBookmarked ?? this.hideBookmarked,
    applyMutes: applyMutes ?? this.applyMutes,
  );

  @override
  bool operator ==(Object other) =>
      other is PtiloUnifiedFilter &&
      query == other.query &&
      tag == other.tag &&
      sort == other.sort &&
      usersThreshold == other.usersThreshold &&
      minBookmarks == other.minBookmarks &&
      maxBookmarks == other.maxBookmarks &&
      timeRange == other.timeRange &&
      startDate == other.startDate &&
      endDate == other.endDate &&
      ratioPattern == other.ratioPattern &&
      resolutionBucket == other.resolutionBucket &&
      workType == other.workType &&
      aiMode == other.aiMode &&
      r18Mode == other.r18Mode &&
      hideBookmarked == other.hideBookmarked &&
      applyMutes == other.applyMutes;

  @override
  int get hashCode => Object.hash(
    query,
    tag,
    sort,
    usersThreshold,
    minBookmarks,
    maxBookmarks,
    timeRange,
    startDate,
    endDate,
    ratioPattern,
    resolutionBucket,
    workType,
    aiMode,
    r18Mode,
    hideBookmarked,
    applyMutes,
  );
}
