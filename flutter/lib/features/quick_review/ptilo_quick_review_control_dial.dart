import 'dart:async';
import 'dart:collection';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_quick_review/venire_quick_review.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 兼容别名：快速回顾操控形态与停靠位置统一复用 `venire_design_system` 公共 `VenireControlDialPlacement`。
typedef QuickReviewControlPlacement = VenireControlDialPlacement;

/// 轮盘可绑定的快捷动作。
enum QuickReviewDialAction {
  completeBatch('complete_batch', '完成本批', Icons.check_rounded),
  nextBatch('next_batch', '下一批', Icons.chevron_right_rounded),
  previousBatch('previous_batch', '上一批', Icons.chevron_left_rounded),
  openBubbles('open_bubbles', '打开气泡', Icons.bubble_chart_rounded),
  endBatch('end_batch', '结束批次', Icons.stop_rounded),
  toggleLayout('toggle_layout', '切换布局', Icons.view_quilt_rounded),
  openSettings('open_settings', '回顾设置', Icons.tune_rounded),
  openEmojiReaction(
    'open_emoji_reaction',
    'Emoji 评价',
    Icons.add_reaction_rounded,
  ),
  none('none', '无操作', Icons.block_rounded);

  const QuickReviewDialAction(this.storageKey, this.label, this.icon);
  final String storageKey;
  final String label;
  final IconData icon;

  static QuickReviewDialAction fromStorage(
    String? raw,
    QuickReviewDialAction fallback,
  ) => values.firstWhere((e) => e.storageKey == raw, orElse: () => fallback);
}

/// 快速回顾底部轮盘 / 底栏的持久化用户配置（扩展公共轮盘半径、扇叶尺寸、触发延迟与触觉反馈）。
class PtiloQuickReviewControlConfig {
  const PtiloQuickReviewControlConfig({
    this.placement = VenireControlDialPlacement.auto,
    this.tapAction = QuickReviewDialAction.completeBatch,
    this.horizontalAction = QuickReviewDialAction.nextBatch,
    this.diagonalAction = QuickReviewDialAction.openBubbles,
    this.upAction = QuickReviewDialAction.previousBatch,
    this.extraAction = QuickReviewDialAction.endBatch,
    this.radius = 92.0,
    this.buttonSize = 52.0,
    this.longPressDelayMs = 140,
    this.hapticsEnabled = true,
  });

  static const defaults = PtiloQuickReviewControlConfig();

  final VenireControlDialPlacement placement;
  final QuickReviewDialAction tapAction;
  final QuickReviewDialAction horizontalAction;
  final QuickReviewDialAction diagonalAction;
  final QuickReviewDialAction upAction;
  final QuickReviewDialAction extraAction;
  final double radius;
  final double buttonSize;
  final int longPressDelayMs;
  final bool hapticsEnabled;

  VenireControlDialPlacement resolvedPlacement({required bool isPhone}) =>
      placement.resolve(isPhone: isPhone);

  bool isDial({required bool isPhone}) => placement.isDial(isPhone: isPhone);

  VenireControlDialBindings<QuickReviewDialAction> toBindings() =>
      VenireControlDialBindings<QuickReviewDialAction>(
        placement: placement,
        tapAction: tapAction,
        horizontalAction: horizontalAction,
        diagonalAction: diagonalAction,
        upAction: upAction,
        extraAction: extraAction,
        radius: radius,
        buttonSize: buttonSize,
        longPressDelayMs: longPressDelayMs,
        hapticsEnabled: hapticsEnabled,
      );

  factory PtiloQuickReviewControlConfig.fromBindings(
    VenireControlDialBindings<QuickReviewDialAction> b,
  ) => PtiloQuickReviewControlConfig(
    placement: b.placement,
    tapAction: b.tapAction,
    horizontalAction: b.horizontalAction,
    diagonalAction: b.diagonalAction,
    upAction: b.upAction,
    extraAction: b.extraAction,
    radius: b.radius,
    buttonSize: b.buttonSize,
    longPressDelayMs: b.longPressDelayMs,
    hapticsEnabled: b.hapticsEnabled,
  );

