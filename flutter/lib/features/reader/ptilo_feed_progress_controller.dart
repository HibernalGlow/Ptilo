import 'dart:async';
import 'dart:convert';
import 'dart:io' show Platform;

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart' show ScrollDirection;
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 对应原版 CMP `FeedProgressResumeMode`（与 `browsing.feedProgressResumeMode` 对齐）。
enum PtiloFeedProgressResumeMode {
  banner,
  auto,
  manual;

  static PtiloFeedProgressResumeMode fromSetting(String? raw) {
    return switch (raw?.trim().toUpperCase()) {
      'AUTO' => PtiloFeedProgressResumeMode.auto,
      'MANUAL' => PtiloFeedProgressResumeMode.manual,
      _ => PtiloFeedProgressResumeMode.banner,
    };
  }
}

/// 顶部工作区动态进度恢复按钮的 UI 阶段。
enum PtiloResumeProgressPhase {
  /// 无有效检查点或本会话已略过/关闭。
  hidden,

  /// 首次进入带检查点的页面：动效展开为胶囊按钮（点击即恢复，略过即自动收起）。
  promptExpanded,

  /// 已自动收起（或处于手动模式）：安静停驻为紧凑图标按钮，随时可点。
  promptCollapsed,

  /// 正在翻页定位锚点作品（最多翻页 5 页，支持中途取消）。
  locating,

  /// 恢复完成后的短暂撤销态（3.5 秒内可一键回到顶部）。
  undoable,
}

/// 跨端兼容的阅读/浏览进度检查点模型（与 CMP `FeedProgressCheckpoint` 及 Rust `ptilo_feed_progress` 1:1 对齐）。
class PtiloFeedProgressCheckpoint {
  const PtiloFeedProgressCheckpoint({
    required this.streamKey,
    this.anchorWorkId = '',
    this.neighborWorkIds = const [],
    this.approxIndex = 0,
    this.pageIndex = 0,
    this.scrollOffsetRatio = 0.0,
    this.scrollPixels = 0.0,
    this.title = '',
    required this.updatedAt,
    this.deviceId = '',
    this.deviceLabel = '',
  });

  final String streamKey;
  final String anchorWorkId;
  final List<String> neighborWorkIds;
  final int approxIndex;
  final int pageIndex;
  final double scrollOffsetRatio;
  final double scrollPixels;
  final String title;
  final int updatedAt;
  final String deviceId;
  final String deviceLabel;

  bool get isMeaningful =>
      scrollPixels >= 140.0 ||
      approxIndex >= 4 ||
      pageIndex > 0 ||
      anchorWorkId.isNotEmpty;

  Map<String, Object?> toJson() => {
    'streamKey': streamKey,
    'anchorWorkId': anchorWorkId,
    if (anchorWorkId.isNotEmpty) 'workId': anchorWorkId,
    'neighborWorkIds': neighborWorkIds,
    'approxIndex': approxIndex,
    if (pageIndex > 0) 'pageIndex': pageIndex,
    'scrollOffsetRatio': scrollOffsetRatio,
    'scrollPixels': scrollPixels,
    if (title.isNotEmpty) 'title': title,
    'updatedAt': updatedAt,
    'deviceId': deviceId,
    'deviceLabel': deviceLabel,
  };

  String toJsonString() => jsonEncode(toJson());

