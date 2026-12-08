import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// GAP-SET-001: 按 `navigation.dockTabOrder` 与 `navigation.dockHiddenTabs` 解析 Dock 顺序与可见项。
/// 去重、缺的 tab 补末尾、解析失败回退 `PtiloTab.values`；隐藏项解析失败视为空集合。
List<PtiloTab> resolvePtiloDockTabs(PtiloSettingsStore store) {
  final hiddenRaw = store.stringValue('navigation.dockHiddenTabs', '[]');
  final hidden = <String>{};
  try {
    final decoded = jsonDecode(hiddenRaw);
    if (decoded is List) {
      for (final item in decoded) {
        hidden.add(item.toString().trim().toLowerCase());
      }
    }
  } catch (_) {}

  final orderRaw = store.stringValue('navigation.dockTabOrder', '');
  final ordered = <PtiloTab>[];
  final seen = <PtiloTab>{};
  if (orderRaw.trim().isNotEmpty) {
    try {
      final decoded = jsonDecode(orderRaw);
      if (decoded is List) {
        for (final item in decoded) {
          final norm = item.toString().trim().toLowerCase();
          for (final tab in PtiloTab.values) {
            if (tab.name.toLowerCase() == norm && seen.add(tab)) {
              ordered.add(tab);
              break;
            }
          }
        }
      }
    } catch (_) {
      ordered.clear();
      seen.clear();
    }
  }
  for (final tab in PtiloTab.values) {
    if (seen.add(tab)) ordered.add(tab);
  }
  return ordered
      .where((tab) => !hidden.contains(tab.name.toLowerCase()))
      .toList(growable: false);
}

/// GAP-DISC-004: 发现货架排序（移动、置顶并经 `settings.set` 持久化）。
final class PtiloDiscoverShelfOrderController extends ChangeNotifier {
  PtiloDiscoverShelfOrderController({
    required this.settingsStore,
    List<String> defaultOrder = const [
      'hot_tags',
      'trending_now',
      'monthly_picks',
      'latest',
      'pixivision',
    ],
  }) : _defaultOrder = List.unmodifiable(defaultOrder) {
    _order = _load();
  }

  static const String settingKey = 'discover.shelfOrder';
  final PtiloSettingsStore settingsStore;
  final List<String> _defaultOrder;
  late List<String> _order;

  List<String> get order => List.unmodifiable(_order);

  List<String> _load() {
    final raw = settingsStore.stringValue(settingKey, '');
    if (raw.trim().isEmpty) return List.of(_defaultOrder);
    try {
      final decoded = jsonDecode(raw);
      if (decoded is List) {
        final seen = <String>{};
        final out = <String>[];
        for (final e in decoded) {
          final s = e.toString();
          if (_defaultOrder.contains(s) && seen.add(s)) out.add(s);
        }
        for (final d in _defaultOrder) {
          if (seen.add(d)) out.add(d);
        }
        return out;
      }
    } catch (_) {}
    return List.of(_defaultOrder);
  }

  Future<void> pinToTop(String shelfId) async {
    if (!_order.contains(shelfId)) return;
    _order = [shelfId, ..._order.where((e) => e != shelfId)];
    notifyListeners();
    await settingsStore.setValue(settingKey, jsonEncode(_order));
  }

  Future<void> move(int oldIndex, int newIndex) async {
    if (oldIndex < 0 ||
        oldIndex >= _order.length ||
        newIndex < 0 ||
        newIndex >= _order.length) {
      return;
    }
    final next = List.of(_order);
    final item = next.removeAt(oldIndex);
    next.insert(newIndex, item);
    _order = next;
    notifyListeners();
    await settingsStore.setValue(settingKey, jsonEncode(_order));
  }
}

/// GAP-DISC-005: 断点续刷协调器（将滚动锚点持久化到 Rust `feed_progress.*`）。
final class PtiloFeedResumeCoordinator {
  PtiloFeedResumeCoordinator({required this.client, this.accountId = 0});

  final PtiloCoreClient client;
  int accountId;

  Future<void> saveCheckpoint({
    required String streamKey,
    required String anchorWorkId,
    int scrollOffset = 0,
  }) async {
    await client.transport.invoke('feed_progress.save', {
      'accountId': accountId,
      'streamKey': streamKey,
      'payloadJson': jsonEncode({
        'streamKey': streamKey,
        'anchorWorkId': anchorWorkId,
        'scrollOffset': scrollOffset,
      }),
    });
  }