  PtiloQuickReviewControlConfig copyWith({
    VenireControlDialPlacement? placement,
    QuickReviewDialAction? tapAction,
    QuickReviewDialAction? horizontalAction,
    QuickReviewDialAction? diagonalAction,
    QuickReviewDialAction? upAction,
    QuickReviewDialAction? extraAction,
    double? radius,
    double? buttonSize,
    int? longPressDelayMs,
    bool? hapticsEnabled,
  }) => PtiloQuickReviewControlConfig(
    placement: placement ?? this.placement,
    tapAction: tapAction ?? this.tapAction,
    horizontalAction: horizontalAction ?? this.horizontalAction,
    diagonalAction: diagonalAction ?? this.diagonalAction,
    upAction: upAction ?? this.upAction,
    extraAction: extraAction ?? this.extraAction,
    radius: radius ?? this.radius,
    buttonSize: buttonSize ?? this.buttonSize,
    longPressDelayMs: longPressDelayMs ?? this.longPressDelayMs,
    hapticsEnabled: hapticsEnabled ?? this.hapticsEnabled,
  );

  Map<String, Object> toJson() => {
    'placement': placement.storageKey,
    'tap': tapAction.storageKey,
    'horizontal': horizontalAction.storageKey,
    'diagonal': diagonalAction.storageKey,
    'up': upAction.storageKey,
    'extra': extraAction.storageKey,
    'radius': radius,
    'buttonSize': buttonSize,
    'longPressDelayMs': longPressDelayMs,
    'hapticsEnabled': hapticsEnabled,
  };

  factory PtiloQuickReviewControlConfig.fromJson(Map<String, dynamic> map) {
    return PtiloQuickReviewControlConfig(
      placement: VenireControlDialPlacement.fromStorage(
        map['placement'] as String?,
      ),
      tapAction: QuickReviewDialAction.fromStorage(
        map['tap'] as String?,
        defaults.tapAction,
      ),
      horizontalAction: QuickReviewDialAction.fromStorage(
        map['horizontal'] as String?,
        defaults.horizontalAction,
      ),
      diagonalAction: QuickReviewDialAction.fromStorage(
        map['diagonal'] as String?,
        defaults.diagonalAction,
      ),
      upAction: QuickReviewDialAction.fromStorage(
        map['up'] as String?,
        defaults.upAction,
      ),
      extraAction: QuickReviewDialAction.fromStorage(
        (map['extra'] ?? map['longPress']) as String?,
        defaults.extraAction,
      ),
      radius: ((map['radius'] as num?)?.toDouble() ?? defaults.radius).clamp(
        72.0,
        128.0,
      ),
      buttonSize:
          ((map['buttonSize'] as num?)?.toDouble() ?? defaults.buttonSize)
              .clamp(42.0, 64.0),
      longPressDelayMs:
          ((map['longPressDelayMs'] as num?)?.toInt() ??
                  defaults.longPressDelayMs)
              .clamp(60, 400),
      hapticsEnabled:
          (map['hapticsEnabled'] as bool?) ?? defaults.hapticsEnabled,
    );
  }
}

/// 快速回顾轮盘与操控配置存储（以 Rust SQLite `PtiloSettingsStore` 为单一真源）：
/// - 轮盘停靠位置、手感参数、5 槽位手势绑定统一读写 Rust `quickReview.controlConfig`；
/// - 自动参与 Rust 云同步；`SharedPreferences` 仅在无 Rust store 的离线/单测场景作本地兜底。
class PtiloQuickReviewControlConfigStore extends ChangeNotifier {
  PtiloQuickReviewControlConfigStore._();