  static PtiloFeedProgressCheckpoint? fromDynamic(
    Object? raw, {
    required String fallbackStreamKey,
  }) {
    Map<Object?, Object?>? map;
    if (raw is String && raw.trim().isNotEmpty) {
      try {
        final decoded = jsonDecode(raw);
        if (decoded is Map) map = decoded;
      } catch (_) {
        return null;
      }
    } else if (raw is Map) {
      map = raw;
    }
    if (map == null) return null;

    final streamKey = (map['streamKey']?.toString().trim().isNotEmpty ?? false)
        ? map['streamKey'].toString().trim()
        : fallbackStreamKey;
    final anchor =
        (map['anchorWorkId'] ?? map['workId'] ?? '').toString().trim();
    final rawNeighbors = map['neighborWorkIds'];
    final neighbors = <String>[
      if (rawNeighbors is List)
        for (final n in rawNeighbors)
          if (n != null && n.toString().trim().isNotEmpty)
            n.toString().trim(),
    ];
    final approxIndex = (map['approxIndex'] as num?)?.toInt() ?? 0;
    final pageIndex = ((map['pageIndex'] as num?)?.toInt() ?? 0).clamp(
      0,
      100000,
    );
    final ratio = ((map['scrollOffsetRatio'] as num?)?.toDouble() ?? 0.0)
        .clamp(0.0, 1.0);
    final pixels =
        ((map['scrollPixels'] ?? map['scrollOffset']) as num?)
            ?.toDouble()
            .clamp(0.0, double.infinity) ??
        0.0;
    final title = (map['title'] ?? '').toString().trim();
    final updatedAt = (map['updatedAt'] as num?)?.toInt() ??
        DateTime.now().millisecondsSinceEpoch;
    final deviceId = (map['deviceId'] ?? '').toString().trim();
    final deviceLabel = (map['deviceLabel'] ?? '').toString().trim();

    final cp = PtiloFeedProgressCheckpoint(
      streamKey: streamKey,
      anchorWorkId: anchor,
      neighborWorkIds: neighbors,
      approxIndex: approxIndex,
      pageIndex: pageIndex,
      scrollOffsetRatio: ratio,
      scrollPixels: pixels,
      title: title,
      updatedAt: updatedAt,
      deviceId: deviceId,
      deviceLabel: deviceLabel,
    );
    return cp.isMeaningful ? cp : null;
  }
}

/// 统一复刻并扩展 CMP `PtiloFeedProgressController.kt`：
/// - 直连 Rust `feed_progress.get` / `feed_progress.save` / `feed_progress.delete`（自动兼容 `payloadJson` 字符串契约）；
/// - 1500ms 防抖记录滚动锚点（作品 ID + 前后各 3 个邻近 ID + 索引 + 滚动像素与比例），退出或切换流时立刻 flush；
/// - 首次进入带检查点的页面时展开顶部动态按钮；用户点击则恢复，不点（略过/继续滑动）则静默收起、绝不强跳；
/// - 支持最多 5 页自动翻页定位目标锚点（可随时取消），恢复后提供 3.5 秒「回顶部」撤销。
class PtiloFeedProgressController extends ChangeNotifier {
  PtiloFeedProgressController({
    this.workspaceController,
    required String streamKey,
    this.fallbackStreamKeys = const [],
    this.settingsStore,
    this.scrollController,
    this.itemsProvider,
    this.onRequestMore,
    this.onCustomResume,
    this.onCustomUndoToTop,
    this.onHighlightWorkId,
    this.minSavePixels = 160.0,
    this.minSaveIndex = 4,
    this.autoCollapseDuration = const Duration(seconds: 8),
  }) : _streamKey = streamKey {
    _attachScrollController(scrollController);
    loadCheckpoint();
  }

  static const int maxLocatePages = 5;
  static const Duration _saveDebounce = Duration(milliseconds: 1500);
  static const Duration _undoDuration = Duration(milliseconds: 3500);

  final PtiloWorkspaceController? workspaceController;
  List<String> fallbackStreamKeys;
  final PtiloSettingsStore? settingsStore;
  ScrollController? scrollController;
  List<PtiloArtworkItem> Function()? itemsProvider;
  Future<bool> Function()? onRequestMore;
  Future<bool> Function(PtiloFeedProgressCheckpoint checkpoint)? onCustomResume;
  Future<void> Function()? onCustomUndoToTop;
  ValueChanged<String>? onHighlightWorkId;
  final double minSavePixels;
  final int minSaveIndex;
  final Duration autoCollapseDuration;

  String _streamKey;
  String get streamKey => _streamKey;

  PtiloFeedProgressCheckpoint? _checkpoint;
  PtiloFeedProgressCheckpoint? get checkpoint => _checkpoint;
  bool get hasCheckpoint => _checkpoint != null;

  PtiloResumeProgressPhase _phase = PtiloResumeProgressPhase.hidden;
  PtiloResumeProgressPhase get phase => _phase;

  int _locatingPage = 0;
  int get locatingPage => _locatingPage;

  bool _disposed = false;
  bool _mutedForSession = false;
  bool _autoResumedThisStream = false;
  bool _isRestoringScroll = false;
  bool get isRestoringScroll => _isRestoringScroll;
  int _loadGeneration = 0;
  int _locateGeneration = 0;

  double _latestPixels = 0.0;
  double _latestMaxExtent = 0.0;
  int _currentHorizontalPage = 0;
  int get currentHorizontalPage => _currentHorizontalPage;
  double _preResumePixels = 0.0;
  PtiloFeedProgressCheckpoint? _pendingSave;

