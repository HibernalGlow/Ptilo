import 'package:flutter/foundation.dart';

/// 可视化搜索生成器共用的站点方言类型。
enum PtiloVisualSearchDialect { danbooru2, gelbooru, creatorArchive }

/// 单个可选项（用于排序、评级、时间、尺寸、平台等共享胶囊行）。
@immutable
final class PtiloVisualOption {
  const PtiloVisualOption({
    required this.value,
    required this.label,
    this.tokenPreview,
  });

  final String value;
  final String label;
  final String? tokenPreview;
}

/// 每个外站的可视化搜索能力与预设描述（共用组件依据该 Schema 动态装配控件）。
@immutable
final class PtiloVisualSearchSchema {
  const PtiloVisualSearchSchema({
    required this.siteKey,
    required this.title,
    required this.engineBadge,
    required this.dialect,
    required this.sortOptions,
    required this.ratingOptions,
    this.scorePresets = const [],
    this.widthPresets = const [],
    this.agePresets = const [],
    this.ratioPresets = const [],
    this.serviceOptions = const [],
    this.quickTagChips = const [],
    this.quickTagSectionTitle = '常用快捷标签',
    this.supportsAnimatedToggle = false,
    this.anonymousTagLimit,
    this.dialectTip = '',
  });

  final String siteKey;
  final String title;
  final String engineBadge;
  final PtiloVisualSearchDialect dialect;
  final List<PtiloVisualOption> sortOptions;
  final List<PtiloVisualOption> ratingOptions;
  final List<PtiloVisualOption> scorePresets;
  final List<PtiloVisualOption> widthPresets;
  final List<PtiloVisualOption> agePresets;
  final List<PtiloVisualOption> ratioPresets;
  final List<PtiloVisualOption> serviceOptions;
  final List<String> quickTagChips;
  final String quickTagSectionTitle;
  final bool supportsAnimatedToggle;
  final int? anonymousTagLimit;
  final String dialectTip;

  bool get isBooru =>
      dialect == PtiloVisualSearchDialect.danbooru2 ||
      dialect == PtiloVisualSearchDialect.gelbooru;

  bool get isArchive => dialect == PtiloVisualSearchDialect.creatorArchive;
}

/// 可视化搜索生成器的结构化草稿状态（支持与原始搜索词双向同步）。
@immutable
final class PtiloVisualSearchDraft {
  const PtiloVisualSearchDraft({
    this.includeTags = const [],
    this.excludeTags = const [],
    this.orTags = const [],
    this.ratings = const {},
    this.sort = '',
    this.minScore = '',
    this.minWidth = '',
    this.age = '',
    this.ratio = '',
    this.animatedOnly = false,
    this.keywords = '',
    this.archiveTags = const [],
    this.service = '',
    this.extraTokens = const [],
  });

  final List<String> includeTags;
  final List<String> excludeTags;
  final List<String> orTags;
  final Set<String> ratings;
  final String sort;
  final String minScore;
  final String minWidth;
  final String age;
  final String ratio;
  final bool animatedOnly;
  final String keywords;
  final List<String> archiveTags;
  final String service;

  /// 未被可视化字段直接接管的高级元标签/原始词元，重建时原样保留。
  final List<String> extraTokens;

  PtiloVisualSearchDraft copyWith({
    List<String>? includeTags,
    List<String>? excludeTags,
    List<String>? orTags,
    Set<String>? ratings,
    String? sort,
    String? minScore,
    String? minWidth,
    String? age,
    String? ratio,
    bool? animatedOnly,
    String? keywords,
    List<String>? archiveTags,
    String? service,
    List<String>? extraTokens,
  }) => PtiloVisualSearchDraft(
    includeTags: includeTags ?? this.includeTags,
    excludeTags: excludeTags ?? this.excludeTags,
    orTags: orTags ?? this.orTags,
    ratings: ratings ?? this.ratings,
    sort: sort ?? this.sort,
    minScore: minScore ?? this.minScore,
    minWidth: minWidth ?? this.minWidth,
    age: age ?? this.age,
    ratio: ratio ?? this.ratio,
    animatedOnly: animatedOnly ?? this.animatedOnly,
    keywords: keywords ?? this.keywords,
    archiveTags: archiveTags ?? this.archiveTags,
    service: service ?? this.service,
    extraTokens: extraTokens ?? this.extraTokens,
  );
}