  Future<Map<String, Object?>?> loadCheckpoint(String streamKey) async {
    final resp = await client.transport.invoke('feed_progress.get', {
      'accountId': accountId,
      'streamKey': streamKey,
    });
    final res = resp.result;
    final data = res is Map && res['data'] is Map ? res['data'] as Map : res;
    final raw = data is Map ? data['payloadJson'] as String? : null;
    if (raw == null || raw.trim().isEmpty) return null;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is Map) return decoded.cast<String, Object?>();
    } catch (_) {}
    return null;
  }
}

/// GAP-SRCH-001 & GAP-SRCH-002: 多搜索气泡独立会话池 + 休眠仅释放自身、唤醒仅重载自身。
final class PtiloSearchBubbleSession {
  PtiloSearchBubbleSession({
    required this.sessionId,
    this.query = '',
    this.cursor = '',
    List<String>? resultIds,
    this.hibernated = false,
  }) : resultIds = resultIds ?? <String>[];

  final String sessionId;
  String query;
  String cursor;
  List<String> resultIds;
  bool hibernated;
}

final class PtiloSearchSessionPool extends ChangeNotifier {
  PtiloSearchSessionPool({this.client});

  final PtiloCoreClient? client;
  final Map<String, PtiloSearchBubbleSession> _sessions = {};

  PtiloSearchBubbleSession ensureSession(String sessionId, {String query = ''}) {
    return _sessions.putIfAbsent(
      sessionId,
      () => PtiloSearchBubbleSession(sessionId: sessionId, query: query),
    );
  }

  PtiloSearchBubbleSession? getSession(String sessionId) => _sessions[sessionId];

  Future<void> updateResults(
    String sessionId, {
    required String query,
    required List<String> resultIds,
    String cursor = '',
  }) async {
    final s = ensureSession(sessionId, query: query);
    s.query = query;
    s.cursor = cursor;
    s.resultIds = List.of(resultIds);
    s.hibernated = false;
    notifyListeners();
    await client?.upsertSearchSession(
      sessionId: sessionId,
      query: query,
      cursor: cursor,
      results: resultIds,
      hibernated: false,
    );
  }

  /// GAP-SRCH-002: 仅休眠指定集合中的会话（清空其结果列表，不触碰其他活跃会话）。
  Future<void> hibernateSessions(Iterable<String> sessionIds) async {
    for (final sid in sessionIds) {
      final s = _sessions[sid];
      if (s == null) continue;
      s.resultIds = <String>[];
      s.hibernated = true;
      await client?.hibernateSearchSession(sid);
    }
    notifyListeners();
  }

  /// GAP-SRCH-002: 唤醒时仅重载目标会话自身，返回被唤醒的会话 ID。
  Future<PtiloSearchBubbleSession?> wakeSessionOnly(
    String sessionId,
    Future<List<String>> Function(String query) reloader,
  ) async {
    final s = _sessions[sessionId];
    if (s == null) return null;
    if (s.hibernated) {
      final reloaded = await reloader(s.query);
      s.resultIds = List.of(reloaded);
      s.hibernated = false;
      notifyListeners();
    }
    return s;
  }
}

/// GAP-SRCH-008: 按 provider 分存的搜索历史与置顶词（上限/去重/持久化）。
final class PtiloProviderSearchHistory extends ChangeNotifier {
  PtiloProviderSearchHistory({required this.client, this.maxPerProvider = 20});

  final PtiloCoreClient client;
  final int maxPerProvider;
  final Map<String, List<String>> _history = {};
  final Map<String, List<String>> _pinned = {};

  List<String> historyFor(String providerId) =>
      List.unmodifiable(_history[providerId] ?? const []);
  List<String> pinnedFor(String providerId) =>
      List.unmodifiable(_pinned[providerId] ?? const []);

  Future<void> record(String providerId, String term) async {
    final clean = term.trim();
    if (clean.isEmpty) return;
    final list = List<String>.from(_history[providerId] ?? const []);
    list.removeWhere((e) => e.toLowerCase() == clean.toLowerCase());
    list.insert(0, clean);
    if (list.length > maxPerProvider) list.removeRange(maxPerProvider, list.length);
    _history[providerId] = list;
    notifyListeners();
    await client.transport.invoke('search.history.record', {
      'providerId': providerId,
      'term': clean,
      'maxPerProvider': maxPerProvider,
    });
  }