  Timer? _saveTimer;
  Timer? _collapseTimer;
  Timer? _undoTimer;

  bool get isEnabled =>
      settingsStore?.boolValue('browsing.rememberFeedProgress', true) ?? true;

  PtiloFeedProgressResumeMode get resumeMode =>
      PtiloFeedProgressResumeMode.fromSetting(
        settingsStore?.stringValue('browsing.feedProgressResumeMode', 'BANNER'),
      );

  bool get allowTopPrompt {
    final store = settingsStore;
    if (store == null) return true;
    if (!store.boolValue('navigation.inAppNotificationsEnabled', true)) {
      return false;
    }
    if (!store.boolValue('navigation.inAppNotifyResumeProgress', true)) {
      return false;
    }
    if (store.boolValue('navigation.inAppNotificationSessionMuted', false)) {
      return false;
    }
    return true;
  }

  Duration get effectiveAutoCollapseDuration {
    final sec =
        settingsStore?.intValue(
          'navigation.topNotificationDurationSeconds',
          0,
        ) ??
        0;
    if (sec > 0) return Duration(seconds: sec.clamp(3, 30));
    return autoCollapseDuration;
  }

  bool get isVisible => _phase != PtiloResumeProgressPhase.hidden;

  String get promptShortLabel {
    final cp = _checkpoint;
    if (cp == null) return '恢复进度';
    if (cp.pageIndex > 0) {
      return '继续 · 第 ${cp.pageIndex + 1} 页';
    }
    if (cp.approxIndex >= 2) {
      return '继续 · 第 ${cp.approxIndex + 1} 项';
    }
    if (cp.title.isNotEmpty) {
      final clean = cp.title.length > 8
          ? '${cp.title.substring(0, 8)}…'
          : cp.title;
      return '继续 · $clean';
    }
    return '继续上次进度';
  }

  String get promptTooltip {
    final cp = _checkpoint;
    if (cp == null) return '恢复上次浏览进度';
    final parts = <String>['恢复上次浏览进度'];
    if (cp.pageIndex > 0) {
      parts.add('第 ${cp.pageIndex + 1} 页');
    } else if (cp.approxIndex >= 2) {
      parts.add('约第 ${cp.approxIndex + 1} 项');
    }
    if (cp.title.isNotEmpty) parts.add(cp.title);
    return parts.join(' · ');
  }

  void _attachScrollController(ScrollController? sc) {
    if (sc != null) {
      sc.addListener(_onScrollControllerTick);
    }
  }

  void _detachScrollController(ScrollController? sc) {
    if (sc != null) {
      sc.removeListener(_onScrollControllerTick);
    }
  }

  /// 更新绑定的 ScrollController 或回调，不重新加载同 streamKey。
  void updateBindings({
    ScrollController? scrollController,
    List<PtiloArtworkItem> Function()? itemsProvider,
    Future<bool> Function()? onRequestMore,
    Future<bool> Function(PtiloFeedProgressCheckpoint checkpoint)?
    onCustomResume,
    Future<void> Function()? onCustomUndoToTop,
    ValueChanged<String>? onHighlightWorkId,
    List<String>? fallbackStreamKeys,
  }) {
    if (!identical(this.scrollController, scrollController)) {
      _detachScrollController(this.scrollController);
      this.scrollController = scrollController;
      _attachScrollController(scrollController);
    }
    this.itemsProvider = itemsProvider;
    this.onRequestMore = onRequestMore;
    this.onCustomResume = onCustomResume;
    this.onCustomUndoToTop = onCustomUndoToTop;
    this.onHighlightWorkId = onHighlightWorkId;
    if (fallbackStreamKeys != null) {
      this.fallbackStreamKeys = fallbackStreamKeys;
    }
  }

  /// 切换频道/关键词/榜单/预设时调用：先刷盘旧进度，再加载新 streamKey 检查点。
  Future<void> updateStreamKey(
    String nextStreamKey, {
    List<String> nextFallbackStreamKeys = const [],
  }) async {
    if (nextStreamKey == _streamKey &&
        listEquals(fallbackStreamKeys, nextFallbackStreamKeys)) {
      return;
    }
    flushPendingSave();
    _cancelTimers();
    _locateGeneration++;
    _streamKey = nextStreamKey;
    fallbackStreamKeys = nextFallbackStreamKeys;
    _checkpoint = null;
    _phase = PtiloResumeProgressPhase.hidden;
    _locatingPage = 0;
    _mutedForSession = false;
    _autoResumedThisStream = false;
    _latestPixels = 0.0;
    _latestMaxExtent = 0.0;
    _currentHorizontalPage = 0;
    _notifySafe();
    await loadCheckpoint();
  }

