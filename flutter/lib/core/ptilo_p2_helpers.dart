import 'dart:async';

import 'package:ptilo_bridge/ptilo_bridge.dart';

/// P2 UI & Domain helpers for `module_ptilo`.
/// Covers:
/// - GAP-DISC-006 (trailing recommended artists chip in following bar)
/// - GAP-ME-001 (header subscription button action model)
/// - GAP-DET-007 (spatial gesture hit-test, compact symmetric snap, pull-lock flip, bottom-swipe viewer, hover preview)
/// - GAP-DET-008 (inspector settings: hide single tab, pin sidebar, sidebar width, narrow thumbnail column solver)
/// - GAP-DET-011 (detail highlight store)
/// - GAP-READ-002 (wheel inertia adapter to Rust `reader.wheel.step`)
/// - GAP-DISC-007 (discover shelf catalog aligned to HERO_ENTRY/CATEGORIES/SHAFT_RANKS/PLAZA)
/// - GAP-DISC-009 (account-switch shelf generation guard & clear)
/// - GAP-DISC-010 & GAP-ME-009 (zh_CN / en_US i18n keys for discover/following/me)
/// - GAP-ME-012 (unified bookmark toggle with rollback on failure)
/// - GAP-SRCH-003 (bubble search snapshot `copyFrom` without sharing cursor/sort)
/// - GAP-SRCH-010 (`shouldPromoteSearchBarToOwnRow` hysteresis breakpoint)
/// - GAP-SRCH-011 (autocomplete match highlight pure function)
/// - GAP-SRCH-015 (14-dimension filter summary chips & per-dimension reset)
/// - GAP-TAG-007 (library tag filter & card count helper)
/// - GAP-TAG-011 (search bar tag chip paste & draft state machine)

/// GAP-DISC-006: Trailing chip entry for the following/dynamic artist strip.
class PtiloRecommendedArtistTrailingChip {
  const PtiloRecommendedArtistTrailingChip({
    required this.keyId,
    required this.labelKey,
    required this.onTap,
  });

  final String keyId;
  final String labelKey;
  final void Function() onTap;

  static PtiloRecommendedArtistTrailingChip build({
    required void Function() onOpenRecommendedArtists,
  }) => PtiloRecommendedArtistTrailingChip(
    keyId: 'following_bar_recommended_artists_chip',
    labelKey: 'ptilo.discover.recommended_artists',
    onTap: onOpenRecommendedArtists,
  );
}

/// GAP-ME-001: Header subscription button descriptor matching CMP `me_header_subscription_btn`.
class PtiloMeHeaderSubscriptionAction {
  const PtiloMeHeaderSubscriptionAction({
    required this.keyId,
    required this.unreadCount,
    required this.onOpen,
  });

  final String keyId;
  final int unreadCount;
  final void Function() onOpen;

  static PtiloMeHeaderSubscriptionAction build({
    int unreadCount = 0,
    required void Function() onOpen,
  }) => PtiloMeHeaderSubscriptionAction(
    keyId: 'me_header_subscription_btn',
    unreadCount: unreadCount < 0 ? 0 : unreadCount,
    onOpen: onOpen,
  );
}

/// GAP-DET-007: Spatial gesture math for detail media viewer.
class PtiloDetailSpatialGestures {
  const PtiloDetailSpatialGestures._();

  /// Residual hit-test: returns true when pointer lies outside media bounds but within residual margin.
  static bool hitsResidualZone({
    required double x,
    required double y,
    required double mediaLeft,
    required double mediaTop,
    required double mediaRight,
    required double mediaBottom,
    double marginPx = 28.0,
  }) {
    final insideMedia =
        x >= mediaLeft && x <= mediaRight && y >= mediaTop && y <= mediaBottom;
    if (insideMedia) return false;
    return x >= mediaLeft - marginPx &&
        x <= mediaRight + marginPx &&
        y >= mediaTop - marginPx &&
        y <= mediaBottom + marginPx;
  }

  /// Compact screen symmetric snap: snaps horizontal offset to -1 (prev), 0 (center), or +1 (next).
  static int resolveCompactSymmetricSnap({
    required double offsetPx,
    required double viewportWidthPx,
    double thresholdFraction = 0.25,
  }) {
    final threshold = viewportWidthPx * thresholdFraction;
    if (offsetPx >= threshold) return 1;
    if (offsetPx <= -threshold) return -1;
    return 0;
  }

  /// Pull-down lock flip: returns true when downward pull crosses lock threshold.
  static bool shouldTogglePullLock({
    required double pullDistancePx,
    double lockThresholdPx = 96.0,
  }) => pullDistancePx >= lockThresholdPx;

