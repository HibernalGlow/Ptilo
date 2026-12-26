import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 单条排序优先级规则（按顺序组合构成多条件优先级排序链）。
final class PtiloSortRule {
  const PtiloSortRule({required this.field, this.descending = true});

  /// 支持字段：`bookmarks` | `views` | `rate` | `published` | `pages` | `title` | `formula`。
  final String field;
  final bool descending;

  static List<(String, String)> get supportedFields => <(String, String)>[
    ('bookmarks', '收藏数'),
    ('rate', '收藏率'),
    ('views', '浏览量'),
    ('published', '发布时间'),
    ('pages', '页数'),
    ('title', '标题'),
    ('rating', t.ptilo.reaction_sort_rating_short),
    ('formula', '综合公式'),
  ];

  String get fieldLabel => switch (field) {
    'bookmarks' || 'popular_desc' || 'bookmarks_desc' => '收藏',
    'views' || 'views_desc' => '浏览',
    'rate' || 'bookmark_rate_desc' => '收藏率',
    'published' || 'date_desc' || 'date_asc' => '时间',
    'pages' || 'pages_desc' => '页数',
    'title' || 'title_asc' => '标题',
    'rating' || 'rating_desc' || 'rating_asc' => t.ptilo.reaction_sort_rating_short,
    'formula' => '公式',
    _ => field,
  };

  String get shortLabel => '$fieldLabel${descending ? '↓' : '↑'}';

  PtiloSortRule copyWith({String? field, bool? descending}) => PtiloSortRule(
    field: field ?? this.field,
    descending: descending ?? this.descending,
  );

  Map<String, Object?> toJson() => {'field': field, 'descending': descending};

  static PtiloSortRule? fromJson(Object? raw) {
    if (raw is! Map) return null;
    final field = raw['field']?.toString().trim() ?? '';
    if (field.isEmpty) return null;
    return PtiloSortRule(
      field: field,
      descending: raw['descending'] is bool ? raw['descending'] as bool : true,
    );
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloSortRule &&
      field == other.field &&
      descending == other.descending;

  @override
  int get hashCode => Object.hash(field, descending);
}

/// 自定义热度综合公式权重（1:1 对齐 CMP `PresetRankWeights`）。
final class PtiloFormulaWeights {
  const PtiloFormulaWeights({
    this.bookmarks = 1.0,
    this.views = 0.01,
    this.rate = 100.0,
  });

  static const balanced = PtiloFormulaWeights(
    bookmarks: 1.0,
    views: 0.01,
    rate: 100.0,
  );
  static const bookmarksOnly = PtiloFormulaWeights(
    bookmarks: 1.0,
    views: 0.0,
    rate: 0.0,
  );
  static const exposureOnly = PtiloFormulaWeights(
    bookmarks: 0.0,
    views: 1.0,
    rate: 0.0,
  );
  static const conversionOnly = PtiloFormulaWeights(
    bookmarks: 0.0,
    views: 0.0,
    rate: 100.0,
  );

  final double bookmarks;
  final double views;
  final double rate;

  PtiloFormulaWeights copyWith({
    double? bookmarks,
    double? views,
    double? rate,
  }) => PtiloFormulaWeights(
    bookmarks: bookmarks ?? this.bookmarks,
    views: views ?? this.views,
    rate: rate ?? this.rate,
  );

  Map<String, double> toJson() => {
    'bookmarks': bookmarks,
    'views': views,
    'rate': rate,
  };

  factory PtiloFormulaWeights.fromJson(Object? raw) {
    if (raw is! Map) return PtiloFormulaWeights.balanced;
    return PtiloFormulaWeights(
      bookmarks: (raw['bookmarks'] as num?)?.toDouble() ?? 1.0,
      views: (raw['views'] as num?)?.toDouble() ?? 0.01,
      rate: (raw['rate'] as num?)?.toDouble() ?? 100.0,
    );
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloFormulaWeights &&
      bookmarks == other.bookmarks &&
      views == other.views &&
      rate == other.rate;

  @override
  int get hashCode => Object.hash(bookmarks, views, rate);
}

/// Emoji Reaction & personal rating filter dimension across artwork & artist scopes plus keep bucket.
final class PtiloReactionFilter {
  const PtiloReactionFilter({
    this.artworkEmojiIds = const [],
    this.artworkMatchMode = 'any',
    this.artistEmojiIds = const [],
    this.artistMatchMode = 'any',
    this.keepScope = 'all',
    this.ratingScope = 'all',
    this.minRating,
    this.maxRating,
  });