  /// 用外部快照（如快速回顾批次 `scrollOffset`）播种兜底检查点（仅在无 Rust 检查点时生效）。
  void seedFallbackCheckpoint(PtiloFeedProgressCheckpoint cp) {
    if (_disposed || !isEnabled || !cp.isMeaningful) return;
    if (_checkpoint != null) return;
    _checkpoint = cp;
    _applyLoadedCheckpointPhase(allowAutoResume: true);
  }

  /// 页面重新激活/切回可见时调用：若位于顶部附近且有断点，再次唤醒可自动收起的顶部提示。
  void activateView({bool forcePrompt = false}) {
    if (_disposed || !isEnabled || _checkpoint == null || _mutedForSession) {
      return;
    }
    if (_phase == PtiloResumeProgressPhase.locating ||
        _phase == PtiloResumeProgressPhase.undoable) {
      return;
    }
    if (!forcePrompt &&
        (_currentPixels() >= 120.0 || _currentHorizontalPage > 0)) {
      return;
    }
    _applyLoadedCheckpointPhase(allowAutoResume: false);
  }

  Future<PtiloFeedProgressCheckpoint?> _fetchCheckpointForKey(
    String key,
  ) async {
    final c = workspaceController;
    if (c == null || !c.isLiveBackend || key.trim().isEmpty) return null;
    final resp = await c.client.transport.invoke('feed_progress.get', {
      'accountId': c.activeAccountId,
      'streamKey': key,
    });
    final root = resp.result;
    final data = root is Map ? (root['data'] ?? root) : null;
    Object? rawPayload;
    if (data is Map) {
      rawPayload =
          data['payloadJson'] ?? data['payload'] ?? data['checkpoint'];
      if (rawPayload == null &&
          (data['anchorWorkId'] != null ||
              data['workId'] != null ||
              data['scrollPixels'] != null ||
              data['scrollOffset'] != null ||
              data['pageIndex'] != null)) {
        rawPayload = data;
      }
    }
    return PtiloFeedProgressCheckpoint.fromDynamic(
      rawPayload,
      fallbackStreamKey: _streamKey,
    );
  }

  /// 从 Rust `feed_progress.get` 读取当前 streamKey（及可选旧键回退）的检查点。
  Future<void> loadCheckpoint() async {
    if (_disposed || !isEnabled || _streamKey.trim().isEmpty) return;
    final c = workspaceController;
    if (c == null || !c.isLiveBackend) return;
    final gen = ++_loadGeneration;
    try {
      var parsed = await _fetchCheckpointForKey(_streamKey);
      if (_disposed || gen != _loadGeneration) return;
      if (parsed == null) {
        for (final fallbackKey in fallbackStreamKeys) {
          parsed = await _fetchCheckpointForKey(fallbackKey);
          if (_disposed || gen != _loadGeneration) return;
          if (parsed != null) break;
        }
      }
      if (parsed == null) {
        if (_checkpoint == null) {
          _phase = PtiloResumeProgressPhase.hidden;
          _notifySafe();
        }
        return;
      }

      _checkpoint = parsed;
      _applyLoadedCheckpointPhase(allowAutoResume: true);
    } catch (_) {
      // 后端不可用时静默降级，不影响正常浏览。
    }
  }

  void _applyLoadedCheckpointPhase({required bool allowAutoResume}) {
    if (_disposed || _checkpoint == null) return;
    if (_mutedForSession) {
      _phase = PtiloResumeProgressPhase.hidden;
      _notifySafe();
      return;
    }
    final mode = resumeMode;
    if (allowAutoResume &&
        mode == PtiloFeedProgressResumeMode.auto &&
        !_autoResumedThisStream) {
      _autoResumedThisStream = true;
      _phase = PtiloResumeProgressPhase.promptExpanded;
      _notifySafe();
      unawaited(resume(fromAuto: true));
    } else if (mode == PtiloFeedProgressResumeMode.manual || !allowTopPrompt) {
      _collapseTimer?.cancel();
      _phase = PtiloResumeProgressPhase.promptCollapsed;
      _notifySafe();
    } else {
      // 默认 BANNER 模式：首次/重新进入展开动态按钮，超时或主动下滑后自动收起。
      _phase = PtiloResumeProgressPhase.promptExpanded;
      _notifySafe();
      _scheduleAutoCollapse();
    }
  }