  /// Bottom-bar left swipe opens fullscreen viewer.
  static bool shouldOpenViewerOnBottomBarSwipe({
    required double dx,
    required double velocityX,
  }) => dx <= -48.0 || velocityX <= -600.0;

  /// Hover preview activates only after dwell threshold on desktop pointer.
  static bool shouldShowHoverPreview({
    required bool isHovering,
    required int dwellMs,
    int minDwellMs = 260,
  }) => isHovering && dwellMs >= minDwellMs;
}

/// GAP-DET-008: Inspector settings & narrow-width thumbnail column solver.
class PtiloInspectorLayoutConfig {
  const PtiloInspectorLayoutConfig({
    this.hideSingleTab = true,
    this.pinSidebar = false,
    this.sidebarWidthDp = 360.0,
    this.thumbnailSizeDp = 56.0,
  });

  final bool hideSingleTab;
  final bool pinSidebar;
  final double sidebarWidthDp;
  final double thumbnailSizeDp;

  double get clampedSidebarWidthDp => sidebarWidthDp.clamp(280.0, 820.0);

  bool shouldShowTabBar(int tabCount) => !(hideSingleTab && tabCount <= 1);

  /// Solves thumbnail grid column count without horizontal overflow on narrow sidebars.
  int computeThumbnailColumns({
    required double availableWidthDp,
    double spacingDp = 6.0,
  }) {
    final safeWidth = availableWidthDp <= 0 ? 1.0 : availableWidthDp;
    final tile = thumbnailSizeDp.clamp(24.0, 96.0);
    final cols = ((safeWidth + spacingDp) / (tile + spacingDp)).floor();
    return cols < 1 ? 1 : cols;
  }
}

/// GAP-DET-011: Detail entry highlight tracker (ignores invalid IDs).
class PtiloDetailHighlightStore {
  String? _highlightedId;

  String? get highlightedId => _highlightedId;

  void markDetailEntered(String? rawId) {
    final trimmed = rawId?.trim() ?? '';
    if (trimmed.isEmpty || trimmed == '0') return;
    _highlightedId = trimmed;
  }

  void clear() {
    _highlightedId = null;
  }
}

/// GAP-READ-002: Wheel inertia adapter wired to Rust `reader.wheel.step`.
class PtiloReaderWheelInertiaAdapter {
  PtiloReaderWheelInertiaAdapter(this._client);

  final PtiloCoreClient _client;
  Map<String, Object?>? _state;

  Future<int> step({required double delta, required int nowMs}) async {
    final resp = await _client.transport.invoke('reader.wheel.step', {
      if (_state != null) 'state': _state,
      'delta': delta,
      'nowMs': nowMs,
    });
    final raw = resp.result;
    final data = raw is Map && raw['data'] is Map
        ? (raw['data'] as Map).cast<String, Object?>()
        : (raw is Map ? raw.cast<String, Object?>() : const <String, Object?>{});
    final next = data['nextState'];
    if (next is Map) {
      _state = next.cast<String, Object?>();
    }
    return (data['step'] as num?)?.toInt() ?? 0;
  }

  void reset() => _state = null;
}

/// GAP-DISC-007: Canonical discover shelf module keys matching CMP.
enum PtiloDiscoverShelfModule {
  heroEntry('HERO_ENTRY'),
  categories('CATEGORIES'),
  shaftRanks('SHAFT_RANKS'),
  plaza('PLAZA');

  const PtiloDiscoverShelfModule(this.wireKey);
  final String wireKey;

  static const List<String> canonicalOrder = [
    'HERO_ENTRY',
    'CATEGORIES',
    'SHAFT_RANKS',
    'PLAZA',
  ];
}

/// GAP-DISC-009: Account-switch generation guard for discover shelves.
class PtiloDiscoverShelfGenerationGuard {
  int _generation = 0;
  int _accountId = 0;
  final Map<String, List<Object?>> _shelves = {};

  int get generation => _generation;
  int get accountId => _accountId;
  Map<String, List<Object?>> get shelves => Map.unmodifiable(_shelves);

  int onAccountSwitched(int newAccountId) {
    if (newAccountId == _accountId) return _generation;
    _accountId = newAccountId;
    _generation += 1;
    _shelves.clear();
    return _generation;
  }

  bool commitShelf({
    required int requestGeneration,
    required String shelfKey,
    required List<Object?> items,
  }) {
    if (requestGeneration != _generation) return false;
    _shelves[shelfKey] = List<Object?>.unmodifiable(items);
    return true;
  }
}

/// GAP-DISC-010 & GAP-ME-009: Localized copy dictionary (`zh_CN` / `en_US`) for Discover/Following/Me.
class PtiloP2L10n {
  const PtiloP2L10n._();