  static final instance = PtiloQuickReviewControlConfigStore._();
  static const controlConfigSettingKey = 'quickReview.controlConfig';
  static const _prefsKey = 'ptilo.quick_review.control_config.v1';
  static const _autoAdvanceKey = 'ptilo.quick_review.auto_advance.v1';
  static const _autoEnterReviewKey = 'ptilo.quick_review.auto_enter_review.v1';
  static const _feedLayoutKey = 'ptilo.quick_review.feed_layout.v1';

  PtiloSettingsStore? _settingsStore;
  final _settingsStoreOwners =
      LinkedHashMap<PtiloSettingsStore, Set<Object>>.identity();
  PtiloQuickReviewControlConfig _config =
      PtiloQuickReviewControlConfig.defaults;
  bool? _savedAutoAdvance;
  bool? _savedAutoEnterReview;
  String? _savedFeedLayout;
  bool _hydrated = false;

  PtiloQuickReviewControlConfig get config => _config;
  bool? get savedAutoAdvance => _savedAutoAdvance;
  bool? get savedAutoEnterReview => _savedAutoEnterReview;
  String? get savedFeedLayout => _savedFeedLayout;
  bool get usesDialOnPhone => _config.isDial(isPhone: true);
  bool get usesRightDialOnPhone =>
      _config.isDial(isPhone: true) &&
      _config.placement.isRightAnchored(isPhone: true);

  void attachSettingsStore(PtiloSettingsStore store, {Object? owner}) {
    _settingsStoreOwners
        .putIfAbsent(store, () => <Object>{})
        .add(owner ?? store);
    _settingsStore = store;
    syncFromSettingsStore(store);
  }

  void detachSettingsStore(PtiloSettingsStore store, {Object? owner}) {
    final registrations = _settingsStoreOwners[store];
    registrations?.remove(owner ?? store);
    if (registrations?.isEmpty ?? false) _settingsStoreOwners.remove(store);
    if (identical(_settingsStore, store) &&
        !_settingsStoreOwners.containsKey(store)) {
      _settingsStore = _settingsStoreOwners.isEmpty
          ? null
          : _settingsStoreOwners.keys.last;
      final remaining = _settingsStore;
      if (remaining != null) syncFromSettingsStore(remaining);
    }
  }

  void syncFromSettingsStore(PtiloSettingsStore store) {
    var changed = false;
    final rawConfig = store.stringValue(controlConfigSettingKey, '');
    if (rawConfig.isNotEmpty) {
      try {
        final decoded = jsonDecode(rawConfig);
        if (decoded is Map) {
          final next = PtiloQuickReviewControlConfig.fromJson(
            decoded.cast<String, dynamic>(),
          );
          if (jsonEncode(next.toJson()) != jsonEncode(_config.toJson())) {
            _config = next;
            changed = true;
          }
        }
      } catch (_) {}
    }
    if (store.hasKey(ptiloCompleteBatchAdvancesKey)) {
      final v = store.boolValue(ptiloCompleteBatchAdvancesKey, false);
      if (_savedAutoAdvance != v) {
        _savedAutoAdvance = v;
        changed = true;
      }
    }
    if (store.hasKey('quickReview.autoEnterReview')) {
      final v = store.boolValue('quickReview.autoEnterReview', true);
      if (_savedAutoEnterReview != v) {
        _savedAutoEnterReview = v;
        changed = true;
      }
    }
    final layout = store.stringValue('quickReview.layout', '');
    if (layout.isNotEmpty && _savedFeedLayout != layout) {
      _savedFeedLayout = layout;
      changed = true;
    }
    if (changed) notifyListeners();
  }