  static const empty = PtiloReactionFilter();

  final List<String> artworkEmojiIds;
  final String artworkMatchMode;
  final List<String> artistEmojiIds;
  final String artistMatchMode;
  final String keepScope;
  final String ratingScope;
  final double? minRating;
  final double? maxRating;

  bool get hasRatingFilter =>
      (ratingScope != 'all' && ratingScope.isNotEmpty) ||
      minRating != null ||
      maxRating != null;

  bool get isActive =>
      artworkEmojiIds.isNotEmpty ||
      artistEmojiIds.isNotEmpty ||
      (keepScope != 'all' && keepScope.isNotEmpty) ||
      hasRatingFilter;

  PtiloReactionFilter copyWith({
    List<String>? artworkEmojiIds,
    String? artworkMatchMode,
    List<String>? artistEmojiIds,
    String? artistMatchMode,
    String? keepScope,
    String? ratingScope,
    double? minRating,
    bool clearMinRating = false,
    double? maxRating,
    bool clearMaxRating = false,
  }) => PtiloReactionFilter(
    artworkEmojiIds: artworkEmojiIds ?? this.artworkEmojiIds,
    artworkMatchMode: artworkMatchMode ?? this.artworkMatchMode,
    artistEmojiIds: artistEmojiIds ?? this.artistEmojiIds,
    artistMatchMode: artistMatchMode ?? this.artistMatchMode,
    keepScope: keepScope ?? this.keepScope,
    ratingScope: ratingScope ?? this.ratingScope,
    minRating: clearMinRating ? null : (minRating ?? this.minRating),
    maxRating: clearMaxRating ? null : (maxRating ?? this.maxRating),
  );

  Map<String, Object?> toJson() => {
    if (artworkEmojiIds.isNotEmpty) 'artworkEmojiIds': artworkEmojiIds,
    if (artworkEmojiIds.isNotEmpty && artworkMatchMode != 'any')
      'artworkMatchMode': artworkMatchMode,
    if (artistEmojiIds.isNotEmpty) 'artistEmojiIds': artistEmojiIds,
    if (artistEmojiIds.isNotEmpty && artistMatchMode != 'any')
      'artistMatchMode': artistMatchMode,
    if (keepScope != 'all' && keepScope.isNotEmpty) 'keepScope': keepScope,
    if (ratingScope != 'all' && ratingScope.isNotEmpty)
      'ratingScope': ratingScope,
    if (minRating != null) 'minRating': minRating,
    if (maxRating != null) 'maxRating': maxRating,
  };

  factory PtiloReactionFilter.fromJson(Object? raw) {
    if (raw is! Map) return PtiloReactionFilter.empty;
    List<String> strList(Object? v) => [
      if (v is List)
        for (final item in v)
          if ('${item ?? ''}'.trim().isNotEmpty) '$item'.trim(),
    ];
    final scopeRaw = raw['keepScope']?.toString().trim() ?? 'all';
    final ratingRaw = raw['ratingScope']?.toString().trim() ?? 'all';
    return PtiloReactionFilter(
      artworkEmojiIds: strList(raw['artworkEmojiIds']),
      artworkMatchMode: raw['artworkMatchMode']?.toString().trim() ?? 'any',
      artistEmojiIds: strList(raw['artistEmojiIds']),
      artistMatchMode: raw['artistMatchMode']?.toString().trim() ?? 'any',
      keepScope: scopeRaw.isEmpty ? 'all' : scopeRaw,
      ratingScope: ratingRaw.isEmpty ? 'all' : ratingRaw,
      minRating: (raw['minRating'] as num?)?.toDouble(),
      maxRating: (raw['maxRating'] as num?)?.toDouble(),
    );
  }