  void _scheduleAutoCollapse() {
    _collapseTimer?.cancel();
    _collapseTimer = Timer(effectiveAutoCollapseDuration, () {
      if (_disposed) return;
      if (_phase == PtiloResumeProgressPhase.promptExpanded) {
        _phase = PtiloResumeProgressPhase.promptCollapsed;
        _notifySafe();
      }
    });
  }

  /// 兼容 `NotificationListener<ScrollNotification>` 接入方式。
  bool handleScrollNotification(ScrollNotification notification) {
    if (_disposed ||
        notification.depth != 0 ||
        notification.metrics.axis != Axis.vertical) {
      return false;
    }
    final isUserDrag =
        (notification is ScrollStartNotification &&
            notification.dragDetails != null) ||
        (notification is UserScrollNotification &&
            notification.direction != ScrollDirection.idle);
    _recordMetrics(
      pixels: notification.metrics.pixels,
      maxExtent: notification.metrics.maxScrollExtent,
      isUserInteraction: isUserDrag,
    );
    return false;
  }

  void _onScrollControllerTick() {
    final sc = scrollController;
    if (_disposed || sc == null || !sc.hasClients) return;
    final pos = sc.position;
    if (!pos.hasContentDimensions) return;
    _recordMetrics(
      pixels: pos.pixels,
      maxExtent: pos.maxScrollExtent,
      isUserInteraction: pos.userScrollDirection != ScrollDirection.idle,
    );
  }

  void _recordMetrics({
    required double pixels,
    required double maxExtent,
    required bool isUserInteraction,
  }) {
    if (!pixels.isFinite || pixels < 0) return;
    _latestPixels = pixels;
    _latestMaxExtent = maxExtent.isFinite && maxExtent > 0 ? maxExtent : 0.0;

    if (_isRestoringScroll) return;

    // 用户开始主动浏览而未点击恢复：略过即不恢复，动态按钮平滑收起。
    if (isUserInteraction &&
        _phase == PtiloResumeProgressPhase.promptExpanded &&
        pixels > 100.0) {
      _collapseTimer?.cancel();
      _phase = PtiloResumeProgressPhase.promptCollapsed;
      _notifySafe();
    } else if (isUserInteraction &&
        _phase == PtiloResumeProgressPhase.undoable &&
        (pixels - _preResumePixels).abs() > 160.0) {
      _undoTimer?.cancel();
      _phase = _checkpoint != null
          ? PtiloResumeProgressPhase.promptCollapsed
          : PtiloResumeProgressPhase.hidden;
      _notifySafe();
    }

    if (!isEnabled) return;

    final items = itemsProvider?.call() ?? const <PtiloArtworkItem>[];
    final ratio = _latestMaxExtent > 0
        ? (pixels / _latestMaxExtent).clamp(0.0, 1.0)
        : 0.0;
    final approxIndex = items.isNotEmpty
        ? (ratio * (items.length - 1)).round().clamp(0, items.length - 1)
        : 0;

    if (pixels < minSavePixels && approxIndex < minSaveIndex) {
      return;
    }

    String anchorId = '';
    String title = '';
    final neighbors = <String>[];
    if (items.isNotEmpty) {
      final anchor = items[approxIndex];
      anchorId = anchor.id;
      title = anchor.title;
      final start = (approxIndex - 3).clamp(0, items.length - 1);
      final end = (approxIndex + 3).clamp(0, items.length - 1);
      for (var i = start; i <= end; i++) {
        if (i != approxIndex) neighbors.add(items[i].id);
      }
    }

    final cp = PtiloFeedProgressCheckpoint(
      streamKey: _streamKey,
      anchorWorkId: anchorId,
      neighborWorkIds: neighbors,
      approxIndex: approxIndex,
      scrollOffsetRatio: ratio,
      scrollPixels: pixels,
      title: title,
      updatedAt: DateTime.now().millisecondsSinceEpoch,
      deviceId: _resolveDeviceId(),
      deviceLabel: _resolveDeviceLabel(),
    );
    if (cp.isMeaningful) {
      _checkpoint = cp;
    }
    _scheduleSave(cp);
  }