  Future<void> ensureHydrated() async {
    final store = _settingsStore;
    if (store != null && store.hydrated) {
      syncFromSettingsStore(store);
      _hydrated = true;
      return;
    }
    if (_hydrated) return;
    _hydrated = true;
    try {
      final prefs = await SharedPreferences.getInstance();
      var changed = false;
      final raw = prefs.getString(_prefsKey);
      if (raw != null && raw.isNotEmpty) {
        final decoded = jsonDecode(raw);
        if (decoded is Map<String, dynamic>) {
          _config = PtiloQuickReviewControlConfig.fromJson(decoded);
          changed = true;
        }
      }
      if (prefs.containsKey(_autoAdvanceKey)) {
        _savedAutoAdvance = prefs.getBool(_autoAdvanceKey);
        changed = true;
      }
      if (prefs.containsKey(_autoEnterReviewKey)) {
        _savedAutoEnterReview = prefs.getBool(_autoEnterReviewKey);
        changed = true;
      }
      final layout = prefs.getString(_feedLayoutKey);
      if (layout != null && layout.isNotEmpty) {
        _savedFeedLayout = layout;
        changed = true;
      }
      if (changed) notifyListeners();
    } catch (_) {
      // 离线/单测无 SharedPreferences 插件时静默保留默认配置。
    }
  }

  void update(PtiloQuickReviewControlConfig next) {
    _config = next;
    notifyListeners();
    final encoded = jsonEncode(next.toJson());
    final store = _settingsStore;
    if (store != null) {
      unawaited(store.setValue(controlConfigSettingKey, encoded));
    }
    unawaited(_persistString(_prefsKey, encoded));
  }

  void saveAutoAdvance(bool enabled) {
    if (_savedAutoAdvance == enabled) return;
    _savedAutoAdvance = enabled;
    notifyListeners();
    unawaited(_persistBool(_autoAdvanceKey, enabled));
  }

  void saveAutoEnterReview(bool enabled) {
    if (_savedAutoEnterReview == enabled) return;
    _savedAutoEnterReview = enabled;
    notifyListeners();
    unawaited(_persistBool(_autoEnterReviewKey, enabled));
  }

  void saveFeedLayout(String mode) {
    if (_savedFeedLayout == mode) return;
    _savedFeedLayout = mode;
    notifyListeners();
    unawaited(_persistString(_feedLayoutKey, mode));
  }

  void reset() => update(PtiloQuickReviewControlConfig.defaults);

  Future<void> _persistBool(String key, bool value) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setBool(key, value);
    } catch (_) {}
  }

  Future<void> _persistString(String key, String value) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString(key, value);
    } catch (_) {}
  }
}

/// 快速回顾悬浮轮盘：薄封装 `venire_design_system` 公共 `VenireControlDial`。
class PtiloQuickReviewControlDial extends StatelessWidget {
  const PtiloQuickReviewControlDial({
    super.key,
    required this.config,
    required this.isPhone,
    required this.enabled,
    required this.hasActiveBatch,
    required this.canGoPreviousBatch,
    required this.canGoNextSavedBatch,
    required this.bubbleCount,
    required this.onDispatchAction,
    required this.bottomBarBuilder,
    this.bottomInset = 16,
  });

  final PtiloQuickReviewControlConfig config;
  final bool isPhone;
  final bool enabled;
  final bool hasActiveBatch;
  final bool canGoPreviousBatch;
  final bool canGoNextSavedBatch;
  final int bubbleCount;
  final ValueChanged<QuickReviewDialAction> onDispatchAction;
  final Widget Function(BuildContext context, {required bool compactCorner})
  bottomBarBuilder;
  final double bottomInset;

  bool _isActionAvailable(QuickReviewDialAction action) {
    if (action == QuickReviewDialAction.none) return false;
    if (!enabled &&
        action != QuickReviewDialAction.openBubbles &&
        action != QuickReviewDialAction.openSettings &&
        action != QuickReviewDialAction.toggleLayout) {
      return false;
    }
    return switch (action) {
      QuickReviewDialAction.previousBatch =>
        hasActiveBatch && canGoPreviousBatch,
      QuickReviewDialAction.completeBatch ||
      QuickReviewDialAction.nextBatch ||
      QuickReviewDialAction.endBatch ||
      QuickReviewDialAction.openEmojiReaction => hasActiveBatch,
      _ => true,
    };
  }