  static const Map<String, Map<String, String>> _strings = {
    'ptilo.discover.recommended_artists': {
      'zh_CN': '推荐画师',
      'en_US': 'Recommended Artists',
    },
    'ptilo.discover.hero_entry': {
      'zh_CN': '精选入口',
      'en_US': 'Featured',
    },
    'ptilo.discover.categories': {
      'zh_CN': '分类货架',
      'en_US': 'Categories',
    },
    'ptilo.discover.shaft_ranks': {
      'zh_CN': '榜单精选',
      'en_US': 'Rankings',
    },
    'ptilo.discover.plaza': {
      'zh_CN': '发现广场',
      'en_US': 'Plaza',
    },
    'ptilo.following.empty': {
      'zh_CN': '暂无关注动态',
      'en_US': 'No following updates yet',
    },
    'ptilo.me.subscriptions': {
      'zh_CN': '订阅',
      'en_US': 'Subscriptions',
    },
    'ptilo.me.local_pools': {
      'zh_CN': '本地合集池',
      'en_US': 'Local Pools',
    },
    'ptilo.me.bookmarks': {
      'zh_CN': '个人收藏',
      'en_US': 'Bookmarks',
    },
  };

  static String translate(String key, {String locale = 'zh_CN'}) {
    final entry = _strings[key];
    if (entry == null) return key;
    return entry[locale] ?? entry['en_US'] ?? key;
  }
}

/// GAP-ME-012: Unified bookmark toggle helper that seeds from one reader and rolls back on failure.
class PtiloBookmarkToggleCoordinator {
  final Map<String, bool> _cache = {};

  bool readState(String workKey, {bool fallback = false}) =>
      _cache[workKey] ?? fallback;

  void seedState(String workKey, bool bookmarked) {
    _cache[workKey] = bookmarked;
  }

  Future<bool> toggle({
    required String workKey,
    required Future<bool> Function(bool nextState) remoteCommit,
    bool fallback = false,
  }) async {
    final previous = readState(workKey, fallback: fallback);
    final optimistic = !previous;
    _cache[workKey] = optimistic;
    try {
      final ok = await remoteCommit(optimistic);
      if (!ok) {
        _cache[workKey] = previous;
        return previous;
      }
      return optimistic;
    } catch (_) {
      _cache[workKey] = previous;
      return previous;
    }
  }
}

/// GAP-SRCH-003: Search bubble state that copies results without sharing cursor or sort state.
class PtiloSearchBubbleSnapshot {
  PtiloSearchBubbleSnapshot({
    required this.query,
    required this.results,
    this.cursor = '',
    this.sort = 'date_desc',
  });

  final String query;
  final List<Map<String, Object?>> results;
  String cursor;
  String sort;

  factory PtiloSearchBubbleSnapshot.copyFrom(PtiloSearchBubbleSnapshot source) {
    return PtiloSearchBubbleSnapshot(
      query: source.query,
      results: List<Map<String, Object?>>.from(source.results),
      cursor: '',
      sort: source.sort,
    );
  }
}

/// GAP-SRCH-010: Hysteresis breakpoint deciding whether search bar promotes to its own row.
bool shouldPromoteSearchBarToOwnRow({
  required double availableWidthDp,
  required bool currentlyPromoted,
  double enterOwnRowWidthDp = 640.0,
  double exitOwnRowWidthDp = 700.0,
}) {
  if (currentlyPromoted) {
    return availableWidthDp < exitOwnRowWidthDp;
  }
  return availableWidthDp <= enterOwnRowWidthDp;
}

/// GAP-SRCH-011: Autocomplete match highlight span pure function.
class PtiloHighlightSpan {
  const PtiloHighlightSpan(this.text, this.matched);
  final String text;
  final bool matched;
}

List<PtiloHighlightSpan> computeAutocompleteHighlightSpans({
  required String candidate,
  required String query,
}) {
  final q = query.trim();
  if (q.isEmpty || candidate.isEmpty) {
    return [if (candidate.isNotEmpty) PtiloHighlightSpan(candidate, false)];
  }
  final lowerCand = candidate.toLowerCase();
  final lowerQ = q.toLowerCase();
  final spans = <PtiloHighlightSpan>[];
  var start = 0;
  while (start < candidate.length) {
    final idx = lowerCand.indexOf(lowerQ, start);
    if (idx < 0) {
      spans.add(PtiloHighlightSpan(candidate.substring(start), false));
      break;
    }
    if (idx > start) {
      spans.add(PtiloHighlightSpan(candidate.substring(start, idx), false));
    }
    spans.add(PtiloHighlightSpan(candidate.substring(idx, idx + q.length), true));
    start = idx + q.length;
  }
  return spans;
}

