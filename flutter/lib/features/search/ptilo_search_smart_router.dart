import 'package:flutter/material.dart';

/// 1:1 对齐原版 `PtiloSearchType.kt`（Pixiv-Shaft 6 种搜索模式枚举）：
/// 0: 关键词搜索 / 1: ID搜插画 / 2: ID搜画师 / 3: ID搜小说 / 4: 网址智能跳转 / 5: 智能搜索
enum PtiloSearchType {
  smart(
    code: 5,
    title: '智能搜索',
    shortLabel: '智能',
    placeholder: '搜索标签、作品名或角色，或输入ID与网址…',
    icon: Icons.bolt_rounded,
    description: '自动识别标签关键词、作品ID、画师UID或Pixiv网址',
  ),
  keyword(
    code: 0,
    title: '关键词搜索',
    shortLabel: '关键词',
    placeholder: '搜索标签、作品名或角色…',
    icon: Icons.label_rounded,
    description: '按作品标签、标题或角色名称检索',
  ),
  illustId(
    code: 1,
    title: 'ID搜插画',
    shortLabel: '插画ID',
    placeholder: '输入插画/漫画作品 ID (纯数字)…',
    icon: Icons.palette_rounded,
    description: '根据作品 ID 直接打开插画或漫画详情',
  ),
  artistId(
    code: 2,
    title: 'ID搜画师',
    shortLabel: '画师ID',
    placeholder: '输入画师 UID (纯数字)…',
    icon: Icons.person_rounded,
    description: '根据画师 UID 直接前往画师主页',
  ),
  novelId(
    code: 3,
    title: 'ID搜小说',
    shortLabel: '小说ID',
    placeholder: '输入小说作品 ID (纯数字)…',
    icon: Icons.menu_book_rounded,
    description: '根据作品 ID 直接进入小说阅读',
  ),
  urlJump(
    code: 4,
    title: '网址智能跳转',
    shortLabel: '网址跳转',
    placeholder: '输入或粘贴 Pixiv 网页链接…',
    icon: Icons.open_in_browser_rounded,
    description: '解析 pixiv.net 作品/画师/小说/特辑/图片直链并直达',
  );

  const PtiloSearchType({
    required this.code,
    required this.title,
    required this.shortLabel,
    required this.placeholder,
    required this.icon,
    required this.description,
  });

  final int code;
  final String title;
  final String shortLabel;
  final String placeholder;
  final IconData icon;
  final String description;

  bool get supportsTagChips => this == smart || this == keyword;

  String placeholderForMode(int mode) {
    return switch (this) {
      PtiloSearchType.smart => switch (mode) {
        2 => '搜索小说标题/标签，或粘贴作品ID与链接…',
        1 => '搜索画师昵称/账号，或输入画师UID与链接…',
        _ => placeholder,
      },
      PtiloSearchType.keyword => switch (mode) {
        2 => '搜索小说标题或标签…',
        1 => '搜索画师昵称或账号…',
        _ => placeholder,
      },
      _ => placeholder,
    };
  }
}

/// 1:1 对齐原版 `PtiloSearchSmartRouter.kt`：
/// 智能识别 Pixiv 作品/画师/小说/小说系列/标签/Pixivision 特辑与外部网页链接。
enum PtiloSearchSmartRouteKind {
  artwork,
  artist,
  novel,
  novelSeries,
  pixivision,
  tag,
  externalUrl,
}

final class PtiloSearchSmartRoute {
  const PtiloSearchSmartRoute({required this.kind, required this.id});

  final PtiloSearchSmartRouteKind kind;
  final String id;