  String _actionLabel(BuildContext context, QuickReviewDialAction action) =>
      action == QuickReviewDialAction.openEmojiReaction
      ? context.t.ptilo.reaction_quick_review_dial_label
      : action.label;

  @override
  Widget build(BuildContext context) {
    return VenireControlDial<QuickReviewDialAction>(
      dialKey: const ValueKey('quick_review_control_dial'),
      bindings: config.toBindings(),
      isPhone: isPhone,
      thumbBadgeCount: bubbleCount,
      bottomInset: bottomInset,
      actionSpecBuilder: (action) => VenireControlDialActionSpec(
        value: action,
        label: _actionLabel(context, action),
        icon: action.icon,
        badgeCount: action == QuickReviewDialAction.openBubbles
            ? bubbleCount
            : 0,
        enabled: _isActionAvailable(action),
        isNone: action == QuickReviewDialAction.none,
      ),
      onDispatchAction: onDispatchAction,
      bottomBarBuilder: bottomBarBuilder,
    );
  }
}

/// 公共轮盘自定义卡片（供「设置 → 导航与手势」、「设置 → 快速回顾」与回顾浮窗统一复用）。
class PtiloQuickReviewControlDialCustomizer extends StatefulWidget {
  const PtiloQuickReviewControlDialCustomizer({
    super.key,
    this.store,
    this.title = '悬浮轮盘与操控自定义',
    this.subtitle = '调整轮盘停靠位置、展开半径、按键大小与 5 个方向手势绑定',
    this.keyPrefix = 'quick_review',
    this.showTuningControls = true,
  });

  final PtiloQuickReviewControlConfigStore? store;
  final String title;
  final String subtitle;
  final String keyPrefix;
  final bool showTuningControls;

  @override
  State<PtiloQuickReviewControlDialCustomizer> createState() =>
      _PtiloQuickReviewControlDialCustomizerState();
}

class _PtiloQuickReviewControlDialCustomizerState
    extends State<PtiloQuickReviewControlDialCustomizer> {
  PtiloQuickReviewControlConfigStore get _store =>
      widget.store ?? PtiloQuickReviewControlConfigStore.instance;

  @override
  void initState() {
    super.initState();
    unawaited(_store.ensureHydrated());
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: _store,
      builder: (context, _) {
        return VenireControlDialCustomizerCard<QuickReviewDialAction>(
          title: widget.title,
          subtitle: widget.subtitle,
          keyPrefix: widget.keyPrefix,
          showTuningControls: widget.showTuningControls,
          bindings: _store.config.toBindings(),
          availableActions: QuickReviewDialAction.values,
          actionSpecBuilder: (action) => VenireControlDialActionSpec(
            value: action,
            label: action == QuickReviewDialAction.openEmojiReaction
                ? context.t.ptilo.reaction_quick_review_dial_label
                : action.label,
            icon: action.icon,
            isNone: action == QuickReviewDialAction.none,
          ),
          onChanged: (next) =>
              _store.update(PtiloQuickReviewControlConfig.fromBindings(next)),
          onReset: _store.reset,
        );
      },
    );
  }
}