/// GAP-SRCH-015: 14-dimension search filter summary chips & per-dimension reset.
enum PtiloSearchFilterDimension {
  source,
  contentType,
  searchTarget,
  sort,
  aiMode,
  rating,
  minBookmarks,
  dateRange,
  ratioPattern,
  minWidth,
  minHeight,
  language,
  excludeTags,
  mediaKind,
}

class PtiloSearchFilterState {
  PtiloSearchFilterState([Map<PtiloSearchFilterDimension, String>? initial])
    : _values = Map<PtiloSearchFilterDimension, String>.from(initial ?? const {});

  final Map<PtiloSearchFilterDimension, String> _values;

  String? valueOf(PtiloSearchFilterDimension dim) => _values[dim];

  void set(PtiloSearchFilterDimension dim, String? value) {
    final trimmed = value?.trim() ?? '';
    if (trimmed.isEmpty) {
      _values.remove(dim);
    } else {
      _values[dim] = trimmed;
    }
  }

  void resetDimension(PtiloSearchFilterDimension dim) => _values.remove(dim);

  void resetAll() => _values.clear();

  List<MapEntry<PtiloSearchFilterDimension, String>> get activeChips =>
      PtiloSearchFilterDimension.values
          .where(_values.containsKey)
          .map((d) => MapEntry(d, _values[d]!))
          .toList(growable: false);
}

/// GAP-TAG-007: Library tag filter & tag frequency card model.
class PtiloLibraryTagCard {
  const PtiloLibraryTagCard({required this.tag, required this.count});
  final String tag;
  final int count;
}

class PtiloLibraryTagFilter {
  const PtiloLibraryTagFilter._();

  static List<PtiloLibraryTagCard> buildTagCards(
    List<Map<String, Object?>> works,
  ) {
    final counts = <String, int>{};
    for (final w in works) {
      final tags = w['tags'];
      if (tags is List) {
        for (final t in tags) {
          final s = t.toString().trim();
          if (s.isNotEmpty) {
            counts[s] = (counts[s] ?? 0) + 1;
          }
        }
      }
    }
    final list = counts.entries
        .map((e) => PtiloLibraryTagCard(tag: e.key, count: e.value))
        .toList();
    list.sort((a, b) => b.count != a.count ? b.count.compareTo(a.count) : a.tag.compareTo(b.tag));
    return list;
  }

  static List<Map<String, Object?>> filterByTags(
    List<Map<String, Object?>> works,
    Set<String> requiredTags,
  ) {
    if (requiredTags.isEmpty) return works;
    final lowerReq = requiredTags.map((e) => e.toLowerCase()).toSet();
    return works.where((w) {
      final tags = w['tags'];
      if (tags is! List) return false;
      final workTags = tags.map((e) => e.toString().toLowerCase()).toSet();
      return lowerReq.every(workTags.contains);
    }).toList(growable: false);
  }
}

/// GAP-TAG-011: Search bar tag chip draft & paste state machine.
class PtiloSearchTagChipController {
  final List<String> _chips = [];
  String _draft = '';

  List<String> get chips => List<String>.unmodifiable(_chips);
  String get draft => _draft;

  void updateDraft(String next) => _draft = next;

  bool commitDraft() {
    final t = _draft.trim().replaceFirst(RegExp(r'^#+'), '');
    _draft = '';
    if (t.isEmpty) return false;
    final lower = t.toLowerCase();
    if (_chips.any((e) => e.toLowerCase() == lower)) return false;
    _chips.add(t);
    return true;
  }

  /// Handles multi-tag paste (delegates tokenization to Rust when available, with local fallback).
  Future<List<String>> handlePaste(
    String pastedText, {
    PtiloCoreClient? client,
  }) async {
    if (client != null) {
      final res = await client.tokenizeTagPaste(
        text: pastedText,
        existing: _chips,
      );
      final raw = res['tags'];
      if (raw is List) {
        _chips
          ..clear()
          ..addAll(raw.map((e) => e.toString()));
        _draft = '';
        return chips;
      }
    }
    final seen = _chips.map((e) => e.toLowerCase()).toSet();
    for (final raw in pastedText.split(RegExp(r'[\s,，;]+'))) {
      final t = raw.trim().replaceFirst(RegExp(r'^#+'), '');
      if (t.isNotEmpty && seen.add(t.toLowerCase())) {
        _chips.add(t);
      }
    }
    _draft = '';
    return chips;
  }

  void removeAt(int index) {
    if (index >= 0 && index < _chips.length) {
      _chips.removeAt(index);
    }
  }

  String toQueryString() {
    final parts = [..._chips, if (_draft.trim().isNotEmpty) _draft.trim()];
    return parts.join(' ');
  }
}