String _normalizeVisualSiteKey(String sourceId) {
  final raw = sourceId.trim().toLowerCase();
  if (raw == 'danbooru' || raw == 'booru.danbooru') return 'danbooru';
  if (raw == 'gelbooru' || raw == 'booru.gelbooru') return 'gelbooru';
  if (raw == 'aibooru' || raw == 'booru.aibooru') return 'aibooru';
  if (raw == 'pawchive' || raw == 'pawarchive' || raw == 'prisma.pawchive') {
    return 'pawchive';
  }
  if (raw == 'kemono' || raw == 'prisma.kemono') return 'kemono';
  return raw;
}

const List<PtiloVisualOption> _kArchiveServices = [
  PtiloVisualOption(value: '', label: '全部平台'),
  PtiloVisualOption(value: 'patreon', label: 'Patreon', tokenPreview: 'service:patreon'),
  PtiloVisualOption(value: 'fanbox', label: 'Fanbox', tokenPreview: 'service:fanbox'),
  PtiloVisualOption(value: 'fantia', label: 'Fantia', tokenPreview: 'service:fantia'),
  PtiloVisualOption(value: 'gumroad', label: 'Gumroad', tokenPreview: 'service:gumroad'),
  PtiloVisualOption(value: 'afdian', label: '爱发电', tokenPreview: 'service:afdian'),
  PtiloVisualOption(value: 'boosty', label: 'Boosty', tokenPreview: 'service:boosty'),
  PtiloVisualOption(value: 'discord', label: 'Discord', tokenPreview: 'service:discord'),
  PtiloVisualOption(value: 'dlsite', label: 'DLsite', tokenPreview: 'service:dlsite'),
  PtiloVisualOption(
    value: 'subscribestar',
    label: 'SubscribeStar',
    tokenPreview: 'service:subscribestar',
  ),
];

const List<PtiloVisualOption> _kDanbooruSorts = [
  PtiloVisualOption(value: '', label: '默认（最新）'),
  PtiloVisualOption(value: 'score', label: '最高分', tokenPreview: 'order:score'),
  PtiloVisualOption(value: 'favcount', label: '最多收藏', tokenPreview: 'order:favcount'),
  PtiloVisualOption(value: 'updated', label: '最近更新', tokenPreview: 'order:updated'),
  PtiloVisualOption(value: 'id_asc', label: '最早发布', tokenPreview: 'order:id_asc'),
  PtiloVisualOption(value: 'random', label: '随机探索', tokenPreview: 'order:random'),
];

const List<PtiloVisualOption> _kDanbooruRatings = [
  PtiloVisualOption(value: 'g', label: '全年龄 (g)', tokenPreview: 'rating:g'),
  PtiloVisualOption(value: 's', label: '轻度 (s)', tokenPreview: 'rating:s'),
  PtiloVisualOption(value: 'q', label: '擦边 (q)', tokenPreview: 'rating:q'),
  PtiloVisualOption(value: 'e', label: 'R18 (e)', tokenPreview: 'rating:e'),
];

const List<PtiloVisualOption> _kGelbooruSorts = [
  PtiloVisualOption(value: '', label: '默认（最新）'),
  PtiloVisualOption(
    value: 'score:desc',
    label: '最高分',
    tokenPreview: 'sort:score:desc',
  ),
  PtiloVisualOption(
    value: 'updated:desc',
    label: '最近更新',
    tokenPreview: 'sort:updated:desc',
  ),
  PtiloVisualOption(
    value: 'id:asc',
    label: '最早发布',
    tokenPreview: 'sort:id:asc',
  ),
  PtiloVisualOption(
    value: 'random',
    label: '随机探索',
    tokenPreview: 'sort:random',
  ),
];