/// 统一浮窗版「回顾设置」：
/// - 移动端使用 `VenireAdaptiveSheet.show`（悬停半高、上滑铺满）；
/// - 桌面端使用右侧自适应抽屉；
/// - 完整保留原版回顾设置，并集成公共轮盘停靠位置、手感与手势自定义配置。
Future<void> showPtiloQuickReviewOptionsSheet({
  required BuildContext context,
  required QuickReviewPreferences preferences,
  required bool hasAccount,
  required bool hasBatch,
  required bool busy,
  required Future<bool> Function(QuickReviewPreferences) onSave,
  required ValueChanged<QuickReviewResetScope> onReset,
  required String presentation,
  required Future<bool> Function(String) onPresentationChange,
  required String? Function() saveError,
  required String gridLabel,
  required bool autoAdvance,
  required Future<bool> Function(bool) onAutoAdvanceChange,
  bool autoEnterReview = true,
  Future<bool> Function(bool)? onAutoEnterReviewChange,
  required PtiloQuickReviewControlConfigStore controlStore,
  String? fixedSourceLabel,
}) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    builder: (sheetContext, scrollController) =>
        _PtiloQuickReviewUnifiedOptionsBody(
          scrollController: scrollController,
          preferences: preferences,
          hasAccount: hasAccount,
          hasBatch: hasBatch,
          busy: busy,
          presentation: presentation,
          onPresentationChange: onPresentationChange,
          saveError: saveError,
          gridLabel: gridLabel,
          autoAdvance: autoAdvance,
          onAutoAdvanceChange: onAutoAdvanceChange,
          autoEnterReview: autoEnterReview,
          onAutoEnterReviewChange: onAutoEnterReviewChange,
          fixedSourceLabel: fixedSourceLabel,
          controlStore: controlStore,
          onDismiss: () => Navigator.of(sheetContext).pop(),
          onSave: (next) async {
            final saved = await onSave(next);
            if (saved &&
                sheetContext.mounted &&
                ModalRoute.of(sheetContext)?.isCurrent == true) {
              Navigator.of(sheetContext).pop();
            }
            return saved;
          },
          onReset: (scope) {
            Navigator.of(sheetContext).pop();
            onReset(scope);
          },
        ),
  );
}

class _PtiloQuickReviewUnifiedOptionsBody extends StatelessWidget {
  const _PtiloQuickReviewUnifiedOptionsBody({
    required this.preferences,
    required this.hasAccount,
    required this.hasBatch,
    required this.busy,
    required this.presentation,
    required this.onPresentationChange,
    required this.saveError,
    required this.gridLabel,
    required this.autoAdvance,
    required this.onAutoAdvanceChange,
    this.autoEnterReview = true,
    this.onAutoEnterReviewChange,
    required this.controlStore,
    required this.onDismiss,
    required this.onSave,
    required this.onReset,
    this.scrollController,
    this.fixedSourceLabel,
  });

  final ScrollController? scrollController;
  final QuickReviewPreferences preferences;
  final bool hasAccount;
  final bool hasBatch;
  final bool busy;
  final String presentation;
  final Future<bool> Function(String) onPresentationChange;
  final String? Function() saveError;
  final String gridLabel;
  final bool autoAdvance;
  final Future<bool> Function(bool) onAutoAdvanceChange;
  final bool autoEnterReview;
  final Future<bool> Function(bool)? onAutoEnterReviewChange;
  final PtiloQuickReviewControlConfigStore controlStore;
  final VoidCallback onDismiss;
  final Future<bool> Function(QuickReviewPreferences) onSave;
  final ValueChanged<QuickReviewResetScope> onReset;
  final String? fixedSourceLabel;

  @override
  Widget build(BuildContext context) {
    return SingleChildScrollView(
      controller: scrollController,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          QuickReviewOptionsContent(
            preferences: preferences,
            hasAccount: hasAccount,
            hasBatch: hasBatch,
            busy: busy,
            presentation: presentation,
            onPresentationChange: onPresentationChange,
            saveError: saveError,
            gridLabel: gridLabel,
            autoAdvance: autoAdvance,
            onAutoAdvanceChange: onAutoAdvanceChange,
            autoEnterReview: autoEnterReview,
            onAutoEnterReviewChange: onAutoEnterReviewChange,
            fixedSourceLabel: fixedSourceLabel,
            onDismiss: onDismiss,
            onSave: onSave,
            onReset: onReset,
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
            child: PtiloQuickReviewControlDialCustomizer(
              store: controlStore,
              title: '底部轮盘与操控自定义',
            ),
          ),
        ],
      ),
    );
  }
}