  Future<void> togglePin(String providerId, String term) async {
    final clean = term.trim();
    if (clean.isEmpty) return;
    final list = List<String>.from(_pinned[providerId] ?? const []);
    if (list.contains(clean)) {
      list.remove(clean);
    } else {
      list.insert(0, clean);
    }
    _pinned[providerId] = list;
    notifyListeners();
    await client.transport.invoke('search.history.pin_toggle', {
      'providerId': providerId,
      'term': clean,
    });
  }
}

/// GAP-DET-002: 按工作区键存储详情侧栏宽度（280..820dp）。
final class PtiloWorkspaceSidebarWidthStore {
  PtiloWorkspaceSidebarWidthStore(this.settingsStore);

  final PtiloSettingsStore settingsStore;

  double widthFor(String workspaceKey, {double fallback = 420.0}) {
    final val = settingsStore.intValue(
      'cards.sidebarWidth.$workspaceKey',
      fallback.round(),
    );
    return val.clamp(280, 820).toDouble();
  }

  Future<void> saveWidth(String workspaceKey, double width) async {
    final clamped = width.round().clamp(280, 820);
    await settingsStore.setValue('cards.sidebarWidth.$workspaceKey', clamped);
  }
}

/// GAP-DET-004: 详情主媒体聚光策略（读写设置真源，区分桌面与手机隔离）。
final class PtiloSpotlightPolicy {
  PtiloSpotlightPolicy(this.settingsStore);

  final PtiloSettingsStore settingsStore;

  bool isSpotlightEnabled({required String contextKey, required bool isPhone}) {
    final platformKey = isPhone
        ? 'cards.mobileSpotlight.$contextKey'
        : 'cards.desktopSpotlight.$contextKey';
    if (settingsStore.hasKey(platformKey)) {
      return settingsStore.boolValue(platformKey, false);
    }
    return settingsStore.boolValue('cards.defaultSpotlight', false);
  }

  Future<void> setSpotlightEnabled({
    required String contextKey,
    required bool isPhone,
    required bool enabled,
  }) async {
    final platformKey = isPhone
        ? 'cards.mobileSpotlight.$contextKey'
        : 'cards.desktopSpotlight.$contextKey';
    await settingsStore.setValue(platformKey, enabled);
  }

  bool get defaultExpanded =>
      settingsStore.boolValue('cards.defaultExpanded', false);
}

/// GAP-DET-016: 动图播放控制条状态机（按 Rust `illustration.ugoira_frames` 时间表驱动帧步进）。
final class PtiloUgoiraPlaybackController extends ChangeNotifier {
  PtiloUgoiraPlaybackController({required this.frameDelaysMs});

  final List<int> frameDelaysMs;
  int _currentFrame = 0;
  bool _playing = false;
  Timer? _timer;

  int get currentFrame => _currentFrame;
  bool get playing => _playing;
  int get frameCount => frameDelaysMs.length;

  void play() {
    if (_playing || frameDelaysMs.isEmpty) return;
    _playing = true;
    notifyListeners();
    _scheduleNext();
  }

  void pause() {
    _timer?.cancel();
    _timer = null;
    if (!_playing) return;
    _playing = false;
    notifyListeners();
  }

  void stepFrame() {
    if (frameDelaysMs.isEmpty) return;
    _currentFrame = (_currentFrame + 1) % frameDelaysMs.length;
    notifyListeners();
  }