  /// 供横向分页视图同步当前页码与代表作品。
  void recordHorizontalPage(
    int pageIndex, {
    int approxStartIndex = 0,
    List<PtiloArtworkItem>? pageItems,
  }) {
    _currentHorizontalPage = pageIndex;
    if (_isRestoringScroll) return;
    if (_phase == PtiloResumeProgressPhase.promptExpanded && pageIndex > 0) {
      _collapseTimer?.cancel();
      _phase = PtiloResumeProgressPhase.promptCollapsed;
      _notifySafe();
    }
    if (_disposed || !isEnabled || _streamKey.trim().isEmpty) return;
    if (pageIndex <= 0 && approxStartIndex < minSaveIndex) return;

    final allItems = itemsProvider?.call() ?? const <PtiloArtworkItem>[];
    final anchorList =
        (pageItems != null && pageItems.isNotEmpty) ? pageItems : allItems;
    final anchorIdx =
        (pageItems != null && pageItems.isNotEmpty)
            ? 0
            : approxStartIndex.clamp(0, anchorList.isEmpty ? 0 : anchorList.length - 1);
    final anchor = anchorList.isNotEmpty ? anchorList[anchorIdx] : null;
    final neighbors = <String>[
      if (allItems.isNotEmpty)
        for (
          var i = (approxStartIndex - 3).clamp(0, allItems.length - 1);
          i <= (approxStartIndex + 3).clamp(0, allItems.length - 1);
          i++
        )
          if (allItems[i].id != anchor?.id) allItems[i].id,
    ];
    final cp = PtiloFeedProgressCheckpoint(
      streamKey: _streamKey,
      anchorWorkId: anchor?.id ?? '',
      neighborWorkIds: neighbors,
      approxIndex: approxStartIndex,
      pageIndex: pageIndex,
      scrollOffsetRatio: _latestMaxExtent > 0
          ? (_latestPixels / _latestMaxExtent).clamp(0.0, 1.0)
          : 0.0,
      scrollPixels: _latestPixels,
      title: anchor?.title ?? '',
      updatedAt: DateTime.now().millisecondsSinceEpoch,
      deviceId: _resolveDeviceId(),
      deviceLabel: _resolveDeviceLabel(),
    );
    _checkpoint = cp;
    _scheduleSave(cp);
  }

  /// 供非纯滚动场景（如快速回顾批次/卡片栈索引）显式记录检查点。
  void recordExplicitCheckpoint({
    required String anchorWorkId,
    int approxIndex = 0,
    int pageIndex = 0,
    double scrollPixels = 0.0,
    double scrollOffsetRatio = 0.0,
    String title = '',
    List<String> neighborWorkIds = const [],
  }) {
    if (_disposed || !isEnabled || _streamKey.trim().isEmpty) return;
    final cp = PtiloFeedProgressCheckpoint(
      streamKey: _streamKey,
      anchorWorkId: anchorWorkId,
      neighborWorkIds: neighborWorkIds,
      approxIndex: approxIndex,
      pageIndex: pageIndex,
      scrollOffsetRatio: scrollOffsetRatio,
      scrollPixels: scrollPixels,
      title: title,
      updatedAt: DateTime.now().millisecondsSinceEpoch,
      deviceId: _resolveDeviceId(),
      deviceLabel: _resolveDeviceLabel(),
    );
    if (cp.isMeaningful) {
      _checkpoint = cp;
    }
    _scheduleSave(cp);
  }

  void _scheduleSave(PtiloFeedProgressCheckpoint cp) {
    _pendingSave = cp;
    _saveTimer?.cancel();
    _saveTimer = Timer(_saveDebounce, () {
      flushPendingSave();
    });
  }

  /// 立即将待写入的检查点刷入 Rust `feed_progress.save`。
  void flushPendingSave() {
    _saveTimer?.cancel();
    final cp = _pendingSave;
    _pendingSave = null;
    if (cp == null || !cp.isMeaningful) return;
    final c = workspaceController;
    if (c == null || !c.isLiveBackend) return;
    unawaited(() async {
      try {
        await c.client.transport.invoke('feed_progress.save', {
          'accountId': c.activeAccountId,
          'streamKey': cp.streamKey,
          'payloadJson': cp.toJsonString(),
          'updatedAt': cp.updatedAt,
        });
      } catch (_) {}
    }());
  }