const List<PtiloVisualOption> _kGelbooruRatings = [
  PtiloVisualOption(
    value: 'general',
    label: '全年龄 (general)',
    tokenPreview: 'rating:general',
  ),
  PtiloVisualOption(
    value: 'sensitive',
    label: '轻度 (sensitive)',
    tokenPreview: 'rating:sensitive',
  ),
  PtiloVisualOption(
    value: 'questionable',
    label: '擦边 (questionable)',
    tokenPreview: 'rating:questionable',
  ),
  PtiloVisualOption(
    value: 'explicit',
    label: 'R18 (explicit)',
    tokenPreview: 'rating:explicit',
  ),
];

const List<PtiloVisualOption> _kBooruScorePresets = [
  PtiloVisualOption(value: '', label: '不限'),
  PtiloVisualOption(value: '>=10', label: '≥ 10', tokenPreview: 'score:>=10'),
  PtiloVisualOption(value: '>=50', label: '≥ 50', tokenPreview: 'score:>=50'),
  PtiloVisualOption(value: '>=100', label: '≥ 100', tokenPreview: 'score:>=100'),
  PtiloVisualOption(value: '>=300', label: '≥ 300', tokenPreview: 'score:>=300'),
];

const List<PtiloVisualOption> _kBooruWidthPresets = [
  PtiloVisualOption(value: '', label: '不限'),
  PtiloVisualOption(value: '>=1280', label: '≥ 720p', tokenPreview: 'width:>=1280'),
  PtiloVisualOption(value: '>=1920', label: '≥ 1080p', tokenPreview: 'width:>=1920'),
  PtiloVisualOption(value: '>=2560', label: '≥ 2K', tokenPreview: 'width:>=2560'),
  PtiloVisualOption(value: '>=3840', label: '≥ 4K', tokenPreview: 'width:>=3840'),
];

const List<PtiloVisualOption> _kDanbooruAgePresets = [
  PtiloVisualOption(value: '', label: '不限'),
  PtiloVisualOption(value: '<24h', label: '24 小时内', tokenPreview: 'age:<24h'),
  PtiloVisualOption(value: '<7d', label: '近 7 天', tokenPreview: 'age:<7d'),
  PtiloVisualOption(value: '<30d', label: '近 30 天', tokenPreview: 'age:<30d'),
  PtiloVisualOption(value: '<1y', label: '近 1 年', tokenPreview: 'age:<1y'),
];

const List<PtiloVisualOption> _kDanbooruRatioPresets = [
  PtiloVisualOption(value: '', label: '不限'),
  PtiloVisualOption(value: '16:9', label: '16:9 横屏', tokenPreview: 'ratio:16:9'),
  PtiloVisualOption(value: '9:16', label: '9:16 竖屏', tokenPreview: 'ratio:9:16'),
  PtiloVisualOption(value: '1:1', label: '1:1 方形', tokenPreview: 'ratio:1:1'),
  PtiloVisualOption(value: '4:3', label: '4:3', tokenPreview: 'ratio:4:3'),
];