  static final _pixivisionUrlRe = RegExp(
    r'pixivision\.net/(?:[a-z]{2}/)?a/(\d+)',
    caseSensitive: false,
  );
  static final _novelSeriesUrlRe = RegExp(
    r'pixiv\.net/(?:[a-z]{2}/)?novel/series/(\d+)',
    caseSensitive: false,
  );
  static final _tagUrlRe = RegExp(
    r'pixiv\.net/(?:[a-z]{2}/)?tags/([^/?#]+)',
    caseSensitive: false,
  );
  static final _artworkUrlRe = RegExp(
    r'pixiv\.net/(?:[a-z]{2}/)?artworks/(\d+)',
    caseSensitive: false,
  );
  static final _legacyIllustUrlRe = RegExp(
    r'illust_id=(\d+)',
    caseSensitive: false,
  );
  static final _artistUrlRe = RegExp(
    r'pixiv\.net/(?:[a-z]{2}/)?users/(\d+)',
    caseSensitive: false,
  );
  static final _novelUrlRe = RegExp(
    r'pixiv\.net/novel/show\.php\?[^#]*id=(\d+)',
    caseSensitive: false,
  );
  static final _prefixedArtworkRe = RegExp(
    r'^(?:illust|artwork|id)[:：\s#]+(\d+)$',
    caseSensitive: false,
  );
  static final _prefixedArtistRe = RegExp(
    r'^(?:uid|user|artist)[:：\s#]+(\d+)$',
    caseSensitive: false,
  );
  static final _prefixedNovelRe = RegExp(
    r'^(?:novel|n)[:：\s#]+(\d+)$',
    caseSensitive: false,
  );
  static final _prefixedSeriesRe = RegExp(
    r'^(?:series|novel_series)[:：\s#]+(\d+)$',
    caseSensitive: false,
  );
  static final _prefixedVisionRe = RegExp(
    r'^(?:pixivision|vision)[:：\s#]+(\d+)$',
    caseSensitive: false,
  );
  static final _pureDigitsRe = RegExp(r'^#?(\d{4,12})$');

  static PtiloSearchSmartRoute? parse(String rawInput) {
    final q = rawInput.trim();
    if (q.isEmpty) return null;

    final visionUrl = _pixivisionUrlRe.firstMatch(q);
    if (visionUrl != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.pixivision,
        id: visionUrl.group(1)!,
      );
    }
    final seriesUrl = _novelSeriesUrlRe.firstMatch(q);
    if (seriesUrl != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.novelSeries,
        id: seriesUrl.group(1)!,
      );
    }
    final tagUrl = _tagUrlRe.firstMatch(q);
    if (tagUrl != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.tag,
        id: Uri.decodeComponent(tagUrl.group(1)!),
      );
    }
    final novelUrl = _novelUrlRe.firstMatch(q);
    if (novelUrl != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.novel,
        id: novelUrl.group(1)!,
      );
    }
    final artUrl =
        _artworkUrlRe.firstMatch(q) ?? _legacyIllustUrlRe.firstMatch(q);
    if (artUrl != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.artwork,
        id: artUrl.group(1)!,
      );
    }
    final userUrl = _artistUrlRe.firstMatch(q);
    if (userUrl != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.artist,
        id: userUrl.group(1)!,
      );
    }
    final parsedUri = Uri.tryParse(q);
    if (parsedUri != null &&
        (parsedUri.scheme == 'http' || parsedUri.scheme == 'https') &&
        parsedUri.host.isNotEmpty) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.externalUrl,
        id: q,
      );
    }
    final preSeries = _prefixedSeriesRe.firstMatch(q);
    if (preSeries != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.novelSeries,
        id: preSeries.group(1)!,
      );
    }
    final preVision = _prefixedVisionRe.firstMatch(q);
    if (preVision != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.pixivision,
        id: preVision.group(1)!,
      );
    }
    final preNovel = _prefixedNovelRe.firstMatch(q);
    if (preNovel != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.novel,
        id: preNovel.group(1)!,
      );
    }
    final preArtist = _prefixedArtistRe.firstMatch(q);
    if (preArtist != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.artist,
        id: preArtist.group(1)!,
      );
    }
    if (q.startsWith('#') && q.length > 1 && !_pureDigitsRe.hasMatch(q)) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.tag,
        id: q.substring(1).trim(),
      );
    }
    final preArt =
        _prefixedArtworkRe.firstMatch(q) ?? _pureDigitsRe.firstMatch(q);
    if (preArt != null) {
      return PtiloSearchSmartRoute(
        kind: PtiloSearchSmartRouteKind.artwork,
        id: preArt.group(1)!,
      );
    }
    return null;
  }
}