  /// 执行进度恢复：匹配锚点作品 -> 缺失时最多翻页 5 页 -> 邻近作品/索引/像素兜底 -> 平滑滚动 + 3.5s 回顶部撤销。
  Future<void> resume({bool fromAuto = false}) async {
    final cp = _checkpoint;
    if (_disposed || cp == null) return;
    _collapseTimer?.cancel();
    _undoTimer?.cancel();

    final gen = ++_locateGeneration;
    _preResumePixels = _currentPixels();
    _locatingPage = 0;
    _phase = PtiloResumeProgressPhase.locating;
    _notifySafe();

    try {
      // 若宿主提供自定义恢复逻辑（如快速回顾切回批次/栈索引），优先调用。
      if (onCustomResume != null) {
        final handled = await onCustomResume!(cp);
        if (_disposed || gen != _locateGeneration) return;
        if (handled) {
          _enterUndoablePhase(fromAuto: fromAuto);
          return;
        }
      }

      // 等待 ScrollController 挂载（最多 2.5 秒）。
      final ready = await _waitForScrollReady(gen);
      if (_disposed || gen != _locateGeneration || !ready) {
        _phase = PtiloResumeProgressPhase.promptCollapsed;
        _notifySafe();
        return;
      }

      int? matchedIndex;
      String? matchedWorkId;

      if (itemsProvider != null && cp.anchorWorkId.isNotEmpty) {
        var items = itemsProvider!();
        matchedIndex = items.indexWhere((a) => a.id == cp.anchorWorkId);
        if (matchedIndex >= 0) {
          matchedWorkId = items[matchedIndex].id;
        } else if (onRequestMore != null) {
          for (var page = 1; page <= maxLocatePages; page++) {
            if (_disposed || gen != _locateGeneration) return;
            _locatingPage = page;
            _notifySafe();
            final loadedMore = await onRequestMore!();
            if (_disposed || gen != _locateGeneration) return;
            await Future<void>.delayed(const Duration(milliseconds: 140));
            items = itemsProvider!();
            matchedIndex = items.indexWhere((a) => a.id == cp.anchorWorkId);
            if (matchedIndex >= 0) {
              matchedWorkId = items[matchedIndex].id;
              break;
            }
            if (!loadedMore) break;
          }
        }

        // 兜底 1：匹配邻近作品 ID。
        if (matchedIndex == null || matchedIndex < 0) {
          for (final nid in cp.neighborWorkIds) {
            final idx = items.indexWhere((a) => a.id == nid);
            if (idx >= 0) {
              matchedIndex = idx;
              matchedWorkId = items[idx].id;
              break;
            }
          }
        }
      }

      if (_disposed || gen != _locateGeneration) return;

      final sc = scrollController;
      if (sc != null && sc.hasClients && sc.position.hasContentDimensions) {
        final maxExtent = sc.position.maxScrollExtent;
        double targetPixels;
        final items = itemsProvider?.call() ?? const <PtiloArtworkItem>[];

        if (matchedIndex != null &&
            matchedIndex >= 0 &&
            items.length > 1 &&
            maxExtent > 0) {
          // 如果锚点位置与上次记录一致且像素合法，优先使用精确像素；若顶部插入了新作品则按比例换算。
          final indexShifted = (matchedIndex - cp.approxIndex).abs() > 2;
          if (!indexShifted &&
              cp.scrollPixels > 0 &&
              cp.scrollPixels <= maxExtent + 120) {
            targetPixels = cp.scrollPixels.clamp(0.0, maxExtent);
          } else {
            final ratio = (matchedIndex / (items.length - 1)).clamp(0.0, 1.0);
            targetPixels = (ratio * maxExtent).clamp(0.0, maxExtent);
          }
        } else if (cp.scrollPixels > 0 && maxExtent > 0) {
          targetPixels = cp.scrollPixels.clamp(0.0, maxExtent);
        } else if (cp.scrollOffsetRatio > 0 && maxExtent > 0) {
          targetPixels = (cp.scrollOffsetRatio * maxExtent).clamp(
            0.0,
            maxExtent,
          );
        } else {
          targetPixels = 0.0;
        }

        _isRestoringScroll = true;
        try {
          await sc.animateTo(
            targetPixels,
            duration: VenireMotion.sidebarTransition,
            curve: VenireMotion.standardSpatialCurve,
          );
        } finally {
          _isRestoringScroll = false;
        }

        if (matchedWorkId != null && onHighlightWorkId != null) {
          onHighlightWorkId!(matchedWorkId);
        }
      }

      if (_disposed || gen != _locateGeneration) return;
      _enterUndoablePhase(fromAuto: fromAuto);
    } catch (_) {
      if (_disposed || gen != _locateGeneration) return;
      _phase = PtiloResumeProgressPhase.promptCollapsed;
      _notifySafe();
    }
  }