/// 按站点 ID 返回对应的可视化搜索 Schema。
PtiloVisualSearchSchema? ptiloVisualSearchSchemaFor(String sourceId) {
  return switch (_normalizeVisualSiteKey(sourceId)) {
    'danbooru' => const PtiloVisualSearchSchema(
      siteKey: 'danbooru',
      title: 'Danbooru 可视化搜索生成器',
      engineBadge: 'Danbooru2',
      dialect: PtiloVisualSearchDialect.danbooru2,
      sortOptions: _kDanbooruSorts,
      ratingOptions: _kDanbooruRatings,
      scorePresets: _kBooruScorePresets,
      widthPresets: _kBooruWidthPresets,
      agePresets: _kDanbooruAgePresets,
      ratioPresets: _kDanbooruRatioPresets,
      quickTagSectionTitle: '常用标签快选',
      quickTagChips: [
        '1girl',
        'scenery',
        'original',
        'highres',
        'solo',
        'wallpaper',
      ],
      supportsAnimatedToggle: true,
      anonymousTagLimit: 2,
      dialectTip: 'Danbooru2 语法：排序用 order:，分级支持逗号多选 rating:g,s；未登录最多 2 个计费标签。',
    ),
    'aibooru' => const PtiloVisualSearchSchema(
      siteKey: 'aibooru',
      title: 'AIBooru 可视化搜索生成器',
      engineBadge: 'Danbooru2 · AI',
      dialect: PtiloVisualSearchDialect.danbooru2,
      sortOptions: _kDanbooruSorts,
      ratingOptions: _kDanbooruRatings,
      scorePresets: _kBooruScorePresets,
      widthPresets: _kBooruWidthPresets,
      agePresets: _kDanbooruAgePresets,
      ratioPresets: _kDanbooruRatioPresets,
      quickTagSectionTitle: 'AI 生成器 / 底模快选',
      quickTagChips: [
        'novelai',
        'stable_diffusion',
        'nai_diffusion_3',
        'flux',
        'midjourney',
        'pony_diffusion',
        '1girl',
        'scenery',
      ],
      supportsAnimatedToggle: true,
      dialectTip: 'AIBooru 兼容 Danbooru2 语法（order: / rating:g,s / ~OR），可直接点选 AI 模型标签组合检索。',
    ),
    'gelbooru' => const PtiloVisualSearchSchema(
      siteKey: 'gelbooru',
      title: 'Gelbooru 可视化搜索生成器',
      engineBadge: 'Gelbooru',
      dialect: PtiloVisualSearchDialect.gelbooru,
      sortOptions: _kGelbooruSorts,
      ratingOptions: _kGelbooruRatings,
      scorePresets: _kBooruScorePresets,
      widthPresets: _kBooruWidthPresets,
      quickTagSectionTitle: '常用标签快选',
      quickTagChips: [
        '1girl',
        'scenery',
        'highres',
        'solo',
        'landscape',
        'animated',
      ],
      dialectTip: 'Gelbooru 语法：排序用 sort:<字段>:<方向>，OR 用 { a ~ b }，多选分级自动转为 -rating: 排除写法。',
    ),
    'pawchive' => const PtiloVisualSearchSchema(
      siteKey: 'pawchive',
      title: 'Pawchive 可视化搜索生成器',
      engineBadge: '创作者归档',
      dialect: PtiloVisualSearchDialect.creatorArchive,
      sortOptions: [],
      ratingOptions: [],
      serviceOptions: _kArchiveServices,
      quickTagSectionTitle: '常见归档标签（tag:）',
      quickTagChips: ['psd', 'highres', 'wip', 'sketch', 'wallpaper', 'timelapse'],
      dialectTip: 'Pawchive 为创作者归档站：关键词全文检索标题/正文，tag: 与 service: 由插件自动解析为过滤参数。',
    ),
    'kemono' => const PtiloVisualSearchSchema(
      siteKey: 'kemono',
      title: 'Kemono 可视化搜索生成器',
      engineBadge: 'Kemono API v1',
      dialect: PtiloVisualSearchDialect.creatorArchive,
      sortOptions: [],
      ratingOptions: [],
      serviceOptions: _kArchiveServices,
      quickTagSectionTitle: '常见归档标签（tag:）',
      quickTagChips: ['psd', 'highres', 'animation', 'sketch', 'commission', 'fanbox'],
      dialectTip: 'Kemono 按关键词全文检索，不支持 Booru 语法；可通过 tag: 标签与 service: 来源平台精准组合过滤。',
    ),
    _ => null,
  };
}