  static bool _listEq(List<String> a, List<String> b) {
    if (identical(a, b)) return true;
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloReactionFilter &&
      _listEq(artworkEmojiIds, other.artworkEmojiIds) &&
      artworkMatchMode == other.artworkMatchMode &&
      _listEq(artistEmojiIds, other.artistEmojiIds) &&
      artistMatchMode == other.artistMatchMode &&
      keepScope == other.keepScope &&
      ratingScope == other.ratingScope &&
      minRating == other.minRating &&
      maxRating == other.maxRating;

  @override
  int get hashCode => Object.hash(
    Object.hashAll(artworkEmojiIds),
    artworkMatchMode,
    Object.hashAll(artistEmojiIds),
    artistMatchMode,
    keepScope,
    ratingScope,
    minRating,
    maxRating,
  );
}

/// 统一的集合筛选模型：与搜索筛选完全共享全部维度，并支持多条件优先级排序链与综合公式权重，
/// 适用于搜索结果二次筛选、画师作品、本地热度榜、Pixiv 榜单、收藏/镜像/留存/稍后再看、
/// 关注动态、推荐流等所有局部集合。
final class PtiloUnifiedFilter {
  const PtiloUnifiedFilter({
    this.query = '',
    this.tag,
    this.sort = 'default',
    this.sortRules = const [],
    this.formulaWeights = PtiloFormulaWeights.balanced,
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
    this.reactionFilter = PtiloReactionFilter.empty,
  });

  static const empty = PtiloUnifiedFilter();

  /// 集合内关键词或布尔表达式（支持 `tagA -tagB`、`a OR b`、`artist:xxx`）。
  final String query;

  /// 单标签快速筛选（如画师页/稍后再看高频标签胶囊）。
  final String? tag;

  /// 单条件排序（向后兼容）；当 [sortRules] 非空时以多条件优先级链为准。
  final String sort;

  /// 多条件优先级排序链（按索引从高到低依次比较，相等时向下级回落）。
  final List<PtiloSortRule> sortRules;

  /// 自定义热度公式权重（在 `formula` 排序维度生效）。
  final PtiloFormulaWeights formulaWeights;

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
  final PtiloReactionFilter reactionFilter;

  bool get usesFormula =>
      sort == 'formula' || sortRules.any((r) => r.field == 'formula');