/// 智能联想直达建议胶囊（对齐 `SearchSmartSuggestion`）。
enum PtiloSmartSuggestionKind { artwork, artist, novel, keyword }

final class PtiloSearchSmartSuggestion {
  const PtiloSearchSmartSuggestion({
    required this.kind,
    required this.value,
    required this.label,
    required this.icon,
  });

  final PtiloSmartSuggestionKind kind;
  final String value;
  final String label;
  final IconData icon;
}

List<PtiloSearchSmartSuggestion> resolvePtiloSmartSuggestions(String rawInput) {
  final trimmed = rawInput.trim();
  if (trimmed.isEmpty) return const [];

  final digits = RegExp(r'^#?(\d{4,12})$').firstMatch(trimmed)?.group(1);
  if (digits != null) {
    return [
      PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.artwork,
        value: digits,
        label: '插画 #$digits',
        icon: Icons.palette_rounded,
      ),
      PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.artist,
        value: digits,
        label: '画师 #$digits',
        icon: Icons.person_rounded,
      ),
      PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.novel,
        value: digits,
        label: '小说 #$digits',
        icon: Icons.menu_book_rounded,
      ),
      PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.keyword,
        value: trimmed,
        label: '关键词 "$trimmed"',
        icon: Icons.label_rounded,
      ),
    ];
  }

  final route = PtiloSearchSmartRoute.parse(trimmed);
  if (route == null) return const [];
  return [
    switch (route.kind) {
      PtiloSearchSmartRouteKind.artwork => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.artwork,
        value: route.id,
        label: '打开插画 #${route.id}',
        icon: Icons.palette_rounded,
      ),
      PtiloSearchSmartRouteKind.artist => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.artist,
        value: route.id,
        label: '打开画师 #${route.id}',
        icon: Icons.person_rounded,
      ),
      PtiloSearchSmartRouteKind.novel => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.novel,
        value: route.id,
        label: '打开小说 #${route.id}',
        icon: Icons.menu_book_rounded,
      ),
      PtiloSearchSmartRouteKind.novelSeries => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.keyword,
        value: 'series:${route.id}',
        label: '打开小说系列 #${route.id}',
        icon: Icons.collections_bookmark_rounded,
      ),
      PtiloSearchSmartRouteKind.pixivision => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.keyword,
        value: 'pixivision:${route.id}',
        label: '打开 Pixivision 特辑 #${route.id}',
        icon: Icons.article_rounded,
      ),
      PtiloSearchSmartRouteKind.tag => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.keyword,
        value: route.id,
        label: '搜索标签 #${route.id}',
        icon: Icons.label_rounded,
      ),
      PtiloSearchSmartRouteKind.externalUrl => PtiloSearchSmartSuggestion(
        kind: PtiloSmartSuggestionKind.keyword,
        value: route.id,
        label: '外部链接 ${route.id}',
        icon: Icons.open_in_new_rounded,
      ),
    },
  ];
}

List<String> chipsFromSearchQuery(String query) {
  final seen = <String>{};
  final chips = <String>[];
  for (final token in query.trim().split(RegExp(r'\s+'))) {
    if (token.isNotEmpty && seen.add(token)) {
      chips.add(token);
    }
  }
  return chips;
}

List<String> commitDraftIntoChips(List<String> chips, String draft) {
  final next = List<String>.of(chips);
  for (final token in draft.trim().split(RegExp(r'\s+'))) {
    if (token.isNotEmpty && !next.contains(token)) {
      next.add(token);
    }
  }
  return next;
}