/// 双向编解码器：将可视化状态编译为站点原生语法，或将现有搜索词回填为可视化状态。
abstract final class PtiloVisualSearchCodec {
  static const Set<String> _danbooruFreePrefixes = {
    'status',
    'rating',
    'limit',
    'is',
    'id',
    'date',
    'age',
    'filesize',
    'filetype',
    'parent',
    'child',
    'md5',
    'width',
    'height',
    'duration',
    'mpixels',
    'ratio',
    'score',
    'upvote',
    'downvotes',
    'favcount',
    'embedded',
    'tagcount',
    'pixiv_id',
    'pixiv',
  };

  /// 计算 Danbooru 匿名 2 标签限额下的计费词元数（与 `danbooru/index.ts` 口径一致）。
  static int countDanbooruBillableTerms(String query) {
    final tokens = query
        .trim()
        .split(RegExp(r'\s+'))
        .where((e) => e.isNotEmpty);
    final unique = <String>{};
    for (final raw in tokens) {
      final t = raw.toLowerCase().replaceFirst(RegExp(r'^[-~]'), '');
      if (t.isEmpty || t == 'and' || t == 'or' || t == 'not') continue;
      if (t.contains(':')) {
        final prefix = t.split(':').first;
        if (_danbooruFreePrefixes.contains(prefix)) continue;
      }
      unique.add(t);
    }
    return unique.length;
  }

  /// 将空格统一规范为 Booru 下划线标签格式。
  static String normalizeBooruTag(String raw) => raw
      .trim()
      .replaceFirst(RegExp(r'^[-~]+'), '')
      .replaceAll(RegExp(r'\s+'), '_');

  /// 将结构化草稿编译为目标站点原生查询字符串。
  static String buildQuery(
    PtiloVisualSearchSchema schema,
    PtiloVisualSearchDraft draft,
  ) {
    return switch (schema.dialect) {
      PtiloVisualSearchDialect.danbooru2 => _buildDanbooru2(draft),
      PtiloVisualSearchDialect.gelbooru => _buildGelbooru(draft),
      PtiloVisualSearchDialect.creatorArchive => _buildArchive(draft),
    };
  }

  static String _buildDanbooru2(PtiloVisualSearchDraft d) {
    final parts = <String>[];
    for (final t in d.includeTags) {
      final clean = normalizeBooruTag(t);
      if (clean.isNotEmpty) parts.add(clean);
    }
    for (final t in d.excludeTags) {
      final clean = normalizeBooruTag(t);
      if (clean.isNotEmpty) parts.add('-$clean');
    }
    final orClean = [
      for (final t in d.orTags)
        if (normalizeBooruTag(t).isNotEmpty) normalizeBooruTag(t),
    ];
    if (orClean.length == 1) {
      parts.add(orClean.first);
    } else if (orClean.length > 1) {
      for (final t in orClean) {
        parts.add('~$t');
      }
    }
    const order = ['g', 's', 'q', 'e'];
    final selectedRatings = [
      for (final r in order)
        if (d.ratings.contains(r)) r,
    ];
    if (selectedRatings.isNotEmpty && selectedRatings.length < order.length) {
      parts.add('rating:${selectedRatings.join(',')}');
    }
    if (d.minScore.isNotEmpty) parts.add('score:${d.minScore}');
    if (d.minWidth.isNotEmpty) parts.add('width:${d.minWidth}');
    if (d.ratio.isNotEmpty) parts.add('ratio:${d.ratio}');
    if (d.age.isNotEmpty) parts.add('age:${d.age}');
    if (d.animatedOnly) parts.add('is:animated');
    if (d.sort.isNotEmpty) parts.add('order:${d.sort}');
    for (final extra in d.extraTokens) {
      final trimmed = extra.trim();
      if (trimmed.isNotEmpty) parts.add(trimmed);
    }
    return parts.join(' ');
  }