  void _scheduleNext() {
    if (!_playing || frameDelaysMs.isEmpty) return;
    final delay = frameDelaysMs[_currentFrame].clamp(10, 5000);
    _timer = Timer(Duration(milliseconds: delay), () {
      if (!_playing) return;
      stepFrame();
      _scheduleNext();
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }
}

/// GAP-ME-003: 我的页小组件编辑会话（拖动/隐藏/档位缩放仅在确认时调用一次 `updateMePlacements`，取消不写入）。
final class PtiloMeWidgetEditSession extends ChangeNotifier {
  PtiloMeWidgetEditSession(List<PtiloMeWidgetPlacement> initial)
    : _draft = List.of(initial);

  static const List<WidgetSpan> snapSpans = [
    WidgetSpan.compact1x1,
    WidgetSpan.wide2x1,
    WidgetSpan.medium2x2,
    WidgetSpan.full4x1,
  ];

  final List<PtiloMeWidgetPlacement> _draft;

  List<PtiloMeWidgetPlacement> get draft => List.unmodifiable(_draft);

  void reorder(int oldIndex, int newIndex) {
    if (oldIndex < 0 ||
        oldIndex >= _draft.length ||
        newIndex < 0 ||
        newIndex >= _draft.length) {
      return;
    }
    final item = _draft.removeAt(oldIndex);
    _draft.insert(newIndex, item);
    notifyListeners();
  }

  void setVisible(String widgetId, bool visible) {
    final idx = _draft.indexWhere((e) => e.id == widgetId);
    if (idx < 0) return;
    _draft[idx] = _draft[idx].copyWith(visible: visible);
    notifyListeners();
  }

  void snapResize(String widgetId, int targetCols, int targetRows) {
    final idx = _draft.indexWhere((e) => e.id == widgetId);
    if (idx < 0) return;
    var best = snapSpans.first;
    var bestDist = 1 << 20;
    for (final s in snapSpans) {
      final dist = (s.cols - targetCols).abs() + (s.rows - targetRows).abs();
      if (dist < bestDist) {
        bestDist = dist;
        best = s;
      }
    }
    _draft[idx] = _draft[idx].copyWith(span: best);
    notifyListeners();
  }

  Future<void> commit(PtiloSettingsStore store) =>
      store.updateMePlacements(_draft);
}

/// GAP-ME-007: 资料库书签/小说/关注镜像筛选器（直连 Rust `mirror.query` 与 `mirror.facets`）。
final class PtiloMirrorFilterController {
  PtiloMirrorFilterController(this.client);

  final PtiloCoreClient client;

  Future<Map<String, Object?>> queryShelf({
    required String shelfKey,
    List<String> tagNames = const [],
    String ai = 'ALL',
    int minBookmarks = 0,
  }) async {
    final resp = await client.transport.invoke('mirror.query', {
      'shelfKey': shelfKey,
      'tagNames': tagNames,
      'ai': ai,
      'minBookmarks': minBookmarks,
    });
    final res = resp.result;
    if (res is Map && res['data'] is Map) {
      return (res['data'] as Map).cast<String, Object?>();
    }
    return const <String, Object?>{};
  }
}

/// GAP-NAV-004: Flutter 侧单笔手势宿主（采集笔画并经 Rust `gesture.recognize` 匹配命令）。
class PtiloGestureHost extends StatefulWidget {
  const PtiloGestureHost({
    super.key,
    required this.client,
    required this.child,
    this.activeScopes = const ['global'],
    this.onCommandRecognized,
  });

  final PtiloCoreClient client;
  final Widget child;
  final List<String> activeScopes;
  final ValueChanged<Map<String, Object?>>? onCommandRecognized;

  @override
  State<PtiloGestureHost> createState() => _PtiloGestureHostState();
}

class _PtiloGestureHostState extends State<PtiloGestureHost> {
  final List<Map<String, double>> _points = [];

  @override
  Widget build(BuildContext context) {
    return Listener(
      onPointerDown: (e) {
        _points
          ..clear()
          ..add({'x': e.localPosition.dx, 'y': e.localPosition.dy});
      },
      onPointerMove: (e) {
        _points.add({'x': e.localPosition.dx, 'y': e.localPosition.dy});
      },
      onPointerUp: (_) async {
        if (_points.length < 4) return;
        final res = await widget.client.recognizeGestureWithScopes(
          List.of(_points),
          activeScopes: widget.activeScopes,
        );
        if (mounted && res.isNotEmpty) {
          widget.onCommandRecognized?.call(res);
        }
      },
      child: widget.child,
    );
  }
}

/// GAP-DISC-002 & GAP-TAG-009: 按视图上下文生成完整作品操作菜单项（含屏蔽画师/屏蔽作品）。
List<String> buildContextualArtworkMenuActions({
  required String viewContext,
  required bool isBookmarked,
  required bool isKept,
  required bool isInWatchLater,
}) {
  return [
    isBookmarked ? 'unbookmark' : 'bookmark',
    isKept ? 'unkeep' : 'keep',
    isInWatchLater ? 'remove_watch_later' : 'add_watch_later',
    'download',
    'copy_link',
    if (viewContext != 'artist_works') 'mute_artist',
    'mute_work',
  ];
}