  /// 解析当前有效排序链（兼容旧单选 `sort`）。
  List<PtiloSortRule> get effectiveSortRules {
    if (sortRules.isNotEmpty) return sortRules;
    return switch (sort) {
      'popular_desc' || 'bookmarks_desc' || 'bookmarks' => const [
        PtiloSortRule(field: 'bookmarks', descending: true),
      ],
      'date_desc' || 'published' || 'recent' => const [
        PtiloSortRule(field: 'published', descending: true),
      ],
      'date_asc' || 'oldest' => const [
        PtiloSortRule(field: 'published', descending: false),
      ],
      'views_desc' || 'views' => const [
        PtiloSortRule(field: 'views', descending: true),
      ],
      'bookmark_rate_desc' || 'rate' => const [
        PtiloSortRule(field: 'rate', descending: true),
      ],
      'pages_desc' || 'pages' => const [
        PtiloSortRule(field: 'pages', descending: true),
      ],
      'title_asc' || 'title' => const [
        PtiloSortRule(field: 'title', descending: false),
      ],
      'rating' || 'rating_desc' => const [
        PtiloSortRule(field: 'rating', descending: true),
      ],
      'rating_asc' => const [
        PtiloSortRule(field: 'rating', descending: false),
      ],
      'formula' => const [PtiloSortRule(field: 'formula', descending: true)],
      _ => const [],
    };
  }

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
    if (sortRules.isNotEmpty) {
      chips.add((
        'sort',
        '排序: ${sortRules.map((r) => r.shortLabel).join(' › ')}',
      ));
    } else if (sort != 'default' && sort.isNotEmpty) {
      final label = switch (sort) {
        'popular_desc' || 'bookmarks_desc' || 'bookmarks' => '按收藏热度',
        'date_desc' || 'published' || 'recent' => '最新排序',
        'date_asc' || 'oldest' => '最早排序',
        'views_desc' || 'views' => '按浏览量',
        'bookmark_rate_desc' || 'rate' => '按收藏率',
        'pages_desc' || 'pages' => '按页数',
        'title_asc' || 'title' => '按标题',
        'rating' || 'rating_desc' => t.ptilo.reaction_sort_rating,
        'rating_asc' => '${t.ptilo.reaction_sort_rating}↑',
        'formula' => '按综合公式',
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
      final label = max != null && max > 0 ? '收藏 $min~$max' : '收藏≥$min';
      chips.add(('bookmarks', label));
    }
    if (timeRange != 'all' && timeRange.isNotEmpty) {
      final label = switch (timeRange) {
        '24h' => '24小时内',
        '7d' => '1周内',
        '1m' => '1月内',
        '6m' => '半年内',
        '1y' => '1年内',
        'custom' => '${startDate ?? '...'} ~ ${endDate ?? '...'}',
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
    if (reactionFilter.artworkEmojiIds.isNotEmpty) {
      final modeLabel = switch (reactionFilter.artworkMatchMode) {
        'all' => t.ptilo.reaction_filter_mode_all,
        'exclude' => t.ptilo.reaction_filter_mode_exclude,
        _ => t.ptilo.reaction_filter_mode_any,
      };
      chips.add((
        'reaction_artwork',
        '${t.ptilo.reaction_filter_artwork_scope}($modeLabel): ${reactionFilter.artworkEmojiIds.length}',
      ));
    }
    if (reactionFilter.artistEmojiIds.isNotEmpty) {
      final modeLabel = switch (reactionFilter.artistMatchMode) {
        'all' => t.ptilo.reaction_filter_mode_all,
        'exclude' => t.ptilo.reaction_filter_mode_exclude,
        _ => t.ptilo.reaction_filter_mode_any,
      };
      chips.add((
        'reaction_artist',
        '${t.ptilo.reaction_filter_artist_scope}($modeLabel): ${reactionFilter.artistEmojiIds.length}',
      ));
    }
    if (reactionFilter.keepScope != 'all' &&
        reactionFilter.keepScope.isNotEmpty) {
      final label = switch (reactionFilter.keepScope) {
        'plain_keep_only' => t.ptilo.reaction_filter_keep_plain_only,
        'reacted_only' => t.ptilo.reaction_filter_keep_reacted_only,
        'kept_only' => t.ptilo.reaction_filter_keep_only,
        _ => reactionFilter.keepScope,
      };
      chips.add(('reaction_keep_scope', label));
    }
    if (reactionFilter.hasRatingFilter) {
      final min = reactionFilter.minRating;
      final max = reactionFilter.maxRating;
      final label = (min != null || max != null)
          ? t.ptilo.reaction_filter_rating_range(
              min: (min ?? 0).toStringAsFixed(1),
              max: (max ?? 10).toStringAsFixed(1),
            )
          : (reactionFilter.ratingScope == 'unrated_only'
                ? t.ptilo.reaction_filter_rating_unrated
                : t.ptilo.reaction_filter_rating_rated);
      chips.add(('reaction_rating', label));
    }
    return chips;
  }

  PtiloUnifiedFilter clearDimension(String dimKey) => switch (dimKey) {
    'query' => copyWith(query: ''),
    'tag' => copyWith(clearTag: true),
    'sort' => copyWith(sort: 'default', sortRules: const []),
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
    'reaction_artwork' => copyWith(
      reactionFilter: reactionFilter.copyWith(
        artworkEmojiIds: const [],
        artworkMatchMode: 'any',
      ),
    ),
    'reaction_artist' => copyWith(
      reactionFilter: reactionFilter.copyWith(
        artistEmojiIds: const [],
        artistMatchMode: 'any',
      ),
    ),
    'reaction_keep_scope' => copyWith(
      reactionFilter: reactionFilter.copyWith(keepScope: 'all'),
    ),
    'reaction_rating' => copyWith(
      reactionFilter: reactionFilter.copyWith(
        ratingScope: 'all',
        clearMinRating: true,
        clearMaxRating: true,
      ),
    ),
    _ => this,
  };

  PtiloUnifiedFilter copyWith({
    String? query,
    String? tag,
    bool clearTag = false,
    String? sort,
    List<PtiloSortRule>? sortRules,
    PtiloFormulaWeights? formulaWeights,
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
    PtiloReactionFilter? reactionFilter,
  }) => PtiloUnifiedFilter(
    query: query ?? this.query,
    tag: clearTag ? null : (tag ?? this.tag),
    sort: sort ?? this.sort,
    sortRules: sortRules ?? this.sortRules,
    formulaWeights: formulaWeights ?? this.formulaWeights,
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
    reactionFilter: reactionFilter ?? this.reactionFilter,
  );

  Map<String, Object?> toJson() => {
    if (query.isNotEmpty) 'query': query,
    if (tag != null && tag!.isNotEmpty) 'tag': tag,
    if (sort != 'default' && sort.isNotEmpty) 'sort': sort,
    if (sortRules.isNotEmpty)
      'sortRules': [for (final r in sortRules) r.toJson()],
    if (formulaWeights != PtiloFormulaWeights.balanced)
      'formulaWeights': formulaWeights.toJson(),
    if (usersThreshold != 'none') 'usersThreshold': usersThreshold,
    if (minBookmarks != null) 'minBookmarks': minBookmarks,
    if (maxBookmarks != null) 'maxBookmarks': maxBookmarks,
    if (timeRange != 'all') 'timeRange': timeRange,
    if (startDate != null && startDate!.isNotEmpty) 'startDate': startDate,
    if (endDate != null && endDate!.isNotEmpty) 'endDate': endDate,
    if (ratioPattern != 'all') 'ratioPattern': ratioPattern,
    if (resolutionBucket != 'all') 'resolutionBucket': resolutionBucket,
    if (workType != 'all') 'workType': workType,
    if (aiMode != 'all') 'aiMode': aiMode,
    if (r18Mode != 'all') 'r18Mode': r18Mode,
    if (hideBookmarked) 'hideBookmarked': true,
    if (applyMutes) 'applyMutes': true,
    if (reactionFilter.isActive) 'reactionFilter': reactionFilter.toJson(),
  };

  factory PtiloUnifiedFilter.fromJson(Object? raw) {
    if (raw is! Map) return PtiloUnifiedFilter.empty;
    final rawRules = raw['sortRules'];
    final rules = <PtiloSortRule>[];
    if (rawRules is List) {
      for (final entry in rawRules) {
        final parsed = PtiloSortRule.fromJson(entry);
        if (parsed != null) rules.add(parsed);
      }
    }
    return PtiloUnifiedFilter(
      query: raw['query']?.toString() ?? '',
      tag: raw['tag']?.toString(),
      sort: raw['sort']?.toString() ?? 'default',
      sortRules: rules,
      formulaWeights: raw['formulaWeights'] != null
          ? PtiloFormulaWeights.fromJson(raw['formulaWeights'])
          : PtiloFormulaWeights.balanced,
      usersThreshold: raw['usersThreshold']?.toString() ?? 'none',
      minBookmarks: (raw['minBookmarks'] as num?)?.toInt(),
      maxBookmarks: (raw['maxBookmarks'] as num?)?.toInt(),
      timeRange: raw['timeRange']?.toString() ?? 'all',
      startDate: raw['startDate']?.toString(),
      endDate: raw['endDate']?.toString(),
      ratioPattern: raw['ratioPattern']?.toString() ?? 'all',
      resolutionBucket: raw['resolutionBucket']?.toString() ?? 'all',
      workType: raw['workType']?.toString() ?? 'all',
      aiMode: raw['aiMode']?.toString() ?? 'all',
      r18Mode: raw['r18Mode']?.toString() ?? 'all',
      hideBookmarked: raw['hideBookmarked'] == true,
      applyMutes: raw['applyMutes'] == true,
      reactionFilter: raw['reactionFilter'] != null
          ? PtiloReactionFilter.fromJson(raw['reactionFilter'])
          : PtiloReactionFilter.empty,
    );
  }

  static bool _rulesEqual(List<PtiloSortRule> a, List<PtiloSortRule> b) {
    if (identical(a, b)) return true;
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }

  @override
  bool operator ==(Object other) =>
      other is PtiloUnifiedFilter &&
      query == other.query &&
      tag == other.tag &&
      sort == other.sort &&
      _rulesEqual(sortRules, other.sortRules) &&
      formulaWeights == other.formulaWeights &&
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
      applyMutes == other.applyMutes &&
      reactionFilter == other.reactionFilter;

  @override
  int get hashCode => Object.hash(
    Object.hash(
      query,
      tag,
      sort,
      Object.hashAll(sortRules),
      formulaWeights,
      usersThreshold,
      minBookmarks,
      maxBookmarks,
      timeRange,
      startDate,
      endDate,
      ratioPattern,
    ),
    resolutionBucket,
    workType,
    aiMode,
    r18Mode,
    hideBookmarked,
    applyMutes,
    reactionFilter,
  );
}