  static String _buildGelbooru(PtiloVisualSearchDraft d) {
    final parts = <String>[];
    for (final t in d.includeTags) {
      final clean = normalizeBooruTag(t);
      if (clean.isNotEmpty) parts.add(clean);
    }
    for (final t in d.excludeTags) {
      final clean = normalizeBooruTag(t);
      if (clean.isNotEmpty) parts.add('-$clean');
    }
    final orClean = [
      for (final t in d.orTags)
        if (normalizeBooruTag(t).isNotEmpty) normalizeBooruTag(t),
    ];
    if (orClean.length == 1) {
      parts.add(orClean.first);
    } else if (orClean.length > 1) {
      parts.add('{ ${orClean.join(' ~ ')} }');
    }
    const all = ['general', 'sensitive', 'questionable', 'explicit'];
    final selectedRatings = [
      for (final r in all)
        if (d.ratings.contains(r)) r,
    ];
    if (selectedRatings.length == 1) {
      parts.add('rating:${selectedRatings.first}');
    } else if (selectedRatings.length > 1 &&
        selectedRatings.length < all.length) {
      for (final r in all) {
        if (!selectedRatings.contains(r)) parts.add('-rating:$r');
      }
    }
    if (d.minScore.isNotEmpty) parts.add('score:${d.minScore}');
    if (d.minWidth.isNotEmpty) parts.add('width:${d.minWidth}');
    if (d.sort.isNotEmpty) parts.add('sort:${d.sort}');
    for (final extra in d.extraTokens) {
      final trimmed = extra.trim();
      if (trimmed.isNotEmpty) parts.add(trimmed);
    }
    return parts.join(' ');
  }

  static String _buildArchive(PtiloVisualSearchDraft d) {
    final parts = <String>[];
    final kw = d.keywords.trim();
    if (kw.isNotEmpty) parts.add(kw);
    for (final t in d.archiveTags) {
      final clean = t.trim().replaceFirst(RegExp(r'^tag:', caseSensitive: false), '');
      if (clean.isNotEmpty) parts.add('tag:$clean');
    }
    if (d.service.trim().isNotEmpty) {
      parts.add('service:${d.service.trim().toLowerCase()}');
    }
    for (final extra in d.extraTokens) {
      final trimmed = extra.trim();
      if (trimmed.isNotEmpty) parts.add(trimmed);
    }
    return parts.join(' ');
  }

  /// 将现有搜索词尽量无损回填到可视化草稿中。
  static PtiloVisualSearchDraft parseQuery(
    PtiloVisualSearchSchema schema,
    String rawQuery,
  ) {
    final trimmed = rawQuery.trim();
    if (trimmed.isEmpty) return const PtiloVisualSearchDraft();
    return switch (schema.dialect) {
      PtiloVisualSearchDialect.danbooru2 => _parseDanbooru2(trimmed),
      PtiloVisualSearchDialect.gelbooru => _parseGelbooru(trimmed),
      PtiloVisualSearchDialect.creatorArchive => _parseArchive(trimmed),
    };
  }

  static PtiloVisualSearchDraft _parseDanbooru2(String raw) {
    final include = <String>[];
    final exclude = <String>[];
    final orTags = <String>[];
    final ratings = <String>{};
    final extra = <String>[];
    var sort = '';
    var minScore = '';
    var minWidth = '';
    var age = '';
    var ratio = '';
    var animated = false;

    for (final token in raw.split(RegExp(r'\s+')).where((e) => e.isNotEmpty)) {
      final lower = token.toLowerCase();
      if (lower.startsWith('order:')) {
        sort = token.substring(6);
      } else if (lower.startsWith('rating:')) {
        for (final piece in lower.substring(7).split(',')) {
          final mapped = switch (piece) {
            'g' || 'general' || 'safe' => 'g',
            's' || 'sensitive' => 's',
            'q' || 'questionable' => 'q',
            'e' || 'explicit' => 'e',
            _ => null,
          };
          if (mapped != null) ratings.add(mapped);
        }
      } else if (lower.startsWith('score:')) {
        minScore = token.substring(6);
      } else if (lower.startsWith('width:')) {
        minWidth = token.substring(6);
      } else if (lower.startsWith('age:')) {
        age = token.substring(4);
      } else if (lower.startsWith('ratio:')) {
        ratio = token.substring(6);
      } else if (lower == 'is:animated') {
        animated = true;
      } else if (token.contains(':')) {
        extra.add(token);
      } else if (token.startsWith('-') && token.length > 1) {
        exclude.add(token.substring(1));
      } else if (token.startsWith('~') && token.length > 1) {
        orTags.add(token.substring(1));
      } else {
        include.add(token);
      }
    }
    return PtiloVisualSearchDraft(
      includeTags: include,
      excludeTags: exclude,
      orTags: orTags,
      ratings: ratings,
      sort: sort,
      minScore: minScore,
      minWidth: minWidth,
      age: age,
      ratio: ratio,
      animatedOnly: animated,
      extraTokens: extra,
    );
  }