  void _enterUndoablePhase({required bool fromAuto}) {
    _locatingPage = 0;
    _phase = PtiloResumeProgressPhase.undoable;
    _notifySafe();
    _undoTimer?.cancel();
    _undoTimer = Timer(_undoDuration, () {
      if (_disposed) return;
      if (_phase == PtiloResumeProgressPhase.undoable) {
        _phase = _checkpoint != null
            ? PtiloResumeProgressPhase.promptCollapsed
            : PtiloResumeProgressPhase.hidden;
        _notifySafe();
      }
    });
  }

  Future<bool> _waitForScrollReady(int gen) async {
    final sc = scrollController;
    if (sc == null) return false;
    final deadline = DateTime.now().add(const Duration(milliseconds: 2500));
    while (!_disposed && gen == _locateGeneration) {
      if (sc.hasClients && sc.position.hasContentDimensions) {
        return true;
      }
      if (DateTime.now().isAfter(deadline)) return false;
      await Future<void>.delayed(const Duration(milliseconds: 80));
    }
    return false;
  }

  /// 取消翻页定位。
  void cancelLocating() {
    _locateGeneration++;
    _locatingPage = 0;
    _phase = _checkpoint != null
        ? PtiloResumeProgressPhase.promptCollapsed
        : PtiloResumeProgressPhase.hidden;
    _notifySafe();
  }

  /// 恢复后 3.5 秒内一键回到顶部。
  Future<void> undoToTop() async {
    _undoTimer?.cancel();
    _phase = _checkpoint != null
        ? PtiloResumeProgressPhase.promptCollapsed
        : PtiloResumeProgressPhase.hidden;
    _mutedForSession = true;
    _notifySafe();
    if (onCustomUndoToTop != null) {
      _isRestoringScroll = true;
      try {
        await onCustomUndoToTop!();
      } finally {
        _isRestoringScroll = false;
      }
    }
    final sc = scrollController;
    if (sc != null && sc.hasClients) {
      _isRestoringScroll = true;
      try {
        await sc.animateTo(
          0.0,
          duration: VenireMotion.navMorphTransition,
          curve: VenireMotion.standardSpatialCurve,
        );
      } finally {
        _isRestoringScroll = false;
      }
    }
  }

  /// 仅在本会话中略过/隐藏浮动提示（不删除断点，仍可从顶部按钮或「更多」菜单点击恢复）。
  void dismissForSession() {
    _cancelTimers();
    _locateGeneration++;
    _mutedForSession = true;
    _phase = _checkpoint != null
        ? PtiloResumeProgressPhase.promptCollapsed
        : PtiloResumeProgressPhase.hidden;
    _notifySafe();
  }

  /// 永久清除当前 streamKey 的进度锚点（写入 tombstone）。
  Future<void> clearCheckpoint() async {
    _cancelTimers();
    _locateGeneration++;
    _pendingSave = null;
    _checkpoint = null;
    _mutedForSession = true;
    _phase = PtiloResumeProgressPhase.hidden;
    _notifySafe();
    final c = workspaceController;
    if (c == null || !c.isLiveBackend) return;
    try {
      await c.client.transport.invoke('feed_progress.delete', {
        'accountId': c.activeAccountId,
        'streamKey': _streamKey,
        'deletedAt': DateTime.now().millisecondsSinceEpoch,
      });
    } catch (_) {}
  }

  double _currentPixels() {
    final sc = scrollController;
    if (sc != null && sc.hasClients && sc.position.hasContentDimensions) {
      return sc.position.pixels;
    }
    return _latestPixels;
  }

  void _cancelTimers() {
    _saveTimer?.cancel();
    _collapseTimer?.cancel();
    _undoTimer?.cancel();
  }

  void _notifySafe() {
    if (!_disposed) notifyListeners();
  }

  static String _resolveDeviceId() {
    if (kIsWeb) return 'flutter-web';
    return 'flutter-${Platform.operatingSystem}';
  }

  static String _resolveDeviceLabel() {
    if (kIsWeb) return 'Web';
    return switch (Platform.operatingSystem) {
      'macos' => 'macOS',
      'android' => 'Android',
      'ios' => 'iOS',
      'windows' => 'Windows',
      'linux' => 'Linux',
      final other => other,
    };
  }

  @override
  void dispose() {
    flushPendingSave();
    _disposed = true;
    _cancelTimers();
    _detachScrollController(scrollController);
    super.dispose();
  }
}