  static PtiloVisualSearchDraft _parseGelbooru(String raw) {
    final include = <String>[];
    final exclude = <String>[];
    final orTags = <String>[];
    final ratings = <String>{};
    final excludedRatings = <String>{};
    final extra = <String>[];
    var sort = '';
    var minScore = '';
    var minWidth = '';

    // 提取 { tag1 ~ tag2 } OR 组
    var rest = raw.replaceAllMapped(RegExp(r'\{\s*([^{}]+?)\s*\}'), (m) {
      final inner = m.group(1) ?? '';
      for (final piece in inner.split('~')) {
        final t = piece.trim();
        if (t.isNotEmpty) orTags.add(t);
      }
      return ' ';
    });

    for (final token in rest.split(RegExp(r'\s+')).where((e) => e.isNotEmpty)) {
      final lower = token.toLowerCase();
      if (lower.startsWith('sort:')) {
        sort = token.substring(5);
      } else if (lower.startsWith('rating:')) {
        final r = lower.substring(7);
        ratings.add(r == 'safe' ? 'general' : r);
      } else if (lower.startsWith('-rating:')) {
        final r = lower.substring(8);
        excludedRatings.add(r == 'safe' ? 'general' : r);
      } else if (lower.startsWith('score:')) {
        minScore = token.substring(6);
      } else if (lower.startsWith('width:')) {
        minWidth = token.substring(6);
      } else if (token.contains(':')) {
        extra.add(token);
      } else if (token.startsWith('-') && token.length > 1) {
        exclude.add(token.substring(1));
      } else {
        include.add(token);
      }
    }

    if (ratings.isEmpty && excludedRatings.isNotEmpty) {
      for (final r in const ['general', 'sensitive', 'questionable', 'explicit']) {
        if (!excludedRatings.contains(r)) ratings.add(r);
      }
    }

    return PtiloVisualSearchDraft(
      includeTags: include,
      excludeTags: exclude,
      orTags: orTags,
      ratings: ratings,
      sort: sort,
      minScore: minScore,
      minWidth: minWidth,
      extraTokens: extra,
    );
  }

  static PtiloVisualSearchDraft _parseArchive(String raw) {
    final kw = <String>[];
    final tags = <String>[];
    var service = '';
    for (final token in raw.split(RegExp(r'\s+')).where((e) => e.isNotEmpty)) {
      final tagMatch = RegExp(r'^tag:(.+)$', caseSensitive: false).firstMatch(token);
      if (tagMatch != null) {
        final t = tagMatch.group(1)!.trim();
        if (t.isNotEmpty && !tags.contains(t)) tags.add(t);
        continue;
      }
      final svcMatch = RegExp(
        r'^service:([a-z0-9_-]+)$',
        caseSensitive: false,
      ).firstMatch(token);
      if (svcMatch != null) {
        service = svcMatch.group(1)!.toLowerCase();
        continue;
      }
      kw.add(token);
    }
    return PtiloVisualSearchDraft(
      keywords: kw.join(' '),
      archiveTags: tags,
      service: service,
    );
  }
}
